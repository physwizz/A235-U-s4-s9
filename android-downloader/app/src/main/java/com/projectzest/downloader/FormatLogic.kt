package com.projectzest.downloader

/** الصيغ والجودة والترجمة والفصول. */

object FormatLogic {
    val AUDIO_FORMATS = listOf("mp3", "m4a", "opus", "flac")

    /** 0 = أعلى جودة متاحة. */
    val VIDEO_HEIGHTS = listOf(360, 480, 720, 1080, 0)

    /** أمر -f للفيديو: بيفضّل H.264+AAC (يشتغل على أي جهاز) وبعدين أي حاجة في الحدود دي. */
    fun videoSelector(maxHeight: Int, fps30: Boolean = false, codec: String = VideoCodecLogic.DEFAULT): String {
        // حد الإطارات: لو مفيش حاجة بالشكل ده بنرجع للقيد الأساسي بدل ما التحميل يفشل
        val f = if (fps30) "[fps<=30]" else ""
        val h = if (maxHeight <= 0) "" else "[height<=$maxHeight]"
        // الكودك المفضّل أول حلقة في السلسلة، ولو مش متاح بنكمّل للباقي بدل ما التحميل يفشل
        val chain = mutableListOf<String>()
        VideoCodecLogic.filter(codec)?.let { chain += "bv*$h$f$it+ba" }
        if (VideoCodecLogic.clamp(codec) == VideoCodecLogic.DEFAULT) chain += "bv*$h$f[vcodec^=avc1]+ba[ext=m4a]"
        chain += listOf("bv*$h$f+ba", "b$h$f")
        if (fps30) chain += listOf("bv*$h+ba", "b$h")
        if (h.isNotEmpty()) chain += "b"
        return chain.joinToString("/")
    }

    /** أوامر yt-dlp حسب النوع والجودة. كل عنصر = اسم الخيار + قيمته (لو فيه). */
    fun args(kind: Kind, quality: String, bitrate: Int = 0, fps30: Boolean = false, formatId: String? = null, codec: String = VideoCodecLogic.DEFAULT, embedCover: Boolean = true): List<List<String>> {
        // صيغة اختارها المستخدم من القايمة المتقدّمة بتحل محل الاختيار بالجودة
        val custom = FormatPickLogic.valid(formatId)
        return when (kind) {
            Kind.AUDIO ->
                if (quality == "m4a") listOf(
                    listOf("-f", custom ?: "bestaudio[ext=m4a]/bestaudio/best"),
                    listOf("-x"), listOf("--audio-format", "m4a"),
                    listOf("--embed-metadata"),
                ) else if (quality == "opus" || quality == "flac") listOf(
                    // Opus: يوتيوب أصلًا بيدّي Opus فبيتنسخ من غير إعادة ترميز. FLAC: من غير فقد من المصدر (مش أحسن من المصدر نفسه).
                    listOf("-f", custom ?: if (quality == "opus") "bestaudio[acodec=opus]/bestaudio/best" else "bestaudio/best"),
                    listOf("-x"), listOf("--audio-format", quality),
                    listOf("--embed-metadata"),
                ) else listOf(
                    listOf("-f", custom ?: "bestaudio/best"),
                    listOf("-x"), listOf("--audio-format", "mp3"), listOf("--audio-quality", BitrateLogic.arg(bitrate)),
                    listOf("--embed-metadata"),
                ) + (
                    // صورة الألبوم جوّا الـ mp3 (Zplayer بيقراها). embedCover=false: بنجيبها ونحطها بنفسنا (Id3Cover) من غير تحويل FFmpeg
                    if (embedCover) listOf(listOf("--embed-thumbnail"), listOf("--convert-thumbnails", "jpg")) else emptyList()
                )
            Kind.VIDEO -> listOf(
                listOf("-f", custom ?: videoSelector(quality.toIntOrNull() ?: 720, fps30, codec)),
                // صيغة يدوية أو كودك VP9/AV1: لو MP4 مش مناسب بنرجع لـ MKV بدل ما الدمج يفشل
                listOf("--merge-output-format", if (custom != null || VideoCodecLogic.clamp(codec) != VideoCodecLogic.DEFAULT) "mp4/mkv" else "mp4"),
                listOf("--embed-metadata"),
            )
        }
    }

