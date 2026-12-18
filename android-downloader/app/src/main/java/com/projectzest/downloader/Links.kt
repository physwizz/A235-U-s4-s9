package com.projectzest.downloader

/** لينكات ومصادر وتكرار وقوايم الويب. */

/** صوت ولا فيديو. */
enum class Kind { AUDIO, VIDEO }

/** منطق صافي (من غير Android) عشان يتختبر بـ unit tests. */
object LinkLogic {
    // علامات ترقيم لاصقة في آخر اللينك (بما فيها العربي: ، ؛ ؟)
    private val TRAIL = charArrayOf('.', ',', ')', ']', '!', '?', ';', '،', '؛', '؟')
    private val URL_RE = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** بيطلّع أول لينك من نص مشاركة ("شوف الفيديو ده https://youtu.be/xyz") وبيشيل علامات الترقيم اللي في آخره. */
    fun extractUrl(text: String?): String? {
        val raw = URL_RE.find(text ?: return null)?.value ?: return null
        return raw.trimEnd(*TRAIL).takeIf { it.length > 8 }
    }

    /** كل اللينكات في النص (لصق كذا لينك مع بعض). من غير تكرار، وبحد أقصى 30. */
    fun extractUrls(text: String?, max: Int = 30): List<String> {
        if (text == null) return emptyList()
        return URL_RE.findAll(text)
            .map { it.value.trimEnd(*TRAIL) }
            .filter { it.length > 8 }
            .distinctBy { DuplicateLogic.key(it) }
            .take(max).toList()
    }
}

object LinkExport {
    /** لينكات كل عنصر (من غير تكرار) كسطر لكل لينك، جاهزة تتلصق تاني وتتحمّل مرة واحدة. */
    fun join(urls: List<String>): String = urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
}

/** آخر عمليات بحث/لينكات (الأحدث الأول، من غير تكرار). */
object RecentLogic {
    const val MAX = 8

    fun add(list: List<String>, entry: String): List<String> {
        val t = entry.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty() || t.length > 300) return list
        return (listOf(t) + list.filterNot { it.equals(t, ignoreCase = true) }).take(MAX)
    }

    fun encode(list: List<String>): String = list.joinToString("\n")

    fun decode(s: String?): List<String> =
        s?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(MAX) ?: emptyList()
}

/** مصدر البحث بالاسم. */
enum class SearchSource(val prefix: String, val label: String) {
    YOUTUBE("ytsearch10:", "YouTube"), SOUNDCLOUD("scsearch10:", "SoundCloud");
    fun next(): SearchSource = values()[(ordinal + 1) % values().size]
    fun query(q: String): String = prefix + q
    companion object { fun fromPref(s: String?): SearchSource = values().firstOrNull { it.name == s } ?: YOUTUBE }
}

/** ترقيم ملفات قايمة التشغيل: "01 - العنوان" عشان الترتيب الأبجدي في أي مشغّل يطابق ترتيب القايمة. */
object PlaylistLogic {
    /** أقصى عدد عناصر بنقراه من قايمة تشغيل أو قناة (كان 100). */
    const val MAX = 500
    private val YT_HOST = Regex("""^https?://(?:(?:www|m|music)\.)?(?:youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE)
    private val LIST_ID = Regex("""[?&]list=([A-Za-z0-9_-]+)""")

    /**
     * لينك فيديو جوه قايمة تشغيل (…watch?v=ID&list=PL…) → لينك القايمة نفسها، وغير كده null.
     * قوايم الـ Mix (بتبدأ بـ RD) متتجاهلش لأنها مالهاش نهاية.
     */
    fun listUrl(url: String?): String? {
        val u = url ?: return null
        if (!YT_HOST.containsMatchIn(u)) return null
        val id = LIST_ID.find(u)?.groupValues?.get(1) ?: return null
        if (id.startsWith("RD") || id.length < 12) return null
        return "https://www.youtube.com/playlist?list=" + id
    }

    fun numbered(name: String, index: Int, total: Int): String {
        if (index <= 0) return name
        val width = maxOf(2, maxOf(total, index).toString().length)
        return index.toString().padStart(width, '0') + " - " + name
    }
}

/** فحص سريع إن ملف الكوكيز بصيغة Netscape (اللي بتطلّعها إضافات المتصفح) قبل ما نحفظه. */
object CookieLogic {
    fun looksValid(text: String): Boolean {
        if (text.length > 2_000_000) return false
        if (text.lineSequence().firstOrNull()?.contains("Netscape HTTP Cookie File") == true) return true
        return text.lineSequence().any { l ->
            val line = l.removePrefix("#HttpOnly_")
            !line.startsWith("#") && line.split('\t').size == 7
        }
    }
}

/** معرفة إن نفس الحاجة اتنزّلت قبل كده حتى لو اللينك مكتوب بشكل تاني. */
object DuplicateLogic {
    private val YOUTUBE_ID = Regex("""^https?://(?:(?:www|m|music)\.)?(?:youtu\.be/|youtube\.com/(?:watch\?(?:[^#]*&)?v=|shorts/|live/|embed/))([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""", RegexOption.IGNORE_CASE)
    private val TRACKING = Regex("""^(utm_[a-z]+|si|igsh|igshid|fbclid|feature)=.*""")

    /** لينكات يوتيوب بكل أشكالها → "yt:ID". غيرها → اللينك من غير باراميترات التتبع. */
    fun key(url: String): String {
        YOUTUBE_ID.find(url)?.let { return "yt:" + it.groupValues[1] }
        val base = url.substringBefore('#')
        val query = base.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !TRACKING.matches(it) }
        return base.substringBefore('?').trimEnd('/') + if (query.isEmpty()) "" else "?" + query.joinToString("&")
    }
}

