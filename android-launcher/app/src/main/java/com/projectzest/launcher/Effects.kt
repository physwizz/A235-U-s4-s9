package com.projectzest.launcher

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * تأثيرات الضبابية والحركة (Depth / Pull / Edge / Steam / Motion / Fluted / Bokeh / Focus).
 * الضبابية الحقيقية (RenderEffect) من أندرويد ١٢؛ على الأقدم بيتعرض بديل بسيط (تعتيم) بدل البلور.
 * اللمس بنراقبه من غير ما نستهلكه (Initial pass)، فكل إيماءات الرئيسية فاضلة شغالة.
 */
const val FX_NONE = 0
const val FX_DEPTH = 1
const val FX_PULL = 2
const val FX_EDGE = 3
const val FX_STEAM = 4
const val FX_MOTION = 5
const val FX_FLUTED = 6
const val FX_BOKEH = 7
const val FX_LENS = 8

class Wipe(val pos: Offset, val t: Long)

class FxState {
    var touch by mutableStateOf<Offset?>(null)
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    var holding by mutableStateOf(false)
    var tick by mutableLongStateOf(0L)
    val wipes = mutableStateListOf<Wipe>()
}

/** مقدار البلور بالبكسل لكل تأثير؛ دالة صافية للاختبار. [maxPx] أقصى بلور. */
fun fxBlurAmount(kind: Int, dx: Float, dy: Float, holding: Boolean, distPx: Float, maxPx: Float): Float = when (kind) {
    FX_PULL -> (abs(dy) / distPx).coerceIn(0f, 1f) * maxPx
    FX_MOTION -> (abs(dx) / distPx).coerceIn(0f, 1f) * maxPx * 0.8f
    FX_DEPTH -> if (holding) maxPx * 0.6f else 0f
    else -> 0f
}

fun Modifier.fxObserve(fx: FxState, kind: Int): Modifier = if (kind == FX_NONE) this else pointerInput(kind) {
    awaitPointerEventScope {
        var start = Offset.Zero
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val ch = ev.changes.firstOrNull { it.pressed }
            if (ch == null) {
                fx.touch = null; fx.dx = 0f; fx.dy = 0f
            } else {
                if (fx.touch == null) start = ch.position
                fx.touch = ch.position
                fx.dx = ch.position.x - start.x
                fx.dy = ch.position.y - start.y
                if (kind == FX_STEAM) {
                    fx.wipes.add(Wipe(ch.position, System.nanoTime()))
                    while (fx.wipes.size > 160) fx.wipes.removeAt(0)
                }
            }
        }
    }
}

/** بلور المحتوى (Pull / Motion / Depth) في مرحلة الرسم بس، فمفيش recomposition مع كل حركة. */
fun Modifier.fxBlur(kind: Int, fx: FxState): Modifier =
    if ((kind != FX_PULL && kind != FX_MOTION && kind != FX_DEPTH) || !blurOn()) this
    else graphicsLayer {
        val px = fxBlurAmount(kind, fx.dx, fx.dy, fx.holding, 320.dp.toPx(), 18.dp.toPx())
        renderEffect = if (px > 0.5f && Build.VERSION.SDK_INT >= 31) BlurEffect(px, px, TileMode.Decal) else null
    }

