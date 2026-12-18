package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllAudioResumeTest {
    @Test fun musicOnlySelectionKeepsIsMusic() {
        val s = audioSelection(false, 30_000)
        assertTrue("is_music != 0" in s)
        assertTrue("duration > 30000" in s)
        assertFalse("is_ringtone" in s)
    }

    @Test fun allAudioSelectionDropsIsMusicButExcludesRingtonesAlarmsNotifications() {
        val s = audioSelection(true, 0)
        assertFalse("is_music" in s)
        assertTrue("is_ringtone" in s && "is_alarm" in s && "is_notification" in s)
        assertTrue(s.endsWith("duration > 0"))
    }

    @Test fun longFormThreshold() {
        assertFalse(isLongForm(19 * 60_000L))
        assertTrue(isLongForm(20 * 60_000L))
    }

    @Test fun resumePositionIgnoresStartAndEnd() {
        val dur = 60 * 60_000L
        assertEquals(0L, resumePositionFor(5_000, dur))                // لسه في أول 10 ثواني
        assertEquals(0L, resumePositionFor(dur - 5_000, dur))          // خلّصه تقريبًا
        assertEquals(600_000L, resumePositionFor(600_000, dur))
        assertEquals(600_000L, resumePositionFor(600_000, 0))          // المدة مجهولة: نكمّل
    }

    @Test fun longPosEncodingRoundTripsAndRejectsGarbage() {
        assertEquals(123L to 456L, decodeLongPos(encodeLongPos(123, 456)))
        assertNull(decodeLongPos(null))
        assertNull(decodeLongPos("abc"))
        assertNull(decodeLongPos("1|2|3"))
        assertNull(decodeLongPos("-1|5"))
    }
}
