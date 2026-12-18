package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V16FeaturesLogicTest {
    @Test fun abCycle() {
        assertEquals(5_000L to -1L, AbLogic.press(-1, -1, 5_000, 60_000))
        assertEquals(5_000L to -1L, AbLogic.press(5_000, -1, 4_000, 60_000))
        assertEquals(5_000L to 9_000L, AbLogic.press(5_000, -1, 9_000, 60_000))
        assertEquals(5_000L to 59_500L, AbLogic.press(5_000, -1, 60_000, 60_000))
        assertEquals(-1L to -1L, AbLogic.press(5_000, 9_000, 7_000, 60_000))
        assertTrue(AbLogic.shouldRewind(5_000, 9_000, 9_000))
        assertFalse(AbLogic.shouldRewind(5_000, -1, 9_000))
    }

    @Test fun cleanTitle() {
        assertEquals("Amr Diab - Tamally Maak", TitleCleanLogic.clean("Amr Diab - Tamally Maak (Official Music Video)"))
        assertEquals("Song", TitleCleanLogic.clean("Song [Lyrics] (HD)"))
        assertEquals("أغنية", TitleCleanLogic.clean("أغنية (فيديو كليب)"))
        assertEquals("Song", TitleCleanLogic.clean("Song | Official Video"))
        assertEquals("Song (feat. X)", TitleCleanLogic.clean("Song (feat. X)"))
        assertEquals("Doom (Video Game OST)", TitleCleanLogic.clean("Doom (Video Game OST)"))
        assertEquals("(Official Video)", TitleCleanLogic.clean("(Official Video)"))
    }

    @Test fun subFormatGoesAround() {
        var f = Kind.AUDIO to "mp3"
        val seen = mutableSetOf(f)
        val total = FormatLogic.AUDIO_FORMATS.size + FormatLogic.VIDEO_HEIGHTS.size
        repeat(total - 1) { f = SubFormatLogic.next(f.first, f.second); seen.add(f) }
        assertEquals(total, seen.size)
        assertEquals(Kind.AUDIO to "mp3", SubFormatLogic.next(f.first, f.second))
    }
}
