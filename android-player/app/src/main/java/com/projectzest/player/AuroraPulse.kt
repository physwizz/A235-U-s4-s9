package com.projectzest.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/**
 * حالة "الثيم المتحرك": [level] نبض الأغنية (0..1، الباس أساسًا) و[phase] طور حركة بطيئة.
 * بتتقرا في مرحلة الرسم بس (AuroraBackground)، فتحديثها كل فريم مبيعملش recomposition للشاشة.
 */
object AuroraPulse {
    var level by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)
}

/**
 * بيحلّل صوت الأغنية الشغالة (من [AudioTap]، من غير صلاحية ميكروفون) ويكتب النبض والطور في [AuroraPulse].
 * [active] = الخيار شغّال + الأغنية شغالة + التطبيق ظاهر. لما يقف النبض بينزل بالراحة.
 */
@Composable
fun AuroraPulseDriver(active: Boolean) {
    DisposableEffect(active) {
        if (active) AudioTap.acquire()
        onDispose { if (active) AudioTap.release() }
    }
    LaunchedEffect(active) {
        if (active) {
            val samples = FloatArray(SPECTRUM_FFT_SIZE)
            val analyzer = SpectrumAnalyzer(SPECTRUM_FFT_SIZE)
            val next = FloatArray(8)
            val smoothed = FloatArray(8)
            var last = 0L
            var sinceAnalysis = 0L
            while (true) {
                val now = withFrameNanos { it }
                val dt = if (last == 0L) 0L else now - last
                last = now
                sinceAnalysis += dt
                // التحليل كل ~33ms (30fps) كفاية لنبض ناعم وبيوفّر CPU
                if (sinceAnalysis >= 33_000_000L) {
                    sinceAnalysis = 0L
                    AudioTap.snapshot(samples.size, samples)
                    analyzer.analyze(samples, AudioTap.sampleRate, next)
                    smoothBands(smoothed, next, attack = 0.5f, release = 0.12f)
                    val bass = (smoothed[0] + smoothed[1] + smoothed[2]) / 3f
                    val all = smoothed.average().toFloat()
                    AuroraPulse.level = (bass * 0.7f + all * 0.3f).coerceIn(0f, 1f)
                }
                // حركة بطيئة دايمًا، وتسرع شوية مع الطاقة العالية
                AuroraPulse.phase += dt / 1_000_000_000f * (0.35f + 0.9f * AuroraPulse.level)
            }
        } else {
            while (AuroraPulse.level > 0.01f) {
                withFrameNanos { }
                AuroraPulse.level *= 0.88f
            }
            AuroraPulse.level = 0f
        }
    }
}
