package com.projectzest.files

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/*
 * Twelfth batch, Android side: Shizuku bridge, transfer queue (copy / move / zip in the background) and its foreground service.
 * Pure logic is in CopyTools.kt, screens in CopyToolsScreens.kt.
 */

// ============================================================================ Shizuku

object ShizukuBridge {
    const val PKG = "moe.shizuku.privileged.api"
    const val REQ = 4712

    fun installed(ctx: Context): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    /** The Shizuku library needs Android 7+; below that Zile never touches it. */
    private val supported = Build.VERSION.SDK_INT >= 24

    fun alive(): Boolean = supported && runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    private fun preV11(): Boolean = runCatching { Shizuku.isPreV11() }.getOrDefault(true)

    private fun granted(): Boolean =
        runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun status(ctx: Context): ShizukuStatus {
        val a = alive()
        val old = a && preV11()
        return ShizukuLogic.status(installed(ctx), a, old, a && !old && granted())
    }

    /** Usable right now (service answers, new enough, Zile allowed). */
    fun ready(): Boolean = alive() && !preV11() && granted()

    fun request() { runCatching { Shizuku.requestPermission(REQ) } }

    fun uid(): Int? = runCatching { Shizuku.getUid() }.getOrNull()

    fun openApp(ctx: Context) {
        val i = ctx.packageManager.getLaunchIntentForPackage(PKG) ?: return
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Runs `sh -c cmd` inside the Shizuku service (uid 2000 with adb, 0 with root).
     * Shizuku 13 made newProcess private (it wants a UserService), but it still works and is the simplest way to run a shell line.
     */
    fun run(cmd: String): ShellResult = try {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
        ).apply { isAccessible = true }
        val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
        var err = ""
        val t = thread { err = runCatching { p.errorStream.bufferedReader().use { it.readText() } }.getOrDefault("") }
        val out = p.inputStream.bufferedReader().use { it.readText() }
        val code = p.waitFor()
        t.join()
        ShellResult(code, out, err)
    } catch (e: Throwable) {
        ShellResult(-1, "", "Shizuku: " + (e.cause?.message ?: e.message ?: e.javaClass.simpleName))
    }
}

/** One shell line as root or through Shizuku, whichever the job uses. */
internal fun elevatedRun(cmd: String, how: Elevation): ShellResult = when (how) {
    Elevation.ROOT -> Shell.run(cmd, true)
    Elevation.SHIZUKU -> ShizukuBridge.run(cmd)
    Elevation.NONE -> Shell.run(cmd, false)
}

// ============================================================================ transfer queue

object TransferPrefs {
    const val K_VERIFY = "verifyHash"
    /** Hash check after a copy: on by default, off = faster copies. */
    fun verify(ctx: Context): Boolean = Watch.prefs(ctx).getBoolean(K_VERIFY, true)
    fun setVerify(ctx: Context, v: Boolean) = Watch.prefs(ctx).edit().putBoolean(K_VERIFY, v).apply()
}

object Transfers {
    enum class Kind { COPY, MOVE, ZIP }
    enum class State { WAITING, RUNNING, PAUSED, DONE, FAILED, CANCELLED }

    /** Files of this size or more are hashed and compared after the copy. */
    private const val VERIFY_MIN = 8L * 1024 * 1024

    class Job(
        val id: Int,
        val kind: Kind,
        val sources: List<String>,
        /** destination folder for COPY / MOVE, full .zip path for ZIP */
        val dest: String,
        val decisions: Map<String, Resolution>,
        val how: Elevation,
    ) {
        val ctl = JobControl()
        var state by mutableStateOf(State.WAITING)
        var done by mutableLongStateOf(0L)
        var total by mutableLongStateOf(0L)
        var line by mutableStateOf("")
        var current by mutableStateOf("")
        var result by mutableStateOf<String?>(null)

        val active: Boolean get() = state == State.WAITING || state == State.RUNNING || state == State.PAUSED

        fun title(): String {
            val what = if (sources.size == 1) File(sources[0]).name else tr("${sources.size} items", "${sources.size} عنصر")
            return when (kind) {
                Kind.COPY -> tr("Copy $what", "نسخ $what")
                Kind.MOVE -> tr("Move $what", "نقل $what")
                Kind.ZIP -> tr("Zip $what", "ضغط $what")
            }
        }
    }

