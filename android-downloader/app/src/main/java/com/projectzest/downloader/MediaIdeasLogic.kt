package com.projectzest.downloader

import java.net.URLEncoder
import java.util.Locale

/** تاجات الموسيقى: فصل "فنان - عنوان" وتنضيف الزوايد، وطلب MusicBrainz، وقص الغلاف مربّع. */
object TagLogic {
    data class Tags(val artist: String, val title: String)

    private val NOISE = Regex(
        "official|video|lyrics?|audio|visuali[sz]er|\\bhd\\b|\\b4k\\b|\\bmv\\b|clip|remaster|كليب|رسمي|حصري|بجودة|كلمات",
        RegexOption.IGNORE_CASE,
    )

    private fun stripNoise(s: String): String {
        var t = s
        // أقواس فيها كلمات زيادة: (Official Video) [HD] 【MV】
        t = Regex("[\\(\\[\\{【][^\\)\\]\\}】]*[\\)\\]\\}】]").replace(t) { if (NOISE.containsMatchIn(it.value)) "" else it.value }
        // ذيل بعد | أو // فيه زوايد
        t = Regex("\\s*[|／/]{1,2}\\s*(.*)$").replace(t) { if (NOISE.containsMatchIn(it.groupValues[1])) "" else it.value }
        return t.replace(Regex("\\s+"), " ").trim().trim('-', '–', '—', ' ')
    }

    fun cleanChannel(c: String): String =
        c.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*VEVO$", RegexOption.IGNORE_CASE), "").trim()

    fun split(rawTitle: String, channel: String?): Tags {
        val t = stripNoise(rawTitle)
        val m = Regex("^(.{1,80}?)\\s+[-–—]\\s+(.+)$").find(t)
        if (m != null) return Tags(m.groupValues[1].trim(), m.groupValues[2].trim())
        return Tags(channel?.let { cleanChannel(it) }.orEmpty(), t)
    }

    private fun lucene(s: String) = s.replace("\"", " ").replace("\\", " ").replace(Regex("\\s+"), " ").trim()

    /** رابط بحث MusicBrainz (JSON). الاستخدام: User-Agent واضح مطلوب من سياستهم، وطلب واحد في الثانية بالكتير. */
    fun musicBrainzUrl(tags: Tags): String? {
        if (tags.title.isBlank()) return null
        val q = buildString {
            append("recording:\"").append(lucene(tags.title)).append('"')
            if (tags.artist.isNotBlank()) append(" AND artist:\"").append(lucene(tags.artist)).append('"')
        }
        return "https://musicbrainz.org/ws/2/recording/?fmt=json&limit=3&query=" + URLEncoder.encode(q, "UTF-8")
    }

    /** فلتر ffmpeg بيقص الصورة مربّعة من النص (-vf للغلاف). */
    const val SQUARE_COVER_FILTER = "crop='min(iw,ih)':'min(iw,ih)'"
}

/** ReplayGain: بدل loudnorm (إعادة ترميز) بنقيس ونكتب التاج بس. المرجع -18 LUFS (ReplayGain 2.0). */
object ReplayGainLogic {
    const val TARGET_LUFS = -18.0
    const val MAX_GAIN = 24.0

    fun measureArgs(input: String) = listOf("-hide_banner", "-nostats", "-i", input, "-af", "ebur128=framelog=quiet", "-f", "null", "-")

    /** من ملخّص ebur128 في آخر خرج ffmpeg: "I:  -14.2 LUFS". بياخد آخر ظهور (الملخّص). */
    fun parseIntegrated(out: String): Double? =
        Regex("\\bI:\\s+(-?\\d+(?:\\.\\d+)?)\\s+LUFS").findAll(out).lastOrNull()?.groupValues?.get(1)?.toDoubleOrNull()

    fun gainDb(measuredLufs: Double, target: Double = TARGET_LUFS): Double =
        (Math.round((target - measuredLufs) * 100.0) / 100.0).coerceIn(-MAX_GAIN, MAX_GAIN)

