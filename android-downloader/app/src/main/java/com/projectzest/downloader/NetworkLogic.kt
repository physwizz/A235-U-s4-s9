package com.projectzest.downloader

/** ضبط الشبكة والسباق والكاش والأخطاء. */

/** تلميح عملي تحت رسالة الفشل (بيقول المستخدم يعمل إيه). null = مفيش تلميح مناسب. */
enum class ErrorHint { INTERRUPTED, PRIVATE, SIGN_IN, GEO, RATE_LIMIT, UNAVAILABLE, STORAGE, NETWORK, OUTDATED, SIZE_LIMIT, DURATION_LIMIT, SHORT_LIMIT }

object ErrorHintLogic {
    private fun has(m: String, vararg keys: String) = keys.any { it in m }

    /** الترتيب مهم: "Private video. Sign in if…" لازم يتصنّف خاص قبل ما يتصنّف تسجيل دخول. */
    fun of(error: String?): ErrorHint? {
        if (error == ResumeLogic.MARK) return ErrorHint.INTERRUPTED
        val m = error?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        return when {
            has(m, "private video", "this video is private") -> ErrorHint.PRIVATE
            has(m, "sign in to confirm", "confirm your age", "age-restricted", "login required", "--cookies") -> ErrorHint.SIGN_IN
            has(m, "available in your country", "geo restriction", "geo-restricted", "blocked it in your country") -> ErrorHint.GEO
            has(m, "http error 429", "too many requests") -> ErrorHint.RATE_LIMIT
            has(m, "video unavailable", "has been removed", "no longer available", "account associated with this video has been terminated", "http error 404") -> ErrorHint.UNAVAILABLE
            has(m, SizeLimitLogic.MESSAGE) -> ErrorHint.SIZE_LIMIT
            has(m, MinDurationLogic.MESSAGE) && !has(m, DurationCapLogic.MESSAGE) -> ErrorHint.SHORT_LIMIT
            has(m, DurationCapLogic.MESSAGE) -> ErrorHint.DURATION_LIMIT
            has(m, "no space left") -> ErrorHint.STORAGE
            has(m, "unable to download webpage", "timed out", "temporary failure in name resolution", "network is unreachable", "connection reset", "name or service not known", "failed to resolve") -> ErrorHint.NETWORK
            FormatLogic.looksOutdated(error) -> ErrorHint.OUTDATED
            else -> null
        }
    }
}

/** إعادة المحاولة بتستنى أكتر كل مرة (5 ثواني، 15، 45) بدل ثابتة، عشان السيرفر والنت يلحقوا يهدوا. */
object BackoffLogic {
    fun delayMs(attempt: Int): Long = when {
        attempt <= 1 -> 5_000L
        attempt == 2 -> 15_000L
        else -> 45_000L
    }
}

/** عدد محاولات إعادة التحميل الفاشل قبل ما يتعلّم "فشل". */
object RetryLogic {
    val STEPS = listOf(1, 3, 5)
    const val DEFAULT = 3
    fun clamp(n: Int): Int = if (n in STEPS) n else DEFAULT
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
}

/**
 * حد سرعة التحميل (`-r`). حدّين: عام، وحد تاني لباقة الموبايل (نت محدود). على الباقة بنطبّق الأبطأ فيهم.
 * القيم القديمة المتخزّنة ("1M" و"3M") لسه صالحة.
 */
object SpeedLogic {
    val STEPS: List<String?> = listOf(null, "500K", "1M", "3M", "5M")
    val MOBILE_STEPS: List<String?> = listOf(null, "300K", "500K", "1M")
    private val RATE = Regex("""^(\d{1,6})([KM])$""")

    fun clamp(v: String?): String? = if (v in STEPS) v else null
    fun clampMobile(v: String?): String? = if (v in MOBILE_STEPS) v else null
    fun next(cur: String?): String? = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
    fun nextMobile(cur: String?): String? = MOBILE_STEPS[(MOBILE_STEPS.indexOf(clampMobile(cur)) + 1) % MOBILE_STEPS.size]

