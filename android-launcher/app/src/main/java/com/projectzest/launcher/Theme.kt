package com.projectzest.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * تصميم "Zest Sky" على كل الثيمات: خلفية مسطّحة، كروت صلبة بظل ناعم (بيضا في السماوي، وأفتح شوية من الخلفية في الغامق)، كارت ساعة بلون التمييز، وعدّادات دائرية.
 * على خلفية الجهاز بيفضل الزجاج الشفاف عشان الصورة تبان.
 * فيه ستايلين للزجاج: كلاسيك (الأصلي) وLiquid Glass (طبقات لمعان وحواف ضوئية وظل ناعم وخلفية سايلة).
 */

val ACCENTS: List<Pair<String, Color>> = listOf(
    "blue" to Color(0xFF5B8CFF), "purple" to Color(0xFF8B5CF6), "teal" to Color(0xFF14B8A6),
    "green" to Color(0xFF22C55E), "orange" to Color(0xFFF97316), "red" to Color(0xFFEF4444),
    "gray" to Color(0xFF94A3B8), "sky" to Color(0xFF0369A1),
)

fun accentColor(name: String): Color = ACCENTS.firstOrNull { it.first == name }?.second ?: ACCENTS[0].second

/** [sky] = ألوان Zest Sky الثابتة للكروت (افتراضيها = [light])؛ التصاميم الفاتحة التانية بتاخد لون تمييزها بدل السماوي. */
class Palette(val ar: String, val en: String, val bg: Color, val glow: Color, val onBg: Color, val onVariant: Color, val light: Boolean = false, val sky: Boolean = light)

val PALETTES: List<Palette> = listOf(
    Palette("كحلي", "Navy", Color(0xFF020617), Color(0xFF8B5CF6), Color(0xFFE2E8F0), Color(0xFF94A3B8)),
    Palette("أسود", "Black", Color(0xFF000000), Color(0xFF8B5CF6), Color(0xFFE2E8F0), Color(0xFF94A3B8)),
    Palette("بنفسجي", "Violet", Color(0xFF0F0B1E), Color(0xFFEC4899), Color(0xFFEDE9FE), Color(0xFFA79FC9)),
    Palette("غابة", "Forest", Color(0xFF06130E), Color(0xFF14B8A6), Color(0xFFE2F3EA), Color(0xFF8FB5A2)),
    Palette("موكا", "Mocha", Color(0xFF14100D), Color(0xFFF97316), Color(0xFFF1E7DD), Color(0xFFB5A596)),
    Palette("فحمي", "Slate", Color(0xFF0D1117), Color(0xFF5B8CFF), Color(0xFFE6EDF3), Color(0xFF8B949E)),
    // Zest Sky: ثيم فاتح (التباين: النص ٠B2A3F على EAF6FF ≈ ١٣:١، والثانوي ٤٧٦A80 ≈ ٥٫١:١)
    Palette("سماوي", "Sky", Color(0xFFEAF6FF), Color(0xFF7DD3FC), Color(0xFF0B2A3F), Color(0xFF476A80), light = true),
)

/** رقم ثيم Zest Sky في [PALETTES] (الافتراضي للتثبيت الجديد). */
const val THEME_SKY = 6

/** اسم لون التمييز اللي بيتسحب من خلفية الجهاز (Material You، أندرويد ١٢+). */
const val ACCENT_SYSTEM = "system"

/** Blur حقيقي متاح (RenderEffect) من أندرويد ١٢. */
val CAN_BLUR: Boolean = Build.VERSION.SDK_INT >= 31

/** مفتاح لقياس الأداء قبل/بعد البلور: الـ benchmark بيبعت extra اسمه zest_no_blur فيقفل كل البلور. */
object BlurSwitch {
    @Volatile var off = false
}

fun blurOn(): Boolean = CAN_BLUR && !BlurSwitch.off

/** ثيم جاهز بنقرة: لون تمييز + خلفية + ستايل زجاج وقوته. */
class LookPreset(val ar: String, val en: String, val accent: String, val theme: Int, val glass: Int, val level: Int)

val PRESETS: List<LookPreset> = listOf(
    LookPreset("سماوي", "Sky", "sky", THEME_SKY, GLASS_CLASSIC, 60),
    LookPreset("أورورا", "Aurora", "blue", 0, GLASS_CLASSIC, 60),
    LookPreset("غروب", "Sunset", "orange", 4, GLASS_CLASSIC, 60),
    LookPreset("نعناع", "Mint", "teal", 3, GLASS_CLASSIC, 60),
    LookPreset("ليل بنفسجي", "Violet night", "purple", 2, GLASS_CLASSIC, 60),
    LookPreset("مونو", "Mono", "gray", 1, GLASS_CLASSIC, 60),
    LookPreset("Material You", "Material You", ACCENT_SYSTEM, 1, GLASS_CLASSIC, 60),
)