    /**
     * خيارات القص وتخطي الإعلانات. الاتنين مع بعض لأ: SponsorBlock توقيتاته على الفيديو الكامل
     * فبتبقى غلط على مقطع مقصوص، والقص له الأولوية.
     */
    fun extraArgs(kind: Kind, section: String?, skipSponsors: Boolean): List<List<String>> = when {
        !section.isNullOrEmpty() -> listOf(listOf("--download-sections", "*$section"))
        skipSponsors -> listOf(
            // music_offtopic = الكلام والمقدمات اللي مش مزيكا، مفيدة للصوت بس
            listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction" + if (kind == Kind.AUDIO) ",music_offtopic" else ""),
        )
        else -> emptyList()
    }

    /** ترجمة عربي وإنجليزي جوّا ملف الفيديو. مش مع القص ولا مع الصوت. */
    fun subtitleArgs(kind: Kind, section: String?, wanted: Boolean, langs: String = "ar,en"): List<List<String>> =
        if (!wanted || kind != Kind.VIDEO || !section.isNullOrEmpty()) emptyList()
        else listOf(
            listOf("--write-subs"), listOf("--write-auto-subs"),
            listOf("--sub-langs", if (langs in SUB_LANGS) langs else SUB_LANGS[0]), listOf("--embed-subs"),
        )

    /** مساحة فاضية قليلة (أقل من 300MB). 0 أو أقل = مجهولة (الجهاز مرجّعش قيمة) فمنمنعش. */
    fun lowSpace(freeBytes: Long, minBytes: Long = 300L * 1024 * 1024): Boolean = freeBytes in 1 until minBytes

    /** زر "نزّله بصيغة تانية": الصوت يتحوّل لفيديو 720 والفيديو لـ MP3. */
    fun otherFormat(kind: Kind): Pair<Kind, String> = if (kind == Kind.AUDIO) Kind.VIDEO to "720" else Kind.AUDIO to "mp3"

    /** توحيد مستوى الصوت. بنحصره على ExtractAudio عشان خطوة دمج صورة الألبوم (نسخ من غير فلتر) متتعطلش. */
    fun normalizeArgs(kind: Kind, wanted: Boolean, quality: String = "mp3"): List<List<String>> =
        // Opus بيتنسخ من المصدر من غير ترميز، وffmpeg مبيقبلش فلتر مع النسخ، فمنطبّقوش عليه بدل ما التحميل يفشل
        if (wanted && kind == Kind.AUDIO && quality != "opus") listOf(listOf("--postprocessor-args", "ExtractAudio:-af loudnorm=I=-16:TP=-1.5:LRA=11"))
        else emptyList()

    /** توفير الباقة: على نت محدود الفيديو بيتقصّ على 480p. 0 (الأعلى) بيبقى 480 كمان. */
    fun capQuality(kind: Kind, quality: String, metered: Boolean, enabled: Boolean, capHeight: Int = DataCapLogic.DEFAULT): String {
        if (!enabled || !metered || kind != Kind.VIDEO) return quality
        val cap = DataCapLogic.clamp(capHeight)
        val h = quality.toIntOrNull() ?: 720
        return if (h == 0 || h > cap) cap.toString() else quality
    }

    val SUB_LANGS = listOf("ar,en", "ar", "en")

    /** الشريحة بتلف على اختيارات اللغة. أي قيمة غريبة بترجع للأول. */
    fun nextSubLangs(cur: String): String = SUB_LANGS[(SUB_LANGS.indexOf(cur) + 1) % SUB_LANGS.size]

    /** رسائل بتدل غالبًا إن yt-dlp قديم (يوتيوب غيّر حاجة) فيستاهل تحديث وإعادة محاولة. */
    fun looksOutdated(raw: String?): Boolean {
        val m = raw?.lowercase() ?: return false
        return listOf("unable to extract", "nsig extraction failed", "signature extraction failed", "http error 403", "please report this issue")
            .any { it in m }
    }

