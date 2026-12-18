package com.projectzest.log

const val SEV_CRASH = 0
const val SEV_HANG = 1
const val SEV_SYSTEM = 2
const val SEV_PERF = 3

/**
 * قاعدة تشخيص قابلة للتخصيص (من assets/rules.json أو ملف المستخدم).
 * scope = "exception": بتتطابق مع اسم الاستثناء + رسالته في كراش Java.
 * scope = "line": بتتطابق مع أي سطر في اللوج وبتطلّع Finding مستقل.
 */
data class RuleDef(
    val pattern: String,
    val why: String,
    val fix: String,
    val scope: String = "exception",
    val title: String = "",
    val kind: String = "",
    val whyEn: String = "",
    val fixEn: String = "",
    val titleEn: String = "",
    val kindEn: String = "",
)

data class Finding(
    val kind: String,
    val title: String,
    val message: String,
    val why: String,
    val fix: String,
    val frame: String?,
    val trace: String,
    val count: Int = 1,
    val severity: Int = SEV_CRASH,
    val pkg: String = "",
    val index: Int = 0,
    val time: String = "",
    val context: List<String> = emptyList(),
) {
    /** بيتحسب مرة واحدة (بيتستخدم كمفتاح في LazyColumn وفي التجميع والمقارنة). */
    val sig: String = "$kind|$title|${message.take(80)}|$frame"

    val group: String
        get() = when (severity) {
            SEV_CRASH -> tr("كراشات", "Crashes")
            SEV_HANG -> tr("تجمّد / ANR", "Hangs / ANR")
            SEV_SYSTEM -> tr("نظام", "System")
            else -> tr("أداء", "Performance")
        }

    fun summary(): String = buildString {
        append("$kind: $title")
        if (count > 1) append(" (x$count)")
        if (message.isNotBlank()) append("\n$message")
        append(tr("\nالسبب: $why\nالحل: $fix", "\nCause: $why\nFix: $fix"))
        if (frame != null) append(tr("\nالمكان: $frame", "\nLocation: $frame"))
    }

    fun markdown(): String = buildString {
        appendLine("### $kind: $title")
        if (count > 1) appendLine(tr("حصل $count مرة", "Happened $count times"))
        if (pkg.isNotBlank()) appendLine(tr("**التطبيق:** `$pkg`", "**App:** `$pkg`"))
        if (time.isNotBlank()) appendLine(tr("**الوقت:** $time", "**Time:** $time"))
        if (message.isNotBlank()) appendLine("`" + message.take(300) + "`")
        appendLine()
        appendLine(tr("**السبب المحتمل:** $why", "**Likely cause:** $why"))
        appendLine(tr("**الحل المقترح:** $fix", "**Suggested fix:** $fix"))
        if (frame != null) appendLine(tr("**المكان:** `$frame`", "**Location:** `$frame`"))
        if (trace.isNotBlank()) {
            appendLine()
            appendLine("```")
            appendLine(trace.lines().take(40).joinToString("\n"))
            appendLine("```")
        }
        if (context.isNotEmpty()) {
            appendLine()
            appendLine(tr("**السياق قبل المشكلة:**", "**Context before the problem:**"))
            appendLine("```")
            appendLine(context.takeLast(10).joinToString("\n"))
            appendLine("```")
        }
    }

    fun issueTitle(): String = "[$kind] $title"
}