/** Material You محتاج أندرويد ١٢+. */
fun availablePresets(sdk: Int = Build.VERSION.SDK_INT): List<LookPreset> = PRESETS.filter { it.accent != ACCENT_SYSTEM || sdk >= 31 }

const val GLASS_CLASSIC = 0
const val GLASS_LIQUID = 1

/** معامل قوة الزجاج: بيضرب في كل الشفافيات واللمعات. [level] من ٠ لـ ١. */
fun glassGain(level: Float): Float = 0.4f + level.coerceIn(0f, 1f) * 0.9f

class Look(
    val p: Palette, val accent: Color, val wallpaper: Boolean = false, val iconShape: Int = 1, val dim: Float = 0.30f, val themedIcons: Boolean = false,
    val glass: Int = GLASS_CLASSIC, val glassLevel: Float = 0.6f, val motion: Boolean = true,
    /** ألوان Material You للأيقونات (Themed) والفولدرات؛ null = مقفول. */
    val youIcon: Color? = null, val youFolder: Color? = null,
    /** خلفية مشهد التصميم ([SCENE_NONE] = لون مسطح). */
    val scene: Int = SCENE_NONE,
    /** تصميم من [DESIGNS] (غير Light): خلفية بتوهج وكروت زجاجية مثلّجة زي المعاينات، بدل السطح المسطّح والكروت الصلبة. */
    val frosted: Boolean = false,
)

/** طور حركة خلفية Liquid، عشان الأسطح الزجاجية ترسم نفس الخلفية مطمّسة ورا نفسها. */
val LocalAuroraPhase = staticCompositionLocalOf<State<Float>?> { null }

val LocalLook = staticCompositionLocalOf { Look(PALETTES[0], ACCENTS[0].second) }

private fun Color.a(x: Float): Color = copy(alpha = x.coerceIn(0f, 1f))

@Composable
fun AuroraBackground(paused: Boolean = false, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val liquid = look.glass == GLASS_LIQUID && !look.wallpaper
    // توفير الطاقة، أو شاشة تانية مغطية الرئيسية: الحركة تقف عشان البطارية
    val saver = (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    // الحركة بتتقري في الرسم بس (من غير recomposition)، ودورة كاملة كل ٤٥ ثانية
    val phase: State<Float>? = if (liquid && look.motion && !paused && !saver) {
        rememberInfiniteTransition(label = "aurora").animateFloat(
            initialValue = 0f, targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(45_000, easing = LinearEasing)), label = "auroraPhase",
        )
    } else null
    // حركة المشهد: بطيئة جداً (دورة كل ٦٠ ثانية) وبتقف مع التوفير أو لو الحركة مقفولة
    val scenePhase: State<Float>? = if (look.scene != SCENE_NONE && !look.wallpaper && !liquid && look.motion && !paused && !saver) {
        rememberInfiniteTransition(label = "scene").animateFloat(
            initialValue = 0f, targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "scenePhase",
        )
    } else null
    Box(
        Modifier.fillMaxSize().background(if (look.wallpaper) Color.Black.copy(alpha = look.dim) else look.p.bg).drawBehind {
            if (look.wallpaper) {
                // تغميق زيادة فوق (الساعة) وتحت (الدوك والأسماء) عشان النص يفضل مقروء على الصور الفاتحة
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.45f),
                        0.4f to Color.Black.copy(alpha = 0.10f),
                        0.65f to Color.Black.copy(alpha = 0.10f),
                        1f to Color.Black.copy(alpha = 0.45f),
                    ),
                )
                return@drawBehind
            }
            if (liquid) {
                drawLiquidAurora(look, phase?.value ?: 0.9f)
                return@drawBehind
            }
            if (look.scene != SCENE_NONE) {
                drawScene(look, scenePhase?.value ?: 0.6f)
                return@drawBehind
            }
            if (look.frosted) {
                drawDesignGlow(look)
                return@drawBehind
            }
            // Zest Sky لكل الثيمات: خلفية مسطّحة بدون توهج، ودايرة ناعمة في الركن
            drawCircle(
                if (look.p.light) look.p.glow.a(0.35f) else look.accent.a(0.14f),
                radius = size.width * 0.55f, center = Offset(size.width * 0.02f, 0f),
            )
        },
    ) {
        CompositionLocalProvider(LocalContentColor provides look.p.onBg, LocalAuroraPhase provides phase) { content() }
    }
}

