package com.projectzest.downloader

import android.content.Context
import android.net.ConnectivityManager
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * غلاف رفيع على مكتبة yt-dlp (youtubedl-android). كل اللي بيلمس المكتبة موجود هنا بس،
 * فلو API المكتبة اتغيّر في نسخة جديدة التعديل في ملف واحد.
 */
object Engine {
    enum class State { LOADING, READY, FAILED }

    private val _state = MutableStateFlow(State.LOADING)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version.asStateFlow()

    @Volatile var initError: String? = null
        private set

    /**
     * لقطة الإعدادات العامة (للتحليل والمعاينة). المتغيّرات تحت واجهات قراءة/كتابة عليها عشان باقي الكود يفضل شغّال،
     * بس التحميل نفسه بياخد `config.copy(...)` ويمرّره لـ [download] فمفيش حالة عامة مشتركة بين تحميلتين.
     * الكتابة متزامنة (copy كامل بدل تعديل حقول متفرّقة).
     */
    @Volatile var config: EngineConfig = EngineConfig()
        private set

    @Synchronized private fun edit(f: (EngineConfig) -> EngineConfig) { config = f(config) }

    var fragments: Int
        get() = config.fragments
        set(v) = edit { it.copy(fragments = v) }
    var maxFilesize: String?
        get() = config.maxFilesize
        set(v) = edit { it.copy(maxFilesize = v) }
    var proxy: String?
        get() = config.proxy
        set(v) = edit { it.copy(proxy = v) }
    var audioLang: String
        get() = config.audioLang
        set(v) = edit { it.copy(audioLang = v) }
    var srtFile: Boolean
        get() = config.srtFile
        set(v) = edit { it.copy(srtFile = v) }
    var videoCodec: String
        get() = config.videoCodec
        set(v) = edit { it.copy(videoCodec = v) }
    var maxDurationMin: Int
        get() = config.maxDurationMin
        set(v) = edit { it.copy(maxDurationMin = v) }
    var minDurationSec: Int
        get() = config.minDurationSec
        set(v) = edit { it.copy(minDurationSec = v) }
    var videoCover: Boolean
        get() = config.videoCover
        set(v) = edit { it.copy(videoCover = v) }
    var geoCountry: String
        get() = config.geoCountry
        set(v) = edit { it.copy(geoCountry = v) }
    var netTimeout: Int
        get() = config.netTimeout
        set(v) = edit { it.copy(netTimeout = v) }
    var netRetries: Int
        get() = config.netRetries
        set(v) = edit { it.copy(netRetries = v) }
    var ytClient: String
        get() = config.ytClient
        set(v) = edit { it.copy(ytClient = v) }
    var forceIpv4: Boolean
        get() = config.forceIpv4
        set(v) = edit { it.copy(forceIpv4 = v) }
    var throttleFix: Boolean
        get() = config.throttleFix
        set(v) = edit { it.copy(throttleFix = v) }
    var requestDelay: Int
        get() = config.requestDelay
        set(v) = edit { it.copy(requestDelay = v) }
    var httpChunk: String
        get() = config.httpChunk
        set(v) = edit { it.copy(httpChunk = v) }
    var extractorRetries: Int
        get() = config.extractorRetries
        set(v) = edit { it.copy(extractorRetries = v) }
    var gentleRetry: Boolean
        get() = config.gentleRetry
        set(v) = edit { it.copy(gentleRetry = v) }
    var skipLive: Boolean
        get() = config.skipLive
        set(v) = edit { it.copy(skipLive = v) }
    var keepFullTitle: Boolean
        get() = config.keepFullTitle
        set(v) = edit { it.copy(keepFullTitle = v) }
    var abortFragments: Boolean
        get() = config.abortFragments
        set(v) = edit { it.copy(abortFragments = v) }
    var slowSubs: Boolean
        get() = config.slowSubs
        set(v) = edit { it.copy(slowSubs = v) }
    var bufferSize: String
        get() = config.bufferSize
        set(v) = edit { it.copy(bufferSize = v) }
    var fastAnalysis: Boolean
        get() = config.fastAnalysis
        set(v) = edit { it.copy(fastAnalysis = v) }
    var raceClients: Boolean
        get() = config.raceClients
        set(v) = edit { it.copy(raceClients = v) }
    var aria2: Boolean
        get() = config.aria2
        set(v) = edit { it.copy(aria2 = v) }
    var fastCover: Boolean
        get() = config.fastCover
        set(v) = edit { it.copy(fastCover = v) }

    @Volatile private var aria2Ready = false
    /** FFmpeg وaria2c محتاجهم التحميل والتحويل بس، مش قراءة اللينك. بيتجهّزوا بعد ما المحرّك يبقى READY، والتحميل بيستنّاهم هنا. */
    private val toolsLatch = java.util.concurrent.CountDownLatch(1)
    @Volatile private var toolsError: String? = null

    /** ملف cookies.txt اللي المستخدم استورده (لو موجود بيتستخدم في كل الطلبات). */
    @Volatile var cookiesFile: File? = null

    /** Referer / User-Agent / Cookie اللي المتصفّح بعتها للرابط ده (للمواقع غير المعروفة). */
    private fun YoutubeDLRequest.withWebHeaders(url: String): YoutubeDLRequest {
        for ((k, v) in WebHeaders.forUrl(url)) addOption("--add-header", "$k:$v")
        return this
    }

