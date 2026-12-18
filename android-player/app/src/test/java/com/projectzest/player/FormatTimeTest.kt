package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTimeTest {
    @Test fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatTime(0))
        assertEquals("1:23", formatTime(83_000))
        assertEquals("3:32", formatTime(212_900))
        assertEquals("0:00", formatTime(-5))
    }
}
