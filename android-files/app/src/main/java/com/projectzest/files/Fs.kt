package com.projectzest.files

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.nio.charset.Charset
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

data class FileItem(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
)

enum class SortBy { NAME, SIZE, DATE }

class ShellResult(val code: Int, val out: String, val err: String) {
    val ok: Boolean get() = code == 0
}

/**
 * Runs a command either as the app (sh) or as root (su).
 * Root commands go through up to [MAX_ROOT] long-lived `su` shells ([RootSession]) instead of starting `su` for every call:
 * starting `su` is the slow part (the superuser daemon checks the app each time), the command itself is usually fast.
 * Plain `sh` commands still start one process per call (cheap, no daemon involved).
 */
object Shell {
    private const val MAX_ROOT = 3
    private val plain = java.util.Collections.synchronizedSet(HashSet<Process>())
    private val poolLock = ReentrantLock()
    private val poolFree = poolLock.newCondition()
    private val idle = java.util.ArrayDeque<RootSession>()
    private val busy = HashSet<RootSession>()
    private var live = 0
    /** Becomes true after the first root command got an answer: until then only one `su` is started, so the superuser prompt appears once. */
    @Volatile private var rootSeen = false

    /** Stops the commands that are running right now (used by the Cancel button). */
    fun cancel() {
        synchronized(plain) { plain.toList() }.forEach { it.destroyForcibly() }
        poolLock.withLock { busy.toList() }.forEach { it.kill() }
    }

    /**
     * How many root commands could start right now without waiting (idle sessions plus room for new ones).
     * 0 until the first root command got an answer, so nothing ahead of the user ever triggers the superuser prompt.
     */
    fun rootFree(): Int = poolLock.withLock {
        if (!rootSeen) 0 else idle.count { !it.dead } + (MAX_ROOT - live).coerceAtLeast(0)
    }

    /** Result code of a command that was stopped because it ran longer than its time limit (see [run]). */
    const val TIMED_OUT = -2

    /**
     * [timeoutMs] > 0: a root command that is still running after that long is stopped (its `su` shell is killed and the
     * pool starts a new one) and the result has code [TIMED_OUT]. 0 = no limit (copy, tar, backups and the terminal need none).
     * Meant for things that should be quick but can hang on a broken mount: listings, stat.
     */
    fun run(cmd: String, root: Boolean, timeoutMs: Long = 0L): ShellResult = if (root) runRoot(cmd, timeoutMs) else runPlain(cmd)

    /**
     * Root command whose output is handed over while it is still running: [onLines] gets the new complete lines
     * (at most every ~120 ms). The returned result still holds the whole output.
     */
    fun runStream(cmd: String, timeoutMs: Long = 0L, onLines: (String) -> Unit): ShellResult {
        val s = try { acquire() } catch (e: Exception) { return ShellResult(-1, "", e.message ?: "error") }
        val r = try { s.execStream(cmd, onLines, timeoutMs) } finally { release(s) }
        if (r.code >= 0) rootSeen = true
        return r
    }

    /**
     * After the first root answer: starts a second `su` shell in the background, so two commands at the same time
     * (a listing and a stat, a listing and a tap) do not wait for the second shell to start.
     */
    fun prewarmRoot() {
        if (!rootSeen) return
        thread(isDaemon = true, name = "zile-su-warm") {
            val room = poolLock.withLock { if (live < 2) { live++; true } else false }
            if (!room) return@thread
            val s = try { startRootSession() } catch (e: Exception) {
                poolLock.withLock { live--; poolFree.signalAll() }
                return@thread
            }
            poolLock.withLock { idle.addLast(s); poolFree.signalAll() }
        }
    }