/** اختيار من القوايم بكلمة: كل كلمة في الاستعلام لازم تكون موجودة في العنوان أو اسم القناة. من غير حساسية لحالة الحروف ولا التشكيل. */
object KeywordLogic {
    private val MARKS = Regex("[\u064B-\u0652\u0640]") // تشكيل وتطويل

    fun norm(s: String): String = s.replace(MARKS, "").lowercase().trim()

    fun matches(title: String, uploader: String?, query: String): Boolean {
        val words = norm(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val hay = norm(title) + " " + norm(uploader.orEmpty())
        return words.all { it in hay }
    }
}

/** بروكسي للتحميل (--proxy). بيقبل host:port أو scheme://host:port أو user:pass@host:port. */
object ProxyLogic {
    private val SCHEMES = setOf("http", "https", "socks4", "socks5", "socks5h")
    private val REST = Regex("^(?:[^\\s:@/]+(?::[^\\s@/]*)?@)?(?:[A-Za-z0-9.-]+|\\[[0-9a-fA-F:]+\\]):(\\d{1,5})$")

    /** null = مش صالح. مفيش scheme = http. نص فاضي = مش صالح (الواجهة بتعتبره "قفل" قبل ما تنادي). */
    fun normalize(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return null
        val scheme = if ("://" in t) t.substringBefore("://").lowercase() else "http"
        val rest = if ("://" in t) t.substringAfter("://") else t
        if (scheme !in SCHEMES) return null
        val port = REST.matchEntire(rest)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return "$scheme://$rest"
    }
}

/** فتح صفحة المصدر في المتصفح: http/https بس (مفيش file: ولا intent:). */
object SourceLogic {
    fun openable(url: String?): Boolean {
        val u = url?.trim()?.lowercase() ?: return false
        return u.startsWith("http://") || u.startsWith("https://")
    }
}

// ====================== إضافات v14 ======================

/** تصدير السجل كـ CSV (بيتفتح في Excel/Sheets). الحقول المقتبسة بتتهرّب، وأي حقل بيبدأ بـ = + - @ بيتأمّن ضد حقن الصيغ. */
object CsvLogic {
    const val HEADER = "title,uploader,url,type,quality,status,size_bytes,created_utc"

    fun field(raw: String?): String {
        var v = raw.orEmpty().replace("\r", " ").replace("\n", " ")
        if (v.isNotEmpty() && v[0] in "=+-@\t") v = "'" + v
        return if (v.any { it == ',' || it == '"' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }

    fun export(items: List<DownloadItem>): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        val rows = items.map {
            listOf(
                field(it.title), field(it.uploader), field(it.url), it.kind.name.lowercase(), field(it.quality),
                it.status.name.lowercase(), it.sizeBytes.toString(), if (it.createdAt > 0) f.format(java.util.Date(it.createdAt)) else "",
            ).joinToString(",")
        }
        return (listOf(HEADER) + rows).joinToString("\n")
    }
}

// ====================== إضافات v15 ======================

/** تحميل بضغطة من الويدجت / Quick Settings / اختصار الأيقونة: بياخد اللينك من الحافظة ويبدأ بآخر صيغة اخترتها. */
object QuickLogic {
    const val ACTION = "com.projectzest.downloader.QUICK_CLIPBOARD"

