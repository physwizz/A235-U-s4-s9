package com.projectzest.log

import android.content.Context
import android.os.DropBoxManager

/**
 * تاريخ الكراشات من DropBoxManager (بيفضل بعد ما logcat buffer يتمسح). محتاج READ_LOGS (نفس أمر adb).
 * بالروت (readRoot) بنقرا ملفات /data/system/dropbox مباشرة.
 * كل entry بيتحط بعد سطر فاصل بنفس صيغة اللوج عشان الـ Analyzer يشوفه.
 */
object DropBox {
    private val TAGS = listOf("data_app_crash", "data_app_anr", "system_app_crash", "system_app_anr", "data_app_native_crash", "system_app_native_crash")
    private const val MAX_ENTRY_BYTES = 64 * 1024
    private const val MAX_ENTRIES = 40

    fun read(ctx: Context): String = try {
        val dbm = ctx.getSystemService(Context.DROPBOX_SERVICE) as DropBoxManager
        val all = ArrayList<Pair<Long, String>>()
        for (tag in TAGS) {
            var since = 0L
            var n = 0
            while (n++ < MAX_ENTRIES) {
                val e = dbm.getNextEntry(tag, since) ?: break
                try {
                    since = e.timeMillis
                    val t = e.getText(MAX_ENTRY_BYTES).orEmpty()
                    if (t.isNotBlank()) all += e.timeMillis to render(tag, e.timeMillis, t)
                } finally { e.close() }
            }
        }
        // الأحدث في الآخر، زي اللوج العادي
        all.sortedBy { it.first }.takeLast(MAX_ENTRIES).joinToString("\n") { it.second }
    } catch (e: SecurityException) { "" } catch (e: Exception) { "" }

    /** اسم ملف في /data/system/dropbox: tag@timeMillis.txt أو .txt.gz (الـ .dat و.lost بنتخطاهم). */
    private val fileRe = Regex("""^((?:data|system)_app_(?:crash|anr|native_crash))@(\d+)\.txt(?:\.gz)?$""")

    /** من خرج ls: (اسم الملف، tag، الوقت) للملفات اللي تهمنا، الأحدث الأول. */
    fun pickFiles(listing: String, max: Int = MAX_ENTRIES): List<Triple<String, String, Long>> =
        listing.lineSequence().map { it.trim() }
            .mapNotNull { n -> fileRe.matchEntire(n)?.let { Triple(n, it.groupValues[1], it.groupValues[2].toLong()) } }
            .sortedByDescending { it.third }.take(max).toList()

    /**
     * بالروت: بنقرا الملفات نفسها من /data/system/dropbox (بتشتغل حتى لو الـ API رافض أو مفيش READ_LOGS).
     * الـ .gz بيتفك تلقائياً بـ Io.
     */
    fun readRoot(): String {
        val dir = "/data/system/dropbox"
        val listing = Root.run("ls $dir 2>/dev/null", 1_000_000) ?: return ""
        val all = ArrayList<Pair<Long, String>>()
        for ((name, tag, time) in pickFiles(listing)) {
            val bytes = Root.readFile("$dir/$name") ?: continue
            val t = try { Io.readText(java.io.ByteArrayInputStream(bytes), MAX_ENTRY_BYTES, keepTail = false).text } catch (e: Exception) { "" }
            if (t.isNotBlank()) all += time to render(tag, time, t)
        }
        return all.sortedBy { it.first }.joinToString("\n") { it.second }
    }

    private var seq = 0

    private fun render(tag: String, time: Long, text: String): String {
        val ts = java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(time))
        val pid = 40000 + (seq++ % 20000)   // pid مختلف لكل entry عشان الـ Analyzer ما يدمجهمش
        fun l(msg: String) = "$ts  $pid  $pid E DropBox: $msg"
        val head = StringBuilder(l("===== $tag ====="))
        // كراش Java في DropBox مفيهوش FATAL EXCEPTION، فبنضيفه عشان الـ Analyzer يبدأ منه
        if (tag.endsWith("_crash") && !tag.contains("native")) head.append("\n").append(l("FATAL EXCEPTION: main"))
        return head.append("\n").append(text.lineSequence().joinToString("\n") { l(it) }).toString()
    }
}
