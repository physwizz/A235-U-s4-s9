package com.projectzest.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.sin

/** لمسة اهتزاز خفيفة (Play / Favorite / سحب). */
fun Modifier.hapticClick(onClick: () -> Unit): Modifier = this.then(
    Modifier.pointerInput(onClick) {
        detectTapGestures {
            // الـ haptic من الـ view في الـ composable اللي بيستدعي performHaptic()
            onClick()
        }
    },
)

@Composable
fun rememberHaptic(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        {
            try {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            } catch (_: Exception) {
            }
        }
    }
}

/**
 * موجة الـ seek: بتبدأ بموجة شكلية ثابتة لكل أغنية، ولما [WaveformExtractor] يخلّص فك الأغنية بتتحوّل للموجة الحقيقية
 * (وبتفضل الشكلية لو الفك فشل أو الأغنية أطول من الحد). [trackDurationMs] = مدة الـ Track (ثابتة، لمفتاح الكاش).
 */
@Composable
fun WaveformSeekBar(
    trackId: Long,
    uri: android.net.Uri,
    trackDurationMs: Long,
    positionMs: Long,
    durationMs: Long,
    dragMs: Float?,
    onDrag: (Float?) -> Unit,
    onSeek: (Long) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val real by produceState<ByteArray?>(null, trackId, uri) {
        value = null
        value = WaveformExtractor.load(ctx, trackId, uri, trackDurationMs)
    }
    val fake = remember(trackId) { proceduralWave(trackId, 64) }
    val bars = remember(real, fake) {
        real?.let { r -> resampleWave(r, 64).let { w -> stretchWave(FloatArray(w.size) { waveHeight(w[it]) }) } } ?: fake
    }
    val dur = durationMs.coerceAtLeast(1)
    val pos = (dragMs ?: positionMs.toFloat()).coerceIn(0f, dur.toFloat())
    val frac = pos / dur
    // TalkBack: الموجة بتتقري كـ slider (الوصف + "الوقت من المدة" + تقديم/تأخير بالإيماءة)
    val seekDesc = stringResource(R.string.seek_bar_desc)
    val seekState = stringResource(R.string.seek_bar_state, formatTime(pos.toLong()), formatTime(dur))
    val style = remember(ctx) { PlayerSettings(ctx).waveStyle }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = seekDesc
                stateDescription = seekState
                progressBarRangeInfo = ProgressBarRangeInfo(pos, 0f..dur.toFloat())
                setProgress { target ->
                    onSeek(target.toLong().coerceIn(0L, dur))
                    true
                }
            }
            .pointerInput(dur) {
                detectTapGestures { offset ->
                    val f = fractionAt(offset.x, size.width.toFloat())
                    onSeek(seekMsAt(f, dur))
                    onDrag(null)
                }
            }
            .pointerInput(dur) {
                var last = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = fractionAt(offset.x, size.width.toFloat())
                        last = seekMsAt(f, dur).toFloat()
                        onDrag(last)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = fractionAt(change.position.x, size.width.toFloat())
                        last = seekMsAt(f, dur).toFloat()
                        onDrag(last)
                    },
                    onDragEnd = {
                        onSeek(last.toLong())
                        onDrag(null)
                    },
                    onDragCancel = { onDrag(null) },
                )
            },
    ) {
        if (style == 0) drawWaveform(bars, frac, accent) else drawCurve(bars, frac, accent, style == 2)
    }
}

private fun DrawScope.drawWaveform(bars: FloatArray, progress: Float, accent: Color) {
    val n = bars.size
    if (n == 0 || size.width <= 0f) return
    val gap = 2f
    val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1.5f)
    val mid = size.height / 2f
    val playedUntil = progress.coerceIn(0f, 1f) * size.width
    for (i in 0 until n) {
        val h = (bars[i] * size.height * 0.9f).coerceAtLeast(4f)
        val x = i * (w + gap)
        val color = if (x + w / 2f <= playedUntil) accent else if (AuroraMode.light) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.22f)
        drawRoundRect(
            color = color,
            topLeft = Offset(x, mid - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(w / 2f, w / 2f),
        )
    }
}

