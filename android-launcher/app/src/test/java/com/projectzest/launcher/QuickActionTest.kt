package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickActionTest {
    @Test fun timerDefaultsToMinutes() = assertEquals(Quick.Timer(300), parseQuick("timer 5"))

    @Test fun timerUnits() {
        assertEquals(Quick.Timer(30), parseQuick("timer 30s"))
        assertEquals(Quick.Timer(7200), parseQuick("timer 2h"))
        assertEquals(Quick.Timer(600), parseQuick("مؤقت ١٠ د"))
    }

    @Test fun torch() {
        assertEquals(Quick.Torch, parseQuick("Torch"))
        assertEquals(Quick.Torch, parseQuick("كشاف"))
    }

    @Test fun rejectsNonsenseAndTooLong() {
        assertNull(parseQuick("timer"))
        assertNull(parseQuick("timer 0"))
        assertNull(parseQuick("timer 9999"))
        assertNull(parseQuick("camera"))
    }

    @Test fun labels() {
        assertEquals("90s", timerLabel(90, "h", "m", "s"))
        assertEquals("5m", timerLabel(300, "h", "m", "s"))
    }
}

class BadgeTest {
    @Test fun badge() {
        assertNull(badgeText(0))
        assertNull(badgeText(1))
        assertEquals("2", badgeText(2))
        assertEquals("99+", badgeText(150))
    }
}