    /** "500K" → 512000، "1M" → 1048576. null = مش صالحة. */
    fun bytesPerSec(v: String?): Long? {
        val m = RATE.matchEntire(v ?: return null) ?: return null
        return m.groupValues[1].toLong() * if (m.groupValues[2] == "K") 1024L else 1024L * 1024L
    }

    /** القيمة اللي تتبعت لـ yt-dlp. على نت محدود: الأبطأ بين الحد العام وحد الباقة (null = من غير حد). */
    fun effective(limit: String?, mobileLimit: String?, metered: Boolean): String? {
        val a = clamp(limit)
        if (!metered) return a
        val b = clampMobile(mobileLimit) ?: return a
        if (a == null) return b
        return if ((bytesPerSec(a) ?: Long.MAX_VALUE) <= (bytesPerSec(b) ?: Long.MAX_VALUE)) a else b
    }
}

/** تنضيف الكاش: ملفات المتوقّف مؤقتًا واللي اتقطع لازم تفضل عشان الاستكمال. */
object CacheLogic {
    fun keep(items: List<DownloadItem>): Set<String> = items
        .filter { it.status.active || it.status == Status.PAUSED || ResumeLogic.shouldResume(it.status, it.error) }
        .map { it.id }.toSet()
}

// ====================== إضافات v17 ======================

object ErrorLogLogic {
    const val MAX_CHARS = 30_000
    private val LINK = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /** اللينكات بتتشال (ممكن تبقى خاصة)، والأقدم بيتقص لما السجل يكبر. */
    fun append(old: String, millis: Long, where: String, message: String, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        f.timeZone = zone
        val entry = "[" + f.format(java.util.Date(millis)) + "] " + where + ": " + message.replace(LINK, "<link>").trim() + "\n"
        return (old + entry).takeLast(MAX_CHARS)
    }
}

/** سرعة yt-dlp ("2.31MiB/s") → بايت في الثانية، وآخر القراءات للرسم. */
object SpeedGraphLogic {
    const val SAMPLES = 40
    private val RE = Regex("""^(\d+(?:\.\d+)?)\s*([KMGT]?)(i?)B/s$""", RegexOption.IGNORE_CASE)

    fun bytes(speed: String?): Float? {
        val m = RE.matchEntire(speed?.trim() ?: return null) ?: return null
        val base = if (m.groupValues[3].isEmpty()) 1000.0 else 1024.0
        val power = "KMGT".indexOf(m.groupValues[2].uppercase().ifEmpty { "?" }) + 1
        return (m.groupValues[1].toDouble() * Math.pow(base, power.toDouble())).toFloat()
    }

    fun add(list: List<Float>, v: Float): List<Float> = (list + v).takeLast(SAMPLES)
}

/** aria2c كمحمّل خارجي (اختياري): أسرع غالبًا على النت السريع. مقفول مع الملفات المحلية والبث المباشر. */
object Aria2Logic {
    fun args(enabled: Boolean, ready: Boolean, local: Boolean, live: Boolean, parts: Int): List<List<String>> {
        if (!enabled || !ready || local || live) return emptyList()
        val n = FragmentLogic.clamp(parts) // 1..16، وده نفس حد aria2c للاتصالات
        return listOf(
            listOf("--downloader", "libaria2c.so"),
            listOf("--external-downloader-args", "aria2c:-x $n -s $n -k 1M --summary-interval=1"),
        )
    }
}

/** بلد التخطّي الجغرافي (`--geo-bypass-country`). بيغيّر هيدر X-Forwarded-For بس، فبينفع مع بعض المواقع وبعض الفيديوهات، مش بديل عن VPN. */
object GeoLogic {
    val STEPS = listOf("", "US", "GB", "DE", "FR", "JP")
    fun clamp(c: String?): String = if (c in STEPS) c!! else ""
    fun next(cur: String): String = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
    fun args(c: String?): List<List<String>> = clamp(c).let { if (it.isEmpty()) emptyList() else listOf(listOf("--geo-bypass-country", it)) }
}

