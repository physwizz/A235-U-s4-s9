package com.projectzest.downloader

import java.security.SecureRandom
import java.util.Locale

/** اختيار فصول محددة من فيديو طويل: بيحوّل الفصول المختارة لمقاطع تتحمّل بـ --download-sections. */
object ChapterPickLogic {
    data class Chapter(val title: String, val startSec: Double, val endSec: Double)

    /** يدمج الفصول المختارة المتتالية في مقطع واحد، ويرجّع وسائط yt-dlp لكل مقطع ("*من-إلى" بالثواني). */
    fun sections(chapters: List<Chapter>, picked: Set<Int>): List<String> {
        val sel = chapters.withIndex().filter { it.index in picked && it.value.endSec > it.value.startSec }.map { it.value }.sortedBy { it.startSec }
        val merged = ArrayList<Chapter>()
        for (c in sel) {
            val last = merged.lastOrNull()
            if (last != null && c.startSec - last.endSec <= 0.5) merged[merged.size - 1] = last.copy(endSec = maxOf(last.endSec, c.endSec)) else merged.add(c)
        }
        return merged.map { String.format(Locale.ROOT, "*%.2f-%.2f", it.startSec, it.endSec) }
    }

    fun totalSec(chapters: List<Chapter>, picked: Set<Int>): Double =
        chapters.withIndex().filter { it.index in picked }.sumOf { (it.value.endSec - it.value.startSec).coerceAtLeast(0.0) }

    fun args(sections: List<String>): List<String> = sections.flatMap { listOf("--download-sections", it) }
}

/** اقتراح جودة من سرعة النت المقاسة (بايت/ثانية) ومدة الفيديو: أعلى جودة تنزل في وقت معقول. */
object SpeedQualityLogic {
    val HEIGHTS = listOf(1080, 720, 480, 360)
    /** تقدير تقريبي لمعدل البت (ميجابت/ث) لكل ارتفاع. */
    private fun mbps(h: Int) = when { h >= 1080 -> 5.0; h >= 720 -> 2.5; h >= 480 -> 1.2; else -> 0.7 }

    /** maxMinutes = أقصى وقت تحميل مقبول. لو النت أبطأ من أقل جودة بنرجّع 360. */
    fun suggest(speedBytesPerSec: Long, durationSec: Int, maxMinutes: Int = 10): Int {
        if (speedBytesPerSec <= 0 || durationSec <= 0) return 720
        for (h in HEIGHTS) {
            val bytes = mbps(h) * 1_000_000 / 8 * durationSec
            if (bytes / speedBytesPerSec <= maxMinutes * 60) return h
        }
        return 360
    }

    /** سرعة من قياس: بايت اتنزلوا في مدة. متوسط بسيط مع تجاهل القياسات القصيرة جدًا. */
    fun speed(bytes: Long, ms: Long): Long = if (ms < 500 || bytes <= 0) 0 else bytes * 1000 / ms
}

/** وسوم لكل تحميل + بحث بيها. */
object TagsLogic {
    const val MAX_TAGS = 8
    const val MAX_LEN = 24

    fun clean(t: String): String = IdeaText.norm(t.replace(Regex("[\\t\\r\\n,#]"), " ")).take(MAX_LEN).trim()

    fun add(tags: Set<String>, t: String): Set<String> = clean(t).let { if (it.isEmpty() || tags.size >= MAX_TAGS) tags else tags + it }

    fun filter(items: Map<String, Set<String>>, wanted: Set<String>): List<String> {
        val w = wanted.map { clean(it) }.filter { it.isNotEmpty() }.toSet()
        return if (w.isEmpty()) items.keys.toList() else items.filter { it.value.containsAll(w) }.keys.toList()
    }

    /** كل الوسوم المستخدمة مع عددها، الأكتر أول. */
    fun counts(items: Map<String, Set<String>>): List<Pair<String, Int>> =
        items.values.flatten().groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    fun serialize(items: Map<String, Set<String>>) = items.filter { it.value.isNotEmpty() }.entries.joinToString("\n") { (k, v) -> k.replace(Regex("[\\t\\r\\n]"), "") + "\t" + v.joinToString(",") }
    fun parse(text: String?): Map<String, Set<String>> = text.orEmpty().lines().mapNotNull {
        val f = it.split('\t', limit = 2)
        if (f.size < 2 || f[0].isEmpty()) null else f[0] to f[1].split(',').map { s -> clean(s) }.filter { s -> s.isNotEmpty() }.take(MAX_TAGS).toSet()
    }.toMap()
}

