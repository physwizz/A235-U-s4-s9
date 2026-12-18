package com.projectzest.log

/**
 * اللغة الحالية للتطبيق (عربي / إنجليزي). منطق صافي بدون أندرويد عشان يتشارك مع الـ CLI والاختبارات.
 * App language (Arabic / English). Pure JVM so the CLI and unit tests can share it.
 * الافتراضي عربي؛ MainViewModel و ZestApp بيضبطوه من إعداد المستخدم.
 */
object Lang {
    const val AUTO = 0
    const val ARABIC = 1
    const val ENGLISH = 2

    /** true = واجهة وتحليل بالعربي، false = English. */
    @Volatile var ar: Boolean = true

    /** [mode] = AUTO/ARABIC/ENGLISH، [systemLang] = كود لغة الجهاز (مثلاً "ar" أو "en"). AUTO بيتبع الجهاز. */
    fun apply(mode: Int, systemLang: String) {
        ar = when (mode) {
            ARABIC -> true
            ENGLISH -> false
            else -> systemLang.equals("ar", ignoreCase = true)
        }
    }
}

/** نص بالعربي أو بالإنجليزي حسب [Lang.ar]. */
fun tr(ar: String, en: String): String = if (Lang.ar) ar else en