/** رسم فوق الرئيسية: حواف (Edge)، بخار (Steam)، لوح مضلّع (Fluted)، عدسة/Bokeh، وبدائل التعتيم لو مفيش بلور. */
fun Modifier.fxDraw(kind: Int, fx: FxState, look: Look): Modifier = if (kind == FX_NONE) this else drawWithContent {
    drawContent()
    val w = size.width
    val h = size.height
    val bg = look.p.bg
    val t = fx.touch
    val tick = fx.tick
    when (kind) {
        FX_EDGE -> {
            val e = 96.dp.toPx()
            val stops = arrayOf(0f to bg.copy(alpha = 0.85f), 0.25f to bg.copy(alpha = 0.55f), 0.5f to bg.copy(alpha = 0.30f), 0.75f to bg.copy(alpha = 0.12f), 1f to Color.Transparent)
            drawRect(Brush.verticalGradient(colorStops = stops, startY = 0f, endY = e), Offset.Zero, Size(w, e))
            val rev = arrayOf(0f to Color.Transparent, 0.25f to bg.copy(alpha = 0.12f), 0.5f to bg.copy(alpha = 0.30f), 0.75f to bg.copy(alpha = 0.55f), 1f to bg.copy(alpha = 0.85f))
            drawRect(Brush.verticalGradient(colorStops = rev, startY = h - e, endY = h), Offset(0f, h - e), Size(w, e))
        }
        FX_STEAM -> {
            val now = System.nanoTime() + (tick - tick)
            drawIntoCanvas { c ->
                c.saveLayer(Rect(0f, 0f, w, h), Paint())
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.34f))))
                for (wp in fx.wipes) {
                    val age = (((now - wp.t) / 1e9f).coerceIn(0f, 4f)) / 4f
                    drawCircle(Color.Black.copy(alpha = 1f - age), radius = 34.dp.toPx(), center = wp.pos, blendMode = BlendMode.DstOut)
                }
                c.restore()
            }
        }
        FX_FLUTED -> if (t != null) {
            val pw = 120.dp.toPx(); val sw = 5.dp.toPx()
            val left = (t.x - pw / 2).coerceIn(0f, (w - pw).coerceAtLeast(0f))
            var x = left; var k = 0
            while (x < left + pw) {
                drawRect(Color.White.copy(alpha = if (k % 2 == 0) 0.16f else 0.03f), Offset(x, 0f), Size(sw, h))
                x += sw; k++
            }
            drawRect(Color.White.copy(alpha = 0.25f), Offset(left, 0f), Size(pw, h), style = Stroke(1.5.dp.toPx()))
        }
        FX_BOKEH, FX_LENS -> if (t != null) {
            val stops = arrayOf(0f to Color.Transparent, 0.30f to Color.Transparent, 1f to bg.copy(alpha = 0.72f))
            drawRect(Brush.radialGradient(colorStops = stops, center = t, radius = maxOf(w, h) * 0.55f))
            if (kind == FX_BOKEH) {
                for (k in 0 until 9) {
                    val a = k * 0.7f
                    val d = w * 0.38f * (0.6f + 0.1f * (k % 4))
                    val c = Offset(t.x + cos(a) * d, t.y + sin(a) * d)
                    val r = (14 + (k % 3) * 8).dp.toPx()
                    drawCircle(look.accent.copy(alpha = 0.14f), r, c)
                    drawCircle(look.accent.copy(alpha = 0.30f), r, c, style = Stroke(1.dp.toPx()))
                }
            }
            drawCircle(look.accent.copy(alpha = 0.55f), radius = 44.dp.toPx(), center = t, style = Stroke(2.dp.toPx()))
        }
        FX_PULL, FX_DEPTH, FX_MOTION -> if (!blurOn()) {
            // بديل أندرويد أقدم من ١٢: تعتيم بدل البلور
            val a = fxBlurAmount(kind, fx.dx, fx.dy, fx.holding, 320.dp.toPx(), 1f)
            if (a > 0.01f) drawRect(bg.copy(alpha = (a * 0.5f).coerceIn(0f, 0.5f)))
        }
    }
}

/** المؤقتات: Depth (دوسة مطوّلة) وإخفاء بقع البخار القديمة (Steam). */
@Composable
fun FxEffects(kind: Int, fx: FxState) {
    val pressed by remember { derivedStateOf { fx.touch != null } }
    LaunchedEffect(kind, pressed) {
        if (kind == FX_DEPTH && pressed) { delay(450); fx.holding = true } else fx.holding = false
    }
    val has by remember { derivedStateOf { fx.wipes.isNotEmpty() } }
    LaunchedEffect(kind, has) {
        if (kind == FX_STEAM && has) {
            while (true) {
                androidx.compose.runtime.withFrameNanos { fx.tick = it }
                val cutoff = System.nanoTime() - 4_000_000_000L
                while (fx.wipes.isNotEmpty() && fx.wipes[0].t < cutoff) fx.wipes.removeAt(0)
                if (fx.wipes.isEmpty()) break
            }
        }
    }
}