    private fun YoutubeDLRequest.withCookies(client: String = ytClient, c: EngineConfig = config): YoutubeDLRequest {
        // من غيرها المكتبة بتضيف --no-cache-dir، فـ yt-dlp بيعيد تجهيز مشغّل يوتيوب كل مرة
        ytCacheDir?.let { addOption("--cache-dir", it.absolutePath) }
        // كل طلب = عملية Python جديدة: نوفّر عليها قراءة ملفات الإعداد والإضافات اللي مش بنستخدمها
        for (a in StartupLogic.args(_version.value)) addOption(a)
        cookiesFile?.takeIf { it.isFile && it.length() > 0 }?.let { addOption("--cookies", it.absolutePath) }
        c.proxy?.let { addOption("--proxy", it) } // نفس نقطة الدخول لكل الطلبات: info وflat والتحميل
        for (a in GeoLogic.args(c.geoCountry)) addOption(a[0], a[1])
        for (a in RequestTuneLogic.extractorArgs(c.extractorRetries)) addOption(a[0], a[1])
        for (a in NetTuneLogic.requestArgs(c.forceIpv4, client, c.fastAnalysis)) { if (a.size == 1) addOption(a[0]) else addOption(a[0], a[1]) }
        return this
    }

    @Volatile private var appCtx: Context? = null
    private fun perfPrefs() = appCtx?.getSharedPreferences("perf", 0)
    private fun metered(): Boolean =
        runCatching { appCtx?.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered }.getOrNull() ?: false
    private fun winHistory(): List<String> =
        perfPrefs()?.getString("raceWins", "")?.split(',')?.filter { it.isNotEmpty() }.orEmpty()
    private fun saveWin(name: String) {
        perfPrefs()?.edit()?.putString("raceWins", RaceLogic.pushWin(winHistory(), name).joinToString(","))?.putInt("raceSolo", 0)?.apply()
    }
    private fun bumpSolo() {
        val p = perfPrefs() ?: return
        p.edit().putInt("raceSolo", p.getInt("raceSolo", 0) + 1).apply()
    }

    @Volatile private var infoDir: File? = null
    @Volatile private var ytCacheDir: File? = null
    private val canceled: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * التحليلات الشغّالة (مفتاح الكاش ← التشغيلة). بتشتغل في scope المحرّك مش في scope اللي طلبها، فلما الشاشة
     * تلغي مهمتها (ضغطة تحميل من المعاينة السريعة) التحليل مبيتقتلش بالغلط، والتحميل هو اللي بيقرّر يستنّاه ولا يقفله.
     */
    private val probeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflight = java.util.concurrent.ConcurrentHashMap<String, ProbeRun>()

    private fun nowMs() = System.nanoTime() / 1_000_000

    private class ProbeRun(val startedAt: Long) {
        val latch = java.util.concurrent.CountDownLatch(1)
        lateinit var deferred: Deferred<Probe>
        private val ids: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
        @Volatile var aborted = false
            private set

        /** كل عملية yt-dlp تابعة للتحليل ده ليها id، عشان نعرف نقفلها كلها. */
        fun newId(): String = ("probe-" + java.util.UUID.randomUUID()).also { ids.add(it) }

        fun killProcesses() {
            for (id in ids) runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }

        /** الإلغاء الأول عشان أي خطأ بيطلع من قتل العملية يتقرا كإلغاء مش كفشل يستاهل إعادة محاولة. */
        fun abort() {
            aborted = true
            deferred.cancel()
            killProcesses()
        }
    }

    private fun infoName(url: String, c: EngineConfig = config) = InfoCacheLogic.name(VideoKeyLogic.key(url), listOf(
        c.proxy.orEmpty(), c.geoCountry, c.ytClient, c.forceIpv4.toString(), c.fastAnalysis.toString(),
        cookiesFile?.takeIf { it.isFile }?.lastModified().toString(),
    ))

    private fun cachedInfo(name: String): File? =
        infoDir?.let { File(it, name) }?.takeIf { it.isFile && InfoCacheLogic.fresh(it.lastModified(), System.currentTimeMillis()) }

    private fun saveInfo(name: String, json: String) {
        val dir = infoDir ?: return
        runCatching {
            dir.mkdirs()
            val now = System.currentTimeMillis()
            dir.listFiles()?.filterNot { InfoCacheLogic.fresh(it.lastModified(), now) }?.forEach { it.delete() }
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(json)
            tmp.renameTo(File(dir, name))
        }
    }

