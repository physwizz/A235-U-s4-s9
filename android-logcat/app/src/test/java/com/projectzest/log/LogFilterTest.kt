package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogFilterTest {
    private val e = "12-11 10:21:05.101  4821  4821 E AndroidRuntime: FATAL EXCEPTION: main"
    private val i = "12-11 10:21:06.000  4821  4821 I Zygote: hello World"
    private val d = "12-11 10:21:07.000  4821  4821 D Net: GET /api"
    private val header = "--------- beginning of main"
    private val all = listOf(header, e, i, d)

    @Test fun levelDetection() {
        assertEquals('E', LogFilter.levelOf(e))
        assertEquals('I', LogFilter.levelOf(i))
        assertEquals('W', LogFilter.levelOf("W/Tag( 12): x"))
        assertNull(LogFilter.levelOf(header))
    }

    @Test fun textSearchIsCaseInsensitive() {
        assertEquals(listOf(i), LogFilter.apply(all, "hello world", false))
        assertEquals(all, LogFilter.apply(all, "   ", false))
    }

    @Test fun regexSearchAndInvalidRegexFallsBackToText() {
        assertEquals(listOf(e, d), LogFilter.apply(all, "fatal|GET", true))
        assertEquals(emptyList<String>(), LogFilter.apply(all, "(unclosed", true))   // نص عادي: مفيش سطر فيه "(unclosed"
    }

    @Test fun minLevelHidesLowerAndUnleveledLines() {
        assertEquals(listOf(e), LogFilter.apply(all, "", false, 'W'))
        assertEquals(listOf(e, i), LogFilter.apply(all, "", false, 'I').filter { it != d })
        assertEquals(all, LogFilter.apply(all, "", false, 'V'))
    }

    @Test fun levelCycles() {
        assertEquals('D', LogFilter.nextLevel('V'))
        assertEquals('V', LogFilter.nextLevel('F'))
    }

    @Test fun fontStepStaysInRange() {
        assertEquals(12, LogFont.step(11, +1))
        assertEquals(10, LogFont.step(11, -1))
        assertEquals(LogFont.MAX, LogFont.step(LogFont.MAX, +1))
        assertEquals(LogFont.MIN, LogFont.step(LogFont.MIN, -1))
    }

    @Test fun parseSplitsLevelTagAndMessage() {
        val p = LogFilter.parse("12-11 07:04:01.123  1234  5678 D PhoneWindowManager: interceptKeyTq keycode=116")!!
        assertEquals('D', p.level)
        assertEquals("PhoneWindowManager", p.tag)
        assertEquals("interceptKeyTq keycode=116", p.msg)
        assertEquals("Binder transaction: x", LogFilter.parse("12-11 07:04:01.123  1  2 W libbinder.Binder: Binder transaction: x")!!.msg)
        assertNull(LogFilter.parse(header))
    }
}
