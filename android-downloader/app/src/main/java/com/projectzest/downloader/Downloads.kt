package com.projectzest.downloader

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** قايمة التحميلات + التنفيذ (العدد المتزامن من الإعدادات، الافتراضي 2). الـ Service بس بيبقّي العملية حيّة. */
object Downloads {
    private lateinit var app: Application
    private lateinit var historyFile: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicInteger(0)
    private val doneCount = AtomicInteger(0)
    private val failCount = AtomicInteger(0)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val lastEmit = ConcurrentHashMap<String, Long>()
    private val mergeStarted = ConcurrentHashMap<String, Long>()
    /** وقت بداية محاولة التحميل لحد أول سطر تقدّم (تفصيل "أول بايت" في تقرير السرعة). */
    private val dlStart = ConcurrentHashMap<String, Long>()
    /** وقت الدمج والنسخ في آخر تحميل خلص (للتشخيص). */
    var saveTiming by mutableStateOf<String?>(null); private set
    /** قراءات السرعة للرسم (في الذاكرة بس). */
    val speeds = ConcurrentHashMap<String, List<Float>>()
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    fun init(application: Application) {
        app = application
        historyFile = File(app.filesDir, "history.json")
        Engine.cookiesFile = File(app.filesDir, "cookies.txt")
        // قراءة آمنة: لو history.json اتقطع بنرجع لآخر نسخة سليمة (.bak) بدل ما نبدأ بسجل فاضي ونكتب فوقه
        val loaded = SafeFile.read(historyFile) { text ->
            val arr = JSONArray(text)
            (0 until arr.length()).map { itemFromJson(arr.getJSONObject(it)) }
        } ?: emptyList()
        // أي حاجة كانت شغّالة لما التطبيق اتقفل بتبقى "فشل" عشان المستخدم يعيدها
        val marked = loaded.map {
            if (it.status.active) it.copy(status = Status.FAILED, error = ResumeLogic.MARK, progress = 0f) else it
        }
        // تنضيف السجل تلقائيًا (لو مفعّل من الإعدادات)
        val days = RetentionLogic.clamp(app.getSharedPreferences("app", 0).getInt("retention", 0))
        _items.value = HistoryCapLogic.prune(
            RetentionLogic.prune(marked, days, System.currentTimeMillis()),
            app.getSharedPreferences("app", 0).getInt("historyCap", 0))
        if (_items.value.size != marked.size) persist()
        // نسخ الملفات اللي كانت بتتحوّل ومبقاش ليها عنصر في القايمة
        val used = _items.value.mapNotNull { localSource(it.url)?.name }.toSet()
        File(app.filesDir, CONVERT_DIR).listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
    }

    /** بيشيل القديم من السجل دلوقتي (بيتنادى لما المستخدم يغيّر مدة الاحتفاظ). */
    fun applyHistoryCap(max: Int) {
        _items.update { HistoryCapLogic.prune(it, max) }
        persist()
    }

    fun applyRetention(days: Int) {
        _items.update { RetentionLogic.prune(it, days, System.currentTimeMillis()) }
        persist()
    }

    fun enqueue(url: String, info: MediaInfo, kind: Kind, quality: String, section: String? = null, skipSponsors: Boolean = false, subtitles: Boolean = false,
                playlist: String? = null, index: Int = 0, total: Int = 0, subLangs: String = "ar,en", normalize: Boolean = false,
                bitrate: Int = 0, chapters: Boolean = false, fps30: Boolean = false, splitChapters: Boolean = false, lyrics: Boolean = false,
                formatId: String? = null, liveStart: Boolean = false, subId: String? = null,
                metaTitle: String? = null, metaArtist: String? = null, cover: String? = null) {
        val item = DownloadItem(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            url = url, title = info.title, thumbnail = info.thumbnail, uploader = info.uploader,
            durationSec = info.durationSec, kind = kind, quality = quality,
            section = section?.ifEmpty { null }, skipSponsors = skipSponsors, subtitles = subtitles,
            playlist = playlist, index = index, total = total, subLangs = subLangs, normalize = normalize,
            bitrate = BitrateLogic.clamp(bitrate), chapters = chapters, fps30 = fps30,
            // نفس قواعد المحرّك: الميزة اللي مبتنفعش مع القص/تخطي الإعلانات بتتقفل هنا كمان (فالسجل يعكس اللي اتنفّذ فعلًا)
            splitChapters = splitChapters && SplitLogic.allowed(section),
            lyrics = lyrics && LyricsLogic.allowed(kind, section, skipSponsors, splitChapters && SplitLogic.allowed(section)),
            formatId = FormatPickLogic.valid(formatId), liveStart = liveStart, subId = subId,
            metaTitle = metaTitle, metaArtist = metaArtist, cover = cover,
        )
        _items.update { listOf(item) + it }
        persist()
        DownloadService.start(app)
        launch(item.id)
        QuickWidget.refresh(app)
    }