/** تجميع التحميلات حسب القناة: عدد وحجم لكل قناة. */
object ChannelGroupLogic {
    data class Item(val channel: String?, val sizeBytes: Long)
    data class Group(val channel: String, val count: Int, val sizeBytes: Long)

    const val UNKNOWN = ""

    fun groups(items: List<Item>): List<Group> =
        items.groupBy { IdeaText.norm(it.channel.orEmpty()) }.map { (k, v) ->
            Group(if (k.isEmpty()) UNKNOWN else v.first { !it.channel.isNullOrBlank() }.channel!!.trim(), v.size, v.sumOf { it.sizeBytes.coerceAtLeast(0) })
        }.sortedWith(compareBy<Group> { it.channel == UNKNOWN }.thenByDescending { it.count }.thenBy { it.channel })
}

/** ترجمة WebVTT/SRT لنص قابل للبحث: بحث بكلمة بيرجّع الثانية اللي اتقالت فيها. */
object TranscriptLogic {
    data class Cue(val startSec: Double, val text: String)

    private val TIME = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})\\s*-->")

    fun parse(vtt: String): List<Cue> {
        val out = ArrayList<Cue>()
        var start = -1.0; val buf = StringBuilder()
        fun flush() { if (start >= 0 && buf.isNotBlank()) out.add(Cue(start, buf.toString().trim())); buf.setLength(0); start = -1.0 }
        for (raw in vtt.lines()) {
            val line = raw.trim()
            val m = TIME.find(line)
            if (m != null) {
                flush()
                val h = m.groupValues[1].ifEmpty { "0" }.toInt(); val mi = m.groupValues[2].toInt(); val s = m.groupValues[3].toInt()
                val ms = m.groupValues[4].padEnd(3, '0').take(3).toInt()
                start = h * 3600.0 + mi * 60 + s + ms / 1000.0
            } else if (line.isEmpty()) flush()
            else if (start >= 0) {
                val t = line.replace(Regex("<[^>]+>"), "").trim()
                if (t.isNotEmpty() && !(buf.isNotEmpty() && buf.endsWith(t))) { if (buf.isNotEmpty()) buf.append(' '); buf.append(t) }
            }
        }
        flush()
        // ترجمة يوتيوب التلقائية بتكرّر السطر في الكيو اللي بعده؛ بنشيل المكرر المتتالي
        return out.filterIndexed { i, c -> i == 0 || out[i - 1].text != c.text }
    }

    fun search(cues: List<Cue>, query: String, limit: Int = 20): List<Cue> {
        val words = IdeaText.norm(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return cues.filter { c -> IdeaText.norm(c.text).let { t -> words.all { it in t } } }.take(limit)
    }

    fun stamp(sec: Double): String {
        val t = sec.toInt(); val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

/** مشاركة ملف على الواي فاي المحلي: رابط بتوكن عشوائي، والمسار بيتفحص (مفيش خروج برّه الملف المشارَك). */
object LocalShareLogic {
    const val PORT_MIN = 20000
    const val PORT_MAX = 60000

    fun token(rnd: SecureRandom = SecureRandom()): String {
        val b = ByteArray(12).also(rnd::nextBytes)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun url(ip: String, port: Int, token: String): String? =
        if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(ip) && port in 1024..65535 && Regex("^[0-9a-f]{24}$").matches(token)) "http://$ip:$port/$token" else null

    /** الطلب لازم يكون بالظبط /<token> (أو /<token>/ ) ومن غير أي زيادة. */
    fun authorize(requestPath: String, token: String): Boolean {
        val p = requestPath.substringBefore('?')
        return token.isNotEmpty() && (p == "/$token" || p == "/$token/")
    }

    fun port(rnd: SecureRandom = SecureRandom()): Int = PORT_MIN + rnd.nextInt(PORT_MAX - PORT_MIN)
}
