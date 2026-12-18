package com.projectzest.log

/** جملة المشكلة بلغة بسيطة (منطق صافي عشان يتختبر). */
fun headline(f: Finding, appName: String): String {
    val app = appName.ifBlank { tr("تطبيق", "An app") }
    return when (Arrange.bucket(f)) {
        Bucket.CRASH -> tr("$app قفل فجأة", "$app closed unexpectedly")
        Bucket.ANR -> tr("$app علّق", "$app froze")
        Bucket.KERNEL, Bucket.SYSTEM -> tr("مشكلة في نظام الموبايل", "A phone system problem")
        Bucket.PERF -> tr("مشكلة أداء", "A performance problem")
    }
}
