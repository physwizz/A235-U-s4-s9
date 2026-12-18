package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateLogicTest {
    @Test fun youtubeLinkShapesMatch() {
        listOf(
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s",
            "https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtube.com/shorts/dQw4w9WgXcQ",
        ).forEach { assertEquals(it, "yt:dQw4w9WgXcQ", DuplicateLogic.key(it)) }
    }

    @Test fun trackingParamsIgnoredButRealOnesKept() {
        assertEquals(DuplicateLogic.key("https://a.example/v/1"), DuplicateLogic.key("https://a.example/v/1/?utm_source=x&si=2#top"))
        assertNotEquals(DuplicateLogic.key("https://a.example/v?id=1"), DuplicateLogic.key("https://a.example/v?id=2"))
    }

    @Test fun subtitlesOnlyForFullVideos() {
        assertTrue(FormatLogic.subtitleArgs(Kind.VIDEO, null, true).flatten().contains("--embed-subs"))
        assertTrue(FormatLogic.subtitleArgs(Kind.AUDIO, null, true).isEmpty())
        assertTrue(FormatLogic.subtitleArgs(Kind.VIDEO, "1-9", true).isEmpty())
        assertTrue(FormatLogic.subtitleArgs(Kind.VIDEO, null, false).isEmpty())
    }
}
