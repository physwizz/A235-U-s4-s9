package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformLogicTest {
    @Test fun emptyAccumulatorGivesNull() { assertNull(PeakAccumulator(10, 1_000_000).result()) }

    @Test fun zeroDurationIgnoresSamples() {
        val a = PeakAccumulator(4, 0); a.add(10, 1f); assertNull(a.result())
    }

    @Test fun loudSectionIsTallerThanQuietSection() {
        val a = PeakAccumulator(4, 4_000_000)
        for (t in 0 until 1_000_000 step 1000) a.add(t.toLong(), 0.1f)          // عمود 0 هادي
        for (t in 1_000_000 until 2_000_000 step 1000) a.add(t.toLong(), 0.9f)  // عمود 1 عالي
        val r = a.result()!!
        assertTrue(waveHeight(r[1]) > waveHeight(r[0]))
        assertEquals(255, r[1].toInt() and 0xFF)   // الأعلى = 255
    }

    @Test fun emptyTrailingBarsRepeatThePreviousOne() {
        val a = PeakAccumulator(4, 4_000_000)
        a.add(0, 0.5f)
        val r = a.result()!!
        assertEquals(r[0], r[3])
    }

    @Test fun sampleAtTheVeryEndLandsInTheLastBar() {
        val a = PeakAccumulator(4, 4_000_000)
        a.add(4_000_000, 1f)   // بالظبط على النهاية
        assertNotNull(a.result())
    }

    @Test fun normalizeSilenceIsAllZeros() { assertTrue(normalizeWave(FloatArray(8)).all { it.toInt() == 0 }) }

    @Test fun resamplingKeepsPeaks() {
        val src = byteArrayOf(0, 0, 0, 100, 0, 0, 0, 0)
        val r = resampleWave(src, 2)
        assertEquals(100, r[0].toInt() and 0xFF)
        assertEquals(0, r[1].toInt() and 0xFF)
        assertEquals(5, resampleWave(src, 5).size)
        assertEquals(3, resampleWave(ByteArray(0), 3).size)
    }

    @Test fun fractionAndSeekMapping() {
        assertEquals(0.5f, fractionAt(50f, 100f), 0f)
        assertEquals(0f, fractionAt(-5f, 100f), 0f)
        assertEquals(1f, fractionAt(500f, 100f), 0f)
        assertEquals(0f, fractionAt(10f, 0f), 0f)
        assertEquals(30_000L, seekMsAt(0.5f, 60_000))
        assertEquals(60_000L, seekMsAt(2f, 60_000))
        assertEquals(0L, seekMsAt(0.5f, 0))
    }

    @Test fun supportedDurations() {
        assertFalse(waveformSupported(0))
        assertTrue(waveformSupported(200_000))
        assertFalse(waveformSupported(WAVE_MAX_DURATION_MS + 1))
    }

    @Test fun addPcmReadsStereoS16AndKeepsBufferPosition() {
        val bb = java.nio.ByteBuffer.allocate(4 * 8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        // 8 فريمات استريو: أول 4 هادية، آخر 4 عالية
        repeat(4) { bb.putShort(1000).putShort(-1000) }
        repeat(4) { bb.putShort(30000).putShort(30000) }
        bb.flip()
        val a = PeakAccumulator(2, 8_000_000)   // 8 ثواني، 1 فريم/ثانية (rate=1)
        a.addPcm(bb, float = false, channels = 2, startUs = 0, sampleRate = 1, stride = 1)
        assertEquals(0, bb.position())
        val r = a.result()!!
        assertTrue(waveHeight(r[1]) > waveHeight(r[0]))
    }

    @Test fun addPcmReadsFloatAndRespectsStrideAndBadRate() {
        val bb = java.nio.ByteBuffer.allocate(4 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bb.putFloat(0.5f).putFloat(0.5f).putFloat(0.5f).putFloat(0.5f)
        bb.flip()
        val a = PeakAccumulator(1, 4_000_000)
        a.addPcm(bb, float = true, channels = 1, startUs = 0, sampleRate = 0)   // rate غلط = تجاهل
        assertNull(a.result())
        a.addPcm(bb, float = true, channels = 1, startUs = 0, sampleRate = 1, stride = 2)
        assertEquals(255, a.result()!![0].toInt() and 0xFF)
    }
}
