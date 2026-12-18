package com.projectzest.log

import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/*
 * ثيم "Aurora Glass" بتاع تطبيق موقع ProjectZesT (android-site/Theme.kt): كحلي غامق، توهج أزرق/بنفسجي،
 * أسطح زجاجية. الألوان والأشكال منقولة حرفياً عشان التطبيقين يبانوا واحد.
 */

val ACCENTS: List<Pair<String, Color>> = listOf(
    "blue" to Color(0xFF5B8CFF), "purple" to Color(0xFF8B5CF6), "green" to Color(0xFF22C55E),
    "gray" to Color(0xFF94A3B8), "red" to Color(0xFFEF4444), "orange" to Color(0xFFF97316), "teal" to Color(0xFF14B8A6),
)

/**
 * لون النص/الأيقونة فوق لون التمييز: أبيض لو تباينه معقول (٣:١ أو أكتر)، وإلا كحلي غامق.
 * كده الرمادي والأخضر والبرتقالي والتيل ما يبقوش نص أبيض على خلفية فاتحة.
 */
fun onAccent(c: Color): Color {
    val whiteContrast = 1.05f / (c.luminance() + 0.05f)
    return if (whiteContrast >= 3.0f) Color.White else Color(0xFF0B1220)
}

fun accentColor(name: String): Color = ACCENTS.firstOrNull { it.first == name }?.second ?: ACCENTS[0].second

/** لون التمييز المختار كـ ARGB للودجت والإشعارات (برّه Compose). مع Material You بيرجع للأزرق عشان لون النظام مش متاح هنا. */
fun accentArgb(ctx: Context): Int {
    val name = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("accent", "blue") ?: "blue"
    return accentColor(name).toArgb()
}

/** themeMode: 0 = النظام، 1 = فاتح، 2..7 = ثيمات غامقة (شوف [DARK_THEMES]). */
fun isDarkMode(themeMode: Int, systemDark: Boolean) = when (themeMode) { 1 -> false; in 2..7 -> true; else -> systemDark }

/** ألوان ثيم غامق واحد. [glow] = التوهج التاني ورا الصفحة، و[widget] = خلفية الودجت (drawable). */
class DarkPalette(
    val bg: Color, val surface: Color, val surfaceVariant: Color, val container: Color,
    val onBg: Color, val onVariant: Color, val outline: Color, val secondary: Color,
    val glow: Color, val widget: Int,
)

/** ثيمات غامقة جاهزة: 2 = كحلي (الأصلي)، 3 = أسود كامل، 4 = بنفسجي ليلي، 5 = أخضر غابة، 6 = موكا دافي، 7 = فحمي. */
val DARK_THEMES: List<Int> = listOf(2, 3, 4, 5, 6, 7)

fun darkPalette(mode: Int): DarkPalette = when (mode) {
    3 -> DarkPalette(Color.Black, Color(0xFF050505), Color(0xFF0D0D0D), Color(0xFF0A0A0A),
        Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF334155), Color(0xFF1B2745), Color(0xFF8B5CF6), R.drawable.widget_bg_dark)
    4 -> DarkPalette(Color(0xFF0F0B1E), Color(0xFF171230), Color(0xFF1F1A3D), Color(0xFF141029),
        Color(0xFFEDE9FE), Color(0xFFA79FC9), Color(0xFF3B3366), Color(0xFF2A2352), Color(0xFFEC4899), R.drawable.widget_bg_violet)
    5 -> DarkPalette(Color(0xFF06130E), Color(0xFF0B1D16), Color(0xFF11291F), Color(0xFF0E231A),
        Color(0xFFE2F3EA), Color(0xFF8FB5A2), Color(0xFF22453A), Color(0xFF173629), Color(0xFF14B8A6), R.drawable.widget_bg_forest)
    6 -> DarkPalette(Color(0xFF14100D), Color(0xFF1D1713), Color(0xFF282019), Color(0xFF221B16),
        Color(0xFFF1E7DD), Color(0xFFB5A596), Color(0xFF473B30), Color(0xFF3A2E24), Color(0xFFF97316), R.drawable.widget_bg_mocha)
    7 -> DarkPalette(Color(0xFF0D1117), Color(0xFF161B22), Color(0xFF1F2630), Color(0xFF12171E),
        Color(0xFFE6EDF3), Color(0xFF8B949E), Color(0xFF30363D), Color(0xFF21262D), Color(0xFF5B8CFF), R.drawable.widget_bg_slate)
    else -> DarkPalette(Color(0xFF020617), Color(0xFF0B1220), Color(0xFF111A2E), Color(0xFF0E1627),
        Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF334155), Color(0xFF1B2745), Color(0xFF8B5CF6), R.drawable.widget_bg_dark)
}