/** أعمدة 0..1 ثابتة لكل trackId (شكل موجة مقنع من غير decode). */
fun proceduralWave(trackId: Long, n: Int): FloatArray {
    val seed = trackId xor (trackId ushr 32)
    return FloatArray(n) { i ->
        val a = sin((i + 1) * 0.37 + seed * 0.0001) * 0.35
        val b = sin((i + 3) * 0.11 + seed * 0.0003) * 0.25
        val c = sin((i * i) * 0.02 + seed * 0.00007) * 0.2
        ((0.45 + a + b + c).toFloat()).coerceIn(0.12f, 1f)
    }
}

/** طيف خفيف خلف الغلاف — يشتغل لما visualizer = true. */
@Composable
fun SpectrumBehind(active: Boolean, accent: Color, modifier: Modifier = Modifier) {
    // بيقف مع "إزالة الأنيميشن" ووضع توفير الطاقة
    val run = active && !rememberReduceMotion()
    // المصفوفات والـ analyzer بتتحجز مرة واحدة؛ الـ tick بس بيتغيّر كل فريم عشان الـ Canvas يتعاد رسمه (من غير copyOf).
    val smoothed = remember { FloatArray(24) }
    val next = remember { FloatArray(24) }
    val samples = remember { FloatArray(SPECTRUM_FFT_SIZE) }
    val analyzer = remember { SpectrumAnalyzer(SPECTRUM_FFT_SIZE) }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(run) {
        if (run) AudioTap.acquire()
        onDispose { if (run) AudioTap.release() }
    }
    LaunchedEffect(run) {
        if (!run) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            if (!AudioTap.enabled) continue
            AudioTap.snapshot(samples.size, samples)
            analyzer.analyze(samples, AudioTap.sampleRate, next)
            smoothBands(smoothed, next)
            tick++
        }
    }
    Canvas(modifier.fillMaxSize()) {
        if (!run) return@Canvas
        @Suppress("UNUSED_VARIABLE") val frame = tick   // قراءة الـ state هنا بتخلّي الـ Canvas يتعاد رسمه مع كل فريم
        val bands = smoothed
        val n = bands.size
        val w = size.width / (n * 1.4f)
        val gap = w * 0.4f
        val baseY = size.height * 0.92f
        val maxH = size.height * 0.55f
        for (i in 0 until n) {
            val h = max(2f, bands[i] * maxH)
            val x = (size.width - (n * w + (n - 1) * gap)) / 2f + i * (w + gap)
            drawRoundRect(
                color = accent.copy(alpha = 0.08f + bands[i] * 0.12f),
                topLeft = Offset(x, baseY - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f, w / 2f),
            )
        }
    }
}

/** عنوان + فنان مع انتقال عند تغيير الأغنية. */
/** اتجاه النص بيتحدد من المحتوى (عنوان عربي/إنجليزي مخلوط ما يتقلبش مع اتجاه الواجهة). */
internal val ContentDirStyle = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Content)

/** تمرير أفقي (marquee) للعناوين الطويلة بدل القطع بـ "…". */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun Modifier.titleMarquee(): Modifier = this.basicMarquee(iterations = 3, initialDelayMillis = 1500, velocity = 40.dp)

/** عرض التلاشي على طرفي الـ marquee. */
internal val MarqueeFade = 12.dp

