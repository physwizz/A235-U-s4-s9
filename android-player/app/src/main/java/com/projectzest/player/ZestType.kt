package com.projectzest.player

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** سلّم المسافات الوحيد: 4 / 8 / 12 / 16 / 24 (نفس ZestSpace في Zest Downloader). */
internal object ZestSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/**
 * سلّم أحجام الخط: 5 أحجام بس بدل 11 حجم مكتوبين بإيد.
 *  caption = وصف صغير / ثواني / عدّادات   body = نص عادي وصفوف القوايم   title = عنوان أغنية
 *  section = عنوان قسم                      display = عنوان شاشة وأرقام كبيرة
 * كلها sp فبتكبر مع Font size بتاع النظام.
 */
internal object ZestSize {
    val caption = 12.sp
    val body = 14.sp
    val title = 16.sp
    val section = 18.sp
    val display = 24.sp
}

/**
 * خط التطبيق. دلوقتي الافتراضي بتاع النظام.
 * لخط عربي مميز: حط الملفات في res/font (مثلًا cairo_regular.ttf و cairo_bold.ttf) وغيّر السطر ده لـ:
 *   FontFamily(Font(R.font.cairo_regular, FontWeight.Normal), Font(R.font.cairo_bold, FontWeight.Bold))
 * وكل الشاشات بتاخده لوحدها (عن طريق ZestTheme).
 */
internal val ZestFontFamily: FontFamily = FontFamily.Default

private fun TextStyle.zest() = copy(fontFamily = ZestFontFamily)

internal fun zestTypography(b: Typography): Typography = if (ZestFontFamily == FontFamily.Default) b else b.copy(
    displayLarge = b.displayLarge.zest(), displayMedium = b.displayMedium.zest(), displaySmall = b.displaySmall.zest(),
    headlineLarge = b.headlineLarge.zest(), headlineMedium = b.headlineMedium.zest(), headlineSmall = b.headlineSmall.zest(),
    titleLarge = b.titleLarge.zest(), titleMedium = b.titleMedium.zest(), titleSmall = b.titleSmall.zest(),
    bodyLarge = b.bodyLarge.zest(), bodyMedium = b.bodyMedium.zest(), bodySmall = b.bodySmall.zest(),
    labelLarge = b.labelLarge.zest(), labelMedium = b.labelMedium.zest(), labelSmall = b.labelSmall.zest(),
)
