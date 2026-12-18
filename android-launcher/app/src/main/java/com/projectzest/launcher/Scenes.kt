package com.projectzest.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** خلفيات المشاهد (غروب، شفق، جبال…) لبعض التصاميم. بتترسم فوق لون الخلفية، وبشفافية معتدلة عشان النص يفضل مقروء. */
const val SCENE_NONE = 0
const val SCENE_SUNSET = 1
const val SCENE_DUSK = 2
const val SCENE_MOUNTAINS = 3
const val SCENE_AURORA = 4
const val SCENE_DUNES = 5
const val SCENE_STARS = 6
const val SCENE_WATER = 7

private fun Color.a(x: Float) = copy(alpha = x.coerceIn(0f, 1f))

/** [t] طور من 0 لـ 2π (بيدور ببطء)؛ 0 لو الحركة واقفة. */
fun DrawScope.drawScene(look: Look, t: Float) {
    val w = size.width
    val h = size.height
    val bg = look.p.bg
    val glow = look.p.glow
    val acc = look.accent
    when (look.scene) {
        SCENE_SUNSET -> {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, glow.a(0.40f), acc.a(0.45f)), startY = h * 0.30f, endY = h))
            val c = Offset(w * 0.5f, h * 0.80f + 10f * sin(t))
            drawCircle(Brush.radialGradient(listOf(acc.a(0.75f), Color.Transparent), center = c, radius = w * 0.55f), radius = w * 0.55f, center = c)
            drawCircle(lerp(acc, Color.White, 0.35f).a(0.9f), radius = w * 0.11f, center = c)
            ridge(h * 0.90f, h * 0.025f, 0.012f, 1f, lerp(bg, Color.Black, 0.35f).a(0.85f))
        }
        SCENE_DUSK -> {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, glow.a(0.35f), acc.a(0.22f)), startY = h * 0.2f, endY = h))
            stars(60, t, look.p.onBg, 0.7f, h * 0.65f)
        }
        SCENE_MOUNTAINS -> {
            drawRect(Brush.verticalGradient(listOf(glow.a(0.35f), Color.Transparent, acc.a(0.18f)), startY = 0f, endY = h))
            stars(25, t, look.p.onBg, 0.5f, h * 0.35f)
            peaks(h * 0.80f, h * 0.10f, 0.010f, 0.5f, lerp(bg, acc, 0.12f))
            peaks(h * 0.86f, h * 0.08f, 0.015f, 2.1f, lerp(bg, acc, 0.20f))
            peaks(h * 0.93f, h * 0.06f, 0.022f, 4.0f, lerp(bg, Color.Black, 0.25f))
        }
        SCENE_AURORA -> {
            for (k in 0 until 3) {
                val p = Path()
                val base = h * (0.16f + 0.12f * k)
                p.moveTo(0f, 0f)
                var x = 0f
                while (x <= w) {
                    p.lineTo(x, base + h * 0.05f * sin(x / w * 5f + t + k * 1.7f) + h * 0.02f * sin(x / w * 11f - t * 2f))
                    x += 10f
                }
                p.lineTo(w, 0f); p.close()
                val col = if (k == 1) glow else acc
                drawPath(p, Brush.verticalGradient(listOf(Color.Transparent, col.a(0.32f - 0.06f * k)), startY = 0f, endY = base + h * 0.06f))
            }
            stars(30, t, look.p.onBg, 0.5f, h * 0.5f)
        }
        SCENE_DUNES -> {
            drawRect(Brush.verticalGradient(listOf(glow.a(0.55f), Color.Transparent), startY = 0f, endY = h * 0.5f))
            val c = Offset(w * 0.75f, h * 0.14f)
            drawCircle(Brush.radialGradient(listOf(Color.White.a(0.8f), acc.a(0.25f), Color.Transparent), center = c, radius = w * 0.3f), radius = w * 0.3f, center = c)
            ridge(h * 0.80f, h * 0.035f, 0.007f, 0.3f, lerp(bg, acc, 0.14f))
            ridge(h * 0.88f, h * 0.035f, 0.009f, 2.5f, lerp(bg, acc, 0.24f))
            ridge(h * 0.95f, h * 0.025f, 0.012f, 5.0f, lerp(bg, acc, 0.34f))
        }
        SCENE_STARS -> {
            drawRect(Brush.radialGradient(listOf(glow.a(0.45f), Color.Transparent), center = Offset(w * 0.5f, h * 0.35f), radius = w * 1.1f))
            stars(90, t, look.p.onBg, 0.9f, h)
        }
        SCENE_WATER -> {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, acc.a(0.20f), glow.a(0.30f)), startY = 0f, endY = h))
            for (k in 0 until 6) {
                val p = Path()
                val y0 = h * (0.25f + 0.13f * k)
                p.moveTo(0f, y0)
                var x = 0f
                while (x <= w) { p.lineTo(x, y0 + 9f * sin(x / w * 6f + t * 2f + k)); x += 12f }
                drawPath(p, look.p.onBg.a(0.07f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
        }
    }
}

private fun DrawScope.stars(n: Int, t: Float, color: Color, maxAlpha: Float, maxY: Float) {
    for (k in 0 until n) {
        val x = size.width * (((k * 53 + 7) % 100) / 100f)
        val y = maxY * (((k * 37 + 11) % 100) / 100f)
        val tw = 0.55f + 0.45f * sin(t * (1 + k % 3) + k)
        drawCircle(color.a(maxAlpha * tw), radius = if (k % 7 == 0) 2.6f else 1.5f, center = Offset(x, y))
    }
}

private fun DrawScope.ridge(baseY: Float, amp: Float, freq: Float, seed: Float, color: Color) {
    val p = Path()
    p.moveTo(0f, size.height)
    var x = 0f
    while (x <= size.width) {
        p.lineTo(x, baseY + amp * sin(x * freq + seed) + amp * 0.5f * sin(x * freq * 2.3f + seed * 1.7f))
        x += 8f
    }
    p.lineTo(size.width, size.height); p.close()
    drawPath(p, color)
}

private fun DrawScope.peaks(baseY: Float, amp: Float, freq: Float, seed: Float, color: Color) {
    val p = Path()
    p.moveTo(0f, size.height)
    var x = 0f
    while (x <= size.width) {
        p.lineTo(x, baseY - amp * abs(sin(x * freq + seed)) - amp * 0.4f * abs(cos(x * freq * 1.9f + seed)))
        x += 8f
    }
    p.lineTo(size.width, size.height); p.close()
    drawPath(p, color)
}

/** دورة كاملة 2π، بتتحسب من وقت بالمللي ثانية (للاختبار). */
fun scenePhase(ms: Long, periodMs: Long = 60_000L): Float = ((ms % periodMs).toFloat() / periodMs) * (2f * PI.toFloat())
