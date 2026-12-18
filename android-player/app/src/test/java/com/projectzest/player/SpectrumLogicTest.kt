package com.projectzest.player

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumLogicTest {
    private fun sine(hz: Float, n: Int, rate: Int, amp: Float = 1f) = FloatArray(n) { (amp * sin(2.0 * PI * hz * it / rate)).toFloat() }

    @Test fun fftFindsASinePeakAtTheRightBin() {
        val n = 1024
        val re = sine(44100f * 64 / n, n, 44100)   // بالظبط على bin رقم 64
        val im = FloatArray(n)
        fft(re, im)
        var best = 0; var bestMag = 0f
        for (k in 1 until n / 2) { val m = re[k] * re[k] + im[k] * im[k]; if (m > bestMag) { bestMag = m; best = k } }
        assertEquals(64, best)
    }

    @Test(expected = IllegalArgumentException::class) fun fftRejectsNonPowerOfTwo() { fft(FloatArray(100), FloatArray(100)) }

    @Test fun silenceGivesAllZeroBands() {
        val b = spectrumBands(FloatArray(1024), 44100, 24)
        assertTrue(b.all { it == 0f })
    }

    @Test fun aToneLightsTheBandThatContainsIt() {
        val rate = 44100
        val bands = 24
        val b = spectrumBands(sine(1000f, 1024, rate), rate, bands)
        val edges = bandEdges(bands, rate)
        val expected = (0 until bands).first { edges[it] <= 1000f && 1000f < edges[it + 1] }
        val loudest = b.indices.maxByOrNull { b[it] }!!
        assertTrue("loudest=$loudest expected=$expected", kotlin.math.abs(loudest - expected) <= 1)
        assertTrue(b[loudest] > 0.8f)
        // باند بعيد جدًا (أول باند) هادي
        assertTrue(b[0] < 0.3f)
    }

    @Test fun quietToneIsLowerThanLoudTone() {
        val rate = 44100
        val loud = spectrumBands(sine(1000f, 1024, rate, 1f), rate, 24).max()
        val quiet = spectrumBands(sine(1000f, 1024, rate, 0.01f), rate, 24).max()
        assertTrue(quiet < loud)
    }

    @Test fun bandEdgesAreIncreasingAndBoundedByNyquist() {
        val e = bandEdges(32, 22050)
        for (i in 1 until e.size) assertTrue(e[i] > e[i - 1])
        assertTrue(e.last() < 11025f)
        assertEquals(40f, e.first(), 0.01f)
    }

    @Test fun smoothingRisesFastAndFallsSlowly() {
        val prev = floatArrayOf(0f, 1f)
        smoothBands(prev, floatArrayOf(1f, 0f), attack = 0.5f, release = 0.1f)
        assertEquals(0.5f, prev[0], 1e-6f)
        assertEquals(0.9f, prev[1], 1e-6f)
    }

    @Test fun tapReturnsRecentSamplesAndZerosBeforeStart() {
        AudioTap.clear(); AudioTap.sampleRate = 1000; AudioTap.latencyMs = 0
        for (i in 1..10) AudioTap.write(i.toFloat())
        val s = AudioTap.snapshot(4)
        assertEquals(listOf(7f, 8f, 9f, 10f), s.toList())
        val early = AudioTap.snapshot(16)
        assertEquals(0f, early[0], 0f)
        assertEquals(10f, early[15], 0f)
    }

    @Test fun tapLatencyShiftsTheWindowBack() {
        AudioTap.clear(); AudioTap.sampleRate = 1000; AudioTap.latencyMs = 3
        for (i in 1..10) AudioTap.write(i.toFloat())
        assertEquals(listOf(4f, 5f, 6f, 7f), AudioTap.snapshot(4).toList())
        AudioTap.latencyMs = 180
    }

    @Test fun lowBandsAreNotAllIdenticalAndToneLightsTheRightOne() {
        // مع نافذة 4096 على 44.1kHz: نغمة 50Hz لازم تنوّر أول باند/اتنين، وباقي الأعمدة الواطية تفضل مختلفة عنها
        val rate = 44100
        val b = spectrumBands(sine(50f, SPECTRUM_FFT_SIZE, rate), rate, 24)
        val loudest = b.indices.maxByOrNull { b[it] }!!
        assertTrue("loudest=$loudest", loudest <= 1)
        assertTrue(b[loudest] > 0.7f)
        assertTrue("band 4 should be much quieter", b[4] < b[loudest] - 0.2f)
        assertTrue("first 5 bands must not be identical", b.take(5).distinct().size > 1)
    }

    @Test fun analyzerIsReusableAndMatchesTheConvenienceFunction() {
        val rate = 48000
        val a = SpectrumAnalyzer(SPECTRUM_FFT_SIZE)
        val out = FloatArray(24)
        val tone1k = sine(1000f, SPECTRUM_FFT_SIZE, rate)
        val tone5k = sine(5000f, SPECTRUM_FFT_SIZE, rate)
        a.analyze(tone1k, rate, out)
        assertEquals(spectrumBands(tone1k, rate, 24).toList(), out.toList())
        // استدعاء تاني بنفس الـ analyzer مش بيورّث حاجة من الأول
        a.analyze(tone5k, rate, out)
        assertEquals(spectrumBands(tone5k, rate, 24).toList(), out.toList())
    }
}
