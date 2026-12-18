package com.projectzest.site

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val ACCENTS: List<Pair<String, Color>> = listOf(
    "blue" to Color(0xFF5B8CFF), "purple" to Color(0xFF8B5CF6), "green" to Color(0xFF22C55E),
    "gray" to Color(0xFF94A3B8), "red" to Color(0xFFEF4444), "orange" to Color(0xFFF97316), "teal" to Color(0xFF14B8A6),
)

fun accentColor(name: String): Color = ACCENTS.firstOrNull { it.first == name }?.second ?: ACCENTS[0].second

@Composable
fun ZestTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        "light" -> false
        "dark", "amoled" -> true
        else -> isSystemInDarkTheme()
    }
    val accent = accentColor(settings.accent)
    val ctx = LocalContext.current
    val useDynamic = settings.dynamic && Build.VERSION.SDK_INT >= 31
    val scheme = if (useDynamic) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else if (dark) {
        val amoled = settings.theme == "amoled"
        darkColorScheme(
            primary = accent, onPrimary = Color.White,
            background = if (amoled) Color.Black else Color(0xFF020617),
            surface = if (amoled) Color(0xFF050505) else Color(0xFF0B1220),
            surfaceVariant = if (amoled) Color(0xFF0D0D0D) else Color(0xFF111A2E),
            surfaceContainer = if (amoled) Color(0xFF0A0A0A) else Color(0xFF0E1627),
            onBackground = Color(0xFFE2E8F0), onSurface = Color(0xFFE2E8F0), onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF334155), secondaryContainer = Color(0xFF1B2745), onSecondaryContainer = Color(0xFFE2E8F0),
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = Color.White,
            background = Color(0xFFF8FAFC), surface = Color.White, surfaceVariant = Color(0xFFEEF2F7),
            surfaceContainer = Color(0xFFF1F5F9),
            onBackground = Color(0xFF0F172A), onSurface = Color(0xFF0F172A), onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1), secondaryContainer = Color(0xFFE0E7FF), onSecondaryContainer = Color(0xFF0F172A),
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