/** توهج التصميم (ثابت): لون التمييز من فوق الشمال ولون التوهج من تحت اليمين، . */
private fun DrawScope.drawDesignGlow(look: Look) {
    val w = size.width; val h = size.height
    val light = look.p.light
    drawRect(
        Brush.radialGradient(
            listOf(look.p.glow.a(if (light) 0.55f else 0.40f), Color.Transparent),
            center = Offset(w * 0.15f, h * 0.10f), radius = w * 1.0f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(look.accent.a(if (light) 0.16f else 0.22f), Color.Transparent),
            center = Offset(w * 0.90f, h * 0.80f), radius = w * 1.1f,
        ),
    )
}

/** خلفية Liquid: أربع كرات ضوء ناعمة بتتحرك ببطء (كل الحركات مضاعفات صحيحة للطور، فالدورة بتتقفل من غير قفزة) + فينييت خفيف. */
private fun DrawScope.drawLiquidAurora(look: Look, p: Float, w: Float = size.width, h: Float = size.height) {
    val third = lerp(look.accent, look.p.glow, 0.5f)
    drawRect(
        Brush.radialGradient(
            listOf(look.accent.a(0.40f), Color.Transparent),
            center = Offset(w * (0.18f + 0.10f * sin(p)), h * (0.16f + 0.05f * cos(p))), radius = w * 0.95f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(look.p.glow.a(0.32f), Color.Transparent),
            center = Offset(w * (0.88f + 0.08f * cos(p)), h * (0.78f + 0.06f * sin(p))), radius = w * 1.1f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(third.a(0.22f), Color.Transparent),
            center = Offset(w * (0.30f + 0.15f * cos(p)), h * (0.60f + 0.07f * sin(p))), radius = w * 0.75f,
        ),
    )
    // لمسة شامبانيا خفيفة تدّي إحساس الفخامة
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFFFFD9A8).a(0.09f), Color.Transparent),
            center = Offset(w * (0.55f + 0.18f * sin(p * 2f)), h * (0.42f + 0.08f * cos(p * 2f))), radius = w * 0.6f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            0.55f to Color.Transparent, 1f to Color.Black.a(0.28f),
            center = Offset(w / 2f, h / 2f), radius = maxOf(w, h) * 0.8f,
        ),
    )
}

/** خلفية قايمة التطبيقات: في Liquid بتسيب توهج اللون يظهر عشان الزجاج يبان. */
fun Modifier.drawerScrim(look: Look): Modifier =
    if (look.glass != GLASS_LIQUID) this.background(look.p.bg.copy(alpha = 0.95f))
    // مع البلور الرئيسية بتبان مطمّسة ورا القايمة، فالتعتيم أخف
    else this.background(look.p.bg.copy(alpha = if (blurOn()) 0.58f else 0.90f)).drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(look.accent.a(0.22f), Color.Transparent),
                center = Offset(size.width * 0.1f, 0f), radius = size.width * 1.1f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(look.p.glow.a(0.18f), Color.Transparent),
                center = Offset(size.width, size.height), radius = size.width * 1.2f,
            ),
        )
    }

