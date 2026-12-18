package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserLogicTest {
    @Test fun normalizeUrlDomainAndSearch() {
        assertNull(BrowserLogic.normalize("   "))
        assertNull(BrowserLogic.normalize(null))
        assertEquals("https://youtu.be/abc", BrowserLogic.normalize(" https://youtu.be/abc "))
        assertEquals("https://example.com/x", BrowserLogic.normalize("example.com/x"))
        assertEquals("https://www.google.com/search?q=lofi+music", BrowserLogic.normalize("lofi music"))
        assertEquals("https://www.google.com/search?q=hello", BrowserLogic.normalize("hello"))
    }

    @Test fun youtubeDownloadablePages() {
        assertTrue(BrowserLogic.canDownload("https://m.youtube.com/watch?v=abc123"))
        assertTrue(BrowserLogic.canDownload("https://www.youtube.com/shorts/xyz"))
        assertTrue(BrowserLogic.canDownload("https://youtu.be/abc123"))
        assertTrue(BrowserLogic.canDownload("https://music.youtube.com/watch?v=abc123"))
        assertTrue(BrowserLogic.canDownload("https://www.youtube.com/playlist?list=PL1"))
        assertFalse(BrowserLogic.canDownload("https://m.youtube.com"))
        assertFalse(BrowserLogic.canDownload("https://m.youtube.com/results?search_query=a"))
        assertFalse(BrowserLogic.canDownload("https://www.youtube.com/@channel"))
    }

    @Test fun otherSites() {
        assertTrue(BrowserLogic.canDownload("https://www.tiktok.com/@u/video/123"))
        assertFalse(BrowserLogic.canDownload("https://www.tiktok.com/@u"))
        assertTrue(BrowserLogic.canDownload("https://www.instagram.com/reel/abc/"))
        assertFalse(BrowserLogic.canDownload("https://www.instagram.com/someone/"))
        assertTrue(BrowserLogic.canDownload("https://x.com/u/status/1"))
        assertTrue(BrowserLogic.canDownload("https://vimeo.com/12345"))
        assertFalse(BrowserLogic.canDownload("https://vimeo.com/watch"))
        assertTrue(BrowserLogic.canDownload("https://soundcloud.com/artist/track"))
        assertFalse(BrowserLogic.canDownload("https://soundcloud.com/discover"))
        assertTrue(BrowserLogic.canDownload("https://fb.watch/abc"))
        assertTrue(BrowserLogic.canDownload("https://www.facebook.com/watch?v=1"))
    }

    @Test fun rejectsNonWebAndGarbage() {
        assertFalse(BrowserLogic.canDownload(null))
        assertFalse(BrowserLogic.canDownload("intent://youtube.com/watch?v=1"))
        assertFalse(BrowserLogic.canDownload("https://example.com/watch?v=1"))
        assertFalse(BrowserLogic.canDownload("https://"))
        assertTrue(BrowserLogic.isWeb("HTTP://a.b"))
        assertFalse(BrowserLogic.isWeb("market://details"))
    }

    @Test fun displayStripsScheme() {
        assertEquals("youtube.com/watch?v=1", BrowserLogic.display("https://www.youtube.com/watch?v=1"))
        assertEquals("", BrowserLogic.display(null))
    }
}