    /** سطر حالة الويدجت: "جاهز" أو "N شغّالة". */
    fun widgetCount(active: Int): Int = active.coerceAtLeast(0)
}

// ====================== إضافات v16 ======================

/** صفحة محفوظة في المتصفّح (مفضلة أو سجل). */
data class WebEntry(val url: String, val title: String, val at: Long = 0L)

object WebListLogic {
    const val MAX_HISTORY = 200
    const val MAX_MARKS = 100

    /** الأحدث الأول من غير تكرار. */
    fun add(list: List<WebEntry>, url: String, title: String, max: Int, at: Long = 0L): List<WebEntry> =
        (listOf(WebEntry(url, title, at)) + list.filterNot { it.url == url }).take(max)

    fun remove(list: List<WebEntry>, url: String): List<WebEntry> = list.filterNot { it.url == url }

    /** بيحدّث العنوان في مكانه (العنوان بيوصل بعد اللينك). */
    fun retitle(list: List<WebEntry>, url: String, title: String): List<WebEntry> =
        list.map { if (it.url == url) it.copy(title = title) else it }

    private fun flat(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(list: List<WebEntry>): String =
        list.joinToString("\n") { flat(it.url) + "\t" + flat(it.title) + if (it.at > 0L) "\t" + it.at else "" }

    fun decode(s: String?): List<WebEntry> = s?.lines()?.mapNotNull {
        val parts = it.split('\t')
        val url = parts[0]
        if (url.isBlank()) null else WebEntry(url, parts.getOrNull(1) ?: url, parts.getOrNull(2)?.toLongOrNull() ?: 0L)
    } ?: emptyList()
}

/** استيراد اشتراكات يوتيوب: ملف Takeout (subscriptions.csv) أو OPML. */
object SubImportLogic {
    const val MAX = 50
    data class Channel(val url: String, val title: String)

    private val ID = Regex("""UC[A-Za-z0-9_-]{22}""")
    private val OPML_TITLE = Regex("""\btitle="([^"]*)"""")

    fun parse(text: String): List<Channel> = text.lines().flatMap { line ->
        // سطر OPML ممكن يبقى فيه كذا <outline>
        line.split("<outline").mapNotNull { part ->
            val id = ID.find(part)?.value ?: return@mapNotNull null
            val title = OPML_TITLE.find(part)?.groupValues?.get(1)
                ?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&amp;", "&")
                ?: part.split(',', limit = 3).getOrNull(2)?.trim()?.trim('"')
            Channel("https://www.youtube.com/channel/$id", title?.takeIf { it.isNotBlank() } ?: id)
        }
    }.distinctBy { it.url }.take(MAX)
}


// ====================== إضافات v21 ======================

/** النسخ المكرّرة: نفس اللينك والنوع والجودة (والقص) نازلين أكتر من مرة. بنسيب الأحدث ونرجّع الباقي (من غير المثبّت). */
object DuplicateCleanLogic {
    fun extras(items: List<DownloadItem>): List<DownloadItem> =
        items.filter { it.status == Status.DONE && it.savedUri != null }
            .groupBy { listOf(DuplicateLogic.key(it.url), it.kind.name, it.quality, it.section ?: "") }
            .values
            .flatMap { group -> group.sortedByDescending { it.createdAt }.drop(1).filter { !it.favorite } }
}


// ====================== إضافات v23 ======================

/** مفتاح الكاش: نفس الفيديو من أي شكل لينك (watch / shorts / youtu.be / m.) = نفس المفتاح. */
object VideoKeyLogic {
    private val YT = Regex("""^https?://(?:(?:www\.|m\.|music\.)?youtube\.com/(?:watch\?(?:[^#]*&)?v=|shorts/|live/|embed/)|youtu\.be/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""", RegexOption.IGNORE_CASE)
    private val TRACKING = setOf("si", "feature", "fbclid", "igshid", "gclid", "mc_cid", "mc_eid")

    fun key(url: String): String {
        val u = url.trim()
        YT.find(u)?.let { return "yt:" + it.groupValues[1] }
        val noHash = u.substringBefore('#')
        val base = noHash.substringBefore('?').trimEnd('/')
        val kept = noHash.substringAfter('?', "").split('&').filter { p ->
            val n = p.substringBefore('=')
            p.isNotEmpty() && n !in TRACKING && !n.startsWith("utm_")
        }
        return if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
    }
}

/** معاينة سريعة (عنوان وصورة) من oEmbed بتاع يوتيوب لحد ما yt-dlp يخلّص. */
object PrefetchLogic {
    /** كام عنصر جاي في الطابور بنحلّله مقدّمًا وإحنا بننزّل اللي قبله. */
    const val LOOKAHEAD = 2

