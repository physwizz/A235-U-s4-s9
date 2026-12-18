package com.projectzest.files

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.withLock

/*
 * Twelfth batch, pure logic (no Android classes, so it runs in the plain JVM tests):
 *   Shizuku status rules, junk finder, name-clash decisions, background copy / move / zip engine with hash check,
 *   speed + ETA text, CBZ / PDF / font helpers.
 * The Android side (Shizuku bridge, foreground service, queue, screens) is in CopyToolsAndroid.kt and CopyToolsScreens.kt.
 */

// ============================================================================ elevation: root or Shizuku

enum class Elevation { NONE, ROOT, SHIZUKU }

enum class ShizukuStatus { NOT_INSTALLED, NOT_RUNNING, TOO_OLD, NEED_PERMISSION, READY }

object ShizukuLogic {
    /**
     * [installed] = the Shizuku app is on the phone, [binderAlive] = its service answers (started with wireless debugging, adb or root),
     * [preV11] = the service is too old for this API, [granted] = Zile was allowed in the Shizuku app.
     */
    fun status(installed: Boolean, binderAlive: Boolean, preV11: Boolean, granted: Boolean): ShizukuStatus = when {
        !binderAlive && !installed -> ShizukuStatus.NOT_INSTALLED
        !binderAlive -> ShizukuStatus.NOT_RUNNING
        preV11 -> ShizukuStatus.TOO_OLD
        !granted -> ShizukuStatus.NEED_PERMISSION
        else -> ShizukuStatus.READY
    }

    /** Android 11+ hides Android/data and Android/obb from normal apps (even with All files access); Android 13+ also hides sub-folders of them. */
    fun needsElevation(path: String, sdk: Int): Boolean {
        if (sdk < 30) return false
        val p = path.trimEnd('/')
        return Regex("(^|/)Android/(data|obb)(/|$)").containsMatchIn(p)
    }

    /** uid number from the output of `id` ("uid=2000(shell) gid=..."). */
    fun parseUid(idOut: String): Int? = Regex("uid=(\\d+)").find(idOut)?.groupValues?.get(1)?.toIntOrNull()

    /** 0 = Shizuku was started with root, 2000 = started with adb (shell), anything else is unexpected. */
    fun uidLabel(uid: Int?): String = when (uid) {
        0 -> "root (0)"
        2000 -> "shell (2000)"
        null -> "?"
        else -> "uid $uid"
    }

    /** Shizuku started with adb runs as shell: it can read Android/data, but not /data/data of other apps. */
    fun canReachAppData(uid: Int?): Boolean = uid == 0
}

// ============================================================================ names, sizes, hashes