    /** للنسخ الاحتياطي: اللي خلص أو فشل (مش الشغّال ولا المتوقّف مؤقتًا ولا اللي اتقطع). */
    fun exportJson(): JSONArray = JSONArray().also { a ->
        _items.value.filter { !it.status.active && it.status != Status.PAUSED && !ResumeLogic.shouldResume(it.status, it.error) }
            .take(200).forEach { a.put(it.toJson()) }
    }

    /** بيضيف من نسخة احتياطية اللي مش موجود (بالـ id). بيرجّع العدد المضاف. */
    fun importJson(arr: JSONArray): Int {
        val incoming = runCatching { (0 until arr.length()).map { itemFromJson(arr.getJSONObject(it)) } }.getOrDefault(emptyList())
            .filter { !it.status.active && it.status != Status.PAUSED && !ResumeLogic.shouldResume(it.status, it.error) }
        val have = _items.value.map { it.id }.toHashSet()
        val add = incoming.filter { have.add(it.id) }
        if (add.isEmpty()) return 0
        _items.update { (it + add).sortedByDescending { x -> x.createdAt } }
        persist()
        return add.size
    }

    /** اتنزّل قبل كده (أو في الطابور) بنفس النوع والجودة والمقطع؟ */
    fun findSame(url: String, kind: Kind, quality: String, section: String): DownloadItem? {
        val key = DuplicateLogic.key(url)
        return _items.value.firstOrNull {
            (it.status == Status.DONE || it.status == Status.PAUSED || it.status.active) && it.kind == kind && it.quality == quality &&
                (it.section ?: "") == section && DuplicateLogic.key(it.url) == key
        }
    }

    private var resumed = false

    /** بيكمّل اللي اتقطع لما التطبيق اتقفل. مرة واحدة في عمر العملية، ومن الواجهة بس (عشان الـ Service يبدأ والتطبيق في المقدمة). */
    @Synchronized
    fun resumeInterrupted() {
        if (resumed) return
        resumed = true
        _items.value.filter { ResumeLogic.shouldResume(it.status, it.error) }.reversed().forEach { retry(it.id) }
    }

    fun retry(id: String) {
        mutate(id, true) { it.copy(status = Status.QUEUED, progress = 0f, etaSec = 0, error = null) }
        DownloadService.start(app)
        launch(id)
    }

    /** يعيد كل اللي فشل (مش الملغي). */
    fun retryFailed() {
        _items.value.filter { it.status == Status.FAILED }.forEach { retry(it.id) }
    }

    private fun tmpDir(id: String) = File(app.cacheDir, "dl/$id")

    /** بيمسح الملفات المؤقتة (من غير ما يلمس اللي محتاج استكمال). بيرجّع الحجم اللي اتمسح. بيتنادى من thread خلفي. */
    fun clearCache(): Long {
        val keep = CacheLogic.keep(_items.value)
        val top = app.cacheDir.listFiles().orEmpty().filter { it.name != "dl" && it.name != "WebView" }
        val partial = File(app.cacheDir, "dl").listFiles().orEmpty().filter { it.name !in keep }
        var freed = 0L
        for (f in top + partial) {
            val size = sizeOf(f)
            if (f.deleteRecursively()) freed += size
        }
        return freed
    }

    private fun sizeOf(f: File): Long = f.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    /** بيوقف التحميل مؤقتًا: بيقتل العملية بس بيسيب الملفات الجزئية، فالاستكمال بيكمّل من مكانه. */
    fun pause(id: String) {
        if (current(id)?.status?.pausable != true) return
        mutate(id, true) { it.copy(status = Status.PAUSED, etaSec = 0, speed = null) }
        Engine.cancel(id)
        jobs.remove(id)?.cancel()
    }

