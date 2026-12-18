package com.projectzest.downloader

/**
 * إعدادات yt-dlp لتحميلة واحدة. ثابتة (immutable): كل تحميل بياخد لقطة منها ويكمّل بيها لحد آخره،
 * فتحميلتين شغّالين مع بعض (مثلًا تحويل ملف محلي من غير حد حجم + تحميل عادي بحد حجم) مبيدوسوش على إعدادات بعض.
 * الـ Engine بيحتفظ بنسخة عامة (Engine.config) للتحليل والمعاينة، والتحميل بيعمل منها copy(...) بقيم الإعدادات الحالية.
 */
data class EngineConfig(
    val fragments: Int = FragmentLogic.DEFAULT,
    val maxFilesize: String? = null,
    val proxy: String? = null,
    val audioLang: String = "",
    val srtFile: Boolean = false,
    val videoCodec: String = VideoCodecLogic.DEFAULT,
    val maxDurationMin: Int = 0,
    val minDurationSec: Int = 0,
    val videoCover: Boolean = false,
    val geoCountry: String = "",
    val netTimeout: Int = 30,
    val netRetries: Int = 5,
    val ytClient: String = "",
    val forceIpv4: Boolean = false,
    val throttleFix: Boolean = false,
    val requestDelay: Int = 0,
    val httpChunk: String = "",
    val extractorRetries: Int = RequestTuneLogic.DEFAULT_EXTRACTOR_RETRIES,
    val gentleRetry: Boolean = false,
    val skipLive: Boolean = false,
    val keepFullTitle: Boolean = false,
    val abortFragments: Boolean = false,
    val slowSubs: Boolean = false,
    val bufferSize: String = "",
    val fastAnalysis: Boolean = false,
    val raceClients: Boolean = true,
    val aria2: Boolean = false,
    /** غلاف الـ MP3 بننزّله بنفسنا (jpg) بدل تحويل yt-dlp. */
    val fastCover: Boolean = true,
)