/**
 * marquee بيقف الأول على بداية العنوان، وبعدين يتحرك، مع تلاشي على الطرفين.
 * الـ padding جوه المحتوى المتحرك عشان أول حرف ما يبقاش باهت وهو واقف.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun Modifier.fadingMarquee(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = MarqueeFade.toPx()
        // الطرف اللي جنب زرار التشغيل أعرض عشان بداية الدورة الجاية (حرف M مثلًا) ما تظهرش تحت الزرار
        val wEnd = (MarqueeFade * 2.5f).toPx().coerceAtMost(size.width / 2)
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = w),
            size = Size(w, size.height), blendMode = BlendMode.DstIn,
        )
        drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - wEnd, endX = size.width),
            topLeft = Offset(size.width - wEnd, 0f), size = Size(wEnd, size.height), blendMode = BlendMode.DstIn,
        )
    }
    .basicMarquee(iterations = 3, initialDelayMillis = 2500, repeatDelayMillis = 2000, velocity = 35.dp)
    .padding(horizontal = MarqueeFade)

@Composable
fun AnimatedTrackMeta(title: String, artist: String, nextUp: String?, modifier: Modifier = Modifier, centered: Boolean = false) {
    AnimatedContent(
        targetState = title to artist,
        transitionSpec = {
            (fadeIn() + slideInVertically { it / 4 }) togetherWith (fadeOut() + slideOutVertically { -it / 4 })
        },
        label = "trackMeta",
        modifier = modifier,
    ) { (ti, ar) ->
        Column(
            if (centered) Modifier.fillMaxWidth() else Modifier,
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(ti, color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold, lineHeight = 30.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = ContentDirStyle)
            Text(ar, color = Aurora.Sub, fontSize = ZestSize.title, fontWeight = FontWeight.Medium, maxLines = 1, style = ContentDirStyle, modifier = Modifier.padding(top = 2.dp))
            if (nextUp != null) {
                Text(nextUp, color = Aurora.Sub.copy(alpha = .85f), fontSize = ZestSize.caption, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** حالة فاضية موحّدة. */
@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.glass(Aurora.rLg).padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, tint = Aurora.Sub, modifier = Modifier.size(40.dp))
            Text(message, color = Aurora.Sub, fontSize = ZestSize.title, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun EmptyQueueState() = EmptyState(Icons.Rounded.QueueMusic, stringResource(R.string.queue) + " — 0")

@Composable
fun EmptySearchState() = EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.search_hint))

@Composable
fun EmptyFavoritesState() = EmptyState(Icons.Rounded.LibraryMusic, stringResource(R.string.favorites))

/** موجة ناعمة مليانة، أو خط بسيط بنقطة عند مكان التشغيل. */
private fun DrawScope.drawCurve(bars: FloatArray, progress: Float, accent: Color, flat: Boolean) {
    val n = bars.size
    if (n < 2 || size.width <= 0f) return
    val mid = size.height / 2f
    val rest = if (AuroraMode.light) Color.Black.copy(alpha = .18f) else Color.White.copy(alpha = .22f)
    val x = progress.coerceIn(0f, 1f) * size.width
    if (flat) {
        val w = 4.dp.toPx()
        drawLine(rest, Offset(0f, mid), Offset(size.width, mid), w, androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(accent, Offset(0f, mid), Offset(x, mid), w, androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(accent, 7.dp.toPx(), Offset(x, mid))
        return
    }
    val step = size.width / (n - 1)
    fun y(i: Int, dir: Int) = mid + dir * bars[i] * size.height * .45f
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(0f, y(0, -1))
        for (i in 1 until n) cubicTo((i - .5f) * step, y(i - 1, -1), (i - .5f) * step, y(i, -1), i * step, y(i, -1))
        lineTo(size.width, y(n - 1, 1))
        for (i in n - 2 downTo 0) cubicTo((i + .5f) * step, y(i + 1, 1), (i + .5f) * step, y(i, 1), i * step, y(i, 1))
        close()
    }
    drawPath(path, rest)
    drawContext.canvas.save()
    drawContext.canvas.clipRect(0f, 0f, x, size.height)
    drawPath(path, accent)
    drawContext.canvas.restore()
}
