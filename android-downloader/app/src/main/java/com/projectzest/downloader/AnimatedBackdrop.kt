package com.projectzest.downloader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** شكل الحركة اللي فوق الكُرات المتحركة: كل ثيم ليه شخصية مختلفة. */
internal enum class MotionStyle {
    /** نجوم صغيرة بتلمع وبتتحرك ببطء جدًا (Aurora). */
    TWINKLE,
    /** تراب دهبي طالع لفوق (Gold). */
    DUST,
    /** فقاعات فاضية طالعة لفوق (Lime). */
    BUBBLES,
    /** دوائر ناعمة كبيرة بتعدّي أفقيًا (Pearl). */
    DRIFT,
    /** يراعات بتلف في مدارات صغيرة وبتلمع (Emerald). */
    FIREFLY,
}

@Immutable
internal class FxMotion(val style: MotionStyle, val colors: List<Color>, val count: Int)

/** جزيء واحد: كل القيم ثابتة (seed)، والحركة بتتحسب من الطور العام بس عشان اللفة تتكرر من غير قفزة. */
private class Particle(
    val x: Float,
    val y: Float,
    val size: Float,
    /** عدد لفّات الصعود/العبور في الدورة الكاملة (عدد صحيح عشان الحلقة تقفل). */
    val wraps: Int,
    val swayAmp: Float,
    val swayM: Int,
    val twM: Int,
    val phase: Float,
    val color: Int,
)

private const val TAU = (2.0 * PI).toFloat()

/** مدة الدورة الكاملة بالمللي ثانية. كل الحركات مضروبة في أعداد صحيحة منها فبتتكرر بسلاسة. */
private const val CYCLE_MS = 40_000

private fun frac(v: Float): Float = v - floor(v)

internal fun particleSizeRangeDp(style: MotionStyle): Pair<Float, Float> = when (style) {
    MotionStyle.TWINKLE -> 0.8f to 2.0f
    MotionStyle.DUST -> 0.8f to 2.2f
    MotionStyle.BUBBLES -> 4f to 14f
    MotionStyle.DRIFT -> 24f to 70f
    MotionStyle.FIREFLY -> 1.5f to 3f
}

private fun makeParticles(m: FxMotion): List<Particle> {
    val rnd = Random(m.style.ordinal * 7919 + m.count)
    val (lo, hi) = particleSizeRangeDp(m.style)
    return List(m.count) {
        Particle(
            x = rnd.nextFloat(),
            y = rnd.nextFloat(),
            size = lo + (hi - lo) * rnd.nextFloat(),
            wraps = 1 + rnd.nextInt(3),
            swayAmp = 0.01f + 0.03f * rnd.nextFloat(),
            swayM = 1 + rnd.nextInt(3),
            twM = 3 + rnd.nextInt(6),
            phase = rnd.nextFloat(),
            color = rnd.nextInt(m.colors.size.coerceAtLeast(1)),
        )
    }
}

/** لو المستخدم قفل الأنيميشن من إعدادات النظام (Remove animations / مقياس 0) منحرّكش حاجة. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            android.provider.Settings.Global.getFloat(
                ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ) == 0f
        }.getOrDefault(false) || MotionGuard.powerSave(ctx)
    }
}

/**
 * الخلفية المتحركة للثيمات الجديدة: كُرات الضوء بتتحرك وبتنبض ببطء + طبقة جزيئات حسب [FxMotion] بتاعة الثيم.
 * الحركة كلها بتتقرا في مرحلة الرسم بس (drawBehind) فمفيش recomposition للشاشات، وبتقف لوحدها لما التطبيق يختفي.
 * لو [animated] = false أو النظام قافل الأنيميشن بترجع للشكل الثابت القديم بالظبط.
 */
