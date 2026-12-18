package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LogicTest {
    @Test fun listCodecRoundTrip() {
        val l = listOf("a.b/.Main", "c.d/.Other")
        assertEquals(l, decodeList(encodeList(l)))
        assertEquals(emptyList<String>(), decodeList(null))
        assertEquals(emptyList<String>(), decodeList("\n\n"))
    }

    @Test fun toggleAddsAndRemoves() {
        assertEquals(listOf("a", "b"), toggled(listOf("a"), "b"))
        assertEquals(listOf("a"), toggled(listOf("a", "b"), "b"))
    }

    @Test fun toggleRespectsMax() {
        val full = listOf("1", "2", "3", "4")
        assertEquals(full, toggled(full, "5", DOCK_MAX))
        assertEquals(listOf("1", "2", "3"), toggled(full, "4", DOCK_MAX))
    }

    @Test fun fractionIsSafe() {
        assertEquals(0f, fraction(5, 0), 0f)
        assertEquals(0.5f, fraction(1, 2), 0.0001f)
        assertEquals(1f, fraction(9, 3), 0f)
        assertEquals(0f, fraction(-4, 10), 0f)
    }

    @Test fun timeFormats() {
        val ms = 1_700_000_000_000L
        val t24 = formatTime(ms, true, Locale.US)
        assertTrue(Regex("\\d{2}:\\d{2}").matches(t24))
        val t12 = formatTime(ms, false, Locale.US)
        assertTrue(Regex("\\d{1,2}:\\d{2}").matches(t12))
        assertTrue(formatDate(ms, Locale.US).isNotBlank())
    }
}