/** ضبط الشبكة: مهلة الاتصال، المحاولات الداخلية لـ yt-dlp، عميل يوتيوب، IPv4 فقط، وإصلاح تقييد السرعة. */
object NetTuneLogic {
    val TIMEOUTS = listOf(30, 60, 120)
    val RETRIES = listOf(5, 10, 20)
    /** "" = الافتراضي. أسماء عملاء يوتيوب المعروفة في yt-dlp. */
    val CLIENTS = listOf("", "android", "ios", "mweb", "tv")
    const val THROTTLE_RATE = "100K"

    fun timeout(v: Int): Int = if (v in TIMEOUTS) v else TIMEOUTS.first()
    fun nextTimeout(v: Int): Int = TIMEOUTS[(TIMEOUTS.indexOf(timeout(v)) + 1) % TIMEOUTS.size]
    fun retries(v: Int): Int = if (v in RETRIES) v else RETRIES.first()
    fun nextRetries(v: Int): Int = RETRIES[(RETRIES.indexOf(retries(v)) + 1) % RETRIES.size]
    fun client(c: String?): String = if (c in CLIENTS) c!! else ""
    fun nextClient(c: String): String = CLIENTS[(CLIENTS.indexOf(client(c)) + 1) % CLIENTS.size]

    /** بتتطبّق على كل الطلبات (قراءة وبحث وتحميل). عميل يوتيوب بيأثّر على يوتيوب بس. */
    fun requestArgs(ipv4: Boolean, client: String?, fast: Boolean = false): List<List<String>> {
        // yt-dlp بياخد آخر --extractor-args لنفس الموقع بس، فلازم كل خيارات يوتيوب تبقى في واحد
        val youtube = listOfNotNull(
            client(client).takeIf { it.isNotEmpty() }?.let { "player_client=$it" },
            if (fast) "skip=hls,translated_subs" else null,
            if (fast) "player_skip=configs" else null,
        )
        return listOfNotNull(
            if (ipv4) listOf("--force-ipv4") else null,
            if (youtube.isEmpty()) null else listOf("--extractor-args", "youtube:" + youtube.joinToString(";")),
        )
    }

    /** لو التحميل اتقيّد تحت الحد yt-dlp بيعيد استخراج اللينك. مالوش لازمة مع الملفات المحلية. */
    fun throttleArgs(on: Boolean, local: Boolean): List<List<String>> =
        if (on && !local) listOf(listOf("--throttled-rate", THROTTLE_RATE)) else emptyList()
}

/** سباق عملاء يوتيوب في التحليل + فشل أسرع وإعادة محاولة واحدة. */
object RaceLogic {
    const val FAST_TIMEOUT = 10
    const val RETRY_TIMEOUT = 20
    /** على داتا الموبايل الاستجابة أبطأ، فالمهلة أطول عشان منفشلش بدري ونعيد. */
    fun fastTimeout(metered: Boolean): Int = if (metered) 15 else FAST_TIMEOUT
    fun retryTimeout(metered: Boolean): Int = if (metered) 30 else RETRY_TIMEOUT

    const val WINS_NEEDED = 5
    const val SOLO_RUNS = 10
    fun clientName(c: String): String = c.ifEmpty { "default" }
    fun clientOf(name: String): String = if (name == "default") "" else name
    fun pushWin(history: List<String>, name: String): List<String> = (history + name).takeLast(WINS_NEEDED)

    /** لو نفس العميل كسب آخر 5 مرات نشغّله لوحده (10 مرات)، وبعدها نعمل سباق كامل تاني. null = سباق. */
    fun soloClient(history: List<String>, soloRuns: Int): String? {
        if (history.size < WINS_NEEDED || soloRuns >= SOLO_RUNS) return null
        val last = history.takeLast(WINS_NEEDED)
        val w = last.first()
        return if (last.all { it == w } && clientOf(w) in CLIENTS) clientOf(w) else null
    }
    /** العملاء اللي بيتسابقوا ("" = الافتراضي). */
    val CLIENTS = listOf("", "mweb")