    /** بيتنادى من thread خلفي في Application (أول مرة بيفك Python وyt-dlp وFFmpeg وبياخد كام ثانية). */
    fun init(app: Context) {
        try {
            appCtx = app.applicationContext
            fastAnalysis = app.getSharedPreferences("app", 0).getBoolean("fastAnalysis", true)
            raceClients = app.getSharedPreferences("app", 0).getBoolean("raceClients", true)
            fastCover = app.getSharedPreferences("app", 0).getBoolean("fastCover", true)
            infoDir = File(app.cacheDir, "info")
            // كاش yt-dlp (مشغّل JS بتاع يوتيوب) في filesDir: النظام بيمسح cacheDir لما المساحة تضيق فكان بيتحمّل من الأول كل مرة
            val ytc = File(app.filesDir, "ytdlp")
            runCatching { CacheGuard.migrate(File(app.cacheDir, "ytdlp"), ytc) }
            runCatching { CacheGuard.trim(ytc) } // مبقاش بيتمسح لوحده فنقصّه لو كبر
            ytCacheDir = ytc
            val t0 = nowMs()
            YoutubeDL.getInstance().init(app)
            _version.value = runCatching { YoutubeDL.getInstance().version(app) }.getOrNull()
            perfPrefs()?.edit()?.putLong("initMs", nowMs() - t0)?.apply()
            _state.value = State.READY
            // FFmpeg وaria2c بعد READY في thread لوحدهم: أول تحليل ميستنّاهمش
            Thread({ initTools(app) }, "engine-tools").start()
        } catch (e: Throwable) {
            initError = e.message ?: e.javaClass.simpleName
            _state.value = State.FAILED
            toolsLatch.countDown()
        }
        // تسخين: yt-dlp بيحمّل مئات الـ extractors في أول تشغيل، فنخلّي ده يحصل قبل أول تحليل حقيقي
        if (_state.value == State.READY && app.getSharedPreferences("app", 0).getBoolean("warmup", true)) warmUp()
    }

    private fun initTools(app: Context) {
        val t = nowMs()
        try {
            FFmpeg.getInstance().init(app)
            // aria2c اختياري: لو فشل تجهيزه بنكمّل بالمحمّل العادي من غير ما نفشّل حاجة
            aria2Ready = runCatching { com.yausername.aria2c.Aria2c.getInstance().init(app) }.isSuccess
        } catch (e: Throwable) {
            toolsError = e.message ?: e.javaClass.simpleName
        } finally {
            perfPrefs()?.edit()?.putLong("toolsMs", nowMs() - t)?.apply()
            toolsLatch.countDown()
        }
    }

    /** بيتنادى من thread التحميل (مش من الـ main). لو FFmpeg فشل تجهيزه التحميل بيفشل برسالته، والقراءة بتفضل شغّالة. */
    private fun awaitTools() {
        toolsLatch.await()
        toolsError?.let { throw IllegalStateException(it) }
    }

    private fun warmUp() {
        runCatching {
            if (inflight.isNotEmpty()) return
            val ver = _version.value
            val measured = StartupLogic.measured(perfPrefs()?.getString("measuredVer", null), ver)
            // أرضية تشغيل العملية (بايثون + استيراد yt-dlp من غير استخراج): للتقرير بس، فبنقيسها مرة لكل نسخة yt-dlp
            var floor = -1L
            if (!measured) {
                val t0 = nowMs()
                YoutubeDL.getInstance().execute(YoutubeDLRequest(emptyList<String>()).apply { addOption("--version") })
                floor = nowMs() - t0
            }
            // تحميل كل الـ extractors هو التسخين الحقيقي (بيدخّل ملفات المحرّك في كاش النظام)، فبيتعمل كل فتحة
            val t1 = nowMs()
            val req = YoutubeDLRequest(emptyList<String>())
            req.addOption("--list-extractors")
            YoutubeDL.getInstance().execute(req)
            if (!measured) perfPrefs()?.edit()?.putLong("floorMs", floor)?.putLong("warmMs", nowMs() - t1)?.putString("measuredVer", ver)?.apply()
        }
        // lazy extractors في الحزمة نفسها؟ (فحص ملف، مش بيشغّل حاجة)
        runCatching {
            val c = appCtx ?: return@runCatching
            val roots = listOf(File(c.noBackupFilesDir, "youtubedl-android"), File(c.filesDir, "youtubedl-android"))
            perfPrefs()?.edit()?.putString("lazy", PackageProbe.label(PackageProbe.hasLazyExtractors(roots)))?.apply()
        }
    }

    /** زمن أول بايت لتحميلة (آخر 10 بس، في ملف perf المنفصل). */
    fun recordFirstByte(ms: Long) {
        val p = perfPrefs() ?: return
        p.edit().putString("fb", StageLogic2.pushFirstByte(p.getString("fb", null), ms)).apply()
    }

    /** سطر بيئة لتقرير السرعة: أرضية تشغيل المحرّك، وتحميل الـ extractors، وهل الحزمة فيها lazy extractors. */
    fun envReport(): String {
        val p = perfPrefs() ?: return ""
        val floor = p.getLong("floorMs", -1)
        val warm = p.getLong("warmMs", -1)
        val lazy = p.getString("lazy", null)
        val fb = StageLogic2.firstByteSummary(p.getString("fb", null))
        val init = p.getLong("initMs", -1)
        val tools = p.getLong("toolsMs", -1)
        if (floor < 0 && warm < 0 && lazy == null && fb.isEmpty()) return ""
        fun s(ms: Long) = if (ms < 0) "-" else "%.1fs".format(java.util.Locale.US, ms / 1000.0)
        return "engine start ${s(floor)} · all extractors ${s(warm)} · lazy extractors: ${lazy ?: "?"} · yt-dlp ${_version.value ?: "?"}" +
            (if (init < 0 && tools < 0) "" else " · init ${s(init)} · tools ${s(tools)}") +
            (if (fb.isEmpty()) "" else "\n$fb")
    }

    suspend fun awaitReady() {
        if (_state.first { it != State.LOADING } == State.FAILED) {
            throw IllegalStateException(initError ?: "engine failed")
        }
    }

