package com.projectzest.player

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * حسابات ألوان pure (على ARGB Int) لضمان تباين مقروء مع ألوان الغلاف. معادلات WCAG 2.x: الـ luminance النسبي ونسبة التباين.
 */

/** أقل تباين لعناصر الواجهة الملوّنة بلون الغلاف (شريط التقدّم، الموجة...) مقابل الخلفية (WCAG لغير النص: 3:1). */
const val MIN_UI_CONTRAST = 3.0

/** أقل تباين للنص فوق الخلفية الملوّنة بلون الغلاف (WCAG للنص العادي: 4.5:1). */
const val MIN_TEXT_CONTRAST = 4.5

fun relativeLuminance(argb: Int): Double {
    fun ch(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
}

fun contrastRatio(a: Int, b: Int): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** مزج لونين (t = 0 → [from]، 1 → [to])، النتيجة معتمة. */
fun mixArgb(from: Int, to: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + (b - a) * k).roundToInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * يفتّح [color] (لو الخلفية داكنة) أو يغمّقه (لو فاتحة) لحد ما تباينه مع [bg] يوصل [min].
 * اللون اللي تباينه كفاية بيرجع زي ما هو.
 */
fun ensureContrast(color: Int, bg: Int, min: Double = MIN_UI_CONTRAST): Int {
    if (contrastRatio(color, bg) >= min) return color
    val target = if (relativeLuminance(bg) < 0.5) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    for (step in 1..20) {
        val c = mixArgb(color, target, step / 20f)
        if (contrastRatio(c, bg) >= min) return c
    }
    return target
}

/**
 * لون الغلاف اللي بيتلوّن بيه الخلفية بشفافية [alpha] (أعلى قيمة له): لو النص [text] فوق الخلفية الناتجة تباينه أقل من [min]،
 * بنقرّب اللون من [bg] خطوة خطوة لحد ما النص يتقري. اللون الهادي بيرجع زي ما هو.
 */
fun legibleWashTint(tint: Int, bg: Int, text: Int, alpha: Float, min: Double = MIN_TEXT_CONTRAST): Int {
    for (step in 0..10) {
        val c = mixArgb(tint, bg, step / 10f)
        if (contrastRatio(text, mixArgb(bg, c, alpha)) >= min) return c
    }
    return bg
}
