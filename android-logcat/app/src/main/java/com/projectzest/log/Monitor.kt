package com.projectzest.log

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** منطق المراقبة الصافي (من غير أندرويد): الفلتر، تتبع الكراشات، "اللي قبل الكراش"، الإحصائيات، التصدير. */

/** only فاضية = كل التطبيقات. muted بتتكتم حتى لو في only. */
data class AppFilter(val only: Set<String> = emptySet(), val muted: Set<String> = emptySet()) {
    fun allows(pkg: String): Boolean =
        muted.none { matches(it, pkg) } && (only.isEmpty() || only.any { matches(it, pkg) })

    companion object {
        fun parse(text: String): Set<String> = text.split(',', '،', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        /** pkg ممكن يكون عملية فرعية (app:service)، أو اسم native مقصوص من أوله (15 حرف). */
        private fun matches(entry: String, pkg: String) =
            pkg.isNotEmpty() && (pkg == entry || pkg.startsWith("$entry:") || (pkg.length >= 15 && entry.endsWith(pkg)))
    }
}

/** بياخد الأسطر واحد واحد ويطلّع اسم التطبيق لكل كراش مرة واحدة ("" = مش معروف). */
class CrashTracker {
    private var pid: String? = null
    private var waited = 0

    fun feed(line: String): List<String> {
        val out = ArrayList<String>(1)
        if (CrashLines.isCrashStart(line)) {
            out += flush()
            when {
                "Fatal signal" in line -> out += nativeRe.find(line)?.groupValues?.get(1).orEmpty()
                "IN SYSTEM PROCESS" in line -> out += "system_server"
                else -> { pid = pidRe.find(line)?.groupValues?.get(1).orEmpty(); waited = 0 }
            }
        } else if (pid != null) {
            val m = processRe.find(line)
            if (m != null && m.groupValues[2] == pid) { out += m.groupValues[1]; pid = null }
            else if (++waited > 20) out += flush()
        }
        return out
    }

    /** كراش مستني سطر Process ومجاش. */
    fun flush(): List<String> {
        if (pid == null) return emptyList()
        pid = null
        return listOf("")
    }

    private companion object {
        val pidRe = Regex("""^\S+\s+\S+\s+(\d+)""")
        val processRe = Regex("""AndroidRuntime\s*:\s+Process:\s*([\w.:]+), PID: (\d+)""")
        val nativeRe = Regex("""\bpid \d+ \(([^)]*)\)""")
    }
}

object Timeline {
    private val timeRe = Regex("""^(\d\d)-(\d\d)\s+(\d\d):(\d\d):(\d\d)\.(\d{3})""")
    private val monthStart = intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)
    private const val DAY = 86_400_000L

    private fun millis(line: String): Long? {
        val v = timeRe.find(line)?.groupValues ?: return null
        val month = v[1].toInt()
        if (month !in 1..12) return null
        val day = monthStart[month - 1] + v[2].toInt() - 1
        return day * DAY + ((v[3].toLong() * 60 + v[4].toLong()) * 60 + v[5].toLong()) * 1000 + v[6].toLong()
    }

    /**
     * الأسطر اللي في آخر windowMs قبل أول سطر وقته = time (ومعاها السطر ده)، بحد أقصى max سطر.
     * null = الوقت ده مش في التسجيل.
     */
    fun before(lines: Sequence<String>, time: String, windowMs: Long = 60_000, max: Int = 600): List<String>? {
        val target = millis(time) ?: return null
        val kept = ArrayDeque<String>()
        for (line in lines) {
            val t = millis(line)
            var age = if (t == null) null else target - t
            if (age != null && age < -300 * DAY) age += 366 * DAY   // ديسمبر قبل يناير
            if (age == null) { if (kept.isNotEmpty()) kept.addLast(line) }
            else if (age in 0..windowMs) kept.addLast(line)
            if (kept.size > max) kept.removeFirst()
            if (line.startsWith(time)) return kept.toList()
        }
        return null
    }
}

object CrashStats {
    private const val DAY = 86_400_000L

    data class Event(val at: Long, val pkg: String, val version: String) {
        fun encode() = "$at\t$pkg\t${version.replace('\t', ' ').replace('\n', ' ')}"
    }

    class Row(val pkg: String, val week: Int, val previous: Int, val versions: Map<String, Int>)

    fun decode(line: String): Event? {
        val p = line.split('\t')
        return if (p.size == 3) p[0].toLongOrNull()?.let { Event(it, p[1], p[2]) } else null
    }

    /** آخر 7 أيام مقابل الـ 7 اللي قبلهم. versions = كراشات الأسبوعين لكل إصدار بترتيب ظهوره. */
    fun summary(events: List<Event>, now: Long): List<Row> =
        events.filter { now - it.at < 14 * DAY }.sortedBy { it.at }.groupBy { it.pkg }.map { (pkg, es) ->
            val week = es.count { now - it.at < 7 * DAY }
            val versions = es.filter { it.version.isNotEmpty() }.groupingBy { it.version }.eachCount()
            Row(pkg, week, es.size - week, versions)
        }.sortedWith(compareByDescending<Row> { it.week }.thenByDescending { it.previous })

    fun text(rows: List<Row>): String = rows.joinToString("\n\n") { r ->
        r.pkg.ifBlank { tr("غير معروف", "Unknown") } + tr("\nآخر 7 أيام: ${r.week} · الـ 7 اللي قبلهم: ${r.previous}", "\nLast 7 days: ${r.week} · the 7 before: ${r.previous}") +
            r.versions.entries.joinToString("") { tr("\n  إصدار ${it.key}: ${it.value}", "\n  Version ${it.key}: ${it.value}") }
    }
}

object RecordExport {
    /** zip فيه التسجيل بعد Redact سطر بسطر. */
    fun zip(input: InputStream, out: OutputStream) {
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("logcat-record.txt"))
            input.bufferedReader().useLines { lines ->
                for (l in lines) z.write((Redact.apply(l) + "\n").toByteArray(Charsets.UTF_8))
            }
            z.closeEntry()
        }
    }
}