    /** اسم ملف آمن: من غير رموز ممنوعة، ومن غير نقط/مسافات في الأطراف. */
    fun safeFileName(raw: String, maxLen: Int = 120): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim().trim('.').trim()
        val cut = if (cleaned.length > maxLen) cleaned.substring(0, maxLen).trim() else cleaned
        return NameBytesLogic.cut(cut, NameBytesLogic.MAX_BYTES).ifEmpty { "download" }
    }

    fun mimeFor(ext: String, kind: Kind): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "opus", "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> if (kind == Kind.AUDIO) "audio/webm" else "video/webm"
        else -> if (kind == Kind.AUDIO) "audio/mpeg" else "video/mp4"
    }

    /** رسالة yt-dlp الطويلة → سطر مفهوم (آخر سطر ERROR، من غير ألوان ANSI، بحد أقصى 220 حرف). */
    fun cleanError(raw: String?): String {
        if (raw.isNullOrBlank()) return "unknown error"
        val noAnsi = raw.replace(Regex("\u001B\\[[0-9;]*m"), "")
        val lines = noAnsi.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val line = lines.lastOrNull { it.contains("ERROR:") } ?: lines.lastOrNull() ?: return "unknown error"
        val msg = line.substringAfter("ERROR:").trim().ifEmpty { line }
        return if (msg.length > 220) msg.substring(0, 220) + "…" else msg
    }

    /** حجم الملف: 500 B / 2 KB / 4.2 MB / 150 MB / 1.50 GB. 0 أو أقل = نص فاضي. */
    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return ""
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < mb -> "${Math.round(bytes / kb)} KB"
            bytes < gb -> {
                val v = bytes / mb
                if (v >= 100) "${Math.round(v)} MB" else "%.1f MB".format(java.util.Locale.US, v)
            }
            else -> "%.2f GB".format(java.util.Locale.US, bytes / gb)
        }
    }

    fun formatEta(sec: Long): String = when {
        sec <= 0 -> ""
        sec < 60 -> "${sec}s"
        sec < 3600 -> "${sec / 60}m ${sec % 60}s"
        else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
    }

    fun formatDuration(sec: Int): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

// ====================== إضافات v10 ======================

/** جودة MP3 (kbps). 0 = الأعلى (VBR الأفضل). بتسري على MP3 بس. */
object BitrateLogic {
    val STEPS = listOf(0, 320, 192, 128)
    fun clamp(k: Int): Int = if (k in STEPS) k else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** قيمة --audio-quality: "0" = الأفضل، وغير كده "320K" وهكذا. */
    fun arg(k: Int): String = if (clamp(k) == 0) "0" else "${clamp(k)}K"
}

/** فصول الفيديو/الأغنية (chapters) جوّا الملف. مش مع القص (التوقيتات بتبقى على الفيديو الكامل). */
object ChapterLogic {
    fun args(section: String?, wanted: Boolean): List<List<String>> =
        if (wanted && section.isNullOrEmpty()) listOf(listOf("--embed-chapters")) else emptyList()
}

/** استبعاد الفيديوهات الطويلة من اختيار القوايم. القيمة بالدقايق، 0 = من غير حد. المدة المجهولة (0) متتستبعدش. */
object LengthLogic {
    val STEPS = listOf(0, 10, 30, 60)
    fun clamp(m: Int): Int = if (m in STEPS) m else 0
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]
    fun exceeds(durationSec: Int, maxMin: Int): Boolean = clamp(maxMin) > 0 && durationSec > clamp(maxMin) * 60
}

// ====================== إضافات v13 ======================

/** تقسيم الفيديو/الميكس الطويل لملفات منفصلة حسب الفصول (`--split-chapters`). مش مع القص (الفصول بتبقى على الفيديو الكامل). */
object SplitLogic {
    /** مجلد الأجزاء جوّا المجلد المؤقت. */
    const val DIR = "chapters"
    const val TEMPLATE = "$DIR/%(section_number)03d - %(section_title)s.%(ext)s"

    fun allowed(section: String?): Boolean = section.isNullOrEmpty()

    /** `--output chapter:…` (الاسم الطويل عن قصد: خيار `-o` متكرر مش مضمون في كل نسخ المكتبة). */
    fun args(section: String?, wanted: Boolean, baseDir: String): List<List<String>> =
        if (wanted && allowed(section)) listOf(listOf("--split-chapters"), listOf("--output", "chapter:" + baseDir.trimEnd('/', '\\') + "/" + TEMPLATE))
        else emptyList()

