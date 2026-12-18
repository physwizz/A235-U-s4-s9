package com.projectzest.log

/** بيربط الكراش/ANR بأحداث حصلت قبله (ذاكرة، حرارة، شبكة، مساحة، SELinux...) من سياق "قبل المشكلة". */
object Correlate {
    private class Sig(val re: Regex, val note: String)

    private val sigs = listOf(
        Sig(Regex("OutOfMemoryError|Out of memory|GC_FOR_ALLOC|Clamp target GC heap|Throwing OutOfMemory", RegexOption.IGNORE_CASE),
            tr("ضغط ذاكرة قبل المشكلة (OOM/GC): الأرجح إن الكراش ناتج عن قلة الذاكرة.", "Memory pressure before the problem (OOM/GC): the crash was most likely caused by low memory.")),
        Sig(Regex("lowmemorykiller|lmkd|Low on memory|killing .* adj", RegexOption.IGNORE_CASE),
            tr("النظام كان بيقتل عمليات لقلة الرامات (LMK) وقتها.", "The system was killing processes due to low RAM (LMK) at that time.")),
        Sig(Regex("thermal|Temperature too high|overheat|throttl", RegexOption.IGNORE_CASE),
            tr("الجهاز كان سخن (thermal throttling) وقت الحدث: ممكن يبطّأ التطبيق ويسبب ANR.", "The device was hot (thermal throttling) at the time of the event: it can slow the app and cause an ANR.")),
        Sig(Regex("No space left on device|ENOSPC|disk full", RegexOption.IGNORE_CASE),
            tr("مفيش مساحة تخزين متاحة (ENOSPC).", "No storage space available (ENOSPC).")),
        Sig(Regex("UnknownHostException|SocketTimeoutException|ECONNRESET|ENETUNREACH|Unable to resolve host", RegexOption.IGNORE_CASE),
            tr("أخطاء شبكة قبل المشكلة (DNS/timeout/اتصال).", "Network errors before the problem (DNS/timeout/connection).")),
        Sig(Regex("avc:\\s+denied", RegexOption.IGNORE_CASE),
            tr("فيه SELinux denials قبل المشكلة: ممكن العملية اتمنعت من الوصول لمورد.", "There were SELinux denials before the problem: the process may have been blocked from accessing a resource.")),
        Sig(Regex("Skipped \\d{2,} frames|Slow operation|Long monitor contention|Slow (?:dispatch|delivery)", RegexOption.IGNORE_CASE),
            tr("الـ Main thread كان مشغول/بطيء قبل المشكلة (frames متخطية أو contention).", "The Main thread was busy/slow before the problem (skipped frames or contention).")),
    )

    fun apply(fs: List<Finding>): List<Finding> = fs.map { f ->
        if (f.severity > SEV_HANG || f.context.isEmpty() || f.why.contains("🔗")) f
        else {
            val ctx = f.context.joinToString("\n")
            val hits = sigs.filter { it.re.containsMatchIn(ctx) }
                .map { it.note }.distinct()
            if (hits.isEmpty()) f
            else f.copy(why = f.why + tr("\n🔗 مرتبط (من السياق قبل المشكلة):\n• ", "\n🔗 Related (from the context before the problem):\n• ") + hits.joinToString("\n• "))
        }
    }
}
