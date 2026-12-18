package com.projectzest.files

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * "Paper" look (design option C): warm cream surfaces, deep teal accent, burnt-orange for root / danger,
 * rounded cards and a serif display face for titles. Everything visual lives here so the rest of the
 * app only uses MaterialTheme.colorScheme / shapes / typography.
 */
object Paper {
    val Cream = Color(0xFFF6F1E7)
    val Card = Color(0xFFFFFDF8)
    val CardLine = Color(0xFFE4DBC9)
    val Sand = Color(0xFFF0E9DA)
    val Ink = Color(0xFF2B2620)
    val Muted = Color(0xFF6B6256)
    val Teal = Color(0xFF0F766E)
    val TealSoft = Color(0xFFDDEEE9)
    val Clay = Color(0xFFB4532A)
    val ClaySoft = Color(0xFFF8E3D8)
    val Gold = Color(0xFFD9A441)
}

val PaperLight = lightColorScheme(
    primary = Paper.Teal,
    onPrimary = Color.White,
    primaryContainer = Paper.TealSoft,
    onPrimaryContainer = Color(0xFF0B4F49),
    secondary = Paper.Teal,
    onSecondary = Color.White,
    secondaryContainer = Paper.TealSoft,
    onSecondaryContainer = Color(0xFF0B4F49),
    tertiary = Paper.Clay,
    onTertiary = Color.White,
    tertiaryContainer = Paper.ClaySoft,
    onTertiaryContainer = Color(0xFF7A2E10),
    error = Color(0xFF9F3A14),
    onError = Color.White,
    errorContainer = Paper.ClaySoft,
    onErrorContainer = Color(0xFF7A2E10),
    background = Paper.Cream,
    onBackground = Paper.Ink,
    surface = Paper.Cream,
    onSurface = Paper.Ink,
    surfaceVariant = Paper.Sand,
    onSurfaceVariant = Paper.Muted,
    surfaceContainerLowest = Paper.Card,
    surfaceContainerLow = Paper.Card,
    surfaceContainer = Paper.Sand,
    surfaceContainerHigh = Paper.Sand,
    surfaceContainerHighest = Color(0xFFE9E0CE),
    outline = Color(0xFF8C8372),
    outlineVariant = Paper.CardLine,
)

val PaperDark = darkColorScheme(
    primary = Color(0xFF5EC8BC),
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF1B4A45),
    onPrimaryContainer = Color(0xFFCDEFE9),
    secondary = Color(0xFF5EC8BC),
    onSecondary = Color(0xFF00201D),
    secondaryContainer = Color(0xFF1B4A45),
    onSecondaryContainer = Color(0xFFCDEFE9),
    tertiary = Color(0xFFFFB79A),
    onTertiary = Color(0xFF4A1A06),
    tertiaryContainer = Color(0xFF5A2A14),
    onTertiaryContainer = Color(0xFFFFDBCD),
    error = Color(0xFFFFB79A),
    onError = Color(0xFF4A1A06),
    errorContainer = Color(0xFF5A2A14),
    onErrorContainer = Color(0xFFFFDBCD),
    background = Color(0xFF1B1813),
    onBackground = Color(0xFFEDE6D8),
    surface = Color(0xFF1B1813),
    onSurface = Color(0xFFEDE6D8),
    surfaceVariant = Color(0xFF2C2820),
    onSurfaceVariant = Color(0xFFB8AF9E),
    surfaceContainerLowest = Color(0xFF14120E),
    surfaceContainerLow = Color(0xFF221F18),
    surfaceContainer = Color(0xFF26231B),
    surfaceContainerHigh = Color(0xFF2C2820),
    surfaceContainerHighest = Color(0xFF353026),
    outline = Color(0xFF8C8372),
    outlineVariant = Color(0xFF3A352A),
)

val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

/** Material 3 defaults, with the display / headline / title-large styles switched to a serif face. */
val PaperTypography: Typography by lazy {
  Typography().let { base ->
    // lazy so DisplayFont.init() (called in MainActivity.onCreate) has run before the family is read
    fun TextStyle.serif(w: FontWeight = FontWeight.Bold) = copy(fontFamily = DisplayFont.family, fontWeight = w)
    base.copy(
        displaySmall = base.displaySmall.serif(),
        headlineLarge = base.headlineLarge.serif(),
        headlineMedium = base.headlineMedium.serif(),
        headlineSmall = base.headlineSmall.serif(),
        titleLarge = base.titleLarge.serif().copy(fontSize = 24.sp),
    )
  }
}

private fun fmtGb(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 10) "%.0f GB".format(gb) else "%.1f GB".format(gb)
}

/** Bento hero: a filled primary card with the big used number and a light bar. */
@Composable
fun BentoStorageHero(modifier: Modifier = Modifier, custom: Int = 0) {
    val stats = remember {
        runCatching {
            val s = StatFs(Environment.getExternalStorageDirectory().path)
            s.totalBytes to (s.totalBytes - s.availableBytes)
        }.getOrNull()
    } ?: return
    val (total, used) = stats
    val frac = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val base = MaterialTheme.colorScheme
    // a custom colour replaces the panel and the text/bar drawn on it (onPrimary slot)
    val cs = if (custom != 0) base.copy(primary = Color(custom), onPrimary = onBarColor(Color(custom))) else base
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = cs.primary) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(tr("Internal storage", "التخزين الداخلي"), style = MaterialTheme.typography.labelMedium, color = cs.onPrimary.copy(alpha = 0.8f))
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                Text(fmtGb(used), fontSize = 24.sp, fontWeight = FontWeight.Medium, color = cs.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text(tr("of ", "من ") + fmtGb(total), style = MaterialTheme.typography.bodySmall, color = cs.onPrimary.copy(alpha = 0.8f))
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(cs.onPrimary.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).height(6.dp).background(cs.onPrimary))
            }
        }
    }
}

/** Internal storage meter shown above the file list: used / total with a teal bar. */
@Composable
fun StorageCard(modifier: Modifier = Modifier, custom: Int = 0) {
    val stats = remember {
        runCatching {
            val s = StatFs(Environment.getExternalStorageDirectory().path)
            s.totalBytes to (s.totalBytes - s.availableBytes)
        }.getOrNull()
    } ?: return
    val (total, used) = stats
    val frac = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (custom != 0) Color(custom) else MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = if (custom != 0) onBarColor(Color(custom)) else MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tr("Internal storage", "التخزين الداخلي"), fontWeight = FontWeight.SemiBold)
                Text(
                    "${fmtGb(used)} / ${fmtGb(total)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(Modifier.fillMaxWidth(frac).height(10.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}