    /** Shared worker pool for the "run these at the same time" helpers (idle threads end after 60 s; daemon threads). */
    private val pool: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "zile-shell").apply { isDaemon = true }
    }

    /** Runs independent commands at the same time and returns the results in the same order. */
    fun runAll(vararg jobs: Pair<String, Boolean>): List<ShellResult> {
        if (jobs.size == 1) return listOf(run(jobs[0].first, jobs[0].second))
        val futures = jobs.map { j -> pool.submit<ShellResult> { run(j.first, j.second) } }
        return futures.map { f -> try { f.get() } catch (e: Exception) { ShellResult(-1, "", "no result") } }
    }

    /** Runs two independent pieces of work at the same time (for example a shell command and an Android API call). */
    fun <A, B> both(a: () -> A, b: () -> B): Pair<A, B> {
        val fa = pool.submit<A> { a() }
        val rb = try { b() } catch (e: Throwable) { fa.cancel(true); throw e }
        val ra = try { fa.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        return ra to rb
    }

    private fun runPlain(cmd: String): ShellResult {
        var started: Process? = null
        return try {
            val p = ProcessBuilder("sh", "-c", cmd).start()
            started = p
            plain.add(p)
            var err = ""
            val t = thread { err = p.errorStream.bufferedReader().use { it.readText() } }
            val out = p.inputStream.bufferedReader().use { it.readText() }
            val code = p.waitFor()
            t.join()
            ShellResult(code, out, err)
        } catch (e: Exception) {
            ShellResult(-1, "", e.message ?: "error")
        } finally {
            started?.let { plain.remove(it) }
        }
    }

    private fun runRoot(cmd: String, timeoutMs: Long): ShellResult {
        val s = try { acquire() } catch (e: Exception) { return ShellResult(-1, "", e.message ?: "error") }
        val r = try { s.exec(cmd, timeoutMs) } finally { release(s) }
        if (r.code >= 0) rootSeen = true
        return r
    }

    private fun acquire(): RootSession {
        poolLock.withLock {
            while (true) {
                while (true) {
                    val s = idle.pollFirst() ?: break
                    if (!s.dead) { busy.add(s); return s }
                    live--
                }
                if (live < (if (rootSeen) MAX_ROOT else 1)) { live++; break }
                poolFree.awaitUninterruptibly()
            }
        }
        try {
            val s = startRootSession()
            poolLock.withLock { busy.add(s) }
            return s
        } catch (e: Exception) {
            poolLock.withLock { live--; poolFree.signalAll() }
            throw e
        }
    }

    private fun release(s: RootSession) {
        poolLock.withLock {
            busy.remove(s)
            if (s.dead) live-- else idle.addLast(s)
            poolFree.signalAll()
        }
    }

    /**
     * Since Android 11 every app runs in its own mount namespace where /data/data (and /data/user/0) only holds the app's own folder.
     * A plain `su` started from the app can inherit that view, so root "works" (uid=0) but /data/data shows just one or two entries.
     * These launchers put the root shell into the global (init) namespace instead. They are tried in order; the first one that
     * really gives `uid=0` is remembered for the rest of the run, and a plain `su` is the last fallback.
     */
    private val SU_LAUNCHERS: List<List<String>> = listOf(
        listOf("su", "--mount-master"),                                        // Magisk, KernelSU, APatch
        listOf("su", "-M"),                                                    // short form of the same option
        listOf("su", "-c", "nsenter --mount=/proc/1/ns/mnt -- sh"),            // any su that can run nsenter
        listOf("su", "-c", "toybox nsenter --mount=/proc/1/ns/mnt -- sh"),
        listOf("su"),                                                          // plain: namespace is whatever su gives
    )
    @Volatile private var launcher: List<String>? = null
    /** true: the root shell is in init's mount namespace (sees every /data/data); false: it is not; null: not checked yet. */
    @Volatile var globalNs: Boolean? = null
        private set
    private val launcherLock = Any()

    /** The su command line that is in use now (for the health screen / debugging). */
    fun rootLauncher(): String? = launcher?.joinToString(" ")

    private fun startRootSession(): RootSession {
        launcher?.let { return RootSession.start(it) }
        synchronized(launcherLock) {
            launcher?.let { return RootSession.start(it) }
            var lastError: Exception? = null
            // uid=0 alone is not enough: a su that ignores the namespace option still answers uid=0 but sees the app's
            // private /data/data. A launcher only wins when its shell is in the same mount namespace as init (pid 1).
            var rootOnly: List<String>? = null
            for (argv in SU_LAUNCHERS) {
                try {
                    val s = RootSession.start(argv)
                    val r = s.exec("id")
                    if (r.ok && r.out.contains("uid=0")) {
                        val ns = s.exec("a=\$(readlink /proc/self/ns/mnt 2>/dev/null); b=\$(readlink /proc/1/ns/mnt 2>/dev/null); [ -n \"\$a\" ] && [ \"\$a\" = \"\$b\" ] && echo GLOBAL")
                        if (ns.out.contains("GLOBAL")) { launcher = argv; globalNs = true; return s }
                        if (rootOnly == null) rootOnly = argv
                    }
                    s.kill()
                } catch (e: Exception) {
                    lastError = e
                }
            }
            // no launcher reached the global namespace: use the first one that gives root (/data/data may look nearly empty)
            rootOnly?.let { argv ->
                val s = RootSession.start(argv)
                launcher = argv; globalNs = false
                return s
            }
            throw lastError ?: Exception("su not available")
        }
    }

    /** Quotes a path for sh: 'it'\\''s' */
    fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    fun hasRoot(): Boolean = run("id", true).let { it.ok && it.out.contains("uid=0") }
}

