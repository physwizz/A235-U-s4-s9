package com.projectzest.downloader

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** سلّم المسافات الوحيد في التطبيق: 4 / 8 / 12 / 16 / 24. أي مسافة جديدة تاخد منه. */
internal object ZestSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/**
 * خط التطبيق. دلوقتي الافتراضي بتاع النظام.
 * لتغييره: حط ملفات الخط في res/font (مثلًا cairo_regular.ttf و cairo_bold.ttf) وغيّر السطر ده لـ:
 *   FontFamily(Font(R.font.cairo_regular, FontWeight.Normal), Font(R.font.cairo_bold, FontWeight.Bold))
 * وكل الشاشات بتاخده لوحدها.
 */
internal val ZestFontFamily: FontFamily = FontFamily.Default

private fun TextStyle.zest() = copy(fontFamily = ZestFontFamily)

/** العربي بيحتاج ارتفاع سطر أكبر (حوالي 1.5 من حجم الخط) عشان التشكيل والحروف المتصلة متتقصّش. */
private fun TextStyle.arabicLeading(): TextStyle =
    if (fontSize.isSp) copy(lineHeight = (fontSize.value * 1.5f).sp) else this

/** تفعيل الأرقام ثابتة العرض: النسبة والسرعة ميهتزوش مع كل رقم جديد. */
internal const val TNUM = "tnum"

/** رقم بتنسيق لغة الجهاز (أرقام عربية في العربي). */
internal fun zestNum(n: Int): String = java.text.NumberFormat.getInstance().format(n)

internal fun zestTypography(b: Typography, arabic: Boolean = false): Typography {
    val customFont = ZestFontFamily != FontFamily.Default
    if (!customFont && !arabic) return b
    fun TextStyle.t(): TextStyle = (if (customFont) zest() else this).let { if (arabic) it.arabicLeading() else it }
    return b.copy(
        displayLarge = b.displayLarge.t(), displayMedium = b.displayMedium.t(), displaySmall = b.displaySmall.t(),
        headlineLarge = b.headlineLarge.t(), headlineMedium = b.headlineMedium.t(), headlineSmall = b.headlineSmall.t(),
        titleLarge = b.titleLarge.t(), titleMedium = b.titleMedium.t(), titleSmall = b.titleSmall.t(),
        bodyLarge = b.bodyLarge.t(), bodyMedium = b.bodyMedium.t(), bodySmall = b.bodySmall.t(),
        labelLarge = b.labelLarge.t(), labelMedium = b.labelMedium.t(), labelSmall = b.labelSmall.t(),
    )
}
