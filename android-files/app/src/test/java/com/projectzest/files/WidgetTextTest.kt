package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Test

/** Text helpers of the home-screen widgets. Plain JVM. */
class WidgetTextTest {
    @Test fun uptime_formats() {
        assertEquals("5m", WidgetText.uptime(5 * 60_000L))
        assertEquals("3h 7m", WidgetText.uptime((3 * 60 + 7) * 60_000L))
        assertEquals("2d 4h", WidgetText.uptime((2 * 1440 + 4 * 60 + 9) * 60_000L))
    }

    @Test fun gb_uses_one_decimal_under_ten() {
        assertEquals("1.5", WidgetText.gb(1_610_612_736L))
        assertEquals("128", WidgetText.gb(137_438_953_472L))
    }

    @Test fun pct_is_clamped() {
        assertEquals(0, WidgetText.pct(5, 0))
        assertEquals(50, WidgetText.pct(50, 100))
        assertEquals(100, WidgetText.pct(500, 100))
    }

    @Test fun root_state() {
        assertEquals(WidgetText.RootState.UNKNOWN, WidgetText.rootState(false, 3, 3))
        assertEquals(WidgetText.RootState.BAD, WidgetText.rootState(true, 1, 2))
        assertEquals(WidgetText.RootState.WARN, WidgetText.rootState(true, 0, 2))
        assertEquals(WidgetText.RootState.OK, WidgetText.rootState(true, 0, 0))
    }
}