    private val ids = AtomicInteger(1)
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "zile-transfers").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    val jobs = mutableStateListOf<Job>()

    /** Set by the view model: refresh the list when a job ends. Called on the main thread. */
    @Volatile var onFinished: ((Job) -> Unit)? = null

    fun newJob(kind: Kind, sources: List<String>, dest: String, decisions: Map<String, Resolution>, how: Elevation) =
        Job(ids.getAndIncrement(), kind, sources, dest, decisions, how)

    fun enqueue(ctx: Context, job: Job) {
        val app = ctx.applicationContext
        main.post { jobs.add(job) }
        worker.execute { runJob(app, job) }
        TransferService.start(app)
    }

    fun anyActive(): Boolean = jobs.any { it.active }
    fun running(): Job? = jobs.firstOrNull { it.state == State.RUNNING || it.state == State.PAUSED }

    fun pause(j: Job) { if (j.state == State.RUNNING) { j.ctl.pause(); j.state = State.PAUSED } }
    fun resume(j: Job) { if (j.state == State.PAUSED) { j.ctl.resume(); j.state = State.RUNNING } }
    fun cancel(j: Job) {
        j.ctl.cancel()
        if (j.state == State.WAITING) j.state = State.CANCELLED
    }
    fun clearFinished() { jobs.removeAll { !it.active } }

    private fun set(j: Job, block: Job.() -> Unit) = main.post { j.block() }

    private fun runJob(ctx: Context, j: Job) {
        if (j.ctl.cancelled) { set(j) { state = State.CANCELLED }; return }
        set(j) { state = State.RUNNING }
        val meter = RateMeter()
        var lastUi = 0L
        var doneLocal = 0L
        val err: String? = try {
            when (j.how) {
                Elevation.NONE -> runPlain(j, meter, TransferPrefs.verify(ctx)) { n ->
                    doneLocal += n
                    meter.add(doneLocal)
                    val now = System.currentTimeMillis()
                    if (now - lastUi > 250) {
                        lastUi = now
                        val d = doneLocal
                        val line = JobText.line(d, j.total, meter.speed(), meter.etaSeconds(j.total - d), tr("left", "متبقي"))
                        set(j) { done = d; this.line = line }
                    }
                }
                else -> runShell(j)
            }
        } catch (e: JobCancelled) {
            set(j) { state = State.CANCELLED; line = tr("Cancelled", "اتلغى") }
            Audit.add(ctx, j.how != Elevation.NONE, j.kind.name.lowercase(), "${j.sources.size} -> ${j.dest}", "cancelled")
            main.post { onFinished?.invoke(j) }
            return
        } catch (e: Throwable) {
            e.message ?: e.javaClass.simpleName
        }
        Audit.add(ctx, j.how != Elevation.NONE, j.kind.name.lowercase(), "${j.sources.size} -> ${j.dest}", err)
        set(j) {
            if (err == null) { done = total; state = State.DONE; line = tr("Finished", "خلص") }
            else { state = State.FAILED; result = err; line = tr("Finished with errors", "خلص بأخطاء") }
            current = ""
        }
        main.post { onFinished?.invoke(j) }
    }

    /** Plain java.io job: byte progress, hash check, .zile-part files. */
    private fun runPlain(j: Job, meter: RateMeter, verify: Boolean, onBytes: (Long) -> Unit): String? {
        val files = j.sources.map { File(it) }
        val total = files.sumOf { Sizes.total(it) }
        set(j) { this.total = total }
        meter.reset()
        val status: (String) -> Unit = { s -> set(j) { current = s } }
        if (j.kind == Kind.ZIP) return CopyEngine.zip(files, File(j.dest), j.ctl, onBytes, status)
        val eng = CopyEngine(j.ctl, verify = verify, verifyMin = VERIFY_MIN, onBytes = onBytes, onStatus = status)
        eng.run(files, File(j.dest), j.kind == Kind.MOVE, j.decisions)
        val o = eng.out
        if (o.ok) return null
        val parts = ArrayList<String>()
        if (o.mismatches.isNotEmpty()) parts.add(tr("Hash mismatch (bad copy removed): ", "الـ hash مختلف (النسخة البايظة اتمسحت): ") + o.mismatches.joinToString(", "))
        parts.addAll(o.errors)
        return parts.joinToString("\n")
    }

    /** Root / Shizuku job: one shell command per item, progress counts items. Pause and cancel act between items. */
    private fun runShell(j: Job): String? {
        val q = ShQuote::q
        set(j) { total = j.sources.size.toLong() }
        val errors = ArrayList<String>()
        val move = j.kind == Kind.MOVE
        j.sources.forEachIndexed { i, src ->
            j.ctl.checkpoint()
            val name = src.trimEnd('/').substringAfterLast('/')
            set(j) { current = name; line = "${i + 1} / ${j.sources.size}" }
            val target = Fs.join(j.dest, name)
            if (target == src || j.dest == src || j.dest.startsWith("$src/")) { errors.add("$name: cannot put a folder inside itself"); return@forEachIndexed }
            val exists = elevatedRun("[ -e ${q(target)} ] || [ -L ${q(target)} ]", j.how).ok
            val policy = if (exists) j.decisions[src] ?: Resolution.KEEP_BOTH else null
            val cmd = when (policy) {
                null -> if (move) "mv ${q(src)} ${q(target)}" else "cp -a ${q(src)} ${q(target)}"
                Resolution.SKIP -> null
                Resolution.KEEP_BOTH -> {
                    val free = Names.unique(name) { n -> elevatedRun("[ -e ${q(Fs.join(j.dest, n))} ]", j.how).ok }
                    val t = Fs.join(j.dest, free)
                    if (move) "mv ${q(src)} ${q(t)}" else "cp -a ${q(src)} ${q(t)}"
                }
                Resolution.MERGE -> "mkdir -p ${q(target)} && cp -a ${q(src)}/. ${q(target)}/" + if (move) " && rm -rf ${q(src)}" else ""
                Resolution.REPLACE, Resolution.NEWER -> {
                    // new copy next to the old one first, swap only when it is complete
                    val part = "$target.zile-part"
                    "rm -rf ${q(part)} && cp -a ${q(src)} ${q(part)} && rm -rf ${q(target)} && mv ${q(part)} ${q(target)}" +
                        if (move) " && rm -rf ${q(src)}" else ""
                }
            }
            if (cmd != null) {
                val r = elevatedRun(cmd, j.how)
                if (!r.ok) errors.add("$name: " + (r.err.ifBlank { r.out }.trim().ifEmpty { "exit ${r.code}" }))
            }
            set(j) { done = (i + 1).toLong() }
        }
        return if (errors.isEmpty()) null else errors.joinToString("\n")
    }
}