@Composable
internal fun AnimatedBackdrop(bg: Color, fx: ZestFx, animated: Boolean, content: @Composable () -> Unit) {
    val live = animated && !rememberReduceMotion()
    val cycle: State<Float>? = if (live) {
        rememberInfiniteTransition(label = "zestBackdrop").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "cycle",
        )
    } else null
    val motion = fx.motion
    val particles = remember(motion, live) { if (live && motion != null) makeParticles(motion) else emptyList() }

    Box(
        Modifier.fillMaxSize().background(bg).drawBehind {
            val c = cycle?.value ?: 0f
            fx.orbs.forEachIndexed { i, o ->
                val m = 1 + i % 2
                val dx = if (live) 0.07f * sin(TAU * (c * m + i * 0.27f)) else 0f
                val dy = if (live) 0.05f * cos(TAU * (c * m + i * 0.41f)) else 0f
                val pulse = if (live) 1f + 0.08f * sin(TAU * (c * 2 + i * 0.2f)) else 1f
                drawRect(
                    Brush.radialGradient(
                        listOf(o.color, Color.Transparent),
                        center = Offset(size.width * (o.x + dx), size.height * (o.y + dy)),
                        radius = size.minDimension * o.r * pulse,
                    ),
                )
            }
            if (motion != null) particles.forEach { drawParticle(it, motion, c) }
        },
    ) { content() }
}

private fun DrawScope.drawParticle(p: Particle, m: FxMotion, c: Float) {
    val w = size.width
    val h = size.height
    val col = m.colors[p.color % m.colors.size]
    val r = p.size.dp.toPx()
    val tw = 0.5f + 0.5f * sin(TAU * (c * p.twM + p.phase))
    when (m.style) {
        MotionStyle.TWINKLE -> {
            val cx = w * (p.x + p.swayAmp * 0.5f * sin(TAU * (c * p.swayM + p.phase)))
            val cy = h * (p.y + p.swayAmp * 0.5f * cos(TAU * (c * p.swayM + p.phase)))
            drawCircle(col.copy(alpha = col.alpha * (0.15f + 0.6f * tw)), r, Offset(cx, cy))
        }
        MotionStyle.DUST -> {
            val f = frac(p.y + c * p.wraps)
            val cx = w * (p.x + p.swayAmp * sin(TAU * (c * p.swayM + p.phase)))
            val cy = h * (1.08f - 1.16f * f)
            val a = edgeFade(f) * (0.25f + 0.45f * tw)
            drawCircle(col.copy(alpha = col.alpha * a), r, Offset(cx, cy))
        }
        MotionStyle.BUBBLES -> {
            val f = frac(p.y + c * p.wraps)
            val cx = w * (p.x + p.swayAmp * sin(TAU * (c * p.swayM + p.phase)))
            val cy = h * (1.08f - 1.16f * f)
            drawCircle(col.copy(alpha = col.alpha * edgeFade(f) * 0.28f), r, Offset(cx, cy), style = Stroke(1.dp.toPx()))
        }
        MotionStyle.DRIFT -> {
            val f = frac(p.x + c * p.wraps)
            val cx = w * (-0.15f + 1.3f * f)
            val cy = h * (p.y + p.swayAmp * sin(TAU * (c * p.swayM + p.phase)))
            val a = edgeFade(f) * 0.22f
            drawCircle(
                Brush.radialGradient(
                    listOf(col.copy(alpha = col.alpha * a), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                r,
                Offset(cx, cy),
            )
        }
        MotionStyle.FIREFLY -> {
            val cx = w * (p.x + 0.06f * sin(TAU * (c * p.swayM + p.phase)))
            val cy = h * (p.y + 0.05f * cos(TAU * (c * (p.swayM + 1) + p.phase)))
            val a = tw * tw
            drawCircle(col.copy(alpha = col.alpha * 0.22f * a), r * 3.2f, Offset(cx, cy))
            drawCircle(col.copy(alpha = col.alpha * 0.9f * a), r, Offset(cx, cy))
        }
    }
}

/** بيخلّي الجزيء يظهر ويختفي بنعومة عند أول وآخر مشواره بدل ما يقفز. */
private fun edgeFade(f: Float): Float = min(1f, min(f / 0.1f, (1f - f) / 0.1f)).coerceIn(0f, 1f)