/**
 * سطح زجاجي. بيشتغل بالستايل المختار في الإعدادات:
 * كلاسيك = خلفية بيضا شفافة + حدود خفيفة، وLiquid = لمعان وحافة ضوئية وظل ناعم (الأسطح اللي ليها [edge] بتبقى "عايمة").
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(22.dp), fill: Float = 0.08f, edge: Float = 0.14f): Modifier = composed {
    val look = LocalLook.current
    if (look.glass != GLASS_LIQUID) return@composed if (!look.wallpaper) { if (look.frosted) frostedGlass(shape, fill, edge, look) else skyCard(shape, edge, look) } else classicGlass(shape, fill, edge)
    // بلور حقيقي لكل سطح زجاجي (أندرويد ١٢+، على الخلفية المولّدة): بنرسم الخلفية السايلة نفسها مطمّسة ورا السطح
    var backdrop: Modifier = Modifier
    if (blurOn() && !look.wallpaper) {
        val layer = rememberGraphicsLayer()
        var origin by remember { mutableStateOf(Offset.Zero) }
        var root by remember { mutableStateOf(Size.Zero) }
        val live = LocalAuroraPhase.current
        // الحركة بتتقسّم لخطوات صغيرة عشان البلور ما يتعاد رسمه كل فريم
        val step by remember(live) { derivedStateOf { live?.let { (it.value * 6f).toInt() / 6f } ?: 0.9f } }
        backdrop = Modifier.onGloballyPositioned {
            origin = it.positionInRoot()
            root = it.findRootCoordinates().size.let { s -> Size(s.width.toFloat(), s.height.toFloat()) }
        }.drawBehind {
            if (root.width > 0f && size.width > 0f && size.height > 0f) {
                layer.renderEffect = BlurEffect(28f, 28f, TileMode.Clamp)
                layer.alpha = 0.55f
                layer.record(density = this, layoutDirection = layoutDirection, size = IntSize(size.width.toInt(), size.height.toInt())) {
                    translate(-origin.x, -origin.y) { drawLiquidAurora(look, step, root.width, root.height) }
                }
                drawLayer(layer)
            }
        }
    }
    liquidGlass(shape, fill, edge, look, backdrop)
}

/** Zest Sky (كل الثيمات): كارت صلب بظل ناعم (لو [edge] > 0 يبقى "عايم")، وإلا سطح داخلي بدرجة أفتح. على خلفية الجهاز بنفضل على الزجاج الشفاف. */
private fun skyCard(shape: Shape, edge: Float, look: Look): Modifier =
    if (edge > 0f) {
        val tint = if (look.p.light) Color(0xFF0E74AA) else Color.Black
        Modifier.shadow(10.dp, shape, clip = false, ambientColor = tint, spotColor = tint).clip(shape).background(look.surface())
    } else Modifier.clip(shape).background(look.surfaceAlt())

/** كارت زجاجي مثلّج للتصاميم: تعبئة شفافة متدرّجة بقوة [Look.glassLevel] + حافة رفيعة (الفاتح: أبيض مثلّج بحافة غامقة خفيفة). */
private fun frostedGlass(shape: Shape, fill: Float, edge: Float, look: Look): Modifier {
    val k = glassGain(look.glassLevel)
    val base = Modifier.clip(shape)
    return if (look.p.light) {
        val top = (0.55f + 0.25f * (k - 0.4f)).coerceIn(0.45f, 0.85f)
        base.background(Brush.verticalGradient(listOf(Color.White.a(top), Color.White.a(top * 0.7f))))
            .then(if (edge > 0f) Modifier.border(1.dp, Color.Black.a(0.07f), shape) else Modifier)
    } else {
        val f = (fill * 1.5f * k).coerceIn(0.04f, 0.30f)
        base.background(Brush.verticalGradient(listOf(Color.White.a(f * 1.3f), Color.White.a(f * 0.7f))))
            .then(if (edge > 0f) Modifier.border(1.dp, Brush.verticalGradient(listOf(Color.White.a(edge * k * 1.4f), Color.White.a(edge * k * 0.4f))), shape) else Modifier)
    }
}

private fun classicGlass(shape: Shape, fill: Float, edge: Float): Modifier =
    Modifier.clip(shape).background(Color.White.copy(alpha = fill))
        .then(if (edge > 0f) Modifier.border(1.dp, Color.White.copy(alpha = edge), shape) else Modifier)

private fun liquidGlass(shape: Shape, fill: Float, edge: Float, look: Look, backdrop: Modifier = Modifier): Modifier {
    val k = glassGain(look.glassLevel)
    val raised = edge > 0f
    val rim = (if (raised) 0.85f else 0.45f) * k
    val accent = look.accent
    val smoked = look.wallpaper
    var m: Modifier = Modifier
    if (raised) m = m.drawBehind { softShadow(shape, accent, k) }
    return m.clip(shape).then(backdrop).drawBehind {
        val w = size.width
        val h = size.height
        // على خلفية الجهاز: طبقة دخانية خفيفة عشان النص يفضل مقروء
        if (smoked) drawRect(Color.Black.a(0.10f * k))
        // جسم الزجاج: أفتح من فوق
        drawRect(Brush.verticalGradient(listOf(Color.White.a((fill + 0.06f) * k), Color.White.a(fill * 0.55f * k))))
        // صبغة بلون التمييز ناحية الركن التحتاني
        drawRect(Brush.linearGradient(listOf(Color.Transparent, accent.a(0.14f * k)), start = Offset(w * 0.2f, 0f), end = Offset(w, h)))
        // لمعة الركن العلوي
        drawRect(Brush.radialGradient(listOf(Color.White.a(0.14f * k), Color.Transparent), center = Offset(w * 0.12f, 0f), radius = maxOf(w, h) * 0.75f))
        drawRect(Brush.verticalGradient(0f to Color.White.a(0.07f * k), 0.35f to Color.Transparent, 1f to Color.Transparent))
        // خط لمعان رفيع على الحافة العلوية (بيدي إحساس السُمك)
        if (raised) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.a(0.38f * k), Color.Transparent)),
                topLeft = Offset(0f, 0f), size = Size(w, 1.dp.toPx()),
            )
        }
    }.border(
        1.dp,
        Brush.linearGradient(
            0f to Color.White.a(rim),
            0.30f to Color.White.a(0.10f * k),
            0.70f to Color.White.a(0.06f * k),
            1f to Color.White.a(rim * 0.55f),
        ),
        shape,
    )
}