    fun gainTag(gain: Double) = String.format(Locale.ROOT, "%.2f dB", gain)

    /** وسائط -metadata للتاج (ffmpeg بيحوّلها لـ TXXX في MP3 وVorbis comment في Opus/FLAC). */
    fun tagArgs(gain: Double) = listOf("-metadata", "REPLAYGAIN_TRACK_GAIN=" + gainTag(gain))
}

/** اكتشاف نفس الأغنية بصيغتين: عنوان مطبّع + مدة متقاربة. */
object DupSongLogic {
    data class Song(val id: String, val title: String, val durationSec: Int, val sizeBytes: Long)

    private val NOISE = Regex("official|video|lyrics?|audio|\\bhd\\b|\\b4k\\b|remaster(ed)?|كليب|رسمي", RegexOption.IGNORE_CASE)

    fun titleKey(title: String): String {
        var t = Regex("[\\(\\[\\{][^\\)\\]\\}]*[\\)\\]\\}]").replace(title) { if (NOISE.containsMatchIn(it.value)) "" else it.value }
        t = IdeaText.norm(t)
        return t.filter { it.isLetterOrDigit() }
    }

    /** مجموعات فيها أكتر من أغنية. المدة لازم تتقارب (فرق ≤ tol ثانية)؛ المدة المجهولة (≤0) بتتقارن بالعنوان بس. */
    fun groups(songs: List<Song>, tol: Int = 3): List<List<Song>> {
        val out = ArrayList<List<Song>>()
        for ((key, same) in songs.groupBy { titleKey(it.title) }) {
            if (key.isEmpty() || same.size < 2) continue
            val clusters = ArrayList<MutableList<Song>>()
            for (s in same.sortedBy { it.durationSec }) {
                val c = clusters.firstOrNull { cl ->
                    val ref = cl.first().durationSec
                    s.durationSec <= 0 || ref <= 0 || Math.abs(s.durationSec - ref) <= tol
                }
                if (c != null) c.add(s) else clusters.add(mutableListOf(s))
            }
            clusters.filter { it.size > 1 }.forEach { out.add(it) }
        }
        return out
    }

    /** بنحتفظ بأكبر حجم (غالبًا أعلى جودة) والباقي مرشّح للحذف. */
    fun removable(group: List<Song>): List<Song> {
        val keep = group.maxByOrNull { it.sizeBytes } ?: return emptyList()
        return group.filter { it !== keep }
    }
}

/**
 * ضغط الفيديو لـ HEVC. تنبيه: لازم تتأكد إن FFmpeg اللي جوّا مكتبة youtubedl-android فيه libx265
 * (`ffmpeg -encoders | grep 265`)، ولو مفيش الزر يتخفّى. والترميز على الموبايل بطيء وبيسخّن.
 */
object CompressLogic {
    const val ENCODER = "libx265"
    val CRFS = listOf(23, 26, 28, 30)
    const val DEFAULT_CRF = 28

    fun clampCrf(c: Int) = if (c in CRFS) c else DEFAULT_CRF

    fun worthCompressing(codec: String?): Boolean {
        val c = codec?.lowercase(Locale.ROOT).orEmpty()
        return !(c.startsWith("hevc") || c.startsWith("h265") || c.startsWith("av1") || c.startsWith("av01") || c.startsWith("hev1") || c.startsWith("hvc1"))
    }

    /** تقدير تقريبي للتوفير (نسبة من الحجم) حسب الكودك الحالي. مش وعد: بيتحقق بعد الضغط ويتشال لو الناتج أكبر. */
    fun estimateSaved(sizeBytes: Long, codec: String?): Long {
        if (sizeBytes <= 0 || !worthCompressing(codec)) return 0
        val c = codec?.lowercase(Locale.ROOT).orEmpty()
        val frac = when { c.startsWith("avc") || c.startsWith("h264") -> 0.45; c.startsWith("vp9") || c.startsWith("vp09") -> 0.15; else -> 0.30 }
        return (sizeBytes * frac).toLong()
    }

