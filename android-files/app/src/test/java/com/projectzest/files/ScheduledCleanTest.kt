package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledCleanTest {
    private val on = ScheduledClean.Cfg(on = true, days = 7, organize = true, deep = true)

    @Test fun only_a_day_or_a_week() {
        assertEquals(1, ScheduledClean.clampDays(1))
        assertEquals(7, ScheduledClean.clampDays(7))
        assertEquals(7, ScheduledClean.clampDays(3))
        assertEquals(7, ScheduledClean.clampDays(0))
    }

    @Test fun nothing_runs_when_switched_off() {
        assertEquals(emptyList<String>(), ScheduledClean.steps(on.copy(on = false), 3, true))
    }

    @Test fun organize_needs_rules_and_deep_clean_needs_root() {
        assertEquals(listOf("organize", "deep-clean"), ScheduledClean.steps(on, 2, true))
        assertEquals(listOf("organize"), ScheduledClean.steps(on, 2, false))
        assertEquals(listOf("deep-clean"), ScheduledClean.steps(on, 0, true))
        assertEquals(emptyList<String>(), ScheduledClean.steps(on, 0, false))
    }

    @Test fun options_can_be_left_out() {
        assertEquals(listOf("deep-clean"), ScheduledClean.steps(on.copy(organize = false), 2, true))
        assertEquals(listOf("organize"), ScheduledClean.steps(on.copy(deep = false), 2, true))
    }

    @Test fun summary_text() {
        assertEquals("", ScheduledClean.summary(0, 0))
        assertEquals("3 files organized", ScheduledClean.summary(3, 0))
        assertEquals("2 MB of cache cleaned", ScheduledClean.summary(0, 2048))
        assertEquals("3 files organized, 2 MB of cache cleaned", ScheduledClean.summary(3, 2048))
    }
}