    /** لينكات الطابور اللي تستاهل تحليل مقدّم: مواقع عادية، من غير تكرار، أول [LOOKAHEAD] بس. */
    fun lookAhead(urls: List<String>): List<String> =
        urls.filter { it.startsWith("http") && eligible(it) }.distinct().take(LOOKAHEAD)

    /**
     * فيه خانة متزامنة فاضية؟ يعني ينفع نحلّل مقدّمًا من غير ما نزاحم الطابور.
     * بنعدّ الشغّال (تحميل أو معالجة) بس، ولو فيه حد مستني في الطابور بنرفض لأنه هياخد الخانة.
     * بنستخدم الحد اللي اختاره المستخدم (من غير الزيادة التلقائية)، فمفيش تحليل بيتعمل والجهاز على آخره.
     */
    fun hasFreeSlot(statuses: List<Status>, parallel: Int): Boolean {
        if (statuses.any { it == Status.QUEUED }) return false
        val running = statuses.count { it == Status.DOWNLOADING || it == Status.PROCESSING }
        return running < ParallelLogic.clamp(parallel)
    }

    /** لصق (قفزة كبيرة في النص مرة واحدة) مفيهوش داعي للانتظار؛ الكتابة بإيد بتستنّى لحد ما تقف. */
    const val TYPED_DELAY_MS = 600L
    const val PASTE_JUMP = 12

    fun typedDelayMs(charsAdded: Int): Long = if (charsAdded >= PASTE_JUMP) 0L else TYPED_DELAY_MS

    /** فيديو أو مقطع واحد معروف، مش قايمة. */
    fun eligible(url: String): Boolean = BrowserLogic.canDownload(url) &&
        "/playlist" !in url && "/sets/" !in url && !("list=" in url && "v=" !in url)
}

/** قراءة كذا لينك مع بعض: اتنين في نفس الوقت بالكتير عشان الجهاز الضعيف ميتخنقش. */
object BatchReadLogic {
    const val PARALLEL = 2
}

object QuickPreviewLogic {
    /** null = مش فيديو يوتيوب عادي (البث المباشر والقوايم لازم يستنّوا yt-dlp). */
    fun endpoint(url: String): String? = youtube(url) ?: other(url)

    private fun other(url: String): String? {
        val base = when {
            Regex("""^https://(?:www\.|m\.)?tiktok\.com/@[^/?#]+/video/\d+""").containsMatchIn(url) -> "https://www.tiktok.com/oembed?url="
            Regex("""^https://(?:www\.)?dailymotion\.com/video/[A-Za-z0-9]+""").containsMatchIn(url) -> "https://www.dailymotion.com/services/oembed?format=json&url="
            Regex("""^https://(?:www\.)?streamable\.com/[A-Za-z0-9]+(?:[?#]|$)""").containsMatchIn(url) -> "https://api.streamable.com/oembed.json?url="
            Regex("""^https://(?:www\.)?vimeo\.com/\d+(?:[/?#]|$)""").containsMatchIn(url) -> "https://vimeo.com/api/oembed.json?url="
            Regex("""^https://(?:www\.|m\.)?soundcloud\.com/(?!discover/|you/|search/)[^/?#]+/(?!sets(?:[/?#]|$))[^/?#]+/?(?:[?#]|$)""").containsMatchIn(url) ->
                "https://soundcloud.com/oembed?format=json&url="
            else -> return null
        }
        return base + java.net.URLEncoder.encode(url, "UTF-8")
    }

    private fun youtube(url: String): String? {
        val m = Regex("""^https?://(?:(?:www\.|m\.|music\.)?youtube\.com/(?:watch\?(?:[^#]*&)?v=|shorts/)|youtu\.be/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""")
            .find(url) ?: return null
        val watch = "https://www.youtube.com/watch?v=${m.groupValues[1]}"
        return "https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode(watch, "UTF-8")
    }

    fun parse(json: String): MediaInfo? = runCatching {
        val o = org.json.JSONObject(json)
        val author = o.optString("author_name")
        // SoundCloud بيرجّع "العنوان by الفنان" واسم الملف مش محتاج ده
        val title = o.optString("title").let { if (o.optString("provider_name") == "SoundCloud") it.removeSuffix(" by $author") else it }
            .takeIf { it.isNotBlank() } ?: return null
        MediaInfo(title, o.optString("thumbnail_url").takeIf { it.isNotBlank() }, o.optString("author_name").takeIf { it.isNotBlank() }, 0)
    }.getOrNull()
}