/**
 * One long-lived shell (`su`) that takes commands on stdin. Every command is wrapped in `sh -c '...' </dev/null`, so a `cd`, an `exit`
 * or a command that reads stdin cannot hurt the session. After each command the shell prints a marker line on stdout (with the exit code)
 * and one on stderr; that is how the end of the answer is found. A session that died (killed, su stopped) is dropped and replaced.
 */
internal class RootSession private constructor(private val proc: Process) {
    private val lock = ReentrantLock()
    private val cond = lock.newCondition()
    private val outBuf = StringBuilder()
    private val errBuf = StringBuilder()
    private val token = java.lang.Long.toHexString(java.util.Random().nextLong()) + java.lang.Long.toHexString(System.nanoTime())
    private val endMark = "\n__ZILE_END_${token}__"
    private val errMark = "\n__ZILE_ERR_${token}__\n"
    private var code: Int? = null
    private var errSeen = false
    private val stdin = proc.outputStream

    @Volatile var dead = false
        private set

    init {
        pump(proc.inputStream, true)
        pump(proc.errorStream, false)
    }

    private fun pump(stream: java.io.InputStream, isOut: Boolean) {
        thread(isDaemon = true, name = if (isOut) "zile-su-out" else "zile-su-err") {
            try {
                val reader = stream.bufferedReader(Charsets.UTF_8)
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    lock.withLock {
                        if (isOut) {
                            val from = maxOf(0, outBuf.length - endMark.length - 1)
                            outBuf.append(buf, 0, n)
                            scanOut(from)
                        } else {
                            val from = maxOf(0, errBuf.length - errMark.length - 1)
                            errBuf.append(buf, 0, n)
                            scanErr(from)
                        }
                        cond.signalAll()
                    }
                }
            } catch (e: Exception) {
                // the stream closed: the shell is gone, handled right below
            }
            lock.withLock { dead = true; cond.signalAll() }
        }
    }

    private fun scanOut(from: Int) {
        if (code != null) return
        val i = outBuf.indexOf(endMark, from)
        if (i < 0) return
        val nl = outBuf.indexOf("\n", i + endMark.length)
        if (nl < 0) return // the exit code is not complete yet
        val c = outBuf.substring(i + endMark.length, nl).trim().toIntOrNull() ?: -1
        outBuf.setLength(i)
        code = c
    }

    private fun scanErr(from: Int) {
        if (errSeen) return
        val i = errBuf.indexOf(errMark, from)
        if (i < 0) return
        errBuf.setLength(i)
        errSeen = true
    }

    /** Stops the shell (Cancel button). The caller that is waiting gets an error result. */
    fun kill() {
        lock.withLock { dead = true; cond.signalAll() }
        proc.destroyForcibly()
    }

    fun exec(cmd: String, timeoutMs: Long = 0L): ShellResult {
        lock.withLock {
            if (dead) return ShellResult(-1, outBuf.toString(), errBuf.toString().ifBlank { "su session closed" })
            outBuf.setLength(0); errBuf.setLength(0); code = null; errSeen = false
        }
        try {
            val line = "sh -c ${Shell.q(cmd)} </dev/null; c=\$?; " +
                "printf '\\n__ZILE_ERR_${token}__\\n' >&2; printf '\\n__ZILE_END_${token}__%d\\n' \"\$c\"\n"
            stdin.write(line.toByteArray(Charsets.UTF_8))
            stdin.flush()
        } catch (e: Exception) {
            kill()
            return ShellResult(-1, "", e.message ?: "su session closed")
        }
        lock.withLock {
            val deadline = if (timeoutMs > 0) System.nanoTime() + timeoutMs * 1_000_000L else 0L
            while (!(code != null && errSeen) && !dead) {
                if (deadline == 0L) { cond.awaitUninterruptibly(); continue }
                val left = deadline - System.nanoTime()
                if (left <= 0) { kill(); return timedOut(timeoutMs) }
                cond.awaitNanos(left)
            }
            val c = code
            return if (c != null && errSeen) ShellResult(c, outBuf.toString(), errBuf.toString())
            else ShellResult(-1, outBuf.toString(), errBuf.toString().ifBlank { "su session closed" })
        }
    }

    private fun timedOut(ms: Long) = ShellResult(Shell.TIMED_OUT, outBuf.toString(), "timed out after ${ms / 1000} s")

    /** Same as [exec], and the new complete lines are passed to [onLines] while the command still runs (never under the lock). */
    fun execStream(cmd: String, onLines: (String) -> Unit, timeoutMs: Long = 0L): ShellResult {
        lock.withLock {
            if (dead) return ShellResult(-1, outBuf.toString(), errBuf.toString().ifBlank { "su session closed" })
            outBuf.setLength(0); errBuf.setLength(0); code = null; errSeen = false
        }
        try {
            val line = "sh -c ${Shell.q(cmd)} </dev/null; c=\$?; " +
                "printf '\\n__ZILE_ERR_${token}__\\n' >&2; printf '\\n__ZILE_END_${token}__%d\\n' \"\$c\"\n"
            stdin.write(line.toByteArray(Charsets.UTF_8))
            stdin.flush()
        } catch (e: Exception) {
            kill()
            return ShellResult(-1, "", e.message ?: "su session closed")
        }
        var sent = 0
        var nextAt = 0L
        val deadline = if (timeoutMs > 0) System.nanoTime() + timeoutMs * 1_000_000L else 0L
        while (true) {
            var delta: String? = null
            var result: ShellResult? = null
            lock.withLock {
                while (true) {
                    val c = code
                    if (c != null && errSeen) { result = ShellResult(c, outBuf.toString(), errBuf.toString()); break }
                    if (dead) { result = ShellResult(-1, outBuf.toString(), errBuf.toString().ifBlank { "su session closed" }); break }
                    if (deadline != 0L && System.nanoTime() >= deadline) { kill(); result = timedOut(timeoutMs); break }
                    val last = outBuf.lastIndexOf("\n")
                    if (last + 1 > sent && System.nanoTime() >= nextAt) {
                        delta = outBuf.substring(sent, last + 1)
                        sent = last + 1
                        break
                    }
                    try { cond.awaitNanos(100_000_000L) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); kill() }
                }
            }
            result?.let { return it }
            delta?.let { nextAt = System.nanoTime() + 120_000_000L; onLines(it) }
        }
    }

    companion object {
        /** Starts the shell; [argv] is `su` in the app and `sh` in tests. Throws when the program cannot be started. */
        fun start(argv: List<String> = listOf("su")): RootSession = RootSession(ProcessBuilder(argv).start())
    }
}

