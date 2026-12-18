package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V18FeaturesLogicTest {
    @Test fun logHidesLinksAndStaysSmall() {
        val one = ErrorLogLogic.append("", 0, "download", "ERROR https://x.com/a?token=1 failed", java.util.TimeZone.getTimeZone("UTC"))
        assertEquals("[1970-01-01 00:00] download: ERROR <link> failed\n", one)
        val big = ErrorLogLogic.append("a".repeat(40_000), 0, "w", "last")
        assertEquals(ErrorLogLogic.MAX_CHARS, big.length)
        assertTrue(big.endsWith("last\n"))
        assertFalse(one.contains("token"))
    }

    @Test fun swipeLevel() {
        assertEquals(1f, SwipeLogic.level(0.5f, 1000f, 1000), 0f)
        assertEquals(0.25f, SwipeLogic.level(0.5f, -250f, 1000), 0f)
        assertEquals(0.5f, SwipeLogic.level(0.5f, 10f, 0), 0f)
    }
}