    /** بيقرا العنوان والصورة والمدة من غير ما ينزّل حاجة. */
    suspend fun info(url: String): MediaInfo = withContext(Dispatchers.IO) {
        awaitReady()
        val req = YoutubeDLRequest(url).withCookies().withWebHeaders(url)
        req.addOption("--no-playlist")
        req.addOption("--socket-timeout", "20")
        val i = YoutubeDL.getInstance().getInfo(req)
        MediaInfo(
            title = i.title?.takeIf { it.isNotBlank() } ?: url,
            thumbnail = i.thumbnail,
            uploader = i.uploader,
            durationSec = i.duration,
        )
    }

    suspend fun flat(target: String, end: Int = 100): FlatResult = withContext(Dispatchers.IO) {
        awaitReady()
        val req = YoutubeDLRequest(target).withCookies().withWebHeaders(target)
        req.addOption("--playlist-end", end.toString())
        req.addOption("--flat-playlist")
        req.addOption("-J")
        req.addOption("--socket-timeout", "20")
        val root = JSONObject(YoutubeDL.getInstance().execute(req).out)
        val list = root.getJSONArray("entries")
        val listTitle = if (root.isNull("title")) null else root.getString("title")
        val items = (0 until list.length()).map { n ->
            val o = list.getJSONObject(n)
            fun str(k: String) = if (o.isNull(k)) null else o.getString(k)
            val id = str("id") ?: ""
            val u = str("url")?.takeIf { it.startsWith("http") } ?: "https://www.youtube.com/watch?v=$id"
            SearchResult(u, MediaInfo(
                str("title") ?: u.trimEnd('/').substringAfterLast('/'),
                if ("youtu" in u) "https://i.ytimg.com/vi/$id/mqdefault.jpg" else null,
                str("channel") ?: str("uploader"), o.optDouble("duration", 0.0).toInt()))
        }
        FlatResult(listTitle, items)
    }

    /** التحليل المحفوظ للينك ده (JSON كامل) لو موجود وطازة. */
    private fun cachedRoot(url: String): JSONObject? =
        cachedInfo(infoName(url))?.let { f -> runCatching { JSONObject(f.readText()) }.getOrNull() }

    /** وصف الفيديو كنص (فاضي لو مفيش). بيتقرا من التحليل المحفوظ لو موجود، من غير عملية yt-dlp جديدة. */
    suspend fun description(url: String): String = withContext(Dispatchers.IO) {
        cachedRoot(url)?.takeIf { !it.isNull("description") }?.let { return@withContext it.optString("description") }
        awaitReady()
        val req = YoutubeDLRequest(url).withCookies().withWebHeaders(url)
        req.addOption("--no-playlist")
        req.addOption("-J")
        req.addOption("--socket-timeout", "20")
        val root = JSONObject(YoutubeDL.getInstance().execute(req).out)
        if (root.isNull("description")) "" else root.optString("description")
    }

    class Probe(val info: MediaInfo, val sizes: Map<String, Long>, val formats: List<FormatOption>, val live: Boolean) {
        /** منين جت النتيجة: cache / race:<عميل> / solo:<عميل> / single / retry:<عميل> (لتقرير السرعة). */
        @Volatile var source: String = ""
        /** تفصيل الزمن (ms): انتظار المحرّك / الاستخراج (عملية yt-dlp) / ترتيب الصيغ. */
        @Volatile var engineMs: Long = 0
        @Volatile var extractMs: Long = 0
        @Volatile var sortMs: Long = 0
        /** حجم الـ JSON اللي رجّعه yt-dlp (بايت)، -1 لو مش معروف. بيبيّن لو حجمه هو سبب بطء القراءة. */
        @Volatile var jsonBytes: Long = -1
        val stages: String get() = StageLogic2.analysis(engineMs, extractMs, sortMs, jsonBytes)
    }

    private class ProbeJson(val out: String, val source: String)

    /** زي [info] بس بطلب واحد بيرجّع كمان الصيغ وأحجامها. */
    suspend fun probe(url: String): Probe {
        val t0 = nowMs()
        awaitReady()
        val engineMs = nowMs() - t0
        val name = infoName(url)
        withContext(Dispatchers.IO) { savedProbe(name, url) }?.let { it.engineMs = engineMs; return it }
        // التحليل بيتشارك: لو نفس اللينك بيتحلّل دلوقتي بننضم له بدل ما نفتح عملية تانية
        try {
            return startOrJoin(name, url).deferred.await().also { it.engineMs = engineMs }
        } catch (e: CancellationException) {
            // لو إحنا اللي اتلغينا نكمّل إلغاء؛ لو التحليل نفسه اتقفل (تحميل أخد مكانه) نرجّع خطأ عادي
            currentCoroutineContext().ensureActive()
            throw IllegalStateException("analysis aborted")
        }
    }

    private fun savedProbe(name: String, url: String): Probe? =
        cachedInfo(name)?.let { f -> runCatching { parseProbe(url, JSONObject(f.readText())) }.getOrNull()?.also { it.jsonBytes = f.length() } }?.also { it.source = "cache" }

    private fun startOrJoin(name: String, url: String): ProbeRun {
        inflight[name]?.let { return it }
        val run = ProbeRun(nowMs())
        val d = probeScope.async(start = CoroutineStart.LAZY) { analyze(name, url, run) }
        run.deferred = d
        val prev = inflight.putIfAbsent(name, run)
        if (prev != null) { d.cancel(); return prev }
        d.invokeOnCompletion {
            inflight.remove(name, run)
            run.latch.countDown()
        }
        d.start()
        return run
    }

