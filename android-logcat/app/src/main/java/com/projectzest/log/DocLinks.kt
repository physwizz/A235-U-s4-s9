package com.projectzest.log

/**
 * رابط مرجع رسمي من developer.android.com لنوع المشكلة (أو null لو مفيش مرجع مناسب).
 * منطق صافي من غير أندرويد عشان يتختبر.
 */
object DocLinks {
    const val ANR = "https://developer.android.com/topic/performance/vitals/anr"
    const val CRASH = "https://developer.android.com/topic/performance/vitals/crash"
    const val MEMORY = "https://developer.android.com/topic/performance/memory-overview"

    fun url(f: Finding): String? {
        val t = (f.kind + " " + f.title + " " + f.message).lowercase()
        return when {
            "anr" in t || "not responding" in t -> ANR
            "outofmemory" in t || "lowmemorykiller" in t || "lmk" in t -> MEMORY
            f.severity == SEV_CRASH -> CRASH
            f.severity == SEV_HANG -> ANR
            else -> null
        }
    }
}