/** لون التوهج التاني ورا الصفحة (AuroraBackground). */
val LocalGlow = compositionLocalOf { Color(0xFF8B5CF6) }

@Composable
fun ZestTheme(themeMode: Int, accent: String, dynamic: Boolean = false, content: @Composable () -> Unit) {
    val dark = isDarkMode(themeMode, isSystemInDarkTheme())
    // Material You (أندرويد 12+): لون التمييز بس بيتاخد من خلفية الجهاز، وباقي الأسطح فضلت Aurora
    val appCtx = LocalContext.current
    val accentC = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        (if (dark) dynamicDarkColorScheme(appCtx) else dynamicLightColorScheme(appCtx)).primary
    } else accentColor(accent)

    // أيقونات شريط الحالة والتنقل لازم تتبع الثيم المختار مش ثيم النظام (زي MainActivity في تطبيق الموقع)
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(dark) {
        val t = android.graphics.Color.TRANSPARENT
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(t, t) { dark },
            navigationBarStyle = SystemBarStyle.auto(t, t) { dark },
        )
        // بدون ده أندرويد بيحط طبقة غامقة تحت أزرار التنقل (3 أزرار) وتبان كشريط أسود تحت الكبسولة
        if (Build.VERSION.SDK_INT >= 29) activity?.window?.isNavigationBarContrastEnforced = false
        onDispose { }
    }

    val pal = darkPalette(themeMode)
    val scheme = if (dark) {
        darkColorScheme(
            primary = accentC, onPrimary = onAccent(accentC),
            background = pal.bg, surface = pal.surface, surfaceVariant = pal.surfaceVariant, surfaceContainer = pal.container,
            onBackground = pal.onBg, onSurface = pal.onBg, onSurfaceVariant = pal.onVariant,
            outline = pal.outline, secondaryContainer = pal.secondary, onSecondaryContainer = pal.onBg,
        )
    } else {
        lightColorScheme(
            primary = accentC, onPrimary = onAccent(accentC),
            background = Color(0xFFF8FAFC), surface = Color.White, surfaceVariant = Color(0xFFEEF2F7),
            surfaceContainer = Color(0xFFF1F5F9),
            onBackground = Color(0xFF0F172A), onSurface = Color(0xFF0F172A), onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1), secondaryContainer = Color(0xFFE0E7FF), onSecondaryContainer = Color(0xFF0F172A),
        )
    }
    CompositionLocalProvider(LocalGlow provides (if (dark) pal.glow else Color(0xFF8B5CF6))) {
    val base = Typography().let { t ->
        // لو فيه خط واجهة في res/font (شوف ZestFonts) بيتطبّق على كل الأنماط، وإلا خط النظام زي ما هو
        if (!ZestFonts.hasSans) t else {
            val f = ZestFonts.sans
            t.copy(
                displayLarge = t.displayLarge.copy(fontFamily = f), displayMedium = t.displayMedium.copy(fontFamily = f), displaySmall = t.displaySmall.copy(fontFamily = f),
                headlineLarge = t.headlineLarge.copy(fontFamily = f), headlineMedium = t.headlineMedium.copy(fontFamily = f), headlineSmall = t.headlineSmall.copy(fontFamily = f),
                titleLarge = t.titleLarge.copy(fontFamily = f), titleMedium = t.titleMedium.copy(fontFamily = f), titleSmall = t.titleSmall.copy(fontFamily = f),
                bodyLarge = t.bodyLarge.copy(fontFamily = f), bodyMedium = t.bodyMedium.copy(fontFamily = f), bodySmall = t.bodySmall.copy(fontFamily = f),
                labelLarge = t.labelLarge.copy(fontFamily = f), labelMedium = t.labelMedium.copy(fontFamily = f), labelSmall = t.labelSmall.copy(fontFamily = f),
            )
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = base.copy(
            headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            bodyMedium = base.bodyMedium.copy(lineHeight = 22.sp),
            labelSmall = base.labelSmall.copy(fontSize = 12.sp),
        ),
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
    }
}