object Fs {
    /** A folder listing / stat that takes longer than this is stopped (broken mount); big folders still finish well before. */
    private const val LIST_TIMEOUT_MS = 90_000L
    private const val STAT_TIMEOUT_MS = 15_000L

    private val TEXT_EXT = setOf(
        "txt", "xml", "prop", "sh", "json", "conf", "cfg", "ini", "log", "md", "rc", "csv",
        "yml", "yaml", "properties", "html", "css", "js", "kt", "java", "py", "gradle", "pro", "list", "te",
    )

    /** System / app-data areas where a wrong delete or edit can stop the phone from booting. */
    private val PROTECTED = listOf(
        "/system", "/vendor", "/product", "/odm", "/system_ext", "/apex", "/boot", "/efs", "/persist",
        "/data/system", "/data/data", "/data/app", "/data/adb",
    )

    fun isProtected(path: String) = PROTECTED.any { path == it || path.startsWith("$it/") }

    /** Keeps the previous version next to the file as name.bak before it is overwritten. */
    private fun backup(path: String, root: Boolean) {
        if (exists(path, root)) Shell.run("cp -f ${Shell.q(path)} ${Shell.q("$path.bak")}", root)
    }

    fun sha256(path: String, root: Boolean): String? {
        val r = Shell.run("sha256sum ${Shell.q(path)}", root)
        return if (r.ok) r.out.trim().substringBefore(' ').ifBlank { null } else null
    }

    fun isTextLike(name: String) = name.substringAfterLast('.', "").lowercase() in TEXT_EXT

    fun parent(path: String): String? {
        if (path == "/") return null
        val p = path.trimEnd('/').substringBeforeLast('/')
        return if (p.isEmpty()) "/" else p
    }

    fun join(dir: String, name: String): String = if (dir == "/") "/$name" else "$dir/$name"

