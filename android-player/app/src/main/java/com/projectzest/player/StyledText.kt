package com.projectzest.player

import java.text.Normalizer

/** حروف وأرقام "مزخرفة" (رياضية/عريضة) بتيجي في الـ tags، زي 𝒏𝒂𝒐𝒎𝒊. */
private fun isStyled(cp: Int): Boolean =
    cp in 0x1D400..0x1D7FF ||
        cp in 0xFF10..0xFF19 || cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A ||
        (cp <= 0xFFFF && "ℂℊℋℌℍℎℐℑℒℓℕℙℚℛℜℝℤℨℬℭℯℰℱℳℴ".indexOf(cp.toChar()) >= 0)

/** بيحوّل الحروف المزخرفة بس لحروف عادية (NFKC)، وباقي النص زي ما هو. */
fun plainStyled(s: String): String {
    val out = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        if (isStyled(cp)) out.append(Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFKC))
        else out.appendCodePoint(cp)
        i += Character.charCount(cp)
    }
    return out.toString()
}