    fun pauseAll() {
        _items.value.filter { it.status.pausable }.forEach { pause(it.id) }
    }

    /** الأقدم الأول (القايمة الأحدث فوق). */
    fun resumeAll() {
        _items.value.filter { it.status == Status.PAUSED }.reversed().forEach { resume(it.id) }
    }

    fun resume(id: String) {
        if (current(id)?.status != Status.PAUSED) return
        retry(id)
    }

    fun cancel(id: String) {
        if (current(id)?.status == Status.PAUSED) tmpDir(id).deleteRecursively()
        mutate(id, true) { it.copy(status = Status.CANCELED) }
        Engine.cancel(id)           // بيقتل عملية yt-dlp لو شغّالة
        jobs.remove(id)?.cancel()   // وبيلغي الانتظار لو لسه في الطابور
    }

    /** بيلغي كل اللي شغّال أو مستني. */
    fun cancelAll() {
        _items.value.filter { it.status.active }.forEach { cancel(it.id) }
    }

    /** بيشيل العنصر من القايمة وبيحذف الملف نفسه من الجهاز. onResult على الـ Main: false لو الملف ماتحذفش. */
    fun removeWithFile(id: String, onResult: (Boolean) -> Unit) {
        val saved = current(id)?.savedUri
        remove(id)
        scope.launch {
            // لو السلة شغّالة بنجرّبها الأول؛ ولو مش مدعومة أو فشلت بنحذف عادي زي زمان
            val useTrash = app.getSharedPreferences("app", 0).getBoolean("trashBin", false)
            val ok = saved == null || (useTrash && MediaSaver.trash(app, saved)) || MediaSaver.delete(app, saved)
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }

    fun restore(item: DownloadItem) {
        _items.update { l -> if (l.any { it.id == item.id }) l else listOf(item) + l }
        persist()
    }

    fun remove(id: String) {
        if (current(id)?.status == Status.PAUSED) tmpDir(id).deleteRecursively()
        _items.update { l -> l.filterNot { it.id == id } }
        persist()
    }

    fun clearFinished() {
        _items.update { l -> l.filter { it.status.active || it.status == Status.PAUSED || it.favorite } }
        persist()
    }

    fun toggleFavorite(id: String) = mutate(id, true) { it.copy(favorite = !it.favorite) }

    /** بيغيّر اسم الملف نفسه والعنوان في القايمة. onResult على الـ Main. */
    fun rename(id: String, input: String, onResult: (Boolean) -> Unit) {
        val saved = current(id)?.savedUri ?: return onResult(false)
        scope.launch {
            val name = MediaSaver.rename(app, saved, input)
            if (name != null) mutate(id, true) { it.copy(title = name.substringBeforeLast('.')) }
            withContext(Dispatchers.Main) { onResult(name != null) }
        }
    }

    /** بيمسح الأقدم من تحميلات الاشتراك (الملف والسطر). لو الملف ماتمسحش بيفضل في القايمة. */
    private fun pruneSubscription(subId: String) {
        val keep = SubscriptionStore.items.value.firstOrNull { it.id == subId }?.keepLast ?: return
        for (old in KeepLastLogic.toRemove(_items.value, subId, keep)) {
            if (old.savedUri == null || MediaSaver.delete(app, old.savedUri)) remove(old.id)
        }
    }

    private fun launch(id: String) {
        jobs[id] = scope.launch { run(id) }
    }

    /** المستنّيين على مكان في الطابور بالترتيب (الأول هو اللي هيبدأ أول ما مكان يفضى). */
    private val waitLock = Any()
    private val gapLock = Any()
    private var lastStartMs = 0L

    /** بيحجز وقت بداية التحميلة: بيرجّع كام ملّي ثانية تستنى عشان يبقى فيه فاصل بين البدايات (إعداد "فاصل بين التحميلات"). */
    private fun reserveStart(): Long = synchronized(gapLock) {
        val gap = StartGapLogic.clamp(app.getSharedPreferences("app", 0).getInt("startGap", 0))
        val now = System.currentTimeMillis()
        val wait = StartGapLogic.waitMs(lastStartMs, now, gap)
        lastStartMs = now + wait
        wait
    }
    private val waiting = ArrayList<String>()

    /** اللي مستنيين دورهم بالترتيب. */
    fun queued(): List<String> = synchronized(waitLock) { waiting.toList() }

    /** ترتيب جديد للمستنيين (من السحب). أي id مبقاش مستني بيتجاهل. */
    fun reorder(ids: List<String>) = synchronized(waitLock) {
        val kept = ids.filter { it in waiting }
        val rest = waiting.filter { it !in kept }
        waiting.clear(); waiting.addAll(kept + rest)
    }

    const val CONVERT_DIR = "convert"

    private fun localSource(url: String): File? =
        if (url.startsWith("file:")) android.net.Uri.parse(url).path?.let { File(it) } else null

    /** "قدّمه": بيخلّي التحميل المستني ياخد أول مكان فاضي. بيرجّع false لو مش مستني (شغّال أصلًا أو مش في الطابور). */
    fun prioritize(id: String): Boolean = synchronized(waitLock) {
        if (id !in waiting) return@synchronized false
        val moved = QueueLogic.promote(waiting.toList(), id)
        waiting.clear(); waiting.addAll(moved)
        true
    }

    /** بياخد مكان في الطابور حسب العدد المتزامن الحالي (بيتقرا كل مرة، فتغييره بيسري على طول). */
    private suspend fun run(id: String) {
        synchronized(waitLock) { waiting.add(id) }
        try {
            while (true) {
                val cur = running.get()
                val sp = app.getSharedPreferences("app", 0)
                val base = ParallelLogic.clamp(sp.getInt("parallel", ParallelLogic.DEFAULT))
                val max = if (sp.getBoolean("parallelAuto", true)) adaptiveMax(base, cur) else base
                val myTurn = synchronized(waitLock) { waiting.firstOrNull() == id }
                if (cur < max && myTurn && running.compareAndSet(cur, cur + 1)) break
                delay(400)
            }
        } finally {
            // خد مكان أو اتلغى وهو مستني: في الحالتين يطلع من الطابور
            synchronized(waitLock) { waiting.remove(id) }
        }
        try {
            // تحويل ملف من الموبايل مش بيكلّم سيرفر، فمالوش فاصل
            if (current(id)?.url?.startsWith("file:") != true) {
                val wait = reserveStart()
                if (wait > 0) delay(wait)
            }
            runInner(id)
        } finally { if (running.decrementAndGet() == 0) maybeSummary(); QuickWidget.refresh(app) }
    }

    @Volatile private var sigAt = 0L
    @Volatile private var sigTemp = -1f
    @Volatile private var sigPct = -1
    @Volatile private var sigCharging = false
    @Volatile private var sigSaver = false

    /** حرارة وبطارية الجهاز بتتقرا مرة كل 5 ثواني (الطابور بيفحص كل 400ms). */
    private fun refreshSignals() {
        val now = SystemClock.elapsedRealtime()
        if (now - sigAt < 5_000) return
        sigAt = now
        runCatching {
            val i = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            if (i != null) {
                val t = i.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1)
                sigTemp = if (t > 0) t / 10f else -1f
                val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
                sigPct = if (level >= 0 && scale > 0) level * 100 / scale else -1
                sigCharging = ChargeLogic.isPlugged(i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0))
            }
            sigSaver = app.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
        }
    }

    /** العدد المتزامن الفعلي: اللي اختاره المستخدم، مع تقليل لو الجهاز سخن/البطارية قليلة، وزيادة واحد لو السرعة واطية. */
    private fun adaptiveMax(base: Int, cur: Int): Int {
        refreshSignals()
        val active = _items.value.filter { it.status == Status.DOWNLOADING }.mapNotNull { speeds[it.id]?.lastOrNull() }
        return AdaptiveParallelLogic.effective(base, AdaptiveParallelLogic.Signals(
            tempC = sigTemp, batteryPct = sigPct, charging = sigCharging, powerSave = sigSaver,
            running = cur, waiting = synchronized(waitLock) { waiting.size },
            avgSpeedBps = if (active.isEmpty()) null else active.average().toFloat(),
        ))
    }

    /** لما الطابور يفضى خالص بنبعت إشعار واحد بالنتيجة (لو كان فيه أكتر من تحميلة). */
    private fun maybeSummary() {
        if (_items.value.any { it.status.active }) return
        val d = doneCount.getAndSet(0)
        val f = failCount.getAndSet(0)
        val sp = app.getSharedPreferences("app", 0)
        if (NotifyLogic.summary(NotifyMode.fromPref(sp.getString("notifyMode", null)), d, f) && !quietNow(sp)) Notifier.summary(app, d, f)
    }

    private suspend fun runInner(id: String) {
        kotlin.run {
            val item = _items.value.firstOrNull { it.id == id } ?: return
            if (item.status == Status.CANCELED || item.status == Status.PAUSED) return
            val tmp = File(app.cacheDir, "dl/$id").apply { mkdirs() }
            val prefs = app.getSharedPreferences("app", 0)
            val net = app.getSystemService(android.net.ConnectivityManager::class.java)
            fun wifiBlocked() = prefs.getBoolean("wifi", false) && net.isActiveNetworkMetered
            fun chargeBlocked(): Boolean {
                if (!prefs.getBoolean("chargingOnly", false)) return false
                val extra = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
                    ?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
                return !ChargeLogic.isPlugged(extra)
            }
            fun windowBlocked(): Boolean {
                val w = DlWindow.fromPref(prefs.getString("dlWindow", null))
                return !w.allows(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
            }
            fun saverBlocked(): Boolean = PowerSaveLogic.shouldHold(
                prefs.getBoolean("saverHold", false),
                app.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true)
            fun batteryBlocked(): Boolean {
                val min = BatteryGuardLogic.clamp(prefs.getInt("minBattery", 0))
                if (min == 0) return false
                val i = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return false
                val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
                val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
                return BatteryGuardLogic.shouldHold(pct, ChargeLogic.isPlugged(i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)), min)
            }
            val local = item.url.startsWith("file:") // تحويل ملف: مش محتاج نت
            fun blocked() = !local && (net.activeNetwork == null || wifiBlocked() || chargeBlocked() || windowBlocked() || batteryBlocked() || saverBlocked())
            try {
                if (FormatLogic.lowSpace(tmp.usableSpace, SpaceLogic.bytes(prefs.getInt("minSpaceMb", SpaceLogic.DEFAULT)))) throw IllegalStateException(app.getString(R.string.low_space))
                if (!local && QuotaLogic.exceeded(QuotaLogic.used(_items.value), prefs.getInt("quotaGb", 0))) throw IllegalStateException(app.getString(R.string.quota_reached))
                // مدة الفيديو معروفة قبل التحميل: نرفض من غير ما نفتح النت (المدة المجهولة بيفلترها yt-dlp نفسه)
                val durMax = DurationCapLogic.clamp(prefs.getInt("durationCap", 0))
                if (!local && DurationCapLogic.exceeds(item.durationSec, durMax)) throw IllegalStateException("Video is ${DurationCapLogic.MESSAGE} ($durMax min)")
                val durMin = MinDurationLogic.clamp(prefs.getInt("minDuration", 0))
                if (!local && MinDurationLogic.tooShort(item.durationSec, durMin)) throw IllegalStateException("Video is ${MinDurationLogic.MESSAGE} (${durMin}s)")
                Engine.awaitReady()
                // غلاف الـ MP3: بينزل بالتوازي مع التحميل، وبيتحط بعد الخلصان (من غير تحويل FFmpeg)
                val coverTask = if (!local && item.cover == null && CoverPlanLogic.isMp3(item.kind, item.quality) &&
                    CoverPlanLogic.ownFetch(Engine.config.fastCover, Engine.config.proxy != null, item.thumbnail))
                    CoverFetch.start(item.thumbnail, File(tmp, "cover.jpg")) else null
                var tries = 0
                var updatedOnce = false
                var done: Engine.Result? = null
                while (done == null) {
                    while (blocked()) delay(3000)
                    mutate(id, true) { it.copy(status = Status.DOWNLOADING, error = null) }
                    dlStart[id] = SystemClock.elapsedRealtime()
                    if (!local) {
                        // نحلّل العنصرين الجايين مقدّمًا عشان يبدأوا بسرعة لما يجي دورهم
                        val next = PrefetchLogic.lookAhead(_items.value.filter { it.status == Status.QUEUED && it.id != id }.map { it.url })
                        if (next.isNotEmpty()) scope.launch { Prefetch.lookAhead(app, next) }
                    }
                    // لقطة إعدادات لتحميلة دي بس (مش متغيّرات عامة): تحميلة محلية من غير حد حجم متدوسش على تحميلة عادية شغّالة
                    val cfg = Engine.config.copy(
                        fragments = FragmentLogic.clamp(prefs.getInt("fragments", FragmentLogic.DEFAULT)),
                        aria2 = prefs.getBoolean("aria2", true),
                        audioLang = AudioLangLogic.clamp(prefs.getString("audioLang", null)),
                        srtFile = prefs.getBoolean("srtFile", false),
                        videoCodec = VideoCodecLogic.clamp(prefs.getString("videoCodec", null)),
                        maxDurationMin = DurationCapLogic.clamp(prefs.getInt("durationCap", 0)),
                        minDurationSec = MinDurationLogic.clamp(prefs.getInt("minDuration", 0)),
                        videoCover = prefs.getBoolean("videoCover", false),
                        geoCountry = GeoLogic.clamp(prefs.getString("geoCountry", null)),
                        netTimeout = NetTuneLogic.timeout(prefs.getInt("netTimeout", 30)),
                        netRetries = NetTuneLogic.retries(prefs.getInt("netRetries", 5)),
                        ytClient = NetTuneLogic.client(prefs.getString("ytClient", null)),
                        forceIpv4 = prefs.getBoolean("forceIpv4", false),
                        throttleFix = prefs.getBoolean("throttleFix", false),
                        requestDelay = RequestTuneLogic.delay(prefs.getInt("requestDelay", 0)),
                        httpChunk = RequestTuneLogic.chunk(prefs.getString("httpChunk", "10M")),
                        extractorRetries = RequestTuneLogic.extractorRetries(prefs.getInt("extractorRetries", RequestTuneLogic.DEFAULT_EXTRACTOR_RETRIES)),
                        gentleRetry = prefs.getBoolean("gentleRetry", false),
                        skipLive = prefs.getBoolean("skipLive", false),
                        keepFullTitle = prefs.getBoolean("keepFullTitle", false),
                        abortFragments = prefs.getBoolean("abortFragments", false),
                        slowSubs = prefs.getBoolean("slowSubs", false),
                        bufferSize = StabilityLogic.buffer(prefs.getString("bufferSize", null)),
                        maxFilesize = if (local) null else SizeLimitLogic.clamp(prefs.getString("maxSize", null)),
                    )
                    val watch = scope.launch {
                        while (true) { delay(3000); if (!local && wifiBlocked()) Engine.cancel(id) }
                    }
                    try {
                        done = Engine.download(
                            item.copy(quality = FormatLogic.capQuality(item.kind, item.quality, net.isActiveNetworkMetered, prefs.getBoolean("dataSaver", false), DataCapLogic.clamp(prefs.getInt("dataCap", DataCapLogic.DEFAULT)))),
                            tmp, if (local) null else SpeedLogic.effective(prefs.getString("limit", null), prefs.getString("mobileLimit", null), net.isActiveNetworkMetered), cfg = cfg) { pct, eta, line -> onProgress(id, pct, eta, line) }
                    } catch (e: Exception) {
                        if (current(id)?.status.let { it == Status.CANCELED || it == Status.PAUSED }) return
                        // yt-dlp قديم؟ نحدّثه مرة (ومرة في الساعة بالكتير) ونعيد من غير ما نعدّ المحاولة
                        val now = System.currentTimeMillis()
                        if (!updatedOnce && FormatLogic.looksOutdated(e.message) && now - prefs.getLong("updatedAt", 0) > 3_600_000) {
                            updatedOnce = true
                            runCatching { Engine.update(app); prefs.edit().putLong("updatedAt", now).apply() }
                        } else if (!blocked() && (DurationCapLogic.isCapError(e.message) || ++tries >= RetryLogic.clamp(prefs.getInt("retries", RetryLogic.DEFAULT)))) throw e
                        mutate(id, true) { it.copy(status = Status.QUEUED) }
                        delay(BackoffLogic.delayMs(tries))
                    } finally {
                        watch.cancel()
                    }
                }
                val res: Engine.Result = done
                val saveFrom = SystemClock.elapsedRealtime()
                val mergeMs = mergeStarted.remove(id)?.let { saveFrom - it } ?: 0L
                if (current(id)?.status.let { it == Status.CANCELED || it == Status.PAUSED }) return
                mutate(id, false) { it.copy(status = Status.PROCESSING, progress = 100f, etaSec = 0, speed = null) }
                // غلاف اختاره المستخدم، أو الغلاف اللي نزّلناه بالتوازي (لو فشل الأغنية نفسها تتحفظ عادي)
                val coverFile = item.cover?.let { File(it) }
                    ?: coverTask?.let { runCatching { it.get(5, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull() }
                coverFile?.let { c ->
                    (res.parts.ifEmpty { listOf(res.main) }).forEach { f -> runCatching { Id3Cover.apply(f, c) } }
                }
                // الاسم بيتقص الأول عشان لاحقة المقطع متضيعش مع العناوين الطويلة
                val styled0 = DatePrefixLogic.apply(
                    FileNameLogic.apply(
                        NameStyle.fromPref(prefs.getString("nameStyle", null)),
                        (if (prefs.getBoolean("cleanNames", false)) TitleCleanLogic.clean(item.title) else item.title)
                            .let { if (prefs.getBoolean("stripEmoji", false)) EmojiNameLogic.strip(it) else it }
                            .let { if (prefs.getBoolean("noHashtags", false)) NameTweakLogic.stripHashtags(it) else it },
                        item.uploader,
                    ),
                    prefs.getBoolean("datePrefix", false), item.createdAt)
                val styled = NameTweakLogic.finish(
                    styled0, prefs.getInt("nameMax", 0),
                    if (prefs.getBoolean("qualityTag", false)) NameTweakLogic.qualityTag(item.kind, item.quality, item.bitrate) else null,
                    prefs.getBoolean("underscores", false))
                val base = item.section?.let { FormatLogic.safeFileName(styled, 100) + ClipLogic.label(it) } ?: styled
                val name = PlaylistLogic.numbered(base, item.index, item.total)
                val folder = FolderLogic.withMonth(FolderLogic.choose(item.playlist, true, item.uploader, prefs.getBoolean("byChannel", false)), prefs.getBoolean("byMonth", false), item.createdAt)
                val root = RootFolderLogic.resolve(prefs.getString("rootFolder", null))
                val uri: android.net.Uri
                val size: Long // قبل الحفظ: المجلد المؤقت بيتمسح في الآخر
                val saved: Int
                if (res.parts.size > 1) {
                    // مقسّم حسب الفصول: كل فصل ملف، كلهم في مجلد باسم العنوان (وبترقيم ورا بعض عشان الترتيب في المشغّل)
                    val album = FolderLogic.forName(item.title) ?: "chapters"
                    val sub = listOfNotNull(folder, album).joinToString("/")
                    var first: android.net.Uri? = null
                    var total = 0L
                    res.parts.forEachIndexed { n, f ->
                        total += f.length()
                        val u = MediaSaver.save(app, f, f.nameWithoutExtension, item.kind, sub, root)
                        if (first == null) first = u
                        if (item.kind == Kind.AUDIO) ZplayerApp.fillTags(app, u, item.metaArtist ?: item.uploader, item.title, n + 1, res.parts.size)
                    }
                    uri = first!!; size = total; saved = res.parts.size
                } else {
                    // فصل واحد بس (أو من غير فصول) = نفس الملف الكامل، مفيش داعي نقسّمه
                    val file = res.main
                    size = file.length()
                    uri = MediaSaver.save(app, file, name, item.kind, folder, root)
                    if (item.kind == Kind.AUDIO) ZplayerApp.fillTags(app, uri, item.metaArtist ?: item.uploader, item.playlist, item.index, item.total)
                    saved = 1
                    // الكلمات جنب الأغنية (في Documents/<المجلد الأساسي>/Lyrics) باسم الأغنية نفسه. لو فشلت الأغنية نفسها فاضلة.
                    res.lyrics?.let { MediaSaver.saveLyrics(app, it, name, root) }
                    res.subs.forEach {
                        MediaSaver.saveSmall(app, it.readBytes(), false, "$root/Subtitles", FormatLogic.safeFileName(name) + "." + SrtLogic.lang(it.name) + ".srt", "application/octet-stream")
                    }
                }
                saveTiming = "merge %.1fs · save %.1fs".format(java.util.Locale.US, mergeMs / 1000.0, (SystemClock.elapsedRealtime() - saveFrom) / 1000.0)
                mutate(id, true) { it.copy(status = Status.DONE, savedUri = uri.toString(), progress = 100f, sizeBytes = size, parts = saved) }
                doneCount.incrementAndGet()
                if (!local) {
                    val (w, m) = UsageLogic.add(prefs.getLong("usageWifi", 0L), prefs.getLong("usageMobile", 0L), size, net.isActiveNetworkMetered)
                    prefs.edit().putLong("usageWifi", w).putLong("usageMobile", m).apply()
                }
                localSource(item.url)?.delete()
                item.subId?.let { pruneSubscription(it) }
                if (NotifyLogic.perItem(NotifyMode.fromPref(prefs.getString("notifyMode", null))) && !quietNow(prefs)) Notifier.done(app, item.title, id.hashCode(), uri.toString(), item.kind)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (current(id)?.status.let { it == Status.CANCELED || it == Status.PAUSED }) return
                mutate(id, true) { it.copy(status = Status.FAILED, error = FormatLogic.cleanError(e.message)) }
                ErrorLog.add(app, "download", FormatLogic.cleanError(e.message))
                failCount.incrementAndGet()
            } finally {
                if (current(id)?.status != Status.PAUSED) tmp.deleteRecursively() // المتوقّف مؤقتًا بنسيب ملفاته للاستكمال
                jobs.remove(id)
                lastEmit.remove(id)
                mergeStarted.remove(id)
                dlStart.remove(id)
                speeds.remove(id)
            }
        }
    }

    private fun current(id: String) = _items.value.firstOrNull { it.id == id }

    /** جوّا ساعات الهدوء (من الإعدادات)؟ إشعارات الخلصان بتتخطّى. */
    private fun quietNow(prefs: android.content.SharedPreferences): Boolean =
        QuietLogic.suppress(DlWindow.fromPref(prefs.getString("quietWin", null)), java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))

    /** التقدّم بيجي كذا مرة في الثانية؛ بنخفّفه لكل 400ms عشان الواجهة والإشعار. */
    private fun onProgress(id: String, pct: Float, eta: Long, line: String?) {
        // أول سطر "[download]" فيه سرعة = أول بايت وصل (بيتسجّل لتقرير السرعة)
        dlStart[id]?.let { t ->
            if (line?.startsWith("[download]") == true && ProgressLogic.speed(line) != null && dlStart.remove(id, t)) {
                Engine.recordFirstByte(SystemClock.elapsedRealtime() - t)
            }
        }
        // قبل فلتر الـ 400ms: سطر الدمج بييجي مرة واحدة ومينفعش يضيع
        if (StageLogic.isPostProcessing(line)) {
            mergeStarted.putIfAbsent(id, SystemClock.elapsedRealtime())
            mutate(id, false) { if (it.status == Status.DOWNLOADING) it.copy(status = Status.PROCESSING, progress = 100f, etaSec = 0, speed = null) else it }
            return
        }
        // محاولة تانية من جوّا Engine (من غير الغلاف/الترجمة) رجعت تنزّل
        if (line?.startsWith("[download]") == true && current(id)?.status == Status.PROCESSING) {
            mutate(id, false) { it.copy(status = Status.DOWNLOADING) }
        }
        val now = SystemClock.elapsedRealtime()
        if (now - (lastEmit[id] ?: 0L) < 400) return
        lastEmit[id] = now
        val speed = ProgressLogic.speed(line)
        SpeedGraphLogic.bytes(speed)?.let { speeds[id] = SpeedGraphLogic.add(speeds[id].orEmpty(), it) }
        mutate(id, false) { it.copy(progress = pct.coerceIn(0f, 100f), etaSec = eta.coerceAtLeast(0), speed = speed ?: it.speed) }
    }

    private fun mutate(id: String, save: Boolean, f: (DownloadItem) -> DownloadItem) {
        _items.update { l -> l.map { if (it.id == id) f(it) else it } }
        if (save) persist()
    }

    @Synchronized
    private fun persist() {
        runCatching {
            val arr = JSONArray()
            _items.value.take(200).forEach { arr.put(it.toJson()) }
            SafeFile.write(historyFile, arr.toString()) { runCatching { JSONArray(it) }.isSuccess }
        }
    }
}