    fun validName(name: String) = name.isNotBlank() && !name.contains('/') && name != "." && name != ".."

    /**
     * Lists [dir]. [onPartial] (optional) gets what is ready so far while a big folder is still being read,
     * so the screen can fill up batch by batch instead of waiting for the last file. Called from a worker thread.
     */
    fun list(
        dir: String,
        root: Boolean,
        onPartial: ((List<FileItem>) -> Unit)? = null,
        /** Root-shell folders only: the folder's own time (seconds), read by the same command, before the listing. */
        onStamp: ((Long) -> Unit)? = null,
    ): Result<List<FileItem>> {
        if (!root) {
            val names = File(dir).list() ?: return Result.failure(Exception("Permission denied"))
            return Result.success(statAll(dir, names, onPartial))
        }
        // root mode on shared storage (/sdcard ...): the app can read it itself with "All files access",
        // and that is much faster than going through the su shell. Android/data and obb still go through root.
        if (plainReadable(dir)) {
            val names = File(dir).list()
            if (names != null) return Result.success(statAll(dir, names, onPartial))
        }
        if (fastList) {
            // one find hands the names to a few batched stat calls: no process per file (big folders were the slow part)
            val fast = "cd ${Shell.q(dir)} || exit 1; " +
                "stat -c '#|%Y' . ; " +
                "find . -mindepth 1 -maxdepth 1 -exec stat -c '%F|%s|%Y|%n' {} + ; " +
                "find . -mindepth 1 -maxdepth 1 -type l -exec sh -c 'for f; do [ -d \"\$f\" ] && echo \"@|\$f\"; done; exit 0' sh {} +"
            val r = if (onPartial != null) {
                // big root folders fill the screen batch by batch instead of after the last file
                val acc = ArrayList<FileItem>()
                Shell.runStream(fast, LIST_TIMEOUT_MS) { chunk ->
                    acc.addAll(parseFastList(dir, chunk))
                    if (acc.size >= 200) onPartial(ArrayList(acc))
                }
            } else Shell.run(fast, true, LIST_TIMEOUT_MS)
            // a hung mount: say so, and do not mistake it for "this ROM cannot do the fast form"
            if (r.code == Shell.TIMED_OUT) return Result.failure(Exception(tr("The folder did not answer in time", "المجلد ما ردّش في الوقت المناسب")))
            val (stamp, body) = splitStamp(r.out)
            if (r.ok || body.isNotBlank()) {
                if (stamp != null) onStamp?.invoke(stamp)
                return Result.success(parseFastList(dir, body))
            }
            // this ROM's find / stat does not understand the fast form: try the slow form once, and only keep it if that works
            val slow = listSlow(dir)
            if (slow.isSuccess) fastList = false
            return slow
        }
        return listSlow(dir)
    }

    private val statThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

    /** Shared worker threads for stat: on /sdcard every stat crosses FUSE, so doing them side by side cuts the wait a lot. */
    private val statPool: java.util.concurrent.ExecutorService by lazy {
        java.util.concurrent.Executors.newFixedThreadPool(statThreads) { r -> Thread(r, "fs-stat").apply { isDaemon = true } }
    }

    /**
     * Stats every name; small folders in one go, big ones split over [statPool]. Keeps the order of [names].
     * With [onPartial] and a big folder the work goes in small batches, and the items done so far are handed
     * over as they finish (at most every ~120 ms), so the first files show up almost at once.
     */
    private fun statAll(dir: String, names: Array<String>, onPartial: ((List<FileItem>) -> Unit)? = null): List<FileItem> {
        val n = names.size
        if (n < 48) return names.map { statItem(dir, it) }
        val progressive = onPartial != null && n >= 400
        val chunk = if (progressive) 120 else (n + statThreads - 1) / statThreads
        val starts = (0 until n step chunk).toList()
        val done = java.util.concurrent.ExecutorCompletionService<Pair<Int, List<FileItem>>>(statPool)
        for (from in starts) {
            done.submit(java.util.concurrent.Callable { from to (from until minOf(from + chunk, n)).map { statItem(dir, names[it]) } })
        }
        val parts = arrayOfNulls<List<FileItem>>(starts.size)
        val soFar = if (progressive) ArrayList<FileItem>(n) else null
        var last = 0L
        for (i in starts.indices) {
            val (from, part) = done.take().get()
            parts[from / chunk] = part
            if (soFar != null && i < starts.size - 1) {
                soFar.addAll(part)
                val now = System.nanoTime()
                if (last == 0L || now - last > 120_000_000L) { onPartial?.invoke(ArrayList(soFar)); last = now }
            }
        }
        val out = ArrayList<FileItem>(n)
        for (p in parts) out.addAll(p!!)
        return out
    }

