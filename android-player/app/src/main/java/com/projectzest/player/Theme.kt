package com.projectzest.player

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** ثيمات الألوان: أساسي، ثانوي، تمييز داكن، تمييز فاتح. */
val PALETTES: List<List<Color>> = listOf(
    listOf(0xFF5B6CFF, 0xFFA24BFF, 0xFF8C9BFF, 0xFF4B5CFF),
    listOf(0xFF1FA87A, 0xFF1C8FA8, 0xFF6FD8B4, 0xFF0B7A57),
    listOf(0xFFF0782F, 0xFFE0486A, 0xFFFFAA72, 0xFFB34E0C),
    listOf(0xFFE0487F, 0xFF8E4BD8, 0xFFFF92B8, 0xFFB52A5E),
    listOf(0xFF2F86E8, 0xFF25B6D2, 0xFF86C1FF, 0xFF1565C0),
).map { p -> p.map { Color(it) } }

object Aurora {
    private val palette: List<Color> get() = AuroraMode.coverPalette ?: PALETTES[AuroraMode.theme.coerceIn(PALETTES.indices)]
    val Bg = Color(0xFF0A0C18)
    val Blue: Color get() = palette[0]
    val Purple: Color get() = palette[1]
    val DarkAccent: Color get() = palette[2]
    val Pink = Color(0xFFFF6FA5)
    val DarkText = Color(0xFFF5F7FF)
    val DarkSub = Color(0xFFB8C4F0)
    // ألوان النص/التمييز بتتبدّل مع الوضع الفاتح (قبل كده كانت ثابتة فاتحة، فكان النص ما يتقراش في الوضع الفاتح: تباين 1:1)
    val Text: Color get() = if (AuroraMode.light) LightText else DarkText
    val Sub: Color get() = if (AuroraMode.light) LightSub else DarkSub
    val Accent: Color get() = if (AuroraMode.light) LightAccent else DarkAccent
    val Art: Brush get() = Brush.linearGradient(listOf(Blue, Purple))
    val Glow: Color get() = Blue
    val rSm = 14.dp
    val rMd = 18.dp
    val rLg = 18.dp
    val rXl = 28.dp
    val rArt = 28.dp
    val rPill = 100.dp

    // Light
    val LightBg = Color(0xFFF3F5FC)
    val LightText = Color(0xFF12141F)
    val LightSub = Color(0xFF5A6280)
    val LightAccent: Color get() = palette[3]
}

/** ألوان أسطح محايدة (شرائح/إطارات) بتشتغل في الداكن والفاتح. */
object AuroraTone {
    val fill: Color get() = if (AuroraMode.light) Color.Black.copy(alpha = .06f) else Color.White.copy(alpha = .10f)
    val fillSoft: Color get() = if (AuroraMode.light) Color.Black.copy(alpha = .035f) else Color.White.copy(alpha = .06f)
    val edge: Color get() = if (AuroraMode.light) Color.Black.copy(alpha = .12f) else Color.White.copy(alpha = .14f)
    /** لون الخلفية الأساسي حسب الثيم (للأسطح اللي بتتعمل يدويًا زي الـ bottom sheet). */
    val base: Color get() = when {
        AuroraMode.light -> Aurora.LightBg
        AuroraMode.amoled -> Color.Black
        else -> Aurora.Bg
    }
}

object AuroraMode {
    var theme by mutableStateOf(0)
    /** لو true: MainActivity بيظبط light حسب وضع النظام. */
    var followSystem by mutableStateOf(false)
    var amoled by mutableStateOf(false)
    var light by mutableStateOf(false)
    var dynamicColor by mutableStateOf(false)

    /** لو true: ألوان التطبيق بتمشي مع لون غلاف الأغنية الشغالة وبتتغيّر معاها. */
    var coverTheme by mutableStateOf(false)

    /** لو true: الخلفية الملوّنة بتتحرك وبتنبض مع الأغنية الشغالة (زي الـ waveform بس للثيم). */
    var animatedTheme by mutableStateOf(false)

    /** ألوان مشتقة من الغلاف الحالي (نفس ترتيب [PALETTES]). null = مفيش غلاف أو الخيار مقفول، فنرجع للثيم العادي. */
    var coverPalette by mutableStateOf<List<Color>?>(null)
        private set

    fun applyCover(c: Color?) {
        coverPalette = if (coverTheme && c != null) coverPaletteOf(c) else null
    }
}

/** بيطلّع [أساسي، ثانوي، تمييز داكن، تمييز فاتح] من لون الغلاف، مع ضمان تباين مقروء للنص الملوّن في الوضعين. */
fun coverPaletteOf(c: Color): List<Color> {
    val argb = c.toArgb()
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    hsv[0] = (hsv[0] + 40f) % 360f
    val second = android.graphics.Color.HSVToColor(hsv)
    return listOf(
        c,
        Color(second),
        Color(ensureContrast(argb, Aurora.Bg.toArgb(), MIN_TEXT_CONTRAST)),
        Color(ensureContrast(argb, Aurora.LightBg.toArgb(), MIN_TEXT_CONTRAST)),
    )
}

