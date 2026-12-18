package com.projectzest.log

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.util.Collections

/**
 * تسجيل مستمر في ملفات دوّارة: log.0.txt هو الحالي، والأكبر رقماً هو الأقدم.
 * لما الحالي يوصل maxBytes بنزحزح الملفات ونمسح الأقدم، فالمساحة محدودة بـ maxBytes × maxFiles.
 * كود صافي (من غير أندرويد) وكل الدوال synchronized: القارئ بيكتب من thread والشاشة بتقرا/تمسح من تاني.
 */
class RotatingLog(private val dir: File, private val maxBytes: Long = 2L * 1024 * 1024, private val maxFiles: Int = 5) {
    private var out: OutputStream? = null
    private var size = 0L

    private fun file(n: Int) = File(dir, "log.$n.txt")

    /** أخطاء الكتابة (مساحة خلصت مثلاً) ما بتوقّفش المراقبة: بنحاول تاني مع السطر اللي بعده. */
    @Synchronized fun write(line: String) {
        try {
            val b = (line + "\n").toByteArray(Charsets.UTF_8)
            if (out == null) open()
            if (size > 0 && size + b.size > maxBytes) rotate()
            out?.write(b)
            size += b.size
        } catch (e: IOException) { close() }
    }

    @Synchronized fun flush() {
        try { out?.flush() } catch (e: IOException) { close() }
    }

    @Synchronized fun close() {
        try { out?.close() } catch (e: IOException) { }
        out = null
    }

    @Synchronized fun clear() {
        close()
        for (n in 0 until maxFiles) file(n).delete()
    }

    /**
     * بيمسح ملفات التسجيل الأقدم من [maxAgeMs] (التسجيل خام من غير Redact، فمش المفروض يفضل للأبد).
     * بيرجّع عدد الملفات اللي اتمسحت. الكتابة بتكمّل بعدها عادي (الملف بيتفتح من جديد عند أول سطر).
     */
    @Synchronized fun purgeOlderThan(maxAgeMs: Long, now: Long = System.currentTimeMillis()): Int {
        close()
        var n = 0
        for (i in 0 until maxFiles) {
            val f = file(i)
            if (f.exists() && now - f.lastModified() > maxAgeMs && f.delete()) n++
        }
        return n
    }

    @Synchronized fun totalBytes(): Long {
        flush()
        return (0 until maxFiles).sumOf { file(it).length() }
    }

    /** كل التسجيل كـ stream واحد من الأقدم للأحدث، أو null لو مفيش. */
    @Synchronized fun openAll(): InputStream? {
        flush()
        val streams = (maxFiles - 1 downTo 0).map { file(it) }.filter { it.length() > 0 }.map { it.inputStream() }
        return if (streams.isEmpty()) null else SequenceInputStream(Collections.enumeration(streams))
    }

    private fun open() {
        dir.mkdirs()
        val f = file(0)
        size = f.length()
        out = FileOutputStream(f, true).buffered()
    }

    private fun rotate() {
        close()
        file(maxFiles - 1).delete()
        for (n in maxFiles - 2 downTo 0) if (file(n).exists()) file(n).renameTo(file(n + 1))
        open()
    }
}

/** أول سطر لكل كراش (Java أو native) بصيغة threadtime. كل كراش ليه سطر واحد، فبنعدّ بيه من غير تكرار. */
object CrashLines {
    private val re = Regex("""\s(?:E\s+AndroidRuntime\s*:\s+(?:\*\*\*\s+)?FATAL EXCEPTION|F\s+libc\s*:\s+Fatal signal\s)""")
    fun isCrashStart(line: String): Boolean = re.containsMatchIn(line)
}

/** عدّاد يومي: بيصفّر لوحده لما اليوم يتغيّر. */
data class DayCount(val day: String, val count: Int) {
    fun hit(today: String) = DayCount(today, on(today) + 1)
    fun on(today: String): Int = if (day == today) count else 0
}