    /** True when [dir] is read with the plain file API (cheap enough to read ahead in the background). */
    fun canListPlain(dir: String, root: Boolean): Boolean = !root || plainReadable(dir)

    /** Kernel / device trees: their folder time does not move when the content changes, so it proves nothing. */
    internal fun stampable(dir: String): Boolean =
        listOf("/proc", "/sys", "/dev", "/d", "/config", "/acct").none { dir == it || dir.startsWith("$it/") }

    /** Takes the `#|seconds` first line off the fast listing output: (folder time or null, the rest). */
    internal fun splitStamp(out: String): Pair<Long?, String> {
        if (!out.startsWith("#|")) return null to out
        return out.substringBefore('\n').substring(2).trim().toLongOrNull() to out.substringAfter('\n', "")
    }

    /**
     * Modification time (seconds) of the folder itself, or null when it cannot be trusted or read.
     * Root-shell folders cost one small `stat` command, much cheaper than listing them again.
     */
    fun dirStamp(dir: String, root: Boolean): Long? {
        if (canListPlain(dir, root)) return try { android.system.Os.stat(dir).st_mtime } catch (e: Throwable) { null }
        if (!stampable(dir)) return null
        val r = Shell.run("stat -L -c %Y ${Shell.q(dir)}", true, STAT_TIMEOUT_MS)
        return if (r.ok) r.out.trim().toLongOrNull() else null
    }

    /**
     * [list] plus the folder's time from just before the listing, or null when that time cannot be trusted:
     * a change in the same second as the listing would not move it, so such a listing gets no stamp.
     */
    fun listStamped(dir: String, root: Boolean, onPartial: ((List<FileItem>) -> Unit)? = null): Pair<Result<List<FileItem>>, Long?> {
        // root-shell folders get the time from the listing command itself (no extra round trip)
        val plain = canListPlain(dir, root)
        var before = if (plain) dirStamp(dir, root) else null
        val started = System.currentTimeMillis() / 1000L
        val res = Perf.time("Fs.list ${if (plain) "plain" else "root"} $dir") {
            list(dir, root, onPartial, if (!plain && stampable(dir)) { t -> before = t } else null)
        }
        val b = before
        return res to (if (b != null && res.isSuccess && started > b + 1) b else null)
    }