@Composable
fun ZestTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val useDynamic = AuroraMode.dynamicColor && Build.VERSION.SDK_INT >= 31 && !AuroraMode.coverTheme
    val light = AuroraMode.light
    val scheme = when {
        useDynamic && light -> dynamicLightColorScheme(ctx)
        useDynamic && !light -> dynamicDarkColorScheme(ctx)
        light -> lightColorScheme(
            primary = Aurora.LightAccent,
            background = Aurora.LightBg,
            surface = Aurora.LightBg,
            onBackground = Aurora.LightText,
            onSurface = Aurora.LightText,
        )
        else -> {
            val bg = if (AuroraMode.amoled) Color.Black else Aurora.Bg
            darkColorScheme(
                primary = Aurora.DarkAccent,
                background = bg,
                surface = bg,
                onBackground = Aurora.Text,
                onSurface = Aurora.Text,
            )
        }
    }
    MaterialTheme(colorScheme = scheme, typography = zestTypography(Typography()), content = content)
}

fun Modifier.glass(radius: Dp = Aurora.rLg): Modifier {
    val s = RoundedCornerShape(radius)
    val fill: Color
    val edge: Color
    when {
        AuroraMode.light -> {
            fill = Color.White.copy(alpha = .72f)
            edge = Color.Black.copy(alpha = .08f)
        }
        AuroraMode.amoled -> {
            fill = Color.Black.copy(alpha = .82f)
            edge = Color.White.copy(alpha = .30f)
        }
        else -> {
            fill = Color.White.copy(alpha = .13f)
            edge = Color.White.copy(alpha = .22f)
        }
    }
    return clip(s).background(fill).border(1.dp, edge, s)
}

fun Modifier.artGlow(radius: Dp = Aurora.rArt, elevation: Dp = 32.dp, tint: Color? = null): Modifier {
    val s = RoundedCornerShape(radius)
    val ambient = (tint ?: Aurora.Glow).copy(alpha = if (AuroraMode.light) 0.25f else 0.50f)
    val spot = (tint ?: Aurora.Purple).copy(alpha = if (AuroraMode.light) 0.18f else 0.38f)
    return shadow(elevation = elevation, shape = s, clip = false, ambientColor = ambient, spotColor = spot).clip(s)
}

@Composable
fun AuroraBackground(tint: Color? = null, content: @Composable BoxScope.() -> Unit) {
    val bg = when {
        AuroraMode.light -> Aurora.LightBg
        AuroraMode.amoled -> Color.Black
        else -> Aurora.Bg
    }
    val peak = when {
        AuroraMode.light -> .22f
        AuroraMode.amoled -> .07f
        else -> .50f
    }
    // اللون الفاقع (أصفر مثلًا) بنهدّيه لو هيخلّي النص فوق الخلفية أقل من 4.5:1
    val textArgb = Aurora.Text.toArgb()
    // ثيم الغلاف: الخلفية العادية كمان بتتلوّن بلون الغلاف (بنفس حماية التباين)
    val effTint = tint ?: if (AuroraMode.coverPalette != null) Aurora.Blue else null
    // الثيم المتحرك بيزوّد شفافية الوهج لحد 25% مع النبض، فبنحسب حماية التباين على الحد الأقصى
    val washPeak = if (AuroraMode.animatedTheme) peak * 1.25f else peak
    val safeTint = remember(effTint, bg, textArgb, washPeak) {
        effTint?.let { Color(legibleWashTint(it.toArgb(), bg.toArgb(), textArgb, washPeak)) }
    }
    val c1 by animateColorAsState(safeTint ?: if (AuroraMode.light) Aurora.LightAccent else Aurora.Blue, tween(700), label = "auroraA")
    val c2 by animateColorAsState(
        if (safeTint != null) lerp(safeTint, Aurora.Purple, .55f) else if (AuroraMode.light) Color(0xFFB0B8FF) else Aurora.Purple,
        tween(700),
        label = "auroraB",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(bg)
            .drawBehind {
                val a1 = when {
                    AuroraMode.light -> .22f
                    AuroraMode.amoled -> .07f
                    else -> .50f
                }
                val a2 = when {
                    AuroraMode.light -> .16f
                    AuroraMode.amoled -> .055f
                    else -> .44f
                }
                // الثيم المتحرك: الوهجين بيدوروا ببطء وبينبضوا مع الباس (بيتقرا هنا في الرسم بس)
                val anim = AuroraMode.animatedTheme
                val lv = if (anim) AuroraPulse.level else 0f
                val ph = if (anim) AuroraPulse.phase else 0f
                val boost = 1f + .25f * lv
                val o1 = if (anim) Offset(size.width * (.1f + .14f * kotlin.math.sin(ph)), size.height * (.12f + .09f * kotlin.math.cos(ph * .8f)))
                    else Offset(size.width * .1f, size.height * .12f)
                val o2 = if (anim) Offset(size.width * (.95f - .14f * kotlin.math.sin(ph * .9f + 1.3f)), size.height * (.45f + .10f * kotlin.math.cos(ph * .7f)))
                    else Offset(size.width * .95f, size.height * .45f)
                drawRect(
                    Brush.radialGradient(
                        listOf(c1.copy(alpha = a1 * boost), Color.Transparent),
                        o1,
                        size.width * .85f * (1f + .15f * lv),
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(c2.copy(alpha = a2 * boost), Color.Transparent),
                        o2,
                        size.width * .78f * (1f + .12f * lv),
                    ),
                )
            },
        content = content,
    )
}

/** ألوان نص متوافقة مع الوضع الحالي. */
object AuroraInk {
    val text: Color get() = if (AuroraMode.light) Aurora.LightText else Aurora.DarkText
    val sub: Color get() = if (AuroraMode.light) Aurora.LightSub else Aurora.DarkSub
    val accent: Color get() = if (AuroraMode.light) Aurora.LightAccent else Aurora.DarkAccent
}
