package com.projectzest.log

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * لوج حي واحد مشترك بين الشاشة (MainViewModel) والخدمة (CrashWatchService): عملية logcat واحدة بس.
 * كل طرف بيعمل start(owner) وstop(owner)، والعملية بتقف لما آخر owner يمشي.
 * لما يظهر FATAL EXCEPTION / ANR / Fatal signal بنستنى 1.5 ثانية (يكتمل الـ trace) وبعدين بنحلل.
 */
object LiveLog {
    private const val MAX_LINES = 5000
    private const val QUIET_MS = 1500L
    private const val RETRY_MS = 3000L
    private const val MAX_RETRY_MS = 60_000L

    /** findings = كل نتايج التحليل، fresh = الجديدة (كراش/ANR لسه ما اتبلّغش عنها) — اللي بيتعمل لها إشعار. */
    class Event(val time: Long, val findings: List<Finding>, val fresh: List<Finding>, val lines: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val buf = ArrayDeque<String>()
    private val owners = LinkedHashSet<String>()
    private val notified = HashSet<String>()
    private var proc: Process? = null
    private var job: Job? = null
    private var pending = false
    private var lineSeq = 0L

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    private val _last = MutableStateFlow<Event?>(null)
    val last: StateFlow<Event?> = _last.asStateFlow()

    /** بيتحدّثوا من الشاشة لما المستخدم يحمّل mapping.txt أو رموز .so. */
    @Volatile var retrace: Retrace? = null
    @Volatile var symbols: Symbolizer? = null

    /** التسجيل في الملفات: كل سطر بيوصل هنا. مش null = التسجيل شغال. */
    @Volatile var sink: RotatingLog? = null
    /** بيتنده مرة لكل كراش جديد باسم التطبيق (للعدّاد والإحصائيات). */
    @Volatile var onCrash: ((String) -> Unit)? = null
    /** آخر كراش بعد تحليله. */
    @Volatile var onLatestCrash: ((Finding) -> Unit)? = null

    fun start(owner: String) {
        synchronized(lock) {
            owners.add(owner)
            if (job?.isActive == true) return
            buf.clear()
            launchReader()
        }
    }

    /** لما وضع الروت يتغيّر: نقفل عملية logcat الحالية ونفتح واحدة بالوضع الجديد (لو فيه حد لسه بيسمع). */
    fun restart() {
        synchronized(lock) {
            if (owners.isEmpty()) return
            proc?.destroy()
            job?.cancel()
            job = null
            proc = null
            launchReader()
        }
    }

    /** لازم تتنده وإحنا ماسكين lock. */
    private fun launchReader() {
        pending = false
        _running.value = true
        val root = Root.enabled
        job = scope.launch {
            val me = this.coroutineContext[Job]
            var wait = RETRY_MS
            try {
                while (isActive) {
                    var got = 0
                    val tracker = CrashTracker()
                    try {
                        // -T 1: من دلوقتي بس (من غيرها logcat بيرمي الـ buffer القديم كله ويطلّع كراشات قديمة كأنها جديدة)
                        // بالروت: logcat بيشوف كل التطبيقات من غير READ_LOGS
                        val p = if (root) Root.spawn("exec logcat -v threadtime -T 1") ?: error(tr("su مش متاح", "su is not available"))
                        else ProcessBuilder("logcat", "-v", "threadtime", "-T", "1").redirectErrorStream(true).start()
                        synchronized(lock) { if (job === me) proc = p else p.destroy() }
                        p.inputStream.bufferedReader().use { r ->
                            while (true) {
                                val l = r.readLine() ?: break
                                got++
                                val out = sink
                                out?.write(l)
                                // flush أول ما اللوج يهدى، عشان آخر الأسطر ما تفضلش في الذاكرة
                                if (out != null && !r.ready()) out.flush()
                                for (pkg in tracker.feed(l)) onCrash?.invoke(pkg)
                                val fire = synchronized(lock) {
                                    buf.addLast(l)
                                    lineSeq++
                                    if (buf.size > MAX_LINES) buf.removeFirst()
                                    if (!pending && Analyzer.isCrashTrigger(l)) { pending = true; true } else false
                                }
                                if (fire) this@launch.launch { delay(QUIET_MS); analyzeNow() }
                            }
                        }
                    } catch (e: Exception) {
                        // العملية اتقفلت أو logcat/su مش متاح
                    }
                    for (pkg in tracker.flush()) onCrash?.invoke(pkg)
                    // من غير تسجيل: زي الأول، بنقف. مع التسجيل: نشغّل logcat تاني (بتأخير بيزيد لو بيفشل على طول)
                    val out = sink ?: break
                    out.flush()
                    wait = if (got > 1) RETRY_MS else (wait * 2).coerceAtMost(MAX_RETRY_MS)
                    delay(wait)
                    if (isActive) out.write(tr("--------- logcat restarted (ممكن يكون فيه أسطر ناقصة هنا)", "--------- logcat restarted (some lines may be missing here)"))
                }
            } finally {
                sink?.flush()
                synchronized(lock) {
                    if (job === me) { job = null; proc = null; _running.value = false }
                }
            }
        }
    }

    fun stop(owner: String) {
        synchronized(lock) {
            owners.remove(owner)
            if (owners.isNotEmpty()) return
            val p = proc
            val j = job
            job = null
            proc = null
            pending = false
            _running.value = false
            p?.destroy()
            j?.cancel()
        }
    }

    /** عدّاد بيزيد مع كل سطر جديد (والمسح): الشاشة الحية بتقارنه عشان ما تعيدش الرسم من غير داعي. */
    fun seq(): Long = synchronized(lock) { lineSeq }

    /** مسح الأسطر المعروضة (التحليل بيبدأ من جديد). */
    fun clear() = synchronized(lock) { buf.clear(); lineSeq++ }

    fun snapshot(): String = synchronized(lock) { buf.joinToString("\n") }

    /** آخر [n] سطر من غير ما نلصق الـ buffer كله في نص ونقسمه تاني (العرض الحي بينده ده كل ثانية). */
    fun tail(n: Int): List<String> = synchronized(lock) {
        val from = (buf.size - n).coerceAtLeast(0)
        List(buf.size - from) { buf[from + it] }
    }

    private fun analyzeNow() {
        val lines = synchronized(lock) { pending = false; buf.toList() }
        val n = lines.size
        val text = lines.joinToString("\n")
        val fs = try { Correlate.apply(Analyzer.analyze(text, retrace, symbols)) } catch (e: Exception) { return }
        // نحلل من أول سطر آخر كراش عشان الـ Widget يعرض الأحدث (التجميع ×N بيحتفظ بأول مرة)
        val start = lines.indexOfLast { CrashLines.isCrashStart(it) }
        if (start >= 0) try {
            Analyzer.analyze(lines.subList(start, lines.size).joinToString("\n"), retrace, symbols)
                .firstOrNull { it.severity == SEV_CRASH }?.let { onLatestCrash?.invoke(it) }
        } catch (e: Exception) { }
        val fresh = synchronized(lock) {
            if (notified.size > 500) notified.clear()
            fs.filter { it.severity <= SEV_HANG }.filter { notified.add("${it.sig}@${it.time}") }
        }
        if (fresh.isEmpty()) return
        val ev = Event(System.currentTimeMillis(), fs, fresh, n)
        _last.value = ev
        _events.tryEmit(ev)
    }
}