/** ظل ناعم متدرّج حوالين الشكل (من برّه بس، عشان ما يبانش من جوه الزجاج الشفاف). */
private fun DrawScope.softShadow(shape: Shape, glow: Color, k: Float) {
    val base = shape.createOutline(size, layoutDirection, this)
    val hole = Path().apply {
        when (base) {
            is Outline.Rectangle -> addRect(base.rect)
            is Outline.Rounded -> addRoundRect(base.roundRect)
            is Outline.Generic -> addPath(base.path)
        }
    }
    val dy = 7.dp.toPx()
    clipPath(hole, ClipOp.Difference) {
        listOf(3.dp to 0.10f, 9.dp to 0.07f, 18.dp to 0.045f).forEach { (e, alpha) ->
            val ex = e.toPx()
            val o = shape.createOutline(Size(size.width + 2 * ex, size.height + 2 * ex), layoutDirection, this)
            translate(-ex, -ex + dy) { fillOutline(o, Color.Black.a(alpha * k)) }
        }
        val ex = 6.dp.toPx()
        val o = shape.createOutline(Size(size.width + 2 * ex, size.height + 2 * ex), layoutDirection, this)
        translate(-ex, -ex + dy * 1.4f) { fillOutline(o, glow.a(0.06f * k)) }
    }
}

private fun DrawScope.fillOutline(o: Outline, color: Color) {
    when (o) {
        is Outline.Rectangle -> drawRect(color, Offset(o.rect.left, o.rect.top), Size(o.rect.width, o.rect.height))
        is Outline.Rounded -> drawRoundRect(
            color, Offset(o.roundRect.left, o.roundRect.top), Size(o.roundRect.width, o.roundRect.height), o.roundRect.topLeftCornerRadius,
        )
        is Outline.Generic -> drawPath(o.path, color)
    }
}

/** لمسة Liquid على أيقونة التطبيق: لمعة من فوق، تعتيم خفيف من تحت، وحافة ضوئية رفيعة. */
fun Modifier.liquidIconFinish(shape: Shape, level: Float): Modifier {
    val k = glassGain(level)
    return this.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.White.a(0.14f * k), 0.5f to Color.Transparent, 1f to Color.Black.a(0.08f * k)))
    }.border(
        0.8.dp,
        Brush.linearGradient(0f to Color.White.a(0.55f * k), 0.5f to Color.White.a(0.05f), 1f to Color.White.a(0.30f * k)),
        shape,
    )
}

/** سطح الكروت: أبيض في السماوي، وفي الغامق درجة أفتح من الخلفية. */
fun Look.surface(): Color = if (p.light) Color.White else lerp(p.bg, Color.White, 0.07f)

/** سطح داخلي (شرايح، مسار العدّادات): أفتح/أغمق شوية من الكارت. */
fun Look.surfaceAlt(): Color = if (p.sky) Color(0xFFE0F2FE) else if (p.light) lerp(p.bg, Color.Black, 0.06f) else lerp(p.bg, Color.White, 0.14f)

/** لون كارت الساعة: سماوي ثابت في الثيم السماوي، ولون التمييز في الباقي. */
fun Look.heroColor(): Color = if (p.sky) Color(0xFF38BDF8) else accent

/** لون الكتابة فوق [heroColor]. */
fun Look.heroInk(): Color = if (p.sky) Color(0xFF0B2A3F) else onSolid(accent)

/** لون العدّادات الدائرية. */
fun Look.ringColor(): Color = if (p.sky) Color(0xFF0EA5E9) else accent

/** أسود أو أبيض، أيهما أوضح فوق [c] (تباين ٤٫٥:١ على الأقل). */
fun onSolid(c: Color): Color = if (contrastRatio(c, Color.White) >= contrastRatio(c, Color.Black)) Color.White else Color.Black

fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}
