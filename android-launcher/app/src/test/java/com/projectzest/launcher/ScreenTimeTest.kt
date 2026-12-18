package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTimeTest {
    private val usage = mapOf("a" to 3_600_000L, "b" to 600_000L, "hidden" to 7_200_000L, "sys" to 99_000_000L)

    @Test fun totalCountsOnlyLaunchableApps() {
        val (total, _) = screenTime(usage, counted = setOf("a", "b", "hidden"), topAllowed = setOf("a", "b"))
        assertEquals(11_400_000L, total)
    }

    @Test fun topSkipsHiddenAndSystem() {
        val (_, top) = screenTime(usage, counted = setOf("a", "b", "hidden"), topAllowed = setOf("a", "b"))
        assertEquals("a", top)
    }

    @Test fun noUsageGivesNullTop() {
        assertEquals(0L to null, screenTime(emptyMap(), setOf("a"), setOf("a")))
    }

    @Test fun formatsDuration() {
        assertEquals("0m", formatDuration(30_000, "h", "m"))
        assertEquals("45m", formatDuration(45 * 60_000L, "h", "m"))
        assertEquals("2h 5m", formatDuration(125 * 60_000L, "h", "m"))
    }
}