// ============================================================================ foreground service

/** Keeps the queue alive while the app is in the background and shows progress with Pause / Resume / Cancel. */
class TransferService : Service() {
    companion object {
        private const val CHANNEL = "transfers"
        private const val NOTIF_ID = 7301
        private const val DONE_ID = 7302
        const val ACTION_PAUSE = "com.projectzest.files.transfers.PAUSE"
        const val ACTION_RESUME = "com.projectzest.files.transfers.RESUME"
        const val ACTION_CANCEL = "com.projectzest.files.transfers.CANCEL"

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TransferService::class.java)) }
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var started = false
    private var finished = 0
    private var failed = 0

    private val tick = object : Runnable {
        override fun run() {
            if (!Transfers.anyActive()) { finish(); return }
            nm().notify(NOTIF_ID, build())
            h.postDelayed(this, 700)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun nm() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Transfers.running()?.let { j ->
            when (intent?.action) {
                ACTION_PAUSE -> Transfers.pause(j)
                ACTION_RESUME -> Transfers.resume(j)
                ACTION_CANCEL -> Transfers.cancel(j)
            }
        }
        if (!started) {
            started = true
            if (Build.VERSION.SDK_INT >= 26) nm().createNotificationChannel(NotificationChannel(CHANNEL, tr("Transfers", "النقل والنسخ"), NotificationManager.IMPORTANCE_LOW))
            val n = build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, 1)   // FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else startForeground(NOTIF_ID, n)
            h.postDelayed(tick, 300)
        }
        return START_NOT_STICKY
    }

    private fun pi(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, TransferService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openQueue(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).putExtra(WidgetKit.EXTRA_TOOL, Sub.QUEUE.name)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun builder(): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)

    private fun build(): Notification {
        val j = Transfers.running()
        val waiting = Transfers.jobs.count { it.state == Transfers.State.WAITING }
        val b = builder().setSmallIcon(R.drawable.ic_tile).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openQueue())
        if (j == null) return b.setContentTitle(tr("Preparing…", "بيجهّز…")).build()
        val pct = JobText.percent(j.done, j.total)
        val more = if (waiting > 0) tr("  ·  $waiting waiting", "  ·  $waiting مستني") else ""
        b.setContentTitle(j.title())
            .setContentText((if (j.state == Transfers.State.PAUSED) tr("Paused", "متوقف مؤقتًا") else j.line) + more)
            .setSubText(j.current)
            .setProgress(100, pct, j.total <= 0)
        if (j.state == Transfers.State.PAUSED) b.addAction(Notification.Action.Builder(null, tr("Resume", "كمّل"), pi(ACTION_RESUME, 2)).build())
        else b.addAction(Notification.Action.Builder(null, tr("Pause", "إيقاف مؤقت"), pi(ACTION_PAUSE, 1)).build())
        b.addAction(Notification.Action.Builder(null, tr("Cancel", "إلغاء"), pi(ACTION_CANCEL, 3)).build())
        return b.build()
    }

    private fun finish() {
        finished = Transfers.jobs.count { it.state == Transfers.State.DONE }
        failed = Transfers.jobs.count { it.state == Transfers.State.FAILED }
        val text = if (failed == 0) tr("$finished done", "$finished خلصوا") else tr("$finished done, $failed with errors", "$finished خلصوا، $failed فيهم أخطاء")
        nm().notify(DONE_ID, builder().setSmallIcon(R.drawable.ic_tile).setAutoCancel(true).setContentIntent(openQueue())
            .setContentTitle(tr("Transfers finished", "النقل خلص")).setContentText(text).build())
        @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
        started = false
    }

    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }

    /** Android 15: dataSync services get about 6 hours a day; stop cleanly instead of crashing. */
    override fun onTimeout(startId: Int) {
        Transfers.jobs.filter { it.active }.forEach { Transfers.cancel(it) }
        finish()
    }
}
