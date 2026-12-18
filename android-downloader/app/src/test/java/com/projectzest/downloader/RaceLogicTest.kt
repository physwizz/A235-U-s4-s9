package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceLogicTest {
    @Test fun youtubeOnly() {
        assertTrue(RaceLogic.isYoutube("https://m.youtube.com/shorts/abc"))
        assertTrue(RaceLogic.isYoutube("https://youtu.be/abc"))
        assertFalse(RaceLogic.isYoutube("https://vimeo.com/123"))
        assertFalse(RaceLogic.isYoutube("https://notyoutube.com/x"))
    }

    @Test fun candidates() {
        val yt = "https://www.youtube.com/watch?v=abcdefghijk"
        assertEquals(RaceLogic.CLIENTS, RaceLogic.candidates(yt, "", true))
        assertTrue(RaceLogic.candidates(yt, "", false).isEmpty())
        assertTrue(RaceLogic.candidates(yt, "ios", true).isEmpty())
        assertTrue(RaceLogic.candidates("https://vimeo.com/1", "", true).isEmpty())
    }

    @Test fun retryClient() {
        assertEquals(NetTuneLogic.nextClient(""), RaceLogic.retryClient("https://youtu.be/x", ""))
        assertEquals("", RaceLogic.retryClient("https://vimeo.com/1", ""))
    }

    @Test fun retryable() {
        assertTrue(RaceLogic.retryable("timed out"))
        assertTrue(RaceLogic.retryable(null))
        assertFalse(RaceLogic.retryable("ERROR: Private video. Sign in if you've been granted access"))
        assertFalse(RaceLogic.retryable("Unsupported URL: https://x"))
    }
}
