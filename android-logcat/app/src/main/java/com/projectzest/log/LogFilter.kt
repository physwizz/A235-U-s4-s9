package com.projectzest.log

/** فلترة أسطر اللوج للعرض الحي: بحث نصي أو regex (من غير حساسية لحالة الحروف) وحد أدنى للمستوى. كود صافي وبيتختبر. */
object LogFilter {
    const val LEVELS = "VDIWEF"

    private val threadtime = Regex("""^(?:\d{4}-)?\d\d-\d\d\s+[\d:.]+\s+\d+\s+\d+\s+([VDIWEF])\s""")
    private val brief = Regex("""^([VDIWEF])/""")

    fun levelOf(line: String): Char? =
        (threadtime.find(line) ?: brief.find(line))?.groupValues?.get(1)?.get(0)

    class Parsed(val level: Char, val tag: String, val msg: String)

    private val full = Regex("""^(?:\d{4}-)?\d\d-\d\d\s+[\d:.]+\s+\d+\s+\d+\s+([VDIWEF])\s+(.+?)\s*:\s?(.*)$""")

    /** بيفصل سطر threadtime لمستوى وtag ورسالة (للعرض الحي). null لو السطر مش بالشكل ده. */
    fun parse(line: String): Parsed? =
        full.find(line)?.let { Parsed(it.groupValues[1][0], it.groupValues[2], it.groupValues[3]) }

    /** المستوى التالي في الدورة V → D → I → W → E → F → V. */
    fun nextLevel(c: Char): Char = LEVELS[(LEVELS.indexOf(c).coerceAtLeast(0) + 1) % LEVELS.length]

    /**
     * regex غلط (مثلاً قوس مفتوح) بيتعامل معاه كنص عادي بدل ما الشاشة تقع.
     * الأسطر اللي من غير مستوى (زي "--------- beginning of main") بتظهر بس لما الحد الأدنى V.
     */
    fun apply(lines: List<String>, query: String, regex: Boolean, minLevel: Char = 'V'): List<String> {
        val q = query.trim()
        val re: Regex? = if (q.isNotEmpty() && regex) {
            try { Regex(q, RegexOption.IGNORE_CASE) } catch (e: Exception) { null }
        } else null
        val min = LEVELS.indexOf(minLevel).coerceAtLeast(0)
        return lines.filter { l ->
            val levelOk = min == 0 || (levelOf(l)?.let { LEVELS.indexOf(it) >= min } ?: false)
            levelOk && when {
                q.isEmpty() -> true
                re != null -> re.containsMatchIn(l)
                else -> l.contains(q, ignoreCase = true)
            }
        }
    }
}
