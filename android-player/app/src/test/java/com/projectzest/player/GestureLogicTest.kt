package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class GestureLogicTest {
    @Test fun doubleTapZones() {
        assertEquals(SeekZone.BACK, seekZone(10f, 300f))
        assertEquals(SeekZone.FAVORITE, seekZone(150f, 300f))
        assertEquals(SeekZone.FORWARD, seekZone(290f, 300f))
        assertEquals(SeekZone.FAVORITE, seekZone(5f, 0f))
    }

    @Test fun volumeZoneIsTheRightQuarter() {
        assertTrue(isVolumeZone(260f, 300f))
        assertFalse(isVolumeZone(200f, 300f))
        assertFalse(isVolumeZone(10f, 0f))
    }

    @Test fun draggingUpRaisesVolume() {
        // الارتفاع 1000 => المدى 800px. سحب 400px لفوق = نص المدى = +7.5 من 15 → 5+7.5 = 12.5 → 13
        assertEquals(13, volumeFromDrag(5, 15, -400f, 1000f))
        assertEquals(15, volumeFromDrag(10, 15, -2000f, 1000f))
    }

    @Test fun draggingDownLowersAndClamps() {
        assertEquals(0, volumeFromDrag(3, 15, 2000f, 1000f))
        assertEquals(7, volumeFromDrag(9, 15, 107f, 1000f))
    }

    @Test fun degenerateInputsKeepVolume() {
        assertEquals(4, volumeFromDrag(4, 0, -100f, 1000f))
        assertEquals(4, volumeFromDrag(4, 15, -100f, 0f))
    }

    @Test fun percent() {
        assertEquals(50, volumePercent(5, 10))
        assertEquals(0, volumePercent(3, 0))
        assertEquals(100, volumePercent(20, 15))
    }

    @Test fun previousNeighbour() {
        assertEquals(1, prevUpIndex(2, 5, false, RepeatMode.OFF))
        assertNull(prevUpIndex(0, 5, false, RepeatMode.OFF))
        assertEquals(4, prevUpIndex(0, 5, false, RepeatMode.ALL))
        assertNull(prevUpIndex(2, 5, true, RepeatMode.OFF))
    }
}