    private suspend fun analyze(name: String, url: String, run: ProbeRun): Probe {
        // تحليل تاني خلّص ورا ضهرنا بين الفحص والبدء؟
        savedProbe(name, url)?.let { return it }
        val tx = nowMs()
        var pj = fetchProbeJson(url, run)
        var root = JSONObject(pj.out)
        // التحليل السريع بيتخطى HLS: البث المباشر (وبعض المواقع) ممكن يرجع من غير صيغ، فنعيد مرة بالتحليل الكامل
        if (config.fastAnalysis && (root.optJSONArray("formats")?.length() ?: 0) == 0) {
            try {
                val full = runProbe(url, ytClient, RaceLogic.retryTimeout(metered()), run, fast = false)
                pj = ProbeJson(full, "full:" + pj.source)
                root = JSONObject(full)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // منكمّل بالنتيجة السريعة
            }
        }
        val out = pj.out
        val status = if (root.isNull("live_status")) null else root.optString("live_status")
        if (InfoCacheLogic.cacheable(status, root.optBoolean("is_live", false), root.optJSONArray("formats")?.length() ?: 0)) saveInfo(name, out)
        val extractMs = nowMs() - tx
        val ts = nowMs()
        return parseProbe(url, root).also {
            it.source = pj.source
            it.jsonBytes = out.length.toLong()
            it.extractMs = extractMs
            it.sortMs = nowMs() - ts
        }
    }