    fun args(input: String, output: String, crf: Int = DEFAULT_CRF) = listOf(
        "-y", "-i", input, "-map", "0:v:0", "-map", "0:a?", "-c:v", ENCODER, "-crf", clampCrf(crf).toString(),
        "-preset", "veryfast", "-tag:v", "hvc1", "-c:a", "copy", "-movflags", "+faststart", output,
    )

    /** النتيجة بتتقبل بس لو أصغر فعلًا من الأصل بهامش 5%. */
    fun accept(originalBytes: Long, newBytes: Long) = originalBytes > 0 && newBytes > 0 && newBytes <= originalBytes * 0.95

    fun outputName(name: String): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        return "$base [hevc].mp4"
    }
}

/** قص مقطع قصير وتصديره: GIF أو ريل 9:16. */
object ClipExportLogic {
    const val MAX_GIF_SEC = 20.0
    const val MAX_REEL_SEC = 90.0

    /** "45" / "1:05" / "1:02:03" / "1:05.5" ← ثواني، أو null. */
    fun parseTime(s: String): Double? {
        val parts = s.trim().split(':')
        if (parts.isEmpty() || parts.size > 3 || parts.any { it.isEmpty() || !Regex("\\d+(\\.\\d+)?").matches(it) }) return null
        var total = 0.0
        for (p in parts) total = total * 60 + p.toDouble()
        return total
    }

    fun validate(start: Double, end: Double, maxSec: Double): Boolean = start >= 0 && end > start && end - start <= maxSec

    private fun sec(d: Double) = String.format(Locale.ROOT, "%.2f", d)

    fun gifArgs(input: String, output: String, start: Double, end: Double, width: Int = 480, fps: Int = 12): List<String>? {
        if (!validate(start, end, MAX_GIF_SEC)) return null
        val w = width.coerceIn(120, 720); val f = fps.coerceIn(5, 20)
        val vf = "fps=$f,scale=$w:-1:flags=lanczos,split[s0][s1];[s0]palettegen[p];[s1][p]paletteuse"
        return listOf("-y", "-ss", sec(start), "-to", sec(end), "-i", input, "-an", "-vf", vf, "-loop", "0", output)
    }

    fun reelArgs(input: String, output: String, start: Double, end: Double): List<String>? {
        if (!validate(start, end, MAX_REEL_SEC)) return null
        val vf = "crop='min(iw,ih*9/16)':ih,scale=1080:1920:force_original_aspect_ratio=decrease,pad=1080:1920:(ow-iw)/2:(oh-ih)/2"
        return listOf("-y", "-ss", sec(start), "-to", sec(end), "-i", input, "-vf", vf, "-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-movflags", "+faststart", output)
    }
}

/**
 * ترجمة الترجمة لعربي: لو العربي موجود (يدوي أو تلقائي) ناخده، وإلا نطلب ترجمة تلقائية من لغة المصدر.
 * تنبيه: صيغة كود الترجمة التلقائية في yt-dlp (`ar-en` = عربي مترجم من الإنجليزي) لازم تتجرّب على لينك حقيقي
 * (`yt-dlp --list-subs`) قبل ما تتعتمد؛ ولو الموقع رفض الطلب الفيديو بينزل من غير ترجمة.
 */
object SubTranslateLogic {
    fun pick(target: String, manual: Set<String>, auto: Set<String>, sourceLang: String?): String? {
        val t = target.lowercase(Locale.ROOT)
        fun has(set: Set<String>) = set.any { it.lowercase(Locale.ROOT) == t }
        if (has(manual)) return t
        if (has(auto)) return t
        val src = sourceLang?.lowercase(Locale.ROOT)?.substringBefore('-')?.takeIf { it.isNotEmpty() && it != t } ?: return null
        val canTranslateFrom = manual.any { it.lowercase(Locale.ROOT) == src } || auto.any { it.lowercase(Locale.ROOT).startsWith(src) }
        return if (canTranslateFrom) "$t-$src" else null
    }
}