    fun isYoutube(url: String): Boolean =
        Regex("""^https?://(?:[\w-]+\.)*(?:youtube\.com|youtu\.be)(?:[/?#]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim())

    /** فاضية = مفيش سباق (مقفول، أو المستخدم مختار عميل بنفسه، أو الموقع مش يوتيوب). */
    fun candidates(url: String, userClient: String, enabled: Boolean): List<String> =
        if (enabled && userClient.isEmpty() && isYoutube(url)) CLIENTS else emptyList()

    /** إعادة المحاولة بعميل مختلف على يوتيوب بس. */
    fun retryClient(url: String, current: String): String =
        if (isYoutube(url)) NetTuneLogic.nextClient(current) else NetTuneLogic.client(current)

    private val FINAL = listOf(
        "private video", "video unavailable", "not available", "has been removed", "unsupported url",
        "sign in to confirm your age", "copyright", "members-only", "this live event will begin", "premieres in",
    )

    /** الأخطاء النهائية (فيديو خاص/محذوف/مش مدعوم) مفيش فايدة من إعادتها. */
    fun retryable(message: String?): Boolean {
        val m = message?.lowercase().orEmpty()
        return FINAL.none { it in m }
    }
}

/**
 * التحميل بدأ والتحليل (نفس اللينك) لسه شغّال. كل عملية yt-dlp بتفتح بايثون وتحمّل yt-dlp من الأول (ثواني على الموبايل)،
 * فتحليل ثم تحميل ورا بعض = تكلفة البدء مرتين. لو التحليل لسه في أولّه الأسرع نقفله وعملية واحدة تحلّل وتنزّل،
 * ولو قطع شوط كبير نستنّاه ونحمّل من نتيجته من غير قراءة تانية للينك.
 */
object ProbeJoinLogic {
    /** أصغر من كده = التحليل لسه في أولّه فنقفله. بعدها بنستنّاه. */
    const val ABANDON_BELOW_MS = 2_000L
    /** أقصى انتظار لتحليل شغّال قبل ما نكمّل من غيره. */
    const val WAIT_MAX_SEC = 45L

    fun abandon(elapsedMs: Long): Boolean = elapsedMs < ABANDON_BELOW_MS
}

/** ضبط طلبات yt-dlp: فاصل بين الطلبات، حجم الـ chunk، محاولات الاستخراج، وانتظار متدرّج بين محاولات الأجزاء. */
object RequestTuneLogic {
    val DELAYS = listOf(0, 1, 2, 5)
    val CHUNKS = listOf("", "5M", "10M", "20M")
    val EXTRACTOR_RETRIES = listOf(3, 6, 10)
    const val DEFAULT_EXTRACTOR_RETRIES = 3

    fun delay(v: Int): Int = if (v in DELAYS) v else 0
    fun nextDelay(v: Int): Int = DELAYS[(DELAYS.indexOf(delay(v)) + 1) % DELAYS.size]
    fun chunk(c: String?): String = if (c in CHUNKS) c!! else ""
    fun nextChunk(c: String): String = CHUNKS[(CHUNKS.indexOf(chunk(c)) + 1) % CHUNKS.size]
    fun extractorRetries(v: Int): Int = if (v in EXTRACTOR_RETRIES) v else DEFAULT_EXTRACTOR_RETRIES
    fun nextExtractorRetries(v: Int): Int = EXTRACTOR_RETRIES[(EXTRACTOR_RETRIES.indexOf(extractorRetries(v)) + 1) % EXTRACTOR_RETRIES.size]

    /** ثواني بين كل طلب HTTP للاستخراج (بتخفّف 429). 0 = مقفول. */
    fun delayArgs(sec: Int): List<List<String>> = if (delay(sec) == 0) emptyList() else listOf(listOf("--sleep-requests", delay(sec).toString()))

    /** التحميل على أجزاء بحجم ثابت بيخفّف تقييد السرعة على يوتيوب. بيأثّر على المحمّل العادي بس مش aria2. */
    fun chunkArgs(c: String?): List<List<String>> = if (chunk(c).isEmpty()) emptyList() else listOf(listOf("--http-chunk-size", chunk(c)))

    /** الافتراضي بتاع yt-dlp (3) مبنبعتش له حاجة. */
    fun extractorArgs(v: Int): List<List<String>> =
        if (extractorRetries(v) == DEFAULT_EXTRACTOR_RETRIES) emptyList() else listOf(listOf("--extractor-retries", extractorRetries(v).toString()))

    /** انتظار متزايد (ثانية ← 30 ثانية) بين إعادة محاولات الجزء المقطوع بدل إعادة فورية. */
    fun gentleArgs(on: Boolean): List<List<String>> = if (on) listOf(listOf("--retry-sleep", "fragment:exp=1:30")) else emptyList()
}

/** استقرار التحميل: وقف عند جزء ناقص، تهدئة طلبات الترجمة، وحجم البفر. */
object StabilityLogic {
    val BUFFERS = listOf("", "64K", "256K", "1M")
    const val SUB_SLEEP_SEC = 3

    fun buffer(b: String?): String = if (b in BUFFERS) b!! else ""
    fun nextBuffer(b: String): String = BUFFERS[(BUFFERS.indexOf(buffer(b)) + 1) % BUFFERS.size]

    fun args(abortFragments: Boolean, slowSubs: Boolean, subsUsed: Boolean, buffer: String?): List<List<String>> = listOfNotNull(
        if (abortFragments) listOf("--abort-on-unavailable-fragments") else null,
        if (slowSubs && subsUsed) listOf("--sleep-subtitles", SUB_SLEEP_SEC.toString()) else null,
        buffer(buffer).takeIf { it.isNotEmpty() }?.let { listOf("--buffer-size", it) },
    )
}

/** حفظ نتيجة تحليل yt-dlp لفترة قصيرة عشان التحميل ولصق الرابط تاني ميحلّلوش من الأول. */
object InfoCacheLogic {
    const val TTL_MS = 2 * 60 * 60_000L // ساعتين: روابط يوتيوب بتعيش حوالي 6 ساعات، ولو قدمت التحميل بيحلّل من جديد لوحده
    fun fresh(savedAt: Long, now: Long): Boolean = savedAt > 0 && now - savedAt in 0 until TTL_MS

    /** أي تغيير في إعداد بيأثّر على التحليل = مفتاح جديد. */
    fun name(url: String, settings: List<String>): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest((listOf(url) + settings).joinToString("\n").toByteArray())
            .joinToString("") { "%02x".format(it) } + ".json"

    /** البث المباشر (أو اللي لسه هيبدأ) والنتايج من غير صيغ مبتتحفظش. */
    fun cacheable(liveStatus: String?, isLive: Boolean, formatCount: Int): Boolean =
        !isLive && liveStatus != "is_live" && liveStatus != "is_upcoming" && liveStatus != "post_live" && formatCount > 0
}

/** خيارات تقلّل وقت فتح كل عملية yt-dlp. --no-plugin-dirs بنستخدمه بس مع نسخ حديثة عشان نسخة قديمة متفشلش عليه. */
object StartupLogic {
    /** قيسنا أرضية المحرّك وتحميل الـ extractors لنسخة yt-dlp دي قبل كده؟ لو آه منقيسش تاني (التسخين بيفضل). */
    fun measured(storedVersion: String?, version: String?): Boolean = version != null && storedVersion == version

    /** أول نسخة بنضمن إنها بتعرف --no-plugin-dirs (حد متحفّظ). */
    const val NO_PLUGIN_DIRS_FROM = 20250101

    fun args(version: String?): List<String> = buildList {
        add("--ignore-config")
        if (supportsNoPluginDirs(version)) add("--no-plugin-dirs")
    }

    /** نسخة yt-dlp شكلها 2025.01.15 (أو 2025.01.15.232754 للـ nightly). غير معروفة = false. */
    fun supportsNoPluginDirs(version: String?): Boolean {
        val m = Regex("""^(\d{4})\.(\d{2})\.(\d{2})""").find(version?.trim() ?: return false) ?: return false
        val n = m.groupValues[1].toInt() * 10_000 + m.groupValues[2].toInt() * 100 + m.groupValues[3].toInt()
        return n >= NO_PLUGIN_DIRS_FROM
    }
}