    /**
     * يوتيوب: سباق عميلين (أو العميل اللي كسب آخر مرات لوحده). غيره: محاولة سريعة.
     * لو فشل بسبب شبكة نعيد مرة بعميل تاني ومهلة أطول. المهل أطول على داتا الموبايل.
     */
    private suspend fun fetchProbeJson(url: String, run: ProbeRun): ProbeJson {
        val metered = metered()
        val fast = RaceLogic.fastTimeout(metered)
        val racers = RaceLogic.candidates(url, ytClient, raceClients)
        try {
            if (racers.isEmpty()) return ProbeJson(runProbe(url, ytClient, fast, run), "single")
            val solo = RaceLogic.soloClient(winHistory(), perfPrefs()?.getInt("raceSolo", 0) ?: 0)
            if (solo != null) {
                try {
                    val out = runProbe(url, solo, fast, run)
                    bumpSolo()
                    return ProbeJson(out, "solo:" + RaceLogic.clientName(solo))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!RaceLogic.retryable(e.message)) throw e
                    // العميل المفضّل فشل: نرجع للسباق الكامل
                }
            }
            // لو التحليل اتقفل (التحميل أخد مكانه) مفيش داعي نفتح عمليات جديدة
            currentCoroutineContext().ensureActive()
            val (client, out) = raceProbe(url, racers, fast, run)
            saveWin(RaceLogic.clientName(client))
            return ProbeJson(out, "race:" + RaceLogic.clientName(client))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!RaceLogic.retryable(e.message)) throw e
        }
        currentCoroutineContext().ensureActive()
        val c = RaceLogic.retryClient(url, ytClient)
        return ProbeJson(runProbe(url, c, RaceLogic.retryTimeout(metered), run), "retry:" + RaceLogic.clientName(c))
    }

    private fun runProbe(url: String, client: String, timeoutSec: Int, run: ProbeRun, processId: String = run.newId(), fast: Boolean = config.fastAnalysis): String {
        if (run.aborted) throw CancellationException("analysis aborted")
        val req = YoutubeDLRequest(url).withCookies(client, if (fast == config.fastAnalysis) config else config.copy(fastAnalysis = fast)).withWebHeaders(url)
        req.addOption("--no-playlist")
        req.addOption("-J")
        req.addOption("--socket-timeout", timeoutSec.toString())
        return YoutubeDL.getInstance().execute(req, processId) { _, _, _ -> }.out
    }

    /** أول عميل ينجح بيكسب والتاني بيتقفل. بيرجّع (العميل الكسبان، الـ JSON). لو الاتنين فشلوا بنرمي آخر خطأ. */
    private suspend fun raceProbe(url: String, clients: List<String>, timeoutSec: Int, run: ProbeRun): Pair<String, String> = coroutineScope {
        val ids = clients.map { run.newId() }
        val ch = Channel<kotlin.Result<Pair<String, String>>>(clients.size)
        val jobs = clients.mapIndexed { i, c ->
            launch(Dispatchers.IO) { ch.send(runCatching { c to runProbe(url, c, timeoutSec, run, ids[i]) }) }
        }
        var last: Throwable? = null
        try {
            repeat(clients.size) {
                val r = ch.receive()
                r.getOrNull()?.let { return@coroutineScope it }
                last = r.exceptionOrNull()
            }
            throw last ?: IllegalStateException("analysis failed")
        } finally {
            ids.forEach { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
            jobs.forEach { it.cancel() }
        }
    }

    private fun parseProbe(url: String, root: JSONObject): Probe {
        fun str(k: String) = if (root.isNull(k)) null else root.optString(k).takeIf { it.isNotBlank() }
        val duration = root.optDouble("duration", 0.0).let { if (it.isNaN()) 0 else it.toInt() }
        val formats = root.optJSONArray("formats")
        return Probe(
            MediaInfo(str("title") ?: url, str("thumbnail"), str("uploader"), duration),
            SizeEstimateLogic.estimate(formats, duration),
            FormatPickLogic.parse(formats, duration),
            LiveLogic.isLive(str("live_status"), root.optBoolean("is_live", false)),
        )
    }

    /** الصيغ المتاحة للينك + هل هو بث مباشر دلوقتي. للقايمة المتقدّمة. */
    class Details(val formats: List<FormatOption>, val live: Boolean)

    suspend fun details(url: String, durationSec: Int): Details = withContext(Dispatchers.IO) {
        // التحليل السريع بيتخطّى HLS فمينفعش مصدر لقايمة "كل الصيغ": الكاش بيتستخدم بس لو التحليل المحفوظ كان كامل
        if (!config.fastAnalysis) {
            cachedRoot(url)?.takeIf { (it.optJSONArray("formats")?.length() ?: 0) > 0 }?.let { root ->
                val status = if (root.isNull("live_status")) null else root.optString("live_status")
                return@withContext Details(FormatPickLogic.parse(root.optJSONArray("formats"), durationSec), LiveLogic.isLive(status, root.optBoolean("is_live", false)))
            }
        }
        awaitReady()
        val req = YoutubeDLRequest(url).withCookies().withWebHeaders(url)
        req.addOption("--no-playlist")
        req.addOption("-J")
        req.addOption("--socket-timeout", "20")
        val root = JSONObject(YoutubeDL.getInstance().execute(req).out)
        val status = if (root.isNull("live_status")) null else root.optString("live_status")
        Details(FormatPickLogic.parse(root.optJSONArray("formats"), durationSec), LiveLogic.isLive(status, root.optBoolean("is_live", false)))
    }

    /** نتيجة التحميل: الملف الأساسي، وأجزاء الفصول (لو اتقسّم)، وملف الكلمات (لو اتنزّل). */
    class Result(val main: File, val parts: List<File>, val lyrics: File?, val subs: List<File>)

    /** بينزّل لمجلد مؤقت ويرجّع الملفات النهائية (بعد التحويل/الدمج). بيتنادى من thread خلفي. */
    fun download(item: DownloadItem, dir: File, limit: String?, cfg: EngineConfig = config, onProgress: (pct: Float, etaSec: Long, line: String?) -> Unit): Result {
        awaitTools()
        canceled.remove(item.id)
        val remote = !item.url.startsWith("file:") && !item.liveStart
        // العميل اللي هيتحلّل بيه لو مفيش تحليل جاهز، وهل فيه تحليل (جاهز أو كان شغّال واستنّيناه) اتعمل للينك ده؟
        var client = cfg.ytClient
        var analyzed = false
        if (remote) {
            val name = infoName(item.url, cfg)
            inflight[name]?.let { run ->
                if (ProbeJoinLogic.abandon(nowMs() - run.startedAt)) {
                    // التحليل لسه في أولّه (ضغط من المعاينة السريعة): عمليتين ورا بعض (تحليل ثم تحميل) كل واحدة بتفتح بايثون
                    // من الأول، وده أبطأ من عملية واحدة بتحلّل وتنزّل. فنقفل التحليل ونسيب التحميل يقرا اللينك بنفسه.
                    run.abort()
                    if (!run.latch.await(3, java.util.concurrent.TimeUnit.SECONDS)) run.killProcesses()
                } else {
                    // التحليل قارب يخلص: نستنّاه ونحمّل من نتيجته (من غير قراءة تانية للينك)
                    run.latch.await(ProbeJoinLogic.WAIT_MAX_SEC, java.util.concurrent.TimeUnit.SECONDS)
                    analyzed = true
                }
            }
            if (item.id in canceled) throw IllegalStateException("canceled")
            cachedInfo(name)?.let { saved ->
                analyzed = true
                try {
                    return attempt(item, dir, limit, cfg, onProgress, saved = saved)
                } catch (e: Exception) {
                    if (item.id in canceled) throw e
                    saved.delete() // النتيجة المحفوظة ممكن تكون قدمت: نحلّل من جديد
                }
            }
            if (!analyzed) client = fastClient(item.url, cfg)
        }
        return try {
            attempt(item, dir, limit, cfg, onProgress, client = client)
        } catch (e: Exception) {
            val local = item.url.startsWith("file:")
            when {
                // الغلاف إضافة شكلية: لو دمجه فشل الفيديو أهم، فنعيد من غيره
                cfg.videoCover && VideoCoverLogic.allowed(item.kind, item.section, item.splitChapters, local) && VideoCoverLogic.isCoverError(e.message) ->
                    attempt(item, dir, limit, cfg, onProgress, withCover = false, client = client)
                // يوتيوب ساعات بيرفض طلب الترجمة (429). الفيديو أهم، فبنكمّل من غيرها (والكلمات كمان).
                (item.subtitles || item.lyrics || cfg.srtFile) && e.message?.contains("subtitle", ignoreCase = true) == true ->
                    attempt(item.copy(subtitles = false, lyrics = false), dir, limit, cfg, onProgress, withSrt = false, client = client)
                // aria2c هو الافتراضي دلوقتي: لو هو اللي فشل نكمّل بالمحمّل العادي
                cfg.aria2 && item.id !in canceled && e.message?.contains("aria2", ignoreCase = true) == true ->
                    attempt(item, dir, limit, cfg, onProgress, useAria2 = false, client = client)
                // العملية الواحدة (تحليل + تحميل) وقعت على يوتيوب: نرجع للتحليل الكامل (سباق عميلين) وننزّل من نتيجته،
                // بدل ما ننتظر الـ backoff ونعيد بنفس العميل اللي وقع
                remote && !analyzed && item.id !in canceled && RaceLogic.isYoutube(item.url) && RaceLogic.retryable(e.message) ->
                    downloadViaAnalysis(item, dir, limit, cfg, onProgress, e)
                else -> throw e
            }
        }
    }

    /** العميل اللي بتشتغل بيه العملية الواحدة: الفايز المفضّل (لو السباق شغّال وفيه فايز ثابت)، وإلا اللي المستخدم مختاره. */
    private fun fastClient(url: String, cfg: EngineConfig): String {
        if (RaceLogic.candidates(url, cfg.ytClient, cfg.raceClients).isEmpty()) return cfg.ytClient
        return RaceLogic.soloClient(winHistory(), perfPrefs()?.getInt("raceSolo", 0) ?: 0) ?: cfg.ytClient
    }

    /** مسار الأمان بعد فشل العملية الواحدة: تحليل كامل بالسباق (من غير العميل اللي لسه فشل)، وبعدين التحميل من نتيجته. */
    private fun downloadViaAnalysis(item: DownloadItem, dir: File, limit: String?, cfg: EngineConfig, onProgress: (pct: Float, etaSec: Long, line: String?) -> Unit, cause: Exception): Result {
        val name = infoName(item.url, cfg)
        // السباق الكامل بدل "الفايز لوحده" (اللي هو العميل اللي لسه وقع)
        perfPrefs()?.edit()?.putInt("raceSolo", RaceLogic.SOLO_RUNS)?.apply()
        val run = startOrJoin(name, item.url)
        while (!run.latch.await(300, java.util.concurrent.TimeUnit.MILLISECONDS)) {
            if (item.id in canceled) throw IllegalStateException("canceled")
        }
        if (item.id in canceled) throw IllegalStateException("canceled")
        val saved = cachedInfo(name) ?: throw cause
        return attempt(item, dir, limit, cfg, onProgress, saved = saved)
    }

    private fun attempt(item: DownloadItem, dir: File, limit: String?, cfg: EngineConfig, onProgress: (pct: Float, etaSec: Long, line: String?) -> Unit, withSrt: Boolean = true, withCover: Boolean = true, saved: File? = null, useAria2: Boolean = true, client: String = cfg.ytClient): Result {
        val srt = withSrt && cfg.srtFile && SrtLogic.allowed(item.kind, item.section, item.splitChapters)
        // لو المستخدم اختار "سجّل البث من أوله" فالبث هو المطلوب، فمنتخطّهوش
        val skipLiveNow = cfg.skipLive && !item.liveStart
        // البث المباشر محتاج HLS، فالتحليل السريع (اللي بيتخطّاه) بيتقفل له
        val reqCfg = if (item.liveStart) cfg.copy(fastAnalysis = false) else cfg
        val req = YoutubeDLRequest(item.url).withCookies(client, reqCfg).withWebHeaders(item.url)
        req.addOption("--no-playlist")
        req.addOption("--no-mtime")
        // yt-dlp بيتجاهل الرابط وبيقرا التحليل المحفوظ
        if (saved != null) req.addOption("--load-info-json", saved.absolutePath)
        // تحويل ملف من الموبايل: yt-dlp بيقفل file:// افتراضيًا
        if (item.url.startsWith("file:")) req.addOption("--enable-file-urls")
        req.addOption("-N", FragmentLogic.clamp(cfg.fragments).toString())
        for (a in Aria2Logic.args(cfg.aria2 && useAria2, aria2Ready, item.url.startsWith("file:"), item.liveStart, cfg.fragments)) req.addOption(a[0], a[1])
        req.addOption("--retries", NetTuneLogic.retries(cfg.netRetries).toString())
        req.addOption("--fragment-retries", NetTuneLogic.retries(cfg.netRetries).toString())
        req.addOption("--socket-timeout", NetTuneLogic.timeout(cfg.netTimeout).toString())
        for (a in NetTuneLogic.throttleArgs(cfg.throttleFix, item.url.startsWith("file:"))) req.addOption(a[0], a[1])
        for (a in StabilityLogic.args(cfg.abortFragments, cfg.slowSubs, item.subtitles || item.lyrics || srt, cfg.bufferSize)) { if (a.size == 1) req.addOption(a[0]) else req.addOption(a[0], a[1]) }
        for (a in RequestTuneLogic.delayArgs(cfg.requestDelay) + RequestTuneLogic.chunkArgs(cfg.httpChunk) + RequestTuneLogic.gentleArgs(cfg.gentleRetry)) req.addOption(a[0], a[1])
        req.addOption("-o", File(dir, "out.%(ext)s").absolutePath)
        if (limit != null) req.addOption("-r", limit)
        cfg.maxFilesize?.let { req.addOption("--max-filesize", it) }
        // "الفنان - الأغنية" بيتقسم في بيانات الملف
        if (item.kind == Kind.AUDIO && !cfg.keepFullTitle) req.addOption("--parse-metadata", """title:^(?P<meta_artist>.+?)\s+[-–—]\s+(?P<meta_title>.+?)(?:\s*[\(\[][^\)\]]*(?i:official|lyric|video|audio|clip|رسمي|كليب)[^\)\]]*[\)\]])*\s*$""")
        for (a in FormatLogic.args(item.kind, item.quality, item.bitrate, item.fps30, item.formatId, cfg.videoCodec,
                embedCover = CoverPlanLogic.ytDlpEmbeds(item.cover != null, cfg.fastCover, cfg.proxy != null, item.thumbnail)) +
            MinDurationLogic.filterArgs(cfg.minDurationSec, cfg.maxDurationMin, item.url.startsWith("file:"), skipLiveNow) +
            VideoCoverLogic.args(cfg.videoCover && withCover, item.kind, item.section, item.splitChapters, item.url.startsWith("file:")) + FormatLogic.extraArgs(item.kind, item.section, item.skipSponsors) +
            // لو بنقسّم لفصول مفيش داعي ندمجها جوّا ملف واحد
            ChapterLogic.args(item.section, item.chapters && !item.splitChapters) +
            SplitLogic.args(item.section, item.splitChapters, dir.absolutePath) +
            LyricsLogic.args(item.kind, item.section, item.skipSponsors, item.splitChapters, item.lyrics, item.subLangs) +
            LiveLogic.args(item.liveStart) +
            FormatLogic.subtitleArgs(item.kind, item.section, item.subtitles, item.subLangs) +
            FormatLogic.normalizeArgs(item.kind, item.normalize, item.quality) +
            MetaArgsLogic.args(item.metaTitle, item.metaArtist) +
            // من غير تكرار لخيارات الترجمة لو الدمج جوّا الفيديو مفعّل كمان
            SrtLogic.args(srt, item.subLangs).filterNot { item.subtitles && it[0] != "--convert-subs" }) {
            if (a.size == 1) req.addOption(a[0])
            else if (a[0] == "-f" && item.formatId == null) req.addOption(a[0], AudioLangLogic.prefer(a[1], cfg.audioLang))
            else req.addOption(a[0], a[1])
        }
        YoutubeDL.getInstance().execute(req, item.id) { progress, eta, line -> onProgress(progress, eta, line) }
        // الملفات الوسيطة اسمها out.f137.mp4 (نقطتين) فبنستبعدها: النهائي بس هو out.<ext>
        val main = dir.listFiles()
            ?.filter { it.isFile && Regex("""out\.[A-Za-z0-9]+""").matches(it.name) && it.extension.lowercase() in FINAL_EXT }
            ?.maxByOrNull { it.length() }
        val parts = if (item.splitChapters && SplitLogic.allowed(item.section)) {
            val byName = File(dir, SplitLogic.DIR).listFiles()?.filter { it.isFile && it.extension.lowercase() in FINAL_EXT }?.associateBy { it.name }.orEmpty()
            SplitLogic.order(byName.keys.toList()).map { byName.getValue(it) }
        } else emptyList()
        // مفيش فصول في الفيديو → yt-dlp مبيطلّعش أجزاء، فبنكمّل بالملف الكامل زي العادي
        if (main == null && parts.isEmpty()) {
            // --match-filter بيتخطّى من غير خطأ زي --max-filesize، فبنحوّل غياب الملف لرسالة مفهومة (المدة المعروفة اتفحصت قبل كده)
            val capped = (cfg.maxDurationMin > 0 || cfg.minDurationSec > 0 || skipLiveNow) && item.durationSec == 0 && !item.url.startsWith("file:")
            throw IllegalStateException(when {
                cfg.maxFilesize != null && capped -> "File is ${SizeLimitLogic.MESSAGE} (${cfg.maxFilesize}) or ${MinDurationLogic.skippedMessage(cfg.minDurationSec, cfg.maxDurationMin, skipLiveNow)}"
                cfg.maxFilesize != null -> "File is ${SizeLimitLogic.MESSAGE} (${cfg.maxFilesize})"
                capped -> MinDurationLogic.skippedMessage(cfg.minDurationSec, cfg.maxDurationMin, skipLiveNow)
                else -> "output file not found"
            })
        }
        val lyrics = if (LyricsLogic.allowed(item.kind, item.section, item.skipSponsors, item.splitChapters) && item.lyrics) {
            LyricsLogic.pick(dir.list()?.toList().orEmpty(), item.subLangs)?.let { File(dir, it) }
                ?.takeIf { it.length() in 1..1_000_000 && LyricsLogic.usable(runCatching { it.readText() }.getOrNull()) }
        } else null
        val subs = if (srt) dir.listFiles()?.filter { it.isFile && it.name.startsWith("out.") && it.extension == "srt" && it.length() in 1..5_000_000 }.orEmpty() else emptyList()
        return Result(main ?: parts.first(), parts, lyrics, subs)
    }

    fun cancel(id: String) {
        canceled.add(id)
        runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
    }

    /** تحديث yt-dlp نفسه (من غير تحديث التطبيق). مهم لأن يوتيوب بيغيّر كتير. */
    suspend fun update(app: Context): String = withContext(Dispatchers.IO) {
        awaitReady()
        val nightly = app.getSharedPreferences("app", 0).getBoolean("engineNightly", false)
        val channel = if (nightly) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
        val status = YoutubeDL.getInstance().updateYoutubeDL(app, channel)
        _version.value = runCatching { YoutubeDL.getInstance().version(app) }.getOrNull()
        status?.toString() ?: "?"
    }

    private val FINAL_EXT = setOf("mp3", "m4a", "opus", "flac", "ogg", "aac", "mp4", "mkv", "webm")
}