    /** True when root mode can list [dir] with the plain file API (all-files access, shared storage, not Android/data|obb). */
    private fun plainReadable(dir: String): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 30) return false
        val ok = try { android.os.Environment.isExternalStorageManager() } catch (e: Throwable) { false }
        if (!ok) return false
        val d = dir.trimEnd('/') + "/"
        val shared = d.startsWith("/storage/emulated/") || d.startsWith("/sdcard/")
        if (!shared) return false
        return !Regex("^/(storage/emulated/\\d+|sdcard)/Android/(data|obb)/").containsMatchIn(d)
    }

    /**
     * One `stat` per file (type, size and time together) instead of three separate File calls.
     * Falls back to the File API when Os.stat is not available (plain JVM tests) or fails (broken symlink).
     */
    private fun statItem(dir: String, name: String): FileItem {
        val path = join(dir, name)
        val st = try { android.system.Os.stat(path) } catch (e: Throwable) { null }
        if (st != null) {
            val isDir = android.system.OsConstants.S_ISDIR(st.st_mode)
            return FileItem(name, path, isDir, if (isDir) 0L else st.st_size, st.st_mtime * 1000L)
        }
        val f = File(path)
        val isDir = f.isDirectory
        return FileItem(name, path, isDir, if (isDir) 0L else f.length(), f.lastModified())
    }

    /** Set to false for the rest of the run when the fast folder listing is not supported by this ROM. */
    @Volatile private var fastList = true

    /** Output of the fast listing: `type|size|mtime|./name` lines, plus `@|./name` for symlinks that point to a folder. */
    internal fun parseFastList(dir: String, out: String): List<FileItem> {
        val linkDirs = HashSet<String>()
        val rows = ArrayList<List<String>>()
        for (line in out.lineSequence()) {
            if (line.startsWith("@|")) { linkDirs.add(line.substring(2).removePrefix("./")); continue }
            val p = line.split("|", limit = 4)
            if (p.size < 4 || p[3].isEmpty()) continue
            rows.add(p)
        }
        return rows.map { p ->
            val name = p[3].removePrefix("./")
            val isDir = p[0] == "directory" || name in linkDirs
            FileItem(
                name = name,
                path = join(dir, name),
                isDir = isDir,
                size = if (isDir) 0L else p[1].toLongOrNull() ?: 0L,
                modified = (p[2].toLongOrNull() ?: 0L) * 1000L,
            )
        }
    }

    /** The first version: one stat per file inside one root call. Slow on big folders, but works on every ROM. */
    private fun listSlow(dir: String): Result<List<FileItem>> {
        // one line per entry: isDir|size|mtime|name  (name last, so a "|" inside it is harmless)
        val script = "cd ${Shell.q(dir)} || exit 1; " +
            "for f in .[!.]* ..?* *; do " +
            "if [ -e \"\$f\" ] || [ -L \"\$f\" ]; then " +
            "d=0; [ -d \"\$f\" ] && d=1; " +
            "echo \"\$d|\$(stat -c '%s|%Y' \"./\$f\")|\$f\"; " +
            "fi; done"
        val r = Shell.run(script, true, LIST_TIMEOUT_MS)
        if (r.code == Shell.TIMED_OUT) return Result.failure(Exception(tr("The folder did not answer in time", "المجلد ما ردّش في الوقت المناسب")))
        if (!r.ok && r.out.isBlank()) return Result.failure(Exception(r.err.ifBlank { "Cannot open folder" }.trim()))
        val items = r.out.lineSequence().mapNotNull { line ->
            val p = line.split("|", limit = 4)
            if (p.size < 4 || p[3].isEmpty()) return@mapNotNull null
            val isDir = p[0] == "1"
            FileItem(
                name = p[3],
                path = join(dir, p[3]),
                isDir = isDir,
                size = if (isDir) 0L else p[1].toLongOrNull() ?: 0L,
                modified = (p[2].toLongOrNull() ?: 0L) * 1000L,
            )
        }.toList()
        return Result.success(items)
    }

    fun exists(path: String, root: Boolean): Boolean =
        if (!root) File(path).exists() else Shell.run("[ -e ${Shell.q(path)} ] || [ -L ${Shell.q(path)} ]", true).ok

    /** name, "name (1)", "name (2)" ... that does not exist yet in [dir]. */
    fun uniqueName(dir: String, name: String, root: Boolean): String {
        if (!exists(join(dir, name), root)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (exists(join(dir, "$base ($i)$ext"), root)) i++
        return "$base ($i)$ext"
    }

    /** All operations return null on success, or an error text. */
    private fun err(r: ShellResult): String? = if (r.ok) null else r.err.ifBlank { "exit ${r.code}" }.trim()

    fun mkdir(path: String, root: Boolean) = err(Shell.run("mkdir -p ${Shell.q(path)}", root))
    fun touch(path: String, root: Boolean) = err(Shell.run("touch ${Shell.q(path)}", root))
    fun delete(paths: List<String>, root: Boolean) =
        err(Shell.run("rm -rf " + paths.joinToString(" ") { Shell.q(it) }, root))
    fun rename(from: String, to: String, root: Boolean) = err(Shell.run("mv ${Shell.q(from)} ${Shell.q(to)}", root))
    fun chmod(path: String, mode: String, root: Boolean) = err(Shell.run("chmod $mode ${Shell.q(path)}", root))

    /** Copies or moves [sources] into [destDir]. Returns an error text, or null if everything worked. */
    fun paste(sources: List<String>, destDir: String, cut: Boolean, root: Boolean, intoSelfMsg: String): String? {
        var firstError: String? = null
        for (src in sources) {
            if (destDir == src || destDir.startsWith("$src/")) { firstError = firstError ?: intoSelfMsg; continue }
            if (cut && parent(src) == destDir) continue // already here
            val name = uniqueName(destDir, File(src).name, root)
            val target = join(destDir, name)
            val cmd = if (cut) "mv ${Shell.q(src)} ${Shell.q(target)}"
            else (if (root) "cp -a" else "cp -r") + " ${Shell.q(src)} ${Shell.q(target)}"
            val e = err(Shell.run(cmd, root))
            if (e != null && firstError == null) firstError = e
        }
        return firstError
    }

    /** "644 root root" (root mode only). */
    fun perms(path: String, root: Boolean): String? {
        if (!root) return null
        val r = Shell.run("stat -c '%a %U %G' ${Shell.q(path)}", true)
        return if (r.ok) r.out.trim() else null
    }

    fun readText(path: String, root: Boolean, cacheDir: File, charset: Charset = Charsets.UTF_8): Result<String> {
        val size = if (root) Shell.run("stat -c %s ${Shell.q(path)}", true).out.trim().toLongOrNull() ?: 0L
        else File(path).length()
        if (size > 1_000_000L) return Result.failure(IllegalStateException("too_large"))
        if (!root) return runCatching { File(path).readText(charset) }
        // root: copy to the app cache first so the bytes are decoded with the chosen charset
        val tmp = File.createTempFile("read", ".txt", cacheDir)
        return try {
            val e = err(Shell.run("cat ${Shell.q(path)} > ${Shell.q(tmp.path)}", true))
            if (e != null) Result.failure(Exception(e)) else Result.success(tmp.readText(charset))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tmp.delete()
        }
    }

    fun writeText(path: String, text: String, root: Boolean, cacheDir: File, charset: Charset = Charsets.UTF_8): Result<Unit> {
        backup(path, root)
        if (!root) return runCatching { File(path).writeText(text, charset) }
        val tmp = File.createTempFile("edit", ".txt", cacheDir)
        return try {
            tmp.writeText(text, charset)
            // "cat >" keeps the target's owner, permissions and SELinux label
            val e = err(Shell.run("cat ${Shell.q(tmp.path)} > ${Shell.q(path)}", true))
            if (e == null) Result.success(Unit) else Result.failure(Exception(e))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tmp.delete()
        }
    }

    /**
     * Root-mode extract: copies the unpacked files from the app cache into [dest].
     * `cp -a` kept the app's uid on every file; here they take the owner of the folder they land in and get its label.
     */
    fun copyOutCmd(from: String, dest: String): String {
        val parent = dest.trimEnd('/').substringBeforeLast('/', "/").ifEmpty { "/" }
        return "mkdir -p ${Shell.q(dest)} && cp -r ${Shell.q(from)}/. ${Shell.q(dest)}/ && " +
            "o=\$(stat -c %u:%g ${Shell.q(parent)}) && chown -R \"\$o\" ${Shell.q(dest)}; " +
            "restorecon -R ${Shell.q(dest)} 2>/dev/null; [ -d ${Shell.q(dest)} ]"
    }

    /** In root mode the file is first copied to the app cache so other apps can read it. */
    fun prepareForOpen(context: Context, item: FileItem, root: Boolean): File? {
        if (!root) return File(item.path)
        // one sub-folder per source path: no stale copy of another "a.zip", and the name (so the extension) stays intact
        val base = File(context.cacheDir, "open").apply { mkdirs() }
        val dir = File(base, Integer.toHexString(item.path.hashCode())).apply { deleteRecursively(); mkdirs() }
        val tmp = File(dir, item.name)
        val uid = android.os.Process.myUid()
        // The copy is made by root, so it would belong to root with a root label: the app itself then gets
        // EACCES from ZipFile / SevenZFile even with chmod 666. Give it back to the app and relabel it.
        val r = Shell.run(
            "cp ${Shell.q(item.path)} ${Shell.q(tmp.path)} && " +
                "chown $uid:$uid ${Shell.q(dir.path)} ${Shell.q(tmp.path)} && " +
                "chmod 700 ${Shell.q(dir.path)} && chmod 600 ${Shell.q(tmp.path)}; " +
                "restorecon -R ${Shell.q(dir.path)} 2>/dev/null; [ -s ${Shell.q(tmp.path)} ] || [ ! -s ${Shell.q(item.path)} ]",
            true,
        )
        return if (r.ok && tmp.exists() && tmp.canRead()) tmp else null
    }

    private fun uriOf(context: Context, file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun mimeOf(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

    fun openIntent(context: Context, file: File): Intent {
        val uri = uriOf(context, file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(file))
            .apply { clipData = ClipData.newRawUri(file.name, uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** "Open with..." always shows the app chooser, even when a default app is set. */
    fun openWithIntent(context: Context, file: File): Intent =
        Intent.createChooser(openIntent(context, file), file.name)

    fun shareIntent(context: Context, file: File): Intent {
        val uri = uriOf(context, file)
        val send = Intent(Intent.ACTION_SEND).setType(mimeOf(file))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .apply { clipData = ClipData.newRawUri(file.name, uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, file.name)
    }
}
