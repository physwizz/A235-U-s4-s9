package com.projectzest.downloader

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    var url by mutableStateOf("")
    var fetching by mutableStateOf(false); private set
    /** وقت كل مرحلة في آخر تحليل (للتشخيص). */
    var timing by mutableStateOf<String?>(null); private set
    var info by mutableStateOf<MediaInfo?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var updating by mutableStateOf(false); private set
    var updateMsg by mutableStateOf<String?>(null); private set

    var results by mutableStateOf<List<SearchResult>>(emptyList()); private set
    var playlistTitle by mutableStateOf<String?>(null); private set
    /** لينك فيديو جوه قايمة: لينك القايمة كلها، عشان الواجهة تعرض زرار نزّل القايمة كلها. */
    var playlistOffer by mutableStateOf<String?>(null); private set
    fun openOfferedPlaylist() { val p = playlistOffer ?: return; url = p; fetch() }

    private var lastTypedPrefetch: String? = null
    /** بيتنادى بعد ما المستخدم يكتب/يلزق لينك ويقف ~0.6 ثانية: نبدأ نحلّله قبل ما يدوس. */
    fun prefetchTyped() {
        if (fetching || isList || info != null) return
        if (LinkLogic.extractUrls(url).size != 1) return
        val u = LinkLogic.extractUrl(url) ?: return
        if (u == lastTypedPrefetch) return
        lastTypedPrefetch = u
        viewModelScope.launch { Prefetch.run(getApplication<Application>(), u) }
    }
    private val prefs = app.getSharedPreferences("app", 0)

    // آخر اختيار بيتفتكر، وهو اللي التحميل الفوري بيستخدمه
    var kind by mutableStateOf(if (prefs.getString("kind", null) == Kind.VIDEO.name) Kind.VIDEO else Kind.AUDIO)
    var audioFormat by mutableStateOf(AudioFormatLogic.clamp(prefs.getString("audioFormat", null)))
    var videoHeight by mutableStateOf(prefs.getInt("videoHeight", 720))
    var customName by mutableStateOf("")
    var metaTitle by mutableStateOf("")
    var metaArtist by mutableStateOf("")
    var cover by mutableStateOf<String?>(null); private set
    var sizes by mutableStateOf<Map<String, Long>>(emptyMap()); private set
    var clipFrom by mutableStateOf("")
    var clipTo by mutableStateOf("")
    var skipSponsors by mutableStateOf(prefs.getBoolean("skipSponsors", false)); private set
    var quickShare by mutableStateOf(prefs.getBoolean("quickShare", false)); private set
    var subtitles by mutableStateOf(prefs.getBoolean("subtitles", false)); private set
    var subLangs by mutableStateOf(prefs.getString("subLangs", null)?.takeIf { it in FormatLogic.SUB_LANGS } ?: "ar,en"); private set
    fun chooseSubLangs(v: String) { if (v in FormatLogic.SUB_LANGS) { subLangs = v; prefs.edit().putString("subLangs", subLangs).apply() } }
    fun nextSubLangs() { subLangs = FormatLogic.nextSubLangs(subLangs); prefs.edit().putString("subLangs", subLangs).apply() }

    var recent by mutableStateOf(RecentLogic.decode(prefs.getString("recent", null))); private set
    fun removeRecent(r: String) {
        recent = recent - r
        // القايمة بتتحفظ بنفس صيغتها القديمة
        prefs.edit().putString("recent", RecentLogic.encode(recent)).apply()
    }
    fun clearRecent() { recent = emptyList(); prefs.edit().remove("recent").apply() }
    fun useRecent(s: String) { url = s; fetch() }
    private fun rememberRecent(entry: String) {
        recent = RecentLogic.add(recent, entry)
        prefs.edit().putString("recent", RecentLogic.encode(recent)).apply()
    }

    /** true لما اللصق فيه كذا لينك مع بعض (مش قايمة تشغيل): بنفس واجهة الاختيار من غير ترقيم ولا مجلد. */
    var isBatch by mutableStateOf(false); private set

    var normalize by mutableStateOf(prefs.getBoolean("normalize", false)); private set
    fun toggleNormalize() { normalize = !normalize; prefs.edit().putBoolean("normalize", normalize).apply() }

    var dataSaver by mutableStateOf(prefs.getBoolean("dataSaver", false)); private set
    fun toggleDataSaver() { dataSaver = !dataSaver; prefs.edit().putBoolean("dataSaver", dataSaver).apply() }

    var autoResume by mutableStateOf(prefs.getBoolean("autoResume", true)); private set
    fun toggleAutoResume() { autoResume = !autoResume; prefs.edit().putBoolean("autoResume", autoResume).apply() }

    var nameStyle by mutableStateOf(NameStyle.fromPref(prefs.getString("nameStyle", null))); private set
    fun nextNameStyle() { nameStyle = nameStyle.next(); prefs.edit().putString("nameStyle", nameStyle.name).apply() }

    var searchSource by mutableStateOf(SearchSource.fromPref(prefs.getString("searchSource", null))); private set
    fun nextSearchSource() { searchSource = searchSource.next(); prefs.edit().putString("searchSource", searchSource.name).apply() }

    var chargingOnly by mutableStateOf(prefs.getBoolean("chargingOnly", false)); private set
    fun toggleChargingOnly() { chargingOnly = !chargingOnly; prefs.edit().putBoolean("chargingOnly", chargingOnly).apply() }

    var rootFolder by mutableStateOf(RootFolderLogic.resolve(prefs.getString("rootFolder", null))); private set

    /** نص فاضي = رجّع الافتراضي. بيرجّع الاسم اللي اتحفظ فعلًا (متنضّف). */
    fun saveRootFolder(raw: String): String {
        rootFolder = RootFolderLogic.resolve(raw)
        prefs.edit().apply { if (rootFolder == RootFolderLogic.DEFAULT) remove("rootFolder") else putString("rootFolder", rootFolder) }.apply()
        return rootFolder
    }

    var notifyMode by mutableStateOf(NotifyMode.fromPref(prefs.getString("notifyMode", null))); private set
    fun nextNotifyMode() { notifyMode = notifyMode.next(); prefs.edit().putString("notifyMode", notifyMode.name).apply() }

    var proxy by mutableStateOf(prefs.getString("proxy", null)?.let { ProxyLogic.normalize(it) }); private set
    init { Engine.proxy = proxy }

    /** نص فاضي = قفل البروكسي. بيرجّع false لو الكتابة مش صالحة. */
    fun saveProxy(raw: String): Boolean {
        val value = if (raw.isBlank()) null else ProxyLogic.normalize(raw) ?: return false
        proxy = value
        Engine.proxy = value
        prefs.edit().apply { if (value == null) remove("proxy") else putString("proxy", value) }.apply()
        return true
    }

    /** اختار (أو شيل) العناصر اللي فيها الكلمة. بيرجّع عدد المطابق. */
    fun selectMatching(query: String, add: Boolean): Int {
        val hits = results.filter { KeywordLogic.matches(it.info.title, it.info.uploader, query) }.map { it.url }.toSet()
        if (hits.isEmpty()) return 0
        picked = if (add) hits else picked - hits
        return hits.size
    }

    var minSpaceMb by mutableStateOf(SpaceLogic.clamp(prefs.getInt("minSpaceMb", SpaceLogic.DEFAULT))); private set
    fun nextMinSpace() { minSpaceMb = SpaceLogic.next(minSpaceMb); prefs.edit().putInt("minSpaceMb", minSpaceMb).apply() }

    var retries by mutableStateOf(RetryLogic.clamp(prefs.getInt("retries", RetryLogic.DEFAULT))); private set
    fun nextRetries() { retries = RetryLogic.next(retries); prefs.edit().putInt("retries", retries).apply() }

    var videoCodec by mutableStateOf(VideoCodecLogic.clamp(prefs.getString("videoCodec", null))); private set
    fun nextVideoCodec() { videoCodec = VideoCodecLogic.next(videoCodec); prefs.edit().putString("videoCodec", videoCodec).apply() }

    var dataCap by mutableStateOf(DataCapLogic.clamp(prefs.getInt("dataCap", DataCapLogic.DEFAULT))); private set
    fun nextDataCap() { dataCap = DataCapLogic.next(dataCap); prefs.edit().putInt("dataCap", dataCap).apply() }

    var startGap by mutableStateOf(StartGapLogic.clamp(prefs.getInt("startGap", 0))); private set
    fun nextStartGap() { startGap = StartGapLogic.next(startGap); prefs.edit().putInt("startGap", startGap).apply() }

    var minDuration by mutableStateOf(MinDurationLogic.clamp(prefs.getInt("minDuration", 0))); private set
    fun nextMinDuration() { minDuration = MinDurationLogic.next(minDuration); prefs.edit().putInt("minDuration", minDuration).apply() }

    var stripEmoji by mutableStateOf(prefs.getBoolean("stripEmoji", false)); private set
    fun toggleStripEmoji() { stripEmoji = !stripEmoji; prefs.edit().putBoolean("stripEmoji", stripEmoji).apply() }

    var videoCover by mutableStateOf(prefs.getBoolean("videoCover", false)); private set
    fun toggleVideoCover() { videoCover = !videoCover; prefs.edit().putBoolean("videoCover", videoCover).apply() }

    /** بيتحط في Engine على طول عشان قراءة اللينك والبحث (مش بس التحميل) يستخدموه. */
    var geoCountry by mutableStateOf(GeoLogic.clamp(prefs.getString("geoCountry", null))); private set
    init { Engine.geoCountry = geoCountry }
    fun nextGeoCountry() {
        geoCountry = GeoLogic.next(geoCountry)
        Engine.geoCountry = geoCountry
        prefs.edit().putString("geoCountry", geoCountry).apply()
    }

    var netTimeout by mutableStateOf(NetTuneLogic.timeout(prefs.getInt("netTimeout", 30))); private set
    fun nextNetTimeout() { netTimeout = NetTuneLogic.nextTimeout(netTimeout); Engine.netTimeout = netTimeout; prefs.edit().putInt("netTimeout", netTimeout).apply() }

    var netRetries by mutableStateOf(NetTuneLogic.retries(prefs.getInt("netRetries", 5))); private set
    fun nextNetRetries() { netRetries = NetTuneLogic.nextRetries(netRetries); Engine.netRetries = netRetries; prefs.edit().putInt("netRetries", netRetries).apply() }

    var throttleFix by mutableStateOf(prefs.getBoolean("throttleFix", false)); private set
    fun toggleThrottleFix() { throttleFix = !throttleFix; Engine.throttleFix = throttleFix; prefs.edit().putBoolean("throttleFix", throttleFix).apply() }

    /** الاتنين بيأثّروا على قراءة اللينك والبحث كمان، فبيتحطوا في Engine على طول. */
    var ytClient by mutableStateOf(NetTuneLogic.client(prefs.getString("ytClient", null))); private set
    var prefetch by mutableStateOf(prefs.getBoolean("prefetch", true)); private set
    fun togglePrefetch() { prefetch = !prefetch; prefs.edit().putBoolean("prefetch", prefetch).apply() }
    var fastCover by mutableStateOf(prefs.getBoolean("fastCover", true)); private set
    fun toggleFastCover() { fastCover = !fastCover; Engine.fastCover = fastCover; prefs.edit().putBoolean("fastCover", fastCover).apply() }
    var parallelAuto by mutableStateOf(prefs.getBoolean("parallelAuto", true)); private set
    fun toggleParallelAuto() { parallelAuto = !parallelAuto; prefs.edit().putBoolean("parallelAuto", parallelAuto).apply() }

    var fastAnalysis by mutableStateOf(prefs.getBoolean("fastAnalysis", true)); private set
    fun toggleFastAnalysis() { fastAnalysis = !fastAnalysis; Engine.fastAnalysis = fastAnalysis; prefs.edit().putBoolean("fastAnalysis", fastAnalysis).apply() }

    var raceClients by mutableStateOf(prefs.getBoolean("raceClients", true)); private set
    init { Engine.raceClients = raceClients }
    fun toggleRaceClients() { raceClients = !raceClients; Engine.raceClients = raceClients; prefs.edit().putBoolean("raceClients", raceClients).apply() }
    var prefetchMobile by mutableStateOf(prefs.getBoolean("prefetchMobile", true)); private set
    fun togglePrefetchMobile() { prefetchMobile = !prefetchMobile; prefs.edit().putBoolean("prefetchMobile", prefetchMobile).apply() }

    var autoUpdateEngine by mutableStateOf(prefs.getBoolean("autoUpdateEngine", true)); private set
    fun toggleAutoUpdateEngine() {
        autoUpdateEngine = !autoUpdateEngine
        prefs.edit().putBoolean("autoUpdateEngine", autoUpdateEngine).apply()
        EngineUpdateScheduler.schedule(getApplication())
    }

    var forceIpv4 by mutableStateOf(prefs.getBoolean("forceIpv4", false)); private set
    init { Engine.ytClient = ytClient; Engine.forceIpv4 = forceIpv4 }
    fun nextYtClient() { ytClient = NetTuneLogic.nextClient(ytClient); Engine.ytClient = ytClient; prefs.edit().putString("ytClient", ytClient).apply() }
    fun toggleForceIpv4() { forceIpv4 = !forceIpv4; Engine.forceIpv4 = forceIpv4; prefs.edit().putBoolean("forceIpv4", forceIpv4).apply() }

    var requestDelay by mutableStateOf(RequestTuneLogic.delay(prefs.getInt("requestDelay", 0))); private set
    fun nextRequestDelay() { requestDelay = RequestTuneLogic.nextDelay(requestDelay); Engine.requestDelay = requestDelay; prefs.edit().putInt("requestDelay", requestDelay).apply() }

    var httpChunk by mutableStateOf(RequestTuneLogic.chunk(prefs.getString("httpChunk", "10M"))); private set
    fun nextHttpChunk() { httpChunk = RequestTuneLogic.nextChunk(httpChunk); Engine.httpChunk = httpChunk; prefs.edit().putString("httpChunk", httpChunk).apply() }

    /** بيأثّر على قراءة اللينك كمان، فبيتحط في Engine على طول. */
    var extractorRetries by mutableStateOf(RequestTuneLogic.extractorRetries(prefs.getInt("extractorRetries", RequestTuneLogic.DEFAULT_EXTRACTOR_RETRIES))); private set
    init { Engine.extractorRetries = extractorRetries }
    fun nextExtractorRetries() { extractorRetries = RequestTuneLogic.nextExtractorRetries(extractorRetries); Engine.extractorRetries = extractorRetries; prefs.edit().putInt("extractorRetries", extractorRetries).apply() }

    var gentleRetry by mutableStateOf(prefs.getBoolean("gentleRetry", false)); private set
    fun toggleGentleRetry() { gentleRetry = !gentleRetry; Engine.gentleRetry = gentleRetry; prefs.edit().putBoolean("gentleRetry", gentleRetry).apply() }

    var skipLive by mutableStateOf(prefs.getBoolean("skipLive", false)); private set
    fun toggleSkipLive() { skipLive = !skipLive; Engine.skipLive = skipLive; prefs.edit().putBoolean("skipLive", skipLive).apply() }

    var noHashtags by mutableStateOf(prefs.getBoolean("noHashtags", false)); private set
    fun toggleNoHashtags() { noHashtags = !noHashtags; prefs.edit().putBoolean("noHashtags", noHashtags).apply() }

    var underscores by mutableStateOf(prefs.getBoolean("underscores", false)); private set
    fun toggleUnderscores() { underscores = !underscores; prefs.edit().putBoolean("underscores", underscores).apply() }

    var qualityTag by mutableStateOf(prefs.getBoolean("qualityTag", false)); private set
    fun toggleQualityTag() { qualityTag = !qualityTag; prefs.edit().putBoolean("qualityTag", qualityTag).apply() }

    var nameMax by mutableStateOf(NameTweakLogic.maxLen(prefs.getInt("nameMax", 0))); private set
    fun nextNameMax() { nameMax = NameTweakLogic.nextMax(nameMax); prefs.edit().putInt("nameMax", nameMax).apply() }

    var saverHold by mutableStateOf(prefs.getBoolean("saverHold", false)); private set
    fun toggleSaverHold() { saverHold = !saverHold; prefs.edit().putBoolean("saverHold", saverHold).apply() }

    var keepFullTitle by mutableStateOf(prefs.getBoolean("keepFullTitle", false)); private set
    fun toggleKeepFullTitle() { keepFullTitle = !keepFullTitle; Engine.keepFullTitle = keepFullTitle; prefs.edit().putBoolean("keepFullTitle", keepFullTitle).apply() }

    var abortFragments by mutableStateOf(prefs.getBoolean("abortFragments", false)); private set
    fun toggleAbortFragments() { abortFragments = !abortFragments; Engine.abortFragments = abortFragments; prefs.edit().putBoolean("abortFragments", abortFragments).apply() }

    var slowSubs by mutableStateOf(prefs.getBoolean("slowSubs", false)); private set
    fun toggleSlowSubs() { slowSubs = !slowSubs; Engine.slowSubs = slowSubs; prefs.edit().putBoolean("slowSubs", slowSubs).apply() }

    var bufferSize by mutableStateOf(StabilityLogic.buffer(prefs.getString("bufferSize", null))); private set
    fun nextBufferSize() { bufferSize = StabilityLogic.nextBuffer(bufferSize); Engine.bufferSize = bufferSize; prefs.edit().putString("bufferSize", bufferSize).apply() }

    var historyCap by mutableStateOf(HistoryCapLogic.clamp(prefs.getInt("historyCap", 0))); private set
    fun nextHistoryCap() {
        historyCap = HistoryCapLogic.next(historyCap)
        prefs.edit().putInt("historyCap", historyCap).apply()
        Downloads.applyHistoryCap(historyCap)
    }

    var durationCap by mutableStateOf(DurationCapLogic.clamp(prefs.getInt("durationCap", 0))); private set
    fun nextDurationCap() { durationCap = DurationCapLogic.next(durationCap); prefs.edit().putInt("durationCap", durationCap).apply() }

    var minBattery by mutableStateOf(BatteryGuardLogic.clamp(prefs.getInt("minBattery", 0))); private set
    fun nextMinBattery() { minBattery = BatteryGuardLogic.next(minBattery); prefs.edit().putInt("minBattery", minBattery).apply() }

    var fps30 by mutableStateOf(prefs.getBoolean("fps30", false)); private set
    fun toggleFps30() { fps30 = !fps30; prefs.edit().putBoolean("fps30", fps30).apply() }

    var maxLenMin by mutableStateOf(LengthLogic.clamp(prefs.getInt("maxLenMin", 0))); private set

    /** بيغيّر حد الطول ويعيد اختيار القايمة: اللي أطول من الحد واللي عندك بالفعل بيتشالوا (اختيارك اليدوي بيتصفّر). */
    fun setMaxLen(v: Int) {
        maxLenMin = LengthLogic.clamp(v)
        prefs.edit().putInt("maxLenMin", maxLenMin).apply()
        if (isList) picked = initialPick(results.map { it.url })
    }
    fun nextMaxLen() {
        maxLenMin = LengthLogic.next(maxLenMin)
        prefs.edit().putInt("maxLenMin", maxLenMin).apply()
        if (isList) picked = initialPick(results.map { it.url })
    }

    var bitrate by mutableStateOf(BitrateLogic.clamp(prefs.getInt("bitrate", 0))); private set
    fun chooseBitrate(v: Int) { bitrate = BitrateLogic.clamp(v); prefs.edit().putInt("bitrate", bitrate).apply() }
    fun nextBitrate() { bitrate = BitrateLogic.next(bitrate); prefs.edit().putInt("bitrate", bitrate).apply() }

    var chapters by mutableStateOf(prefs.getBoolean("chapters", false)); private set
    fun toggleChapters() { chapters = !chapters; prefs.edit().putBoolean("chapters", chapters).apply() }

    var maxSize by mutableStateOf(SizeLimitLogic.clamp(prefs.getString("maxSize", null))); private set
    fun nextMaxSize() { maxSize = SizeLimitLogic.next(maxSize); prefs.edit().putString("maxSize", maxSize).apply() }

    var splitChapters by mutableStateOf(prefs.getBoolean("splitChapters", false)); private set
    fun toggleSplitChapters() { splitChapters = !splitChapters; prefs.edit().putBoolean("splitChapters", splitChapters).apply() }

    var lyrics by mutableStateOf(prefs.getBoolean("lyrics", false)); private set
    fun toggleLyrics() { lyrics = !lyrics; prefs.edit().putBoolean("lyrics", lyrics).apply() }

    var datePrefix by mutableStateOf(prefs.getBoolean("datePrefix", false)); private set
    fun toggleDatePrefix() { datePrefix = !datePrefix; prefs.edit().putBoolean("datePrefix", datePrefix).apply() }

    var dlWindow by mutableStateOf(DlWindow.fromPref(prefs.getString("dlWindow", null))); private set
    fun nextDlWindow() { dlWindow = dlWindow.next(); prefs.edit().putString("dlWindow", dlWindow.name).apply() }

    var retention by mutableStateOf(RetentionLogic.clamp(prefs.getInt("retention", 0))); private set
    fun nextRetention() {
        retention = RetentionLogic.next(retention)
        prefs.edit().putInt("retention", retention).apply()
        Downloads.applyRetention(retention)
    }

    var aria2 by mutableStateOf(prefs.getBoolean("aria2", true)); private set
    fun toggleAria2() { aria2 = !aria2; prefs.edit().putBoolean("aria2", aria2).apply() }

    /** تنضيف الملفات القديمة: مبنمسحش حاجة من غير ما المستخدم يأكّد في نافذة. */
    var fileCleanDays by mutableStateOf(FileCleanLogic.clamp(prefs.getInt("fileClean", 0))); private set
    var cleanCandidates by mutableStateOf<List<DownloadItem>>(emptyList()); private set
    var cleanDaysShown by mutableStateOf(0); private set
    init { checkFileClean() }

    fun nextFileClean() {
        fileCleanDays = FileCleanLogic.next(fileCleanDays)
        prefs.edit().putInt("fileClean", fileCleanDays).apply()
        checkFileClean()
    }

    /** manual: من زر "نضّف دلوقتي". لو التنضيف مقفول بيستخدم 30 يوم، ولو مفيش حاجة بيقول كده. */
    fun checkFileClean(manual: Boolean = false) {
        val days = if (manual && fileCleanDays == 0) 30 else fileCleanDays
        cleanDaysShown = days
        cleanCandidates = FileCleanLogic.candidates(Downloads.items.value, days, System.currentTimeMillis())
        if (manual && cleanCandidates.isEmpty()) subMsg = str(R.string.file_clean_none)
    }

    fun dismissFileClean() { cleanCandidates = emptyList() }

    fun confirmFileClean() {
        val list = cleanCandidates
        cleanCandidates = emptyList()
        var left = list.size
        var ok = 0
        list.forEach { item ->
            Downloads.removeWithFile(item.id) { deleted ->
                if (deleted) ok++
                if (--left == 0) subMsg = str(R.string.file_clean_done, ok, list.size)
            }
        }
    }

    /** تنضيف المكرّر: بيستخدم نفس نافذة التأكيد، وcleanDaysShown = 0 معناها "مكرّر" مش "قديم". */
    fun checkDuplicates() {
        cleanDaysShown = 0
        cleanCandidates = DuplicateCleanLogic.extras(Downloads.items.value)
        if (cleanCandidates.isEmpty()) subMsg = str(R.string.dup_clean_none)
    }

    var quotaGb by mutableStateOf(QuotaLogic.clamp(prefs.getInt("quotaGb", 0))); private set
    fun nextQuota() { quotaGb = QuotaLogic.next(quotaGb); prefs.edit().putInt("quotaGb", quotaGb).apply() }

    var quietWin by mutableStateOf(DlWindow.fromPref(prefs.getString("quietWin", null))); private set
    fun nextQuietWin() { quietWin = quietWin.next(); prefs.edit().putString("quietWin", quietWin.name).apply() }

    var startTab by mutableStateOf(StartTabLogic.clamp(prefs.getInt("startTab", 0))); private set
    fun nextStartTab() { startTab = StartTabLogic.next(startTab); prefs.edit().putInt("startTab", startTab).apply() }

    var byMonth by mutableStateOf(prefs.getBoolean("byMonth", false)); private set
    fun toggleByMonth() { byMonth = !byMonth; prefs.edit().putBoolean("byMonth", byMonth).apply() }

    var cleanNames by mutableStateOf(prefs.getBoolean("cleanNames", false)); private set
    fun toggleCleanNames() { cleanNames = !cleanNames; prefs.edit().putBoolean("cleanNames", cleanNames).apply() }
    var trashBin by mutableStateOf(prefs.getBoolean("trashBin", false)); private set
    fun toggleTrashBin() { trashBin = !trashBin; prefs.edit().putBoolean("trashBin", trashBin).apply() }

    var engineNightly by mutableStateOf(prefs.getBoolean("engineNightly", false)); private set
    /** بيغيّر القناة وينزّل نسختها على طول. */
    fun toggleEngineNightly() {
        if (updating) return
        engineNightly = !engineNightly
        prefs.edit().putBoolean("engineNightly", engineNightly).apply()
        updateEngine()
    }

    fun clearCache() {
        val app = getApplication<Application>()
        if (updating) return // تحديث المحرّك بينزّل في الكاش
        viewModelScope.launch {
            // كاش المتصفّح ليه API خاص (على الـ Main)
            runCatching { android.webkit.WebView(app).apply { clearCache(true); destroy() } }
            val freed = withContext(Dispatchers.IO) { Downloads.clearCache() }
            Toast.makeText(app, app.getString(R.string.cache_cleared, FormatLogic.formatSize(freed).ifEmpty { "0 B" }), Toast.LENGTH_SHORT).show()
        }
    }

    var audioLang by mutableStateOf(AudioLangLogic.clamp(prefs.getString("audioLang", null))); private set
    fun nextAudioLang() { audioLang = AudioLangLogic.next(audioLang); prefs.edit().putString("audioLang", audioLang).apply() }

    var srtFile by mutableStateOf(prefs.getBoolean("srtFile", false)); private set
    fun toggleSrtFile() { srtFile = !srtFile; prefs.edit().putBoolean("srtFile", srtFile).apply() }

    /** بيضيف القنوات من ملف. أول فحص ليها بيعلّم الموجود "اتشاف" من غير تنزيل. */
    fun importSubscriptions(uri: Uri) {
        val app = getApplication<Application>()
        val q = quality()
        val k = kind
        viewModelScope.launch {
            val channels = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r -> SubImportLogic.parse(r.readText().take(500_000)) }
                }.getOrNull()
            }.orEmpty()
            var added = 0
            for (c in channels) if (!SubscriptionStore.hasUrl(c.url)) {
                SubscriptionStore.add(Subscription(java.util.UUID.randomUUID().toString().replace("-", "").take(12), c.url, c.title, k, q))
                added++
            }
            SubscriptionScheduler.schedule(app)
            subMsg = str(R.string.subs_imported, added)
        }
    }

    var themeMode by mutableStateOf(ThemeMode.fromPref(prefs.getString("theme", null))); private set
    var desktopSite by mutableStateOf(false)
    fun setTheme(m: ThemeMode) { themeMode = m; prefs.edit().putString("theme", m.name).apply() }
    fun nextTheme() { themeMode = themeMode.next(); prefs.edit().putString("theme", themeMode.name).apply() }

    /** خلفية الثيمات الجديدة المتحركة (كُرات ضوء + جزيئات). شغّالة افتراضيًا. */
    var animatedBg by mutableStateOf(prefs.getBoolean("animatedBg", true)); private set
    fun toggleAnimatedBg() { animatedBg = !animatedBg; prefs.edit().putBoolean("animatedBg", animatedBg).apply() }

    var browserLayout by mutableStateOf(BrowserLayout.fromPref(prefs.getString("browserLayout", null))); private set
    fun nextBrowserLayout() { browserLayout = browserLayout.next(); prefs.edit().putString("browserLayout", browserLayout.name).apply() }

    var fragments by mutableStateOf(FragmentLogic.clamp(prefs.getInt("fragments", FragmentLogic.DEFAULT))); private set
    fun nextFragments() { fragments = FragmentLogic.next(fragments); prefs.edit().putInt("fragments", fragments).apply() }

    fun toggleSubtitles() { subtitles = !subtitles; prefs.edit().putBoolean("subtitles", subtitles).apply() }

    // ---------- الصيغ المتقدّمة والبث المباشر ----------
    var formats by mutableStateOf<List<FormatOption>?>(null); private set
    var formatsBusy by mutableStateOf(false); private set
    var formatsError by mutableStateOf<String?>(null); private set
    var chosenFormat by mutableStateOf<FormatOption?>(null); private set
    var isLiveNow by mutableStateOf(false); private set
    var liveFromStart by mutableStateOf(false); private set
    private var formatsJob: Job? = null

    private fun resetAdvanced() {
        formatsJob?.cancel()
        formats = null; formatsBusy = false; formatsError = null; chosenFormat = null; isLiveNow = false; liveFromStart = false
    }

    /** بيجيب كل الصيغ المتاحة للينك الحالي (طلب شبكة تاني، فبيتعمل لما تطلبه بس). */
    fun loadFormats() {
        val u = fetchedUrl ?: return
        if (formatsBusy) return
        formatsBusy = true; formatsError = null
        val dur = info?.durationSec ?: 0
        formatsJob = viewModelScope.launch {
            try {
                val d = Engine.details(u, dur)
                formats = d.formats
                isLiveNow = d.live
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                formatsError = FormatLogic.cleanError(e.message)
            } finally {
                formatsBusy = false
            }
        }
    }

    fun chooseFormat(f: FormatOption?) { chosenFormat = f }
    fun toggleLiveFromStart() { liveFromStart = !liveFromStart }

    /** من الويدجت / Quick Settings / اختصار الأيقونة: اللينك اللي في الحافظة يتحلّل ويتحمّل بآخر صيغة. false لو مفيش لينك. */
    fun quickFromClipboard(text: String?): Boolean {
        val u = LinkLogic.extractUrl(text) ?: return false
        url = if (LinkLogic.extractUrls(text).size > 1) text!!.trim() else u
        fetch(autoStart = true)
        return true
    }

    fun alreadyHave(): Boolean {
        val u = fetchedUrl ?: return false
        val section = ClipLogic.section(clipFrom, clipTo, info?.durationSec ?: 0) ?: return false
        val quality = if (kind == Kind.AUDIO) audioFormat else videoHeight.toString()
        return Downloads.findSame(u, kind, quality, section) != null
    }

    // المتصفّح المدمج: بنحتفظ بحالته عشان ما يرجعش للبداية لما نبدّل التبويبات
    var browserState: android.os.Bundle? = null
    var browserUrl: String? = null
    /** صفحة البداية بتاعة المتصفّح مفتوحة؟ null = لسه المتصفّح متفتحش. */
    var browserStart: Boolean? = null
    /** تبويبات المتصفّح المتعددة والوضع الخاص. */
    val browserTabs = BrowserTabsModel()

    /** من المتصفّح → تبويب التحميل: نحط اللينك ونبدأ التحليل على طول. */
    fun downloadFromBrowser(u: String) {
        url = u
        fetch()
    }

    /** تحميل تلقائي (من إعداد المتصفّح): بيبدأ لوحده وبيفضل المستخدم في الصفحة، وبيطلعله تنبيه. */
    fun autoDownloadFromBrowser(u: String) {
        url = u
        fetch(autoStart = true, quiet = true)
        subMsg = str(R.string.browser_auto_started)
    }

    /** بتبقى true بعد تحميل فوري عشان الواجهة تفتح تبويب التحميلات. */
    var showDownloads by mutableStateOf(false)

    /** المستخدم ضغط "نزّل أول ما يجهز" قبل ما التحليل يخلص: التحميل بيبدأ أول ما العنوان يوصل. */
    var startWhenReady by mutableStateOf(false); private set
    /** بتبقى true بعد ما التحميل المؤجّل بدأ فعلًا (شاشة الشير بتقفل نفسها). */
    var autoStarted by mutableStateOf(false); private set

    /** لينك واحد عادي (مش قايمة ولا قناة ولا كذا لينك): نقدر نختار النوع والجودة قبل ما التحليل يخلص. */
    fun canPreChoose(): Boolean {
        val u = LinkLogic.extractUrl(url) ?: return false
        return LinkLogic.extractUrls(url).size <= 1 && "/playlist?" !in u && "/sets/" !in u &&
            !("list=" in u && "v=" !in u) && !SubscriptionLogic.isChannel(u)
    }

    /** لو التحليل لسه شغّال بيجدول التحميل (والضغطة التانية بتلغيه)، ولو خلص بيبدأ على طول. */
    fun downloadWhenReady(): Boolean {
        if (info != null) return startDownload()
        if (fetching) startWhenReady = !startWhenReady
        return false
    }

    /** التحميل المؤجّل متعملش لأن النسخة دي موجودة (الضغط تاني بينزّلها). */
    var pendingWasDuplicate by mutableStateOf(false); private set

    /** زراير الشير السريعة: MP3 أو أفضل فيديو. بيرجّع true لو التحميل بدأ دلوقتي؛ غير كده بيتجدول (ونفس الزرار تاني بيلغيه). */
    fun quickDownload(k: Kind): Boolean {
        val cancel = startWhenReady && kind == k
        kind = k
        pendingWasDuplicate = false
        if (k == Kind.AUDIO) audioFormat = "mp3" else videoHeight = 0
        if (info != null) return startDownload()
        startWhenReady = fetching && !cancel
        return false
    }

    private fun runPendingStart() {
        if (!startWhenReady || info == null || fetchedUrl == null) return
        startWhenReady = false
        pendingWasDuplicate = alreadyHave()
        if (!pendingWasDuplicate && startDownload()) {
            autoStarted = true
            showDownloads = true
        }
    }

    fun toggleSkipSponsors() { skipSponsors = !skipSponsors; prefs.edit().putBoolean("skipSponsors", skipSponsors).apply() }
    fun toggleQuickShare() { quickShare = !quickShare; prefs.edit().putBoolean("quickShare", quickShare).apply() }

    private fun quality(): String {
        prefs.edit().putString("kind", kind.name).putString("audioFormat", audioFormat).putInt("videoHeight", videoHeight).apply()
        return if (kind == Kind.AUDIO) audioFormat else videoHeight.toString()
    }

    private fun resetClip() { customName = ""; clipFrom = ""; clipTo = ""; metaTitle = ""; metaArtist = ""; cover = null; sizes = emptyMap(); resetAdvanced() }

    init {
        if (autoResume) Downloads.resumeInterrupted()
        // تحديث المحرّك مرة في اليوم، في صمت (ومش وقت تحميل شغّال)
        viewModelScope.launch {
            if (System.currentTimeMillis() - prefs.getLong("updatedAt", 0) < 86_400_000) return@launch
            try {
                Engine.awaitReady()
                if (updating || Downloads.items.value.any { it.status.active }) return@launch
                updating = true
                try {
                    Engine.update(getApplication())
                    prefs.edit().putLong("updatedAt", System.currentTimeMillis()).apply()
                } finally { updating = false }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // مفيش نت: هنجرّب المرة الجاية
            }
        }
    }

    fun onClipboard(text: String?) {
        val u = LinkLogic.extractUrl(text) ?: return
        if (u == prefs.getString("clip", null) || url.isNotBlank() || info != null || fetching) return
        prefs.edit().putString("clip", u).apply()
        results = emptyList()
        url = u
        viewModelScope.launch { Prefetch.run(getApplication<Application>(), u) }
    }

    var isList by mutableStateOf(false); private set
    /** الباقي من القايمة لسه بيتقرا في الخلفية (الدفعة الأولى معروضة). */
    var listLoadingMore by mutableStateOf(false); private set
    private var moreJob: kotlinx.coroutines.Job? = null
    var picked by mutableStateOf(setOf<String>()); private set
    var wifiOnly by mutableStateOf(prefs.getBoolean("wifi", false)); private set
    var limit by mutableStateOf(SpeedLogic.clamp(prefs.getString("limit", null))); private set

    fun toggle(u: String) { picked = if (u in picked) picked - u else picked + u }
    private fun peekQuality() = if (kind == Kind.AUDIO) audioFormat else videoHeight.toString()

    /** عندك الحاجة دي بالفعل (بالنوع والجودة المختارين دلوقتي)؟ بتتحدّث لو غيّرت صوت/فيديو. */
    fun hasAlready(u: String): Boolean = Downloads.findSame(u, kind, peekQuality(), "") != null

    /** اللي اتنزّل قبل كده بيتشال من الاختيار الافتراضي. */
    private fun initialPick(urls: List<String>): Set<String> =
        urls.filterNot { hasAlready(it) || LengthLogic.exceeds(durationOf(it), maxLenMin) }.toSet()

    private fun durationOf(u: String): Int = results.firstOrNull { it.url == u }?.info?.durationSec ?: 0

    /** مجموع مدد اللي مختارهم. */
    val pickedDurationSec: Int get() = DurationLogic.total(results.filter { it.url in picked }.map { it.info.durationSec })

    fun selectAll() { picked = results.map { it.url }.toSet() }
    fun selectNone() { picked = emptySet() }
    fun invertPick() { picked = PickRangeLogic.invert(results.map { it.url }, picked) }
    /** [add] = true بيزوّد المدى على اللي مختاره، false بيشيل المدى منه. */
    fun selectRange(from: Int, to: Int, add: Boolean) {
        val hits = PickRangeLogic.range(results.map { it.url }, from, to)
        picked = if (add) picked + hits else picked - hits
    }

    /** شاشة اختيار القايمة (صور وأسماء وتحديد متعدد): بتفتح لوحدها أول ما قايمة تتحمّل. */
    var pickerOpen by mutableStateOf(false); private set
    fun openPicker() { if (isList) pickerOpen = true }
    fun closePicker() { pickerOpen = false }
    fun selectFirst(n: Int) { picked = PickFirstLogic.first(results.map { it.url }, n) }

    var numberList by mutableStateOf(prefs.getBoolean("numberList", true)); private set
    var listFolder by mutableStateOf(prefs.getBoolean("listFolder", true)); private set
    fun toggleNumberList() { numberList = !numberList; prefs.edit().putBoolean("numberList", numberList).apply() }
    fun toggleListFolder() { listFolder = !listFolder; prefs.edit().putBoolean("listFolder", listFolder).apply() }
    var byChannel by mutableStateOf(prefs.getBoolean("byChannel", false)); private set
    fun toggleByChannel() { byChannel = !byChannel; prefs.edit().putBoolean("byChannel", byChannel).apply() }

    private val cookiesFile get() = java.io.File(getApplication<Application>().filesDir, "cookies.txt")
    var hasCookies by mutableStateOf(cookiesFile.isFile); private set

    /** بيقرا الملف اللي المستخدم اختاره ويحفظه لو بصيغة Netscape. بيرجّع true لو اتحفظ. */
    fun importCookies(uri: android.net.Uri): Boolean = try {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        if (text != null && CookieLogic.looksValid(text)) { cookiesFile.writeText(text); hasCookies = true; true } else false
    } catch (_: Exception) { false }

    fun clearCookies() { cookiesFile.delete(); hasCookies = false }

    var parallel by mutableStateOf(ParallelLogic.clamp(prefs.getInt("parallel", ParallelLogic.DEFAULT))); private set
    fun nextParallel() { setParallel(ParallelLogic.next(parallel)) }
    /** الجدولة بتقرا القيمة من الإعدادات كل 400ms، فالتغيير بيسري على طول (حتى والتحميلات شغّالة). */
    @JvmName("updateParallel")
    fun setParallel(n: Int) { parallel = ParallelLogic.clamp(n); prefs.edit().putInt("parallel", parallel).apply() }

    fun toggleWifi() { wifiOnly = !wifiOnly; prefs.edit().putBoolean("wifi", wifiOnly).apply() }
    fun nextLimit() {
        limit = SpeedLogic.next(limit)
        prefs.edit().apply { if (limit == null) remove("limit") else putString("limit", limit) }.apply()
    }

    var mobileLimit by mutableStateOf(SpeedLogic.clampMobile(prefs.getString("mobileLimit", null))); private set
    fun nextMobileLimit() {
        mobileLimit = SpeedLogic.nextMobile(mobileLimit)
        prefs.edit().apply { if (mobileLimit == null) remove("mobileLimit") else putString("mobileLimit", mobileLimit) }.apply()
    }

    fun downloadPicked() {
        val quality = quality()
        val total = results.size
        // الترقيم بمكان العنصر في القايمة الأصلية، فلو اخترت جزء الأرقام بتفضل زي القايمة
        results.forEachIndexed { n, r ->
            if (r.url !in picked) return@forEachIndexed
            Downloads.enqueue(
                r.url, r.info, kind, quality, skipSponsors = skipSponsors, subtitles = subtitles, subLangs = subLangs, normalize = normalize, bitrate = bitrate, chapters = chapters, fps30 = fps30, splitChapters = splitChapters, lyrics = lyrics,
                playlist = if (listFolder && !isBatch) playlistTitle else null,
                index = if (numberList && !isBatch) n + 1 else 0, total = total,
            )
        }
        results = emptyList(); playlistTitle = null; isBatch = false; isList = false; pickerOpen = false; url = ""
    }

    fun pick(r: SearchResult) { resetClip(); info = r.info; fetchedUrl = r.url; error = null }
    fun backToResults() { info = null }

    private var fetchJob: Job? = null
    private var fetchSeq = 0
    private var fetchedUrl: String? = null

    private fun str(id: Int, vararg a: Any) = getApplication<Application>().getString(id, *a)

    /** لينك جاي من "مشاركة": بنحطه ونحلّله على طول. */
    fun onSharedText(text: String?) {
        val u = LinkLogic.extractUrl(text) ?: return
        url = if (LinkLogic.extractUrls(text).size > 1) text!!.trim() else u
        fetch(autoStart = quickShare)
    }

    /** ملف txt فيه لينكات (أول 500 سطر): بيتعرضوا للاختيار من غير تحميل تلقائي. */
    fun importLinks(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()
                        ?.useLines { it.take(500).joinToString("\n") }
                }.getOrNull()
            }
            if (text == null || LinkLogic.extractUrl(text) == null) {
                Toast.makeText(getApplication(), R.string.invalid_link, Toast.LENGTH_SHORT).show()
            } else {
                url = text.trim()
                fetch()
            }
        }
    }

    /** تحميل تلقائي من المتصفّح: منفتحش تبويب التحميلات ومنقاطعش المستخدم. */
    private var quietNow = false

    fun fetch(autoStart: Boolean = false, quiet: Boolean = false) {
        quietNow = quiet
        val u = LinkLogic.extractUrl(url)
        val q = url.trim()
        if (u == null && q.isEmpty()) return
        val urls = LinkLogic.extractUrls(url)
        if (urls.size <= 1) url = u ?: q
        rememberRecent(if (urls.size > 1) urls.first() + " …" else (u ?: q))
        results = emptyList()
        isBatch = false
        playlistTitle = null
        playlistOffer = null
        isList = false
        pickerOpen = false
        error = null
        info = null
        resetClip()
        startWhenReady = false
        pendingWasDuplicate = false
        autoStarted = false
        fetching = true
        timing = null
        val started = android.os.SystemClock.elapsedRealtime()
        fun secs() = "%.1fs".format(java.util.Locale.US, (android.os.SystemClock.elapsedRealtime() - started) / 1000.0)
        val my = ++fetchSeq
        val app = getApplication<Application>()
        var perfPending = false
        var perfCold = false
        var previewMs = -1L
        fetchJob?.cancel()
        moreJob?.cancel()
        listLoadingMore = false
        fetchJob = viewModelScope.launch {
            try {
                if (urls.size > 1) {
                    // كذا لينك مع بعض: بنقراهم اتنين اتنين عن طريق probe (فيها الكاش والمشاركة مع التحليل المسبق،
                    // وبتحفظ التحليل فالتحميل بعدها يبدأ منه). ولو واحد فشل بيفضل في القايمة بعنوانه. الترتيب ثابت.
                    val read = arrayOfNulls<MediaInfo>(urls.size)
                    val gate = kotlinx.coroutines.sync.Semaphore(BatchReadLogic.PARALLEL)
                    kotlinx.coroutines.coroutineScope {
                        urls.forEachIndexed { n, x ->
                            launch {
                                gate.acquire()
                                try {
                                    read[n] = try { Engine.probe(x).info } catch (e: CancellationException) { throw e } catch (_: Exception) { MediaInfo(x, null, null, 0) }
                                    results = urls.indices.mapNotNull { k -> read[k]?.let { SearchResult(urls[k], it) } }
                                } finally { gate.release() }
                            }
                        }
                    }
                    picked = initialPick(urls)
                    isBatch = true
                    isList = true
                    pickerOpen = true
                } else if (u != null && ("/playlist?" in u || "/sets/" in u || ("list=" in u && "v=" !in u) || SubscriptionLogic.isChannel(u))) {
                    // أول دفعة بس (بتخلّص بعد أول صفحة) تتعرض فورًا، والباقي بيتكمّل في الخلفية
                    val feed = SubscriptionLogic.feedUrl(u)
                    val r = Engine.flat(feed, PlaylistBatchLogic.FIRST)
                    results = r.items
                    playlistTitle = r.title
                    picked = initialPick(results.map { it.url })
                    isList = true
                    pickerOpen = true
                    if (PlaylistBatchLogic.needsMore(r.items.size)) loadRestOfList(feed, my)
                } else if (u != null) {
                    playlistOffer = PlaylistLogic.listUrl(u)
                    // yt-dlp بياخد ثواني: بنعرض العنوان والصورة الأول وزرار التحميل يشتغل على طول
                    val quick = QuickPreviewLogic.endpoint(u)?.takeIf { Engine.proxy == null }
                    val key = VideoKeyLogic.key(u)
                    NetWarm.dns(u)
                    perfPending = true
                    perfCold = Engine.state.value == Engine.State.LOADING
                    launch {
                        // معاينة محفوظة من قبل (لنفس الفيديو من أي شكل لينك) بتظهر فورًا من غير نت
                        val hit = withContext(Dispatchers.IO) { PreviewCache.load(app, key) }
                        // مواقع من غير معاينة جاهزة: نقرا og:title وog:image من أول الصفحة (مهلة ثانيتين)
                        val og = hit == null && quick == null && Engine.proxy == null && OgPreviewLogic.eligible(u)
                        if (hit == null && quick == null && !og) return@launch
                        val result = if (hit != null) Result.success(hit) else (if (quick != null) quickPreview(quick) else ogPreview(u)).also { r ->
                            // معاينة og مبتتحفظش: ممكن تبقى عنوان عام، والتحليل الحقيقي هو اللي بيتحفظ
                            if (!og) r.getOrNull()?.let { withContext(Dispatchers.IO) { PreviewCache.save(app, key, it) } }
                        }
                        if (my != fetchSeq) return@launch
                        previewMs = android.os.SystemClock.elapsedRealtime() - started
                        val note = "preview ${secs()} " + (if (hit != null) "cache" else (result.exceptionOrNull()?.javaClass?.simpleName ?: "✓"))
                        timing = listOfNotNull(timing, note).joinToString(" · ")
                        val preview = result.getOrNull() ?: return@launch
                        if (my != fetchSeq || !fetching || info != null) return@launch
                        info = preview
                        // معاينة og ممكن تبقى عنوان عام للموقع: نستنّى التحليل الحقيقي قبل ما نسمح بالتحميل منها
                        if (og) return@launch
                        fetchedUrl = u
                        if (autoStart && !liveFromStart && !alreadyHave() && startDownload()) { if (!quietNow) showDownloads = true }
                        else runPendingStart()
                    }
                    val p = Engine.probe(u)
                    val analysisMs = android.os.SystemClock.elapsedRealtime() - started
                    timing = listOfNotNull(timing, "analysis ${secs()}" + p.source.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()).joinToString(" · ")
                    if (perfPending) {
                        perfPending = false
                        val host = runCatching { java.net.URI(u).host }.getOrNull() ?: "?"
                        PerfLog.add(app, PerfEntry(System.currentTimeMillis(), host, previewMs, analysisMs, p.source, perfCold, true, stages = p.stages))
                    }
                    if (!p.live && p.formats.isNotEmpty()) withContext(Dispatchers.IO) { PreviewCache.save(app, VideoKeyLogic.key(u), p.info) }
                    info = p.info
                    sizes = p.sizes
                    formats = p.formats
                    isLiveNow = p.live
                    fetchedUrl = u
                    // قوايم التشغيل عمرها ما بتنزل لوحدها: الفرع اللي فوق بيعرضها للاختيار
                    // لو عنده النسخة دي بالفعل بنعرضها بالتنبيه بدل ما ننزّلها تاني
                    if (autoStart && !alreadyHave() && startDownload()) { if (!quietNow) showDownloads = true }
                    else runPendingStart()
                } else results = Engine.flat(searchSource.query(q)).items
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = FormatLogic.cleanError(e.message)
                startWhenReady = false
                if (perfPending) {
                    perfPending = false
                    val host = runCatching { java.net.URI(LinkLogic.extractUrl(url) ?: "").host }.getOrNull() ?: "?"
                    PerfLog.add(app, PerfEntry(System.currentTimeMillis(), host, previewMs, android.os.SystemClock.elapsedRealtime() - started, "", perfCold, false, (error ?: "").take(60)))
                }
            } finally {
                if (my == fetchSeq) fetching = false
            }
        }
    }

    /** باقي القايمة (لحد PlaylistLogic.MAX) في الخلفية. لو فشل أو اتلغى بنكمّل بالدفعة الأولى زي ما هي. */
    private fun loadRestOfList(feed: String, seq: Int) {
        listLoadingMore = true
        moreJob = viewModelScope.launch {
            try {
                val full = Engine.flat(feed, PlaylistLogic.MAX)
                if (seq != fetchSeq || !isList) return@launch
                val shown = results.map { it.url }
                if (full.items.size <= shown.size) return@launch
                results = full.items
                if (playlistTitle == null) playlistTitle = full.title
                picked = PlaylistBatchLogic.mergePicked(shown, full.items.map { it.url }, picked) { initialPick(listOf(it)).isNotEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // الدفعة الأولى كفاية
            } finally {
                if (seq == fetchSeq) listLoadingMore = false
            }
        }
    }

    var extraBusy by mutableStateOf(false); private set

    private fun saveExtra(block: suspend (Application, String) -> Boolean) {
        val i = info ?: return
        if (extraBusy) return
        extraBusy = true
        val app = getApplication<Application>()
        val base = FormatLogic.safeFileName(customName.ifBlank { i.title })
        viewModelScope.launch {
            val ok = try { block(app, base) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            extraBusy = false
            Toast.makeText(app, if (ok) R.string.saved_ok else R.string.save_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** الصورة المصغرة لوحدها → Pictures/<المجلد الأساسي>. */
    fun saveThumbnail() {
        val link = info?.thumbnail ?: return
        saveExtra { app, base ->
            withContext(Dispatchers.IO) {
                val c = java.net.URL(link).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 15_000; c.readTimeout = 15_000
                try {
                    if (c.responseCode !in 200..299) return@withContext false
                    val mime = c.contentType?.substringBefore(';')?.trim()?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                    val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
                    val bytes = c.inputStream.use { it.readBytes() }
                    MediaSaver.saveSmall(app, bytes, true, rootFolder, "$base.$ext", mime) != null
                } finally { c.disconnect() }
            }
        }
    }

    /** الوصف كملف نصي → Documents/<المجلد الأساسي>/Descriptions. */
    fun saveDescription() {
        val u = fetchedUrl ?: return
        saveExtra { app, base ->
            val text = Engine.description(u)
            text.isNotBlank() && withContext(Dispatchers.IO) {
                MediaSaver.saveSmall(app, "$text\n\n$u\n".toByteArray(), false, "$rootFolder/Descriptions", "$base.txt", "text/plain") != null
            }
        }
    }

    var autoBackup by mutableStateOf(prefs.getBoolean("autoBackup", false)); private set
    fun toggleAutoBackup() {
        autoBackup = !autoBackup
        prefs.edit().putBoolean("autoBackup", autoBackup).apply()
        if (autoBackup) {
            val app = getApplication<Application>()
            viewModelScope.launch(Dispatchers.IO) { AutoBackup.run(app, force = true) }
        }
    }

    private suspend fun ogPreview(u: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 2000
            c.readTimeout = 2000
            c.setRequestProperty("User-Agent", OgPreviewLogic.UA)
            try {
                if (c.responseCode !in 200..299) throw java.io.IOException("http " + c.responseCode)
                requireNotNull(OgPreviewLogic.parse(OgPreviewLogic.readHead(c.inputStream)))
            } finally { c.disconnect() }
        }
    }

    private suspend fun quickPreview(endpoint: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val c = java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 4000
            c.readTimeout = 4000
            try { requireNotNull(QuickPreviewLogic.parse(c.inputStream.bufferedReader().use { it.readText() })) } finally { c.disconnect() }
        }
    }

    fun startDownload(): Boolean {
        val i = info ?: return false
        val u = fetchedUrl ?: return false
        val section = ClipLogic.section(clipFrom, clipTo, i.durationSec) ?: return false
        val custom = chosenFormat
        val k = custom?.let { FormatPickLogic.kindOf(it) } ?: kind
        // الصيغة اليدوية بتحل محل اختيار الجودة: السجل بيتكتب بجودتها الفعلية
        val q = custom?.let { FormatPickLogic.qualityOf(it, audioFormat) } ?: quality()
        val sponsors = skipSponsors && section.isEmpty()
        val split = splitChapters && SplitLogic.allowed(section)
        val fileName = customName.ifBlank { metaTitle }.trim()
        val named = if (fileName.isEmpty()) i else i.copy(title = fileName)
        Downloads.enqueue(u, named, k, q, section, sponsors, subtitles, subLangs = subLangs, normalize = normalize,
            bitrate = bitrate, chapters = chapters && section.isEmpty(), fps30 = fps30,
            splitChapters = split, lyrics = lyrics && LyricsLogic.allowed(k, section, sponsors, split),
            formatId = custom?.let { FormatPickLogic.selector(it) }, liveStart = liveFromStart && isLiveNow,
            metaTitle = metaTitle.trim().ifEmpty { null }, metaArtist = metaArtist.trim().ifEmpty { null },
            cover = cover?.takeIf { k == Kind.AUDIO && q == "mp3" })
        // لو التحليل لسه شغّال (ضغط من المعاينة السريعة) منخلّيهوش يرجّع الكارت تاني
        if (fetching) { fetchSeq++; fetchJob?.cancel(); fetching = false }
        resetClip()
        info = null
        url = ""
        return true
    }

    /** صورة الغلاف: بنصغّرها ونحفظها JPEG في مساحة التطبيق. */
    fun pickCover(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    fun open() = app.contentResolver.openInputStream(uri)!!
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    open().use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = 1
                        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1600) inSampleSize *= 2
                    }
                    val bmp = open().use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }!!
                    val dir = java.io.File(app.filesDir, "covers").apply { mkdirs() }
                    // الأغلفة القديمة (أكتر من أسبوع) بتتمسح
                    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 7 * 86_400_000L }?.forEach { it.delete() }
                    val f = java.io.File(dir, java.util.UUID.randomUUID().toString() + ".jpg")
                    f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                    f.absolutePath
                }.getOrNull()
            }
            if (path == null) Toast.makeText(app, R.string.save_failed, Toast.LENGTH_SHORT).show() else cover = path
        }
    }

    /** ملف صوت/فيديو من الموبايل → MP3 أو M4A في الطابور. بننسخه الأول لأن yt-dlp مبيقراش content://. */
    fun convertFile(uri: Uri, quality: String = "mp3") {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val name = app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "audio"
                    val ext = name.substringAfterLast('.', "mp4").lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "mp4" }
                    val dir = java.io.File(app.filesDir, Downloads.CONVERT_DIR).apply { mkdirs() }
                    val f = java.io.File(dir, java.util.UUID.randomUUID().toString() + "." + ext)
                    app.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
                    name.substringBeforeLast('.') to f
                }.getOrNull()
            }
            if (copied == null) Toast.makeText(app, R.string.save_failed, Toast.LENGTH_SHORT).show()
            else {
                val (title, file) = copied
                Downloads.enqueue(Uri.fromFile(file).toString(), MediaInfo(title, null, null, 0), Kind.AUDIO, if (quality == "m4a") "m4a" else "mp3", metaTitle = title)
                showDownloads = true
            }
        }
    }

    fun updateEngine() {
        if (updating) return
        updating = true
        updateMsg = str(R.string.engine_updating)
        viewModelScope.launch {
            updateMsg = try {
                str(R.string.engine_updated, Engine.update(getApplication()))
            } catch (e: Exception) {
                str(R.string.engine_update_failed, FormatLogic.cleanError(e.message))
            }
            updating = false
        }
    }

    // ---------- الاشتراكات ----------
    var subBusy by mutableStateOf(false); private set
    /** رسالة قصيرة للواجهة (Toast) بعد اشتراك أو فحص. الواجهة بتفضّيها بعد العرض. */
    var subMsg by mutableStateOf<String?>(null)
    var subHours by mutableStateOf(SubscriptionLogic.clampHours(prefs.getInt("subHours", SubscriptionLogic.DEFAULT_HOURS))); private set

    fun nextSubHours() {
        subHours = SubscriptionLogic.nextHours(subHours)
        prefs.edit().putInt("subHours", subHours).apply()
        SubscriptionScheduler.schedule(getApplication())
    }

    fun setSubEnabled(id: String, on: Boolean) { SubscriptionStore.setEnabled(id, on); SubscriptionScheduler.schedule(getApplication()) }
    fun removeSub(id: String) { SubscriptionStore.remove(id); SubscriptionScheduler.schedule(getApplication()) }

    /** اشتراك جديد: الموجود دلوقتي في القناة بيتعلّم "اتشاف"، فبننزّل اللي هيترفع بعد كده بس. */
    fun subscribe(u: String) {
        if (subBusy || !SubscriptionLogic.isSubscribable(u)) return
        if (SubscriptionStore.hasUrl(u)) { subMsg = str(R.string.sub_exists); return }
        subBusy = true
        val q = quality()
        val k = kind
        viewModelScope.launch {
            subMsg = try {
                val flat = Engine.flat(SubscriptionLogic.feedUrl(u), end = 30)
                val title = SubscriptionLogic.cleanTitle(flat.title, u)
                SubscriptionStore.add(Subscription(
                    id = java.util.UUID.randomUUID().toString().replace("-", "").take(12),
                    url = u.trim(), title = title, kind = k, quality = q,
                    lastCheck = System.currentTimeMillis(),
                    seen = SubscriptionLogic.mergeSeen(emptyList(), flat.items.map { it.url }),
                ))
                SubscriptionScheduler.schedule(getApplication())
                str(R.string.sub_added, title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                str(R.string.sub_failed, FormatLogic.cleanError(e.message))
            } finally {
                subBusy = false
            }
        }
    }

    fun checkSubscriptionsNow() {
        if (subBusy) return
        val subs = SubscriptionStore.items.value.filter { it.enabled }
        if (subs.isEmpty()) return
        subBusy = true
        viewModelScope.launch {
            var queued = 0
            subMsg = try {
                Engine.awaitReady()
                for (s in subs) queued += runCatching { SubscriptionChecker.check(getApplication(), s) }.getOrElse { if (it is CancellationException) throw it else 0 }
                str(R.string.sub_check_result, queued)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                str(R.string.sub_failed, FormatLogic.cleanError(e.message))
            } finally {
                subBusy = false
            }
            if (queued > 0) showDownloads = true
        }
    }

    // ---------- قفل التطبيق ----------
    var lockEnabled by mutableStateOf(prefs.getBoolean("lockEnabled", false) && prefs.getString("pinHash", null) != null); private set
    var biometricOn by mutableStateOf(prefs.getBoolean("biometric", false)); private set
    /** بيبدأ مقفول لو القفل شغّال (فتح التطبيق من الصفر). */
    var locked by mutableStateOf(lockEnabled); private set
    private var backgroundAt = 0L

    fun setPin(pin: String): Boolean {
        if (!LockLogic.validPin(pin)) return false
        val salt = LockLogic.newSalt()
        val v2 = LockLogic.hashV2(salt, pin, PinVault::mac)
        prefs.edit().putString("pinSalt", salt).putString("pinHash", v2 ?: LockLogic.hash(salt, pin))
            .putBoolean("pinV2", v2 != null)
            .putBoolean("lockEnabled", true).putInt("lockFails", 0).putLong("lockUntil", 0L).apply()
        lockEnabled = true
        return true
    }

    /** بيقفل الـ PIN والبصمة. محتاج الـ PIN الصح (وبيعدّ المحاولات الغلط زي شاشة القفل). */
    fun disableLock(pin: String): Boolean {
        if (!verifyPin(pin)) return false
        prefs.edit().remove("pinSalt").remove("pinHash").remove("pinV2").putBoolean("lockEnabled", false).putBoolean("biometric", false)
            .putInt("lockFails", 0).putLong("lockUntil", 0L).apply()
        PinVault.deleteKey()
        lockEnabled = false; biometricOn = false; locked = false
        return true
    }

    fun toggleBiometric() {
        if (!lockEnabled) return
        biometricOn = !biometricOn
        prefs.edit().putBoolean("biometric", biometricOn).apply()
    }

    private fun verifyPin(pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (prefs.getLong("lockUntil", 0L) > now) return false
        val salt = prefs.getString("pinSalt", null)
        val stored = prefs.getString("pinHash", null)
        val v2 = prefs.getBoolean("pinV2", false)
        val ok = if (v2) LockLogic.verifyV2(salt, stored, pin, PinVault::mac) else LockLogic.verify(salt, stored, pin)
        if (ok) {
            val e = prefs.edit().putInt("lockFails", 0).putLong("lockUntil", 0L)
            // ترحيل تلقائي: PIN متخزّن بالطريقة القديمة بيتحوّل لـ Keystore أول مرة يتفتح بيها صح
            if (!v2 && salt != null) LockLogic.hashV2(salt, pin, PinVault::mac)?.let { e.putString("pinHash", it).putBoolean("pinV2", true) }
            e.apply()
            return true
        }
        val fails = prefs.getInt("lockFails", 0) + 1
        val wait = LockLogic.lockoutMs(fails)
        prefs.edit().putInt("lockFails", fails).putLong("lockUntil", if (wait > 0) now + wait else 0L).apply()
        return false
    }

    fun tryUnlock(pin: String): Boolean {
        if (!verifyPin(pin)) return false
        locked = false
        return true
    }

    fun unlockWithBiometric() {
        prefs.edit().putInt("lockFails", 0).putLong("lockUntil", 0L).apply()
        locked = false
    }

    /** ثواني الانتظار المتبقية بعد محاولات غلط كتير (0 = مفيش انتظار). */
    fun lockoutSeconds(): Int {
        val ms = prefs.getLong("lockUntil", 0L) - System.currentTimeMillis()
        return if (ms <= 0) 0 else ((ms + 999) / 1000).toInt()
    }

    /** تحقق من الـ PIN (لقفل سجل المتصفّح). بيعدّ المحاولات الغلط زي شاشة القفل. */
    fun checkPin(pin: String): Boolean = verifyPin(pin)

    fun onBackground() { backgroundAt = System.currentTimeMillis(); browserTabs.historyUnlocked = false }
    fun onForeground() {
        if (LockLogic.shouldLock(lockEnabled, backgroundAt, System.currentTimeMillis())) locked = true
        backgroundAt = 0L
    }

    // ---------- النسخ الاحتياطي ----------
    fun exportBackup(uri: android.net.Uri): Boolean = BackupManager.export(getApplication(), uri)
    fun restoreBackup(uri: android.net.Uri): Int = BackupManager.restore(getApplication(), uri)
}
