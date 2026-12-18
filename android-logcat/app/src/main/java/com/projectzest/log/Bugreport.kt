package com.projectzest.log

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * bugreport.zip: الملف الأساسي (bugreport-*.txt) ممكن يبقى 100MB، فبناخد الأقسام المهمة بس
 * (logcat والكراشات والكيرنل وANR وtombstones) بدل ما نقطع الملف ونضيّع الـ logcat اللي في نصه.
 * صافي من غير أندرويد (بيستخدمه الـ CLI كمان). الالتقاط نفسه (bugreportz) في Root.kt.
 */
object Bugreport {
    private val secRe = Regex("""^------ (.*) ------\s*$""")
    private val keepRe = Regex("""^(SYSTEM LOG|CRASH LOG|KERNEL LOG|LAST KMSG|LAST LOGCAT|VM TRACES|ANR FILES|TOMBSTONE|DROPBOX SYSTEM)""")
    /** dumpstate بيستخدم "-v uid" فبيبقى فيه عمود زيادة قبل الـ pid: بنشيله عشان الـ Analyzer يفهم السطر. */
    private val uidRe = Regex("""^(\d\d-\d\d\s+[\d:.]+)\s+\S+\s+(\d+\s+\d+\s+[VDIWEF]\s)""")

    fun isMain(name: String): Boolean {
        val n = name.substringAfterLast('/').lowercase()
        return n.startsWith("bugreport") && n.endsWith(".txt")
    }

    /** null لو ده مش bugreport (مفيش ملف bugreport-*.txt جوه الـ zip). */
    fun readZip(input: InputStream, max: Int = 5_000_000): String? =
        ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null && !isMain(e.name)) e = z.nextEntry
            if (e == null) null else filter(z.bufferedReader(Charsets.UTF_8).lineSequence(), max)
        }

    fun filter(lines: Sequence<String>, max: Int = 5_000_000): String {
        val sb = StringBuilder()
        var keep = false
        for (l in lines) {
            val h = secRe.matchEntire(l)
            if (h != null) {
                keep = keepRe.containsMatchIn(h.groupValues[1])
                if (keep) sb.append("=== ").append(h.groupValues[1]).append('\n')
                continue
            }
            if (!keep) continue
            sb.append(uidRe.replaceFirst(l, "$1 $2")).append('\n')
            if (sb.length > max * 2) sb.delete(0, sb.length - max)   // الأحدث في الآخر
        }
        if (sb.length > max) sb.delete(0, sb.length - max)
        return sb.toString()
    }
}
