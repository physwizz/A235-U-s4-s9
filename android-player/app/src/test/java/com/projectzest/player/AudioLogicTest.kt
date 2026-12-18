package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioLogicTest {
    // ───────── fade ─────────
    @Test fun fadeIsOffWhenDisabledOrDurationUnknown() {
        assertEquals(1f, fadeFactor(0, 60_000, 0), 0f)
        assertEquals(1f, fadeFactor(10, 0, 4_000), 0f)
    }

    @Test fun fadeRampsUpAndDownWithSquaredCurve() {
        assertEquals(0f, fadeFactor(0, 60_000, 4_000), 0f)
        assertEquals(0.25f, fadeFactor(2_000, 60_000, 4_000), 0.001f)   // نص الـ fade-in => 0.5 تربيع
        assertEquals(1f, fadeFactor(30_000, 60_000, 4_000), 0f)
        assertEquals(0.25f, fadeFactor(58_000, 60_000, 4_000), 0.001f)  // نص الـ fade-out
        assertEquals(0f, fadeFactor(60_000, 60_000, 4_000), 0f)
    }

    @Test fun fadeIsShorterOnShortTracks() {
        // أغنية 6 ثواني والـ fade 4: بيتقلّص لتلت المدة (2 ثانية)
        assertEquals(0.25f, fadeFactor(1_000, 6_000, 4_000), 0.001f)
        assertEquals(1f, fadeFactor(3_000, 6_000, 4_000), 0.001f)
    }

    @Test fun fadeNeverLeavesZeroToOneRange() {
        for (pos in -500L..61_000L step 250) {
            val f = fadeFactor(pos, 60_000, 6_000)
            assertTrue("pos=$pos f=$f", f in 0f..1f)
        }
    }

    // ───────── ReplayGain ─────────
    @Test fun parsesCommonGainFormats() {
        assertEquals(-6.54, parseGainDb("-6.54 dB")!!, 1e-9)
        assertEquals(3.2, parseGainDb("+3,2")!!, 1e-9)
        assertEquals(-1.0, parseGainDb("  -1 ")!!, 1e-9)
        assertEquals(0.0, parseGainDb("0.00 dB")!!, 1e-9)
    }

    @Test fun rejectsGarbageAndAbsurdGains() {
        assertNull(parseGainDb(null))
        assertNull(parseGainDb("abc"))
        assertNull(parseGainDb(""))
        assertNull(parseGainDb("99 dB"))
    }

    @Test fun r128IsShiftedToReplayGainReference() {
        assertEquals(5.0, r128ToDb(0), 1e-9)
        assertEquals(0.0, r128ToDb(-1280), 1e-9)   // -5 dB (Q7.8) + 5
    }

    @Test fun gainOnlyAttenuates() {
        assertEquals(1f, gainVolume(null), 0f)
        assertEquals(1f, gainVolume(0.0), 0f)
        assertEquals(1f, gainVolume(4.0), 0f)                 // مبنرفعش فوق 1.0
        assertEquals(0.501f, gainVolume(-6.0), 0.001f)
        assertEquals(0.03f, gainVolume(-60.0), 0.0001f)       // حد أدنى عشان متتكتمش
    }

    // ───────── سجل التشغيل ─────────
    @Test fun historyPutsNewestFirstWithoutDuplicates() {
        assertEquals(listOf(3L, 1L, 2L), pushHistory(listOf(1L, 2L), 3))
        assertEquals(listOf(2L, 1L, 3L), pushHistory(listOf(1L, 2L, 3L), 2))
        assertEquals(listOf(1L), pushHistory(emptyList(), 1))
    }

    @Test fun historyIsCapped() {
        val big = (1L..150L).toList()
        val out = pushHistory(big, 999)
        assertEquals(HISTORY_MAX, out.size)
        assertEquals(999L, out.first())
        assertEquals(listOf(5L, 4L), pushHistory(listOf(4L, 3L), 5, max = 2))
    }
}