    /** "003 - Intro.mp3" → 3. بدون رقم → null. */
    fun numberOf(fileName: String): Int? = fileName.substringBefore(" - ", "").toIntOrNull()

    /** الأجزاء بترتيب رقمها (اللي من غير رقم في الآخر، بترتيب الاسم). */
    fun order(names: List<String>): List<String> =
        names.sortedWith(compareBy<String> { numberOf(it) ?: Int.MAX_VALUE }.thenBy { it })

    /** عنوان الجزء من اسم الملف: "003 - Intro.mp3" → "Intro". */
    fun titleOf(fileName: String): String {
        val stem = fileName.substringBeforeLast('.')
        return if (numberOf(fileName) != null) stem.substringAfter(" - ") else stem
    }
}

/**
 * كلمات الأغنية (.lrc) من الترجمة اللي رافعها صاحب الفيديو (من غير الترجمة التلقائية: بتبقى مكرّرة وغير مظبوطة).
 * مش مع القص ولا تخطي الإعلانات ولا التقسيم لأن التوقيتات بتتزحزح.
 */
object LyricsLogic {
    /** مجلد الكلمات جوّا Documents/<المجلد الأساسي>. Zplayer بيدوّر عليه لو اخترت Documents/<المجلد الأساسي> في إعداداته. */
    const val DIR = "Lyrics"
    private val TIMED = Regex("""^\[\d{1,3}:\d{2}""")

    fun allowed(kind: Kind, section: String?, skipSponsors: Boolean, split: Boolean): Boolean =
        kind == Kind.AUDIO && section.isNullOrEmpty() && !skipSponsors && !split

    fun args(kind: Kind, section: String?, skipSponsors: Boolean, split: Boolean, wanted: Boolean, langs: String): List<List<String>> =
        if (!wanted || !allowed(kind, section, skipSponsors, split)) emptyList()
        else listOf(
            listOf("--write-subs"),
            listOf("--sub-langs", if (langs in FormatLogic.SUB_LANGS) langs else FormatLogic.SUB_LANGS[0]),
            listOf("--convert-subs", "lrc"),
        )

    private fun langOf(name: String) = name.removePrefix("out.").removeSuffix(".lrc")

    /** من ملفات المجلد ("out.en.lrc" …) بنختار حسب ترتيب اللغات المطلوبة، وإلا أول واحد. null = مفيش. */
    fun pick(names: List<String>, langs: String): String? {
        val lrc = names.filter { it.startsWith("out.") && it.endsWith(".lrc") }.sorted()
        if (lrc.isEmpty()) return null
        for (l in langs.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            // مطابقة تامة الأول ("en") وبعدها اللهجات ("en-US")
            lrc.firstOrNull { langOf(it).equals(l, true) }?.let { return it }
            lrc.firstOrNull { langOf(it).startsWith("$l-", true) }?.let { return it }
        }
        return lrc.first()
    }

    /** ملف فيه على الأقل سطرين متوقّتين؟ (غير كده مش كلمات مفيدة). */
    fun usable(text: String?): Boolean = text != null && text.lineSequence().count { TIMED.containsMatchIn(it.trim()) } >= 2

    /** اسم ملف الكلمات: نفس اسم الأغنية بالظبط عشان المشغّل يلاقيه. */
    fun fileName(audioBaseName: String): String = FormatLogic.safeFileName(audioBaseName) + ".lrc"
}

/** صيغة من القايمة المتقدّمة (من `formats` في JSON بتاع yt-dlp). */
data class FormatOption(
    val id: String,
    val ext: String,
    val height: Int,
    val fps: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val vcodec: String,
    val acodec: String,
    val bitrateK: Int,
    val sizeBytes: Long,
)

object FormatPickLogic {
    private val SAFE = Regex("""^[A-Za-z0-9_+/\[\]=.\-^*<>,]{1,200}$""")
    const val MAX_OPTIONS = 30

