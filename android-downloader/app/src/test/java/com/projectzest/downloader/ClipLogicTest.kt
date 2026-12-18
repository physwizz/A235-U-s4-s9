package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipLogicTest {
    @Test fun parsesTimes() {
        assertEquals(90, ClipLogic.parseTime("90"))
        assertEquals(90, ClipLogic.parseTime(" 1:30 "))
        assertEquals(3723, ClipLogic.parseTime("1:02:03"))
        assertEquals(90, ClipLogic.parseTime("١:٣٠"))
    }

    @Test fun rejectsBadTimes() =
        listOf("", "abc", "1:", "1:75", "-5", "1:2:3:4", "999999999999").forEach { assertNull(it, ClipLogic.parseTime(it)) }

    @Test fun buildsSections() {
        assertEquals("", ClipLogic.section("", ""))
        assertEquals("30-105", ClipLogic.section("0:30", "1:45"))
        assertEquals("0-60", ClipLogic.section("", "1:00"))
        assertEquals("60-inf", ClipLogic.section("1:00", ""))
    }

    @Test fun rejectsBadSections() {
        assertNull(ClipLogic.section("2:00", "1:00"))
        assertNull(ClipLogic.section("1:00", "1:00"))
        assertNull(ClipLogic.section("x", ""))
        assertNull(ClipLogic.section("5:00", "", durationSec = 200))
    }

    @Test fun labelsFileName() {
        assertEquals(" [0.30-1.45]", ClipLogic.label("30-105"))
        assertEquals(" [0.00-end]", ClipLogic.label("0-inf"))
    }

    @Test fun clipWinsOverSponsorRemoval() {
        val a = FormatLogic.extraArgs(Kind.AUDIO, "30-105", true).flatten()
        assertEquals(listOf("--download-sections", "*30-105"), a)
    }

    @Test fun musicOfftopicIsAudioOnly() {
        assertTrue(FormatLogic.extraArgs(Kind.AUDIO, null, true).flatten()[1].contains("music_offtopic"))
        assertEquals("sponsor,selfpromo,interaction", FormatLogic.extraArgs(Kind.VIDEO, null, true).flatten()[1])
        assertTrue(FormatLogic.extraArgs(Kind.VIDEO, null, false).isEmpty())
    }
}
