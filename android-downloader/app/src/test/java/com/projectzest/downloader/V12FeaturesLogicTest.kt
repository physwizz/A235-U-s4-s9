package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V12FeaturesLogicTest {
    // ---- أقل مساحة ----
    @Test fun minSpaceStepsAndBytes() {
        assertEquals(listOf(1024, 2048, 300), listOf(300, 1024, 2048).map { SpaceLogic.next(it) })
        assertEquals(300, SpaceLogic.clamp(5))
        assertEquals(300L * 1024 * 1024, SpaceLogic.bytes(300))
        assertEquals(2048L * 1024 * 1024, SpaceLogic.bytes(2048))
        assertEquals(listOf("300MB", "1GB", "2GB"), listOf(300, 1024, 2048).map { SpaceLogic.label(it) })
    }

    @Test fun lowSpaceHonoursCustomMinimum() {
        val gb = 1024L * 1024 * 1024
        assertTrue(FormatLogic.lowSpace(gb, SpaceLogic.bytes(2048)))
        assertFalse(FormatLogic.lowSpace(3 * gb, SpaceLogic.bytes(2048)))
        assertFalse(FormatLogic.lowSpace(0, SpaceLogic.bytes(2048))) // مجهولة
    }

    // ---- المحاولات ----
    @Test fun retriesCycle() {
        assertEquals(listOf(3, 5, 1), listOf(1, 3, 5).map { RetryLogic.next(it) })
        assertEquals(3, RetryLogic.clamp(0))
        assertEquals(3, RetryLogic.clamp(99))
    }

    // ---- حماية البطارية ----
    @Test fun batteryGuardHoldsOnlyWhenLowAndUnplugged() {
        assertTrue(BatteryGuardLogic.shouldHold(10, false, 15))
        assertFalse(BatteryGuardLogic.shouldHold(15, false, 15))
        assertFalse(BatteryGuardLogic.shouldHold(10, true, 15))
        assertFalse(BatteryGuardLogic.shouldHold(10, false, 0))
        assertFalse(BatteryGuardLogic.shouldHold(-1, false, 30))
        assertTrue(BatteryGuardLogic.shouldHold(0, false, 30))
    }

    @Test fun batteryGuardCycles() {
        assertEquals(listOf(15, 30, 0), listOf(0, 15, 30).map { BatteryGuardLogic.next(it) })
        assertEquals(0, BatteryGuardLogic.clamp(50))
        assertFalse(BatteryGuardLogic.shouldHold(5, false, 50)) // قيمة غريبة = مقفول
    }

    // ---- حد الطول ----
    @Test fun lengthLimit() {
        assertFalse(LengthLogic.exceeds(99_999, 0))
        assertFalse(LengthLogic.exceeds(600, 10))      // 10:00 بالظبط مسموح
        assertTrue(LengthLogic.exceeds(601, 10))
        assertFalse(LengthLogic.exceeds(0, 10))        // مدة مجهولة
        assertEquals(listOf(10, 30, 60, 0), listOf(0, 10, 30, 60).map { LengthLogic.next(it) })
    }

    // ---- 30 إطار ----
    @Test fun selectorUnchangedWithoutFpsCap() {
        assertEquals("bv*[vcodec^=avc1]+ba[ext=m4a]/bv*+ba/b", FormatLogic.videoSelector(0))
        assertEquals(
            "bv*[height<=720][vcodec^=avc1]+ba[ext=m4a]/bv*[height<=720]+ba/b[height<=720]/b",
            FormatLogic.videoSelector(720),
        )
    }

    @Test fun fpsCapAddsFilterButKeepsFallbacks() {
        val s = FormatLogic.videoSelector(1080, true)
        assertTrue(s.startsWith("bv*[height<=1080][fps<=30][vcodec^=avc1]+ba[ext=m4a]/"))
        assertTrue(s.contains("/bv*[height<=1080]+ba/")) // من غير حد الإطارات لو مفيش
        assertTrue(s.endsWith("/b"))
        assertTrue(FormatLogic.videoSelector(0, true).contains("[fps<=30]"))
    }

    @Test fun argsPassFpsToVideoOnly() {
        val v = FormatLogic.args(Kind.VIDEO, "720", 0, true).flatten()
        assertTrue(v[v.indexOf("-f") + 1].contains("fps<=30"))
        val a = FormatLogic.args(Kind.AUDIO, "mp3", 0, true).flatten()
        assertFalse(a.any { it.contains("fps") })
    }
}