    fun codecLabel(c: String?): String {
        val v = c?.lowercase()?.trim().orEmpty()
        return when {
            v.isEmpty() || v == "none" -> ""
            v.startsWith("avc") || v.startsWith("h264") -> "H.264"
            v.startsWith("vp09") || v.startsWith("vp9") -> "VP9"
            v.startsWith("vp8") -> "VP8"
            v.startsWith("av01") || v.startsWith("av1") -> "AV1"
            v.startsWith("hev") || v.startsWith("hvc") || v.startsWith("h265") -> "HEVC"
            v.startsWith("mp4a") || v.startsWith("aac") -> "AAC"
            v.startsWith("opus") -> "Opus"
            v.startsWith("vorbis") -> "Vorbis"
            v.startsWith("mp3") || v.startsWith("mp4a.6b") -> "MP3"
            else -> v.substringBefore('.')
        }
    }

    private fun org.json.JSONObject.text(key: String): String? =
        if (isNull(key)) null else optString(key, "").takeIf { it.isNotBlank() && it != "null" }

    /** بيحوّل `formats` لقايمة صيغ للاختيار. بيشيل الـ storyboards، وبيرتّب: فيديو (الأعلى الأول) ثم صوت. */
    fun parse(arr: org.json.JSONArray?, durationSec: Int): List<FormatOption> {
        if (arr == null) return emptyList()
        val out = ArrayList<FormatOption>()
        for (n in 0 until arr.length()) {
            val o = arr.optJSONObject(n) ?: continue
            val id = o.text("format_id") ?: continue
            val ext = o.text("ext") ?: continue
            if (ext == "mhtml" || o.text("format_note")?.contains("storyboard", true) == true) continue
            val v = o.text("vcodec")
            val a = o.text("acodec")
            val h = o.optInt("height", 0)
            val hasVideo = if (v != null) v != "none" else h > 0
            val hasAudio = if (a != null) a != "none" else !hasVideo
            if (!hasVideo && !hasAudio) continue
            val tbr = o.optDouble("tbr", 0.0).let { if (it.isNaN()) 0.0 else it }
            val abr = o.optDouble("abr", 0.0).let { if (it.isNaN()) 0.0 else it }
            val size = o.optLong("filesize", 0L).takeIf { it > 0 }
                ?: o.optLong("filesize_approx", 0L).takeIf { it > 0 }
                ?: if (tbr > 0 && durationSec > 0) (tbr * 1000 / 8 * durationSec).toLong() else 0L
            out += FormatOption(
                id = id, ext = ext, height = if (hasVideo) h else 0, fps = o.optInt("fps", 0), hasVideo = hasVideo, hasAudio = hasAudio,
                vcodec = codecLabel(v), acodec = codecLabel(a),
                bitrateK = Math.round(if (hasVideo) tbr else if (abr > 0) abr else tbr).toInt(), sizeBytes = size,
            )
        }
        // نفس الجودة والكودك والحاوية → نسيب الأعلى بت ريت بس
        val unique = out.groupBy { listOf(it.hasVideo, it.hasAudio, it.height, it.fps, it.vcodec, it.acodec, it.ext) }
            .values.map { g -> g.maxByOrNull { it.bitrateK }!! }
        return unique
            .sortedWith(compareByDescending<FormatOption> { it.hasVideo }.thenByDescending { it.height }.thenByDescending { it.fps }.thenByDescending { it.bitrateK })
            .take(MAX_OPTIONS)
    }

    /** "1080p60 · H.264 · mp4 · 45.2 MB" للفيديو، و"128k · Opus · webm · 3.2 MB" للصوت. */
    fun label(f: FormatOption): String {
        val parts = ArrayList<String>()
        if (f.hasVideo) {
            parts += (if (f.height > 0) "${f.height}p" else "?") + (if (f.fps > 30) f.fps.toString() else "")
            f.vcodec.takeIf { it.isNotEmpty() }?.let { parts += it }
        } else {
            if (f.bitrateK > 0) parts += "${f.bitrateK}k"
            f.acodec.takeIf { it.isNotEmpty() }?.let { parts += it }
        }
        parts += f.ext
        FormatLogic.formatSize(f.sizeBytes).takeIf { it.isNotEmpty() }?.let { parts += (if (f.sizeBytes < 0) "" else "~") + it }
        return parts.joinToString(" · ")
    }

