package com.projectzest.downloader

import org.json.JSONObject

enum class Status {
    QUEUED, DOWNLOADING, PROCESSING, DONE, FAILED, CANCELED, PAUSED;

    val active: Boolean get() = this == QUEUED || this == DOWNLOADING || this == PROCESSING

    /** ينفع يتوقّف مؤقتًا (مش وهو بيحوّل ويحفظ). */
    val pausable: Boolean get() = this == QUEUED || this == DOWNLOADING
}

/** اللي رجع من قراءة اللينك قبل التحميل. */
data class MediaInfo(val title: String, val thumbnail: String?, val uploader: String?, val durationSec: Int)

data class SearchResult(val url: String, val info: MediaInfo)

/** نتيجة قراءة قايمة تشغيل أو بحث: اسم القايمة (لو موجود) + العناصر. */
data class FlatResult(val title: String?, val items: List<SearchResult>)

/** عنصر في قايمة التحميلات. quality: للصوت "mp3"/"m4a"، للفيديو أقصى ارتفاع ("720") أو "0" = الأعلى. */
data class DownloadItem(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String?,
    val uploader: String?,
    val durationSec: Int,
    val kind: Kind,
    val quality: String,
    val status: Status = Status.QUEUED,
    val progress: Float = 0f,
    val etaSec: Long = 0,
    val error: String? = null,
    val savedUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val section: String? = null,
    val skipSponsors: Boolean = false,
    val subtitles: Boolean = false,
    /** لو العنصر جاي من قايمة تشغيل: اسمها، وترتيبه فيها (من 1)، وعدد عناصرها. index = 0 معناه مش من قايمة. */
    val playlist: String? = null,
    val index: Int = 0,
    val total: Int = 0,
    /** حجم الملف النهائي بالبايت (0 = مش معروف). */
    val sizeBytes: Long = 0,
    /** سرعة التحميل الحالية ("2.3MiB/s"). مش بتتحفظ في السجل. */
    val speed: String? = null,
    /** لغات الترجمة المدمجة: "ar,en" أو "ar" أو "en". */
    val subLangs: String = "ar,en",
    /** توحيد مستوى الصوت (loudnorm) للصوت بس. */
    val normalize: Boolean = false,
    /** جودة MP3 بالـ kbps (0 = الأعلى). */
    val bitrate: Int = 0,
    /** فصول جوّا الملف. */
    val chapters: Boolean = false,
    /** فيديو بحد أقصى 30 إطار/ثانية (ملف أصغر). */
    val fps30: Boolean = false,
    /** تقسيم لملفات منفصلة حسب الفصول. */
    val splitChapters: Boolean = false,
    /** كلمات الأغنية (.lrc) من الترجمة. */
    val lyrics: Boolean = false,
    /** صيغة اختارها المستخدم يدويًا (selector لـ yt-dlp -f). null = الاختيار العادي بالجودة. */
    val formatId: String? = null,
    /** بث مباشر: سجّل من البداية. */
    val liveStart: Boolean = false,
    /** عدد الملفات اللي اتحفظت (أكتر من 1 = اتقسّم حسب الفصول). */
    val parts: Int = 0,
    /** مثبّت في أول القايمة، ومبيتمسحش مع تنضيف السجل. */
    val favorite: Boolean = false,
    /** الاشتراك اللي نزّله (لـ "احتفظ بآخر N"). */
    val subId: String? = null,
    /** بيانات كتبها المستخدم بدل بيانات المصدر، ومسار صورة غلاف (MP3 بس). */
    val metaTitle: String? = null,
    val metaArtist: String? = null,
    val cover: String? = null,
)

private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)

fun DownloadItem.toJson(): JSONObject = JSONObject()
    .put("id", id).put("url", url).put("title", title)
    .put("thumbnail", thumbnail ?: JSONObject.NULL)
    .put("uploader", uploader ?: JSONObject.NULL)
    .put("duration", durationSec).put("kind", kind.name).put("quality", quality)
    .put("status", status.name).put("error", error ?: JSONObject.NULL)
    .put("savedUri", savedUri ?: JSONObject.NULL).put("createdAt", createdAt)
    .put("section", section ?: JSONObject.NULL).put("skipSponsors", skipSponsors).put("subtitles", subtitles)
    .put("playlist", playlist ?: JSONObject.NULL).put("index", index).put("total", total).put("size", sizeBytes).put("subLangs", subLangs).put("normalize", normalize).put("bitrate", bitrate).put("chapters", chapters).put("fps30", fps30)
    .put("splitChapters", splitChapters).put("lyrics", lyrics).put("formatId", formatId ?: JSONObject.NULL).put("liveStart", liveStart).put("parts", parts).put("favorite", favorite).put("subId", subId ?: JSONObject.NULL)
    .put("metaTitle", metaTitle ?: JSONObject.NULL).put("metaArtist", metaArtist ?: JSONObject.NULL).put("cover", cover ?: JSONObject.NULL)

fun itemFromJson(o: JSONObject): DownloadItem = DownloadItem(
    id = o.getString("id"), url = o.getString("url"), title = o.getString("title"),
    thumbnail = o.str("thumbnail"), uploader = o.str("uploader"),
    durationSec = o.optInt("duration", 0),
    kind = runCatching { Kind.valueOf(o.getString("kind")) }.getOrDefault(Kind.AUDIO),
    quality = o.optString("quality", "mp3"),
    status = runCatching { Status.valueOf(o.getString("status")) }.getOrDefault(Status.FAILED),
    error = o.str("error"), savedUri = o.str("savedUri"),
    createdAt = o.optLong("createdAt", 0L),
    // السجل القديم مفيهوش الخانتين دول: str بترجّع null لو المفتاح مش موجود
    section = o.str("section"), skipSponsors = o.optBoolean("skipSponsors", false),
    subtitles = o.optBoolean("subtitles", false),
    playlist = o.str("playlist"), index = o.optInt("index", 0), total = o.optInt("total", 0),
    sizeBytes = o.optLong("size", 0L), subLangs = o.optString("subLangs", "ar,en"),
    normalize = o.optBoolean("normalize", false),
    bitrate = BitrateLogic.clamp(o.optInt("bitrate", 0)), chapters = o.optBoolean("chapters", false), fps30 = o.optBoolean("fps30", false),
    splitChapters = o.optBoolean("splitChapters", false), lyrics = o.optBoolean("lyrics", false),
    formatId = FormatPickLogic.valid(o.str("formatId")), liveStart = o.optBoolean("liveStart", false), parts = o.optInt("parts", 0),
    favorite = o.optBoolean("favorite", false), subId = o.str("subId"),
    metaTitle = o.str("metaTitle"), metaArtist = o.str("metaArtist"), cover = o.str("cover"),
)
