package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class V11FeaturesLogicTest {
    // ---- جودة MP3 ----
    @Test fun bitrateArgDefaultsToBest() {
        assertEquals("0", BitrateLogic.arg(0))
        assertEquals("320K", BitrateLogic.arg(320))
        assertEquals("128K", BitrateLogic.arg(128))
        assertEquals("0", BitrateLogic.arg(999))
    }

    @Test fun bitrateCyclesAndClamps() {
        assertEquals(listOf(320, 192, 128, 0), listOf(0, 320, 192, 128).map { BitrateLogic.next(it) })
        assertEquals(0, BitrateLogic.clamp(256))
    }

    @Test fun mp3ArgsUseChosenBitrate() {
        val flat = FormatLogic.args(Kind.AUDIO, "mp3", 192).flatten()
        assertEquals("192K", flat[flat.indexOf("--audio-quality") + 1])
        val def = FormatLogic.args(Kind.AUDIO, "mp3").flatten()
        assertEquals("0", def[def.indexOf("--audio-quality") + 1])
    }

    @Test fun m4aAndVideoIgnoreBitrate() {
        assertTrue("--audio-quality" !in FormatLogic.args(Kind.AUDIO, "m4a", 128).flatten())
        assertTrue("--audio-quality" !in FormatLogic.args(Kind.VIDEO, "720", 128).flatten())
    }

    // ---- حد الحجم ----
    @Test fun sizeLimitCycles() {
        assertEquals("100M", SizeLimitLogic.next(null))
        assertEquals("500M", SizeLimitLogic.next("100M"))
        assertEquals("1G", SizeLimitLogic.next("500M"))
        assertNull(SizeLimitLogic.next("1G"))
        assertNull(SizeLimitLogic.clamp("7G"))
        assertEquals("500M", SizeLimitLogic.clamp("500M"))
    }

    @Test fun sizeLimitErrorGetsItsHint() {
        assertEquals(ErrorHint.SIZE_LIMIT, ErrorHintLogic.of("File is ${SizeLimitLogic.MESSAGE} (500M)"))
    }

    // ---- الفصول ----
    @Test fun chaptersOnlyWithoutClip() {
        assertEquals(listOf(listOf("--embed-chapters")), ChapterLogic.args("", true))
        assertEquals(listOf(listOf("--embed-chapters")), ChapterLogic.args(null, true))
        assertTrue(ChapterLogic.args("30-90", true).isEmpty())
        assertTrue(ChapterLogic.args("", false).isEmpty())
    }

    // ---- الانتظار قبل إعادة المحاولة ----
    @Test fun backoffGrows() {
        assertEquals(listOf(5_000L, 5_000L, 15_000L, 45_000L, 45_000L), listOf(0, 1, 2, 3, 9).map { BackoffLogic.delayMs(it) })
    }

    // ---- التاريخ قبل الاسم ----
    @Test fun datePrefixFormats() {
        val utc = TimeZone.getTimeZone("UTC")
        // 2026-12-17T10:00:00Z
        val t = 1_797_501_600_000L
        assertEquals("2026-12-17 - أغنية", DatePrefixLogic.apply("أغنية", true, t, utc))
        assertEquals("أغنية", DatePrefixLogic.apply("أغنية", false, t, utc))
        assertEquals("أغنية", DatePrefixLogic.apply("أغنية", true, 0, utc))
    }
}