    fun kindOf(f: FormatOption): Kind = if (f.hasVideo) Kind.VIDEO else Kind.AUDIO

    /** صيغة فيديو من غير صوت بتتدمج مع أفضل صوت. M4A الأول عشان يتدمج في MP4 من غير مشاكل. */
    fun selector(f: FormatOption): String =
        if (f.hasVideo && !f.hasAudio) "${f.id}+bestaudio[ext=m4a]/${f.id}+bestaudio/${f.id}" else f.id

    /** الجودة اللي بتتسجّل في السجل (للصوت: صيغة الصوت المختارة). */
    fun qualityOf(f: FormatOption, audioFormat: String): String =
        if (f.hasVideo) (if (f.height > 0) f.height.toString() else "0") else audioFormat

    /** selector قادم من سجل أو نسخة احتياطية: بنقبله لو حروفه آمنة بس. */
    fun valid(selector: String?): String? = selector?.takeIf { SAFE.matches(it) }
}

/** البث المباشر: تسجيل من البداية (`--live-from-start`، يوتيوب). */
object LiveLogic {
    fun isLive(liveStatus: String?, isLiveFlag: Boolean): Boolean = liveStatus == "is_live" || (liveStatus == null && isLiveFlag)

    fun args(fromStart: Boolean): List<List<String>> =
        // mpegts عشان لو التسجيل اتقطع الملف يفضل قابل للتشغيل
        if (fromStart) listOf(listOf("--live-from-start"), listOf("--hls-use-mpegts")) else emptyList()
}

/** تكرار A-B. -1 = النقطة لسه متحددتش. */
object AbLogic {
    const val MIN_GAP = 1_000L

    /** ضغطة الزرار: تحديد A، وبعدين B، وبعدين إلغاء. لو B قريبة من A أو قبلها بتتجاهل. */
    fun press(a: Long, b: Long, pos: Long, dur: Long): Pair<Long, Long> = when {
        a < 0 -> pos.coerceAtLeast(0L) to -1L
        b >= 0 -> -1L to -1L
        else -> {
            // B في آخر الملف بالظبط كان المشغّل هيعدّي على اللي بعده قبل ما نرجّعه
            val end = if (dur > 0) pos.coerceAtMost(dur - 500L) else pos
            if (end - a >= MIN_GAP) a to end else a to -1L
        }
    }

    fun shouldRewind(a: Long, b: Long, pos: Long): Boolean = a >= 0 && b > a && pos >= b
}

/** صيغة الاشتراك: الضغط بيلف على كل الاختيارات. */
object SubFormatLogic {
    private val ALL: List<Pair<Kind, String>> =
        FormatLogic.AUDIO_FORMATS.map { Kind.AUDIO to it } + FormatLogic.VIDEO_HEIGHTS.map { Kind.VIDEO to it.toString() }

    fun next(kind: Kind, quality: String): Pair<Kind, String> = ALL[(ALL.indexOf(kind to quality) + 1) % ALL.size]

    fun label(kind: Kind, quality: String): String =
        if (kind == Kind.AUDIO) quality.uppercase() else if (quality == "0") "MP4 ↑" else "${quality}p"
}

/** تفضيل لغة الصوت لما الفيديو فيه كذا دبلجة. لو اللغة مش موجودة بنرجع للاختيار العادي. */
object AudioLangLogic {
    val STEPS = listOf("", "ar", "en")
    fun clamp(l: String?): String = if (l in STEPS) l!! else ""
    fun next(cur: String): String = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    fun prefer(selector: String, lang: String): String {
        val l = clamp(lang)
        if (l.isEmpty()) return selector
        val wanted = selector.split('/').filter { "+ba" in it || it.startsWith("bestaudio") }.map {
            val v = it.replace("+ba", "+ba[language^=$l]")
            if (v.startsWith("bestaudio")) v.replaceFirst("bestaudio", "bestaudio[language^=$l]") else v
        }
        return (wanted + selector).joinToString("/")
    }
}

/** ملف ترجمة .srt منفصل (للفيديو الكامل بس). */
object SrtLogic {
    fun allowed(kind: Kind, section: String?, split: Boolean): Boolean = kind == Kind.VIDEO && section.isNullOrEmpty() && !split