object ShQuote {
    fun q(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}

object Names {
    /** name, "name (1).ext", "name (2).ext" ... the first one [taken] says is free. */
    fun unique(name: String, taken: (String) -> Boolean): String {
        if (!taken(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (taken("$base ($i)$ext")) i++
        return "$base ($i)$ext"
    }
}

internal fun isSymlink(f: File): Boolean = try {
    java.nio.file.Files.isSymbolicLink(f.toPath())
} catch (e: Throwable) {
    // Android 7 and older have no java.nio.file: a link is a path whose real path differs from the one we walked
    try {
        val parent = f.absoluteFile.parentFile
        parent != null && File(parent.canonicalFile, f.name).let { it.canonicalPath != it.absolutePath }
    } catch (e2: Exception) { false }
}

object Sizes {
    /** Bytes in a file or folder, links are not followed. */
    fun total(f: File): Long {
        if (isSymlink(f)) return 0L
        if (!f.isDirectory) return f.length()
        var n = 0L
        f.listFiles()?.forEach { n += total(it) }
        return n
    }

    fun human(b: Long): String {
        if (b < 1024) return "$b B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = b / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
        return String.format(java.util.Locale.US, if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
    }
}

object Hash {
    fun hex(b: ByteArray): String = b.joinToString("") { String.format("%02x", it) }

    /** SHA-256 of a file, read in 256 KB blocks; pauses and cancels through [ctl]. */
    fun sha256(f: File, ctl: JobControl? = null): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        f.inputStream().use { i ->
            while (true) {
                ctl?.checkpoint()
                val n = i.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return hex(md.digest())
    }
}

// ============================================================================ pause / cancel / speed

class JobCancelled : RuntimeException("cancelled")

class JobControl {
    private val lock = ReentrantLock()
    private val cond = lock.newCondition()
    @Volatile var paused = false
        private set
    @Volatile var cancelled = false
        private set

    fun pause() { paused = true }
    fun resume() { lock.withLock { paused = false; cond.signalAll() } }
    fun cancel() { lock.withLock { cancelled = true; paused = false; cond.signalAll() } }

    /** Called between blocks of work: waits while paused, throws [JobCancelled] after cancel. */
    fun checkpoint() {
        if (cancelled) throw JobCancelled()
        if (paused) lock.withLock { while (paused && !cancelled) cond.await(250, TimeUnit.MILLISECONDS) }
        if (cancelled) throw JobCancelled()
    }
}

/** Speed over the last few seconds (a plain average since the start would hide a slowdown) and the time left. */
class RateMeter(private val windowMs: Long = 5000, private val clock: () -> Long = { System.currentTimeMillis() }) {
    private val times = ArrayDeque<Long>()
    private val bytes = ArrayDeque<Long>()

    @Synchronized fun reset() { times.clear(); bytes.clear() }

    /** [doneTotal] = bytes finished so far. */
    @Synchronized fun add(doneTotal: Long) {
        val now = clock()
        times.addLast(now); bytes.addLast(doneTotal)
        while (times.size > 2 && now - times.first() > windowMs) { times.removeFirst(); bytes.removeFirst() }
    }

    /** Bytes per second, 0 until there are two samples. */
    @Synchronized fun speed(): Long {
        if (times.size < 2) return 0L
        val dt = times.last() - times.first()
        if (dt <= 0) return 0L
        return ((bytes.last() - bytes.first()) * 1000L / dt).coerceAtLeast(0L)
    }

    fun etaSeconds(remaining: Long): Long? {
        val s = speed()
        return if (s <= 0L || remaining < 0) null else (remaining + s - 1) / s
    }
}

object JobText {
    fun duration(sec: Long): String = when {
        sec < 60 -> "${sec}s"
        sec < 3600 -> "${sec / 60}m ${sec % 60}s"
        else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
    }

    fun percent(done: Long, total: Long): Int = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)

    /** "45%  ·  12.3 MB/s  ·  2m 5s left" (parts that are not known yet are left out). */
    fun line(done: Long, total: Long, speed: Long, etaSec: Long?, leftWord: String = "left"): String {
        val parts = ArrayList<String>()
        parts.add("${percent(done, total)}%")
        if (speed > 0) parts.add(Sizes.human(speed) + "/s")
        if (etaSec != null) parts.add("${duration(etaSec)} $leftWord")
        return parts.joinToString("  ·  ")
    }
}

// ============================================================================ name clashes

enum class Resolution { REPLACE, SKIP, KEEP_BOTH, MERGE, NEWER }

object ConflictPlan {
    /** One item that already exists in the destination. Sizes and times are for the dialog only. */
    data class Clash(
        val src: String, val name: String, val srcIsDir: Boolean, val dstIsDir: Boolean,
        val srcSize: Long = 0, val dstSize: Long = 0, val srcTime: Long = 0, val dstTime: Long = 0,
    )

    /** The buttons for one clash: Merge only exists for folder on folder. */
    fun choices(c: Clash): List<Resolution> =
        if (c.srcIsDir && c.dstIsDir) listOf(Resolution.MERGE, Resolution.REPLACE, Resolution.KEEP_BOTH, Resolution.SKIP)
        else listOf(Resolution.REPLACE, Resolution.KEEP_BOTH, Resolution.SKIP)

    /**
     * Walks the clashes one by one for the dialog. "Apply to all" remembers the answer for the rest: a folder answer only for folders
     * and a file answer for files, except that anything other than Merge also covers folders. Merge never covers plain files.
     */
    class Chooser(private val clashes: List<Clash>) {
        private var index = 0
        private var allFiles: Resolution? = null
        private var allDirs: Resolution? = null
        private val decided = LinkedHashMap<String, Resolution>()
        var aborted = false
            private set

        init { skipAuto() }

        val current: Clash? get() = clashes.getOrNull(index)
        val done: Boolean get() = !aborted && index >= clashes.size
        val remaining: Int get() = (clashes.size - index).coerceAtLeast(0)
        val decisions: Map<String, Resolution> get() = decided

        fun choose(r: Resolution, applyToAll: Boolean) {
            val c = current ?: return
            require(r in choices(c)) { "not allowed here: $r" }
            decided[c.src] = r
            if (applyToAll) {
                if (c.srcIsDir && c.dstIsDir) allDirs = r
                if (r != Resolution.MERGE) allFiles = r
            }
            index++
            skipAuto()
        }

        fun abort() { aborted = true }

        private fun auto(c: Clash): Resolution? {
            val both = c.srcIsDir && c.dstIsDir
            return if (both) (allDirs ?: allFiles) else allFiles
        }

        private fun skipAuto() {
            while (true) {
                val c = clashes.getOrNull(index) ?: return
                val r = auto(c) ?: return
                if (r !in choices(c)) return
                decided[c.src] = r
                index++
            }
        }
    }
}

// ============================================================================ copy / move / zip engine

/**
 * Copies, moves and zips with progress, pause and cancel. Works on files the app itself can reach (plain java.io);
 * root / Shizuku jobs use shell commands in the service instead.
 *  - every file is written to name.zile-part and renamed at the end, so a cancel or a crash never leaves a half file under the real name
 *  - a file of [verifyMin] bytes or more is hashed while it is copied and read back and compared at the end; a mismatch deletes the bad
 *    copy and, for a move, keeps the original
 *  - "Replace" copies next to the old one first and swaps only when the new copy is complete
 *  - inside a merged folder a file with the same name is replaced only when the source is newer (never silently the other way round)
 */
class CopyEngine(
    private val ctl: JobControl,
    private val verify: Boolean,
    private val verifyMin: Long,
    private val onBytes: (Long) -> Unit,
    private val onStatus: (String) -> Unit = {},
    private val log: (String) -> Unit = {},
) {
    class Outcome {
        var copied = 0
        var skipped = 0
        var verified = 0
        val errors = ArrayList<String>()
        val mismatches = ArrayList<String>()
        val ok: Boolean get() = errors.isEmpty() && mismatches.isEmpty()
    }

    val out = Outcome()

    private fun exists(f: File) = f.exists() || isSymlink(f)

    fun run(sources: List<File>, destDir: File, move: Boolean, decisions: Map<String, Resolution>) {
        destDir.mkdirs()
        val destCanon = runCatching { destDir.canonicalPath }.getOrDefault(destDir.absolutePath)
        for (src in sources) {
            ctl.checkpoint()
            try {
                val srcCanon = runCatching { src.canonicalPath }.getOrDefault(src.absolutePath)
                if (src.isDirectory && (destCanon == srcCanon || destCanon.startsWith("$srcCanon/"))) {
                    out.errors.add("${src.name}: cannot put a folder inside itself"); continue
                }
                if (move && src.absoluteFile.parentFile?.canonicalPath == destCanon) { out.skipped++; continue } // already there
                val target = File(destDir, src.name)
                val policy = if (exists(target)) {
                    val r = decisions[src.path] ?: Resolution.KEEP_BOTH
                    if (r == Resolution.MERGE && !(src.isDirectory && target.isDirectory)) Resolution.KEEP_BOTH else r
                } else Resolution.KEEP_BOTH
                transfer(src, target, policy, move)
            } catch (e: JobCancelled) {
                throw e
            } catch (e: Exception) {
                out.errors.add("${src.name}: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** true = the source was fully handled (copied, or moved away), so a move may remove what is left of it. */
    private fun transfer(src: File, target: File, policy: Resolution, move: Boolean): Boolean {
        ctl.checkpoint()
        if (isSymlink(src)) { log("skipped link ${src.name}"); out.skipped++; return false }
        if (!exists(target)) {
            if (move && src.renameTo(target)) {
                onBytes(Sizes.total(target)); out.copied++; return true
            }
            return if (src.isDirectory) copyDir(src, target, move) else copyFile(src, target, move)
        }
        return when (policy) {
            Resolution.SKIP -> { onBytes(Sizes.total(src)); out.skipped++; log("skipped ${src.name}"); false }
            Resolution.KEEP_BOTH -> {
                val dir = target.absoluteFile.parentFile ?: return false
                val t2 = File(dir, Names.unique(target.name) { exists(File(dir, it)) })
                transfer(src, t2, Resolution.REPLACE, move)
            }
            Resolution.REPLACE -> replace(src, target, move)
            Resolution.MERGE, Resolution.NEWER -> when {
                src.isDirectory && target.isDirectory -> merge(src, target, move)
                !src.isDirectory && !target.isDirectory -> {
                    if (src.lastModified() > target.lastModified()) replace(src, target, move)
                    else { onBytes(src.length()); out.skipped++; false }
                }
                else -> { onBytes(Sizes.total(src)); out.skipped++; log("kept ${target.name}: file and folder with the same name"); false }
            }
        }
    }

    private fun merge(src: File, target: File, move: Boolean): Boolean {
        var ok = true
        val kids = src.listFiles() ?: return false
        for (k in kids) {
            ctl.checkpoint()
            try {
                if (!transfer(k, File(target, k.name), Resolution.NEWER, move)) ok = false
            } catch (e: JobCancelled) { throw e } catch (e: Exception) {
                out.errors.add("${k.name}: ${e.message ?: e.javaClass.simpleName}"); ok = false
            }
        }
        if (ok && move) src.delete()
        return ok
    }

    private fun copyDir(src: File, target: File, move: Boolean): Boolean {
        if (!target.mkdirs() && !target.isDirectory) throw IOException("cannot create ${target.name}")
        var ok = true
        val kids = src.listFiles()
        if (kids == null) { out.errors.add("${src.name}: cannot read"); return false }
        for (k in kids) {
            ctl.checkpoint()
            try {
                if (!transfer(k, File(target, k.name), Resolution.NEWER, move)) ok = false
            } catch (e: JobCancelled) { throw e } catch (e: Exception) {
                out.errors.add("${k.name}: ${e.message ?: e.javaClass.simpleName}"); ok = false
            }
        }
        target.setLastModified(src.lastModified())
        if (ok && move) src.delete()
        return ok
    }

    /** Copy next to the old one, then swap. The old copy is only deleted after the new one is complete (and verified). */
    private fun replace(src: File, target: File, move: Boolean): Boolean {
        val dir = target.absoluteFile.parentFile ?: throw IOException("no parent")
        val tmp = File(dir, Names.unique(target.name + ".zile-new") { exists(File(dir, it)) })
        val sub = CopyEngine(ctl, verify, verifyMin, onBytes, onStatus, log)
        val done = try {
            if (src.isDirectory) sub.copyDir(src, tmp, false) else sub.copyFile(src, tmp, false)
        } catch (e: Exception) {
            tmp.deleteRecursively(); throw e
        }
        out.copied += sub.out.copied; out.skipped += sub.out.skipped; out.verified += sub.out.verified
        out.errors.addAll(sub.out.errors); out.mismatches.addAll(sub.out.mismatches)
        if (!done) { tmp.deleteRecursively(); return false }
        if (!target.deleteRecursively() && exists(target)) { tmp.deleteRecursively(); throw IOException("cannot remove the old ${target.name}") }
        if (!tmp.renameTo(target)) throw IOException("cannot rename the new copy of ${target.name}")
        if (move) src.deleteRecursively()
        return true
    }

    private fun copyFile(src: File, target: File, move: Boolean): Boolean {
        val dir = target.absoluteFile.parentFile ?: throw IOException("no parent")
        val part = File(dir, target.name + ".zile-part")
        val size = src.length()
        val wantHash = verify && size >= verifyMin
        val md = if (wantHash) MessageDigest.getInstance("SHA-256") else null
        onStatus(src.name)
        try {
            src.inputStream().use { i ->
                java.io.FileOutputStream(part).use { o ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        ctl.checkpoint()
                        val n = i.read(buf)
                        if (n < 0) break
                        md?.update(buf, 0, n)
                        o.write(buf, 0, n)
                        onBytes(n.toLong())
                    }
                    o.flush()
                    runCatching { o.fd.sync() }
                }
            }
        } catch (e: Exception) {
            part.delete(); throw e
        }
        if (!part.renameTo(target)) { part.delete(); throw IOException("cannot rename the copy of ${target.name}") }
        target.setLastModified(src.lastModified())
        if (md != null) {
            onStatus("verify:${src.name}")
            val want = Hash.hex(md.digest())
            val got = try { Hash.sha256(target, ctl) } catch (e: JobCancelled) { target.delete(); throw e }
            if (want != got) {
                target.delete()
                out.mismatches.add("${src.name}: hash differs, bad copy removed" + if (move) ", original kept" else "")
                return false
            }
            out.verified++
        }
        out.copied++
        if (move && !src.delete()) { out.errors.add("${src.name}: copied, but the original could not be removed"); return false }
        return true
    }

    companion object {
        /** Zips [sources] into [dest] (written as dest.zile-part first). Returns an error text, or null. Cancel throws [JobCancelled]. */
        fun zip(sources: List<File>, dest: File, ctl: JobControl, onBytes: (Long) -> Unit, onStatus: (String) -> Unit = {}): String? {
            val part = File(dest.absoluteFile.parentFile, dest.name + ".zile-part")
            try {
                ZipOutputStream(java.io.FileOutputStream(part).buffered()).use { z ->
                    for (s in sources) addZip(z, s, s.absoluteFile.parentFile ?: s, ctl, onBytes, onStatus)
                }
            } catch (e: JobCancelled) {
                part.delete(); throw e
            } catch (e: Exception) {
                part.delete(); return e.message ?: "zip error"
            }
            if (!part.renameTo(dest)) { part.delete(); return "cannot rename the zip" }
            return null
        }

        private fun addZip(z: ZipOutputStream, f: File, root: File, ctl: JobControl, onBytes: (Long) -> Unit, onStatus: (String) -> Unit) {
            ctl.checkpoint()
            if (isSymlink(f)) return
            val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
            if (f.isDirectory) {
                z.putNextEntry(ZipEntry("$rel/").apply { time = f.lastModified() })
                z.closeEntry()
                f.listFiles()?.forEach { addZip(z, it, root, ctl, onBytes, onStatus) }
            } else {
                onStatus(f.name)
                z.putNextEntry(ZipEntry(rel).apply { time = f.lastModified() })
                f.inputStream().use { i ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        ctl.checkpoint()
                        val n = i.read(buf)
                        if (n < 0) break
                        z.write(buf, 0, n)
                        onBytes(n.toLong())
                    }
                }
                z.closeEntry()
            }
        }
    }
}

// ============================================================================ junk finder

object JunkFinder {
    enum class Kind { EMPTY_DIR, BROKEN_LINK, ZERO_FILE, LEFTOVER }

    data class Junk(val kind: Kind, val path: String, val size: Long = 0L)

    /** Files that are empty on purpose: never offered. */
    private val KEEP_NAMES = setOf(".nomedia", ".gitkeep", ".keep", ".placeholder", ".gitignore", ".htaccess", "__init__.py")

    /** One shell script, three finds. Output lines: E|empty folder, Z|zero byte file, L|broken link. Works with toybox find (no GNU options). */
    fun script(root: String): String {
        val r = ShQuote.q(root)
        return "find $r -type d -empty 2>/dev/null | sed 's/^/E|/'; " +
            "find $r -type f -empty 2>/dev/null | sed 's/^/Z|/'; " +
            "find $r -type l -exec sh -c 'for f; do [ -e \"\$f\" ] || echo \"L|\$f\"; done' sh {} + 2>/dev/null; true"
    }

    /** Paths that are never junk: Zile's own trash, and everything under Android (apps keep empty folders and marker files there on purpose; leftovers are checked separately). */
    fun isProtected(path: String): Boolean =
        path.contains("/.ZestTrash") || Regex("(^|/)Android(/|$)").containsMatchIn(path)

    fun parse(out: String, root: String): List<Junk> {
        val seen = HashSet<String>()
        val res = ArrayList<Junk>()
        for (line in out.lineSequence()) {
            if (line.length < 3 || line[1] != '|') continue
            val kind = when (line[0]) { 'E' -> Kind.EMPTY_DIR; 'Z' -> Kind.ZERO_FILE; 'L' -> Kind.BROKEN_LINK; else -> continue }
            val path = line.substring(2)
            if (path.isEmpty() || path == root || path.trimEnd('/') == root.trimEnd('/')) continue
            if (isProtected(path)) continue
            if (kind == Kind.ZERO_FILE && path.substringAfterLast('/') in KEEP_NAMES) continue
            if (seen.add("${kind.name}:$path")) res.add(Junk(kind, path))
        }
        return res.sortedWith(compareBy({ it.kind.ordinal }, { it.path.lowercase() }))
    }

    /** "com.example.app" style: letters, digits, underscores, at least one dot. */
    fun looksLikePackage(name: String): Boolean = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$").matches(name)

    /** Folders under Android/data, Android/obb or Android/media that are named like a package which is no longer installed. */
    fun leftovers(parent: String, names: Collection<String>, installed: Set<String>): List<Junk> =
        names.filter { looksLikePackage(it) && it !in installed }.sorted()
            .map { Junk(Kind.LEFTOVER, parent.trimEnd('/') + "/" + it) }

    /** `du -sk` for many paths in one call. */
    fun duScript(paths: List<String>): String = "du -sk " + paths.joinToString(" ") { ShQuote.q(it) } + " 2>/dev/null; true"

    fun parseDu(out: String): Map<String, Long> {
        val m = HashMap<String, Long>()
        for (l in out.lineSequence()) {
            val i = l.indexOf('\t').takeIf { it > 0 } ?: l.indexOf(' ').takeIf { it > 0 } ?: continue
            val kb = l.substring(0, i).trim().toLongOrNull() ?: continue
            m[l.substring(i + 1).trim()] = kb * 1024L
        }
        return m
    }

    fun withSizes(items: List<Junk>, sizes: Map<String, Long>): List<Junk> = items.map { it.copy(size = sizes[it.path] ?: it.size) }

    fun totalSize(items: Collection<Junk>) = items.sumOf { it.size }
}

// ============================================================================ viewers: CBZ, PDF, fonts

object Reader {
    enum class Kind { COMIC, PDF, FONT }

    fun kindOf(name: String): Kind? = when (name.substringAfterLast('.', "").lowercase()) {
        "cbz" -> Kind.COMIC
        "pdf" -> Kind.PDF
        "ttf", "otf", "ttc" -> Kind.FONT
        else -> null
    }

    private val PAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    /** A zip entry that is a comic page: an image, not in a folder named __MACOSX, not hidden. */
    fun isPage(entryName: String): Boolean {
        if (entryName.endsWith("/")) return false
        val parts = entryName.split('/')
        if (parts.any { it == "__MACOSX" }) return false
        val base = parts.last()
        if (base.startsWith(".")) return false
        return base.substringAfterLast('.', "").lowercase() in PAGE_EXT
    }

    /** "page2" before "page10": numbers inside names compare as numbers. */
    val natural: Comparator<String> = Comparator { a, b -> naturalCompare(a.lowercase(), b.lowercase()) }

    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i; while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j; while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ei; j = ej
            } else {
                if (ca != cb) return ca.compareTo(cb)
                i++; j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    fun pages(entryNames: List<String>): List<String> = entryNames.filter { isPage(it) }.sortedWith(natural)

    /** Sample size for BitmapFactory so a page is not decoded much bigger than the screen needs. */
    fun sampleSize(w: Int, h: Int, targetW: Int, targetH: Int): Int {
        var s = 1
        if (w <= 0 || h <= 0 || targetW <= 0 || targetH <= 0) return 1
        while (w / (s * 2) >= targetW && h / (s * 2) >= targetH) s *= 2
        return s
    }
}

object FontInfo {
    data class Info(
        val family: String, val style: String, val fullName: String, val version: String, val copyright: String,
        val glyphs: Int, val cff: Boolean,
    )

    private const val SFNT_TTF = 0x00010000
    private const val SFNT_OTTO = 0x4F54544F
    private const val SFNT_TRUE = 0x74727565
    private const val TTCF = 0x74746366

    fun parse(f: File): Info? = try { RandomAccessFile(f, "r").use { parse(it) } } catch (e: Exception) { null }

    private fun parse(r: RandomAccessFile): Info? {
        val len = r.length()
        if (len < 12) return null
        var sfnt = r.readInt()
        if (sfnt == TTCF) {
            r.skipBytes(8)
            val first = r.readInt().toLong() and 0xFFFFFFFFL
            if (first + 12 > len) return null
            r.seek(first)
            sfnt = r.readInt()
        }
        if (sfnt != SFNT_TTF && sfnt != SFNT_OTTO && sfnt != SFNT_TRUE) return null
        val numTables = r.readUnsignedShort()
        if (numTables == 0 || numTables > 256) return null
        r.skipBytes(6)
        var nameOff = -1L
        var maxpOff = -1L
        for (i in 0 until numTables) {
            val tag = r.readInt()
            r.skipBytes(4)
            val off = r.readInt().toLong() and 0xFFFFFFFFL
            r.skipBytes(4)
            if (tag == 0x6E616D65) nameOff = off          // 'name'
            if (tag == 0x6D617870) maxpOff = off          // 'maxp'
        }
        var glyphs = 0
        if (maxpOff in 0..(len - 6)) { r.seek(maxpOff + 4); glyphs = r.readUnsignedShort() }
        val names = HashMap<Int, Pair<Int, String>>()   // nameID -> (rank, text); lower rank = better
        if (nameOff in 0..(len - 6)) {
            r.seek(nameOff)
            r.readUnsignedShort()
            val count = r.readUnsignedShort()
            val strOff = r.readUnsignedShort()
            if (count > 5000) return null
            val recs = ArrayList<IntArray>()
            for (i in 0 until count) {
                if (r.filePointer + 12 > len) break
                recs.add(intArrayOf(r.readUnsignedShort(), r.readUnsignedShort(), r.readUnsignedShort(), r.readUnsignedShort(), r.readUnsignedShort(), r.readUnsignedShort()))
            }
            for (rec in recs) {
                val platform = rec[0]; val lang = rec[2]; val id = rec[3]; val length = rec[4]; val offset = rec[5]
                if (id !in intArrayOf(0, 1, 2, 4, 5)) continue
                if (length <= 0 || length > 2048) continue
                val pos = nameOff + strOff + offset
                if (pos + length > len) continue
                val rank = when {
                    platform == 3 && lang == 0x409 -> 0
                    platform == 3 -> 1
                    platform == 0 -> 2
                    platform == 1 -> 3
                    else -> 9
                }
                if (rank == 9) continue
                if ((names[id]?.first ?: 99) <= rank) continue
                val bytes = ByteArray(length)
                r.seek(pos)
                r.readFully(bytes)
                val text = if (platform == 1) String(bytes, Charsets.ISO_8859_1) else String(bytes, Charsets.UTF_16BE)
                names[id] = rank to text.trim()
            }
        }
        fun n(id: Int) = names[id]?.second.orEmpty()
        return Info(n(1), n(2), n(4), n(5), n(0), glyphs, sfnt == SFNT_OTTO)
    }
}