    fun args(wanted: Boolean, langs: String): List<List<String>> = if (!wanted) emptyList() else listOf(
        listOf("--write-subs"), listOf("--write-auto-subs"),
        listOf("--sub-langs", if (langs in FormatLogic.SUB_LANGS) langs else FormatLogic.SUB_LANGS[0]),
        listOf("--convert-subs", "srt"),
    )

    /** "out.ar.srt" → "ar". */
    fun lang(fileName: String): String = fileName.removeSuffix(".srt").substringAfterLast('.')
}

/** صيغ الصوت: تقدير الحجم في الشريحة. FLAC مفيهوش تقدير (حجمه بيتغيّر حسب المصدر) فمنعرضش رقم غلط. */
object AudioFormatLogic {
    /** الافتراضي M4A: بيتنسخ من المصدر من غير إعادة ترميز (أسرع من MP3). MP3 بيفضل اختيار متاح. */
    const val DEFAULT = "m4a"
    fun clamp(f: String?): String = if (f in FormatLogic.AUDIO_FORMATS) f!! else DEFAULT

    /** بايت. 0 = مفيش تقدير. Opus قريب من M4A في الحجم عادةً فبنستعير تقديره. */
    fun estimate(format: String, durationSec: Int, bitrate: Int, m4aSize: Long): Long = when (clamp(format)) {
        "mp3" -> SizeEstimateLogic.mp3(durationSec, bitrate)
        "m4a", "opus" -> m4aSize
        else -> 0L
    }
}

/** الكودك المفضّل للفيديو. الافتراضي H.264 (بيشتغل على أي جهاز). VP9/AV1 أصغر حجمًا بس مش كل الأجهزة بتشغّلهم بسلاسة. */
object VideoCodecLogic {
    const val DEFAULT = "h264"
    val STEPS = listOf(DEFAULT, "vp9", "av1", "any")
    fun clamp(c: String?): String = if (c in STEPS) c!! else DEFAULT
    fun next(cur: String): String = STEPS[(STEPS.indexOf(clamp(cur)) + 1) % STEPS.size]

    /** فلتر yt-dlp للكودك. null = H.264 (له سلسلته الأصلية) أو أي كودك. */
    fun filter(c: String?): String? = when (clamp(c)) {
        "vp9" -> "[vcodec~='^(vp9|vp09)']"
        "av1" -> "[vcodec~='^(av01|av1)']"
        else -> null
    }

    fun label(c: String?): String = when (clamp(c)) {
        "vp9" -> "VP9"
        "av1" -> "AV1"
        "any" -> "Auto"
        else -> "H.264"
    }
}

/** غلاف مدمج جوّا ملف الفيديو (MP4/MKV). مش مع القص ولا تقسيم الفصول (كل جزء ملف لوحده) ولا الملفات المحلية. */
object VideoCoverLogic {
    fun allowed(kind: Kind, section: String?, splitChapters: Boolean, local: Boolean): Boolean =
        kind == Kind.VIDEO && section.isNullOrEmpty() && !splitChapters && !local

    fun args(enabled: Boolean, kind: Kind, section: String?, splitChapters: Boolean, local: Boolean): List<List<String>> =
        if (enabled && allowed(kind, section, splitChapters, local)) listOf(listOf("--embed-thumbnail"), listOf("--convert-thumbnails", "jpg")) else emptyList()

    /** لو الدمج فشل بسبب الغلاف نعيد من غيره بدل ما الفيديو يضيع. */
    fun isCoverError(message: String?): Boolean = message?.contains("thumbnail", ignoreCase = true) == true
}

/** سطور yt-dlp اللي معناها إن التنزيل خلص وبدأ الدمج/التحويل. */
object StageLogic {
    private val POST = listOf("[Merger]", "[ExtractAudio]", "[VideoRemuxer]", "[VideoConvertor]", "[EmbedSubtitle]",
        "[Metadata]", "[EmbedThumbnail]", "[SplitChapters]", "[ModifyChapters]", "[Fixup")
    fun isPostProcessing(line: String?): Boolean = line != null && POST.any { line.startsWith(it) }
}
