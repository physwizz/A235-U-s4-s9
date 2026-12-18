package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedLogicTest {
    @Test fun sameYoutubeVideoSameKey() {
        val k = "yt:abcdefghijk"
        assertEquals(k, VideoKeyLogic.key("https://youtu.be/abcdefghijk?si=xyz"))
        assertEquals(k, VideoKeyLogic.key("https://m.youtube.com/shorts/abcdefghijk"))
        assertEquals(k, VideoKeyLogic.key("https://www.youtube.com/watch?v=abcdefghijk&feature=share"))
        assertEquals(k, VideoKeyLogic.key("https://music.youtube.com/watch?app=m&v=abcdefghijk"))
        assertEquals(k, VideoKeyLogic.key("https://youtube.com/live/abcdefghijk"))
        assertTrue(VideoKeyLogic.key("https://youtu.be/AAAAAAAAAAA") != VideoKeyLogic.key("https://youtu.be/aaaaaaaaaaa"))
    }

    @Test fun otherSitesKeepMeaningfulQuery() {
        assertEquals("https://vimeo.com/123", VideoKeyLogic.key("https://vimeo.com/123/?utm_source=x&fbclid=1#t=3"))
        assertEquals("https://site.com/v?id=5", VideoKeyLogic.key("https://site.com/v?id=5&utm_medium=a"))
    }

    @Test fun soloClientNeedsFiveSameWinsAndLimitedRuns() {
        assertNull(RaceLogic.soloClient(listOf("mweb", "mweb", "mweb", "mweb"), 0))
        assertEquals("mweb", RaceLogic.soloClient(List(5) { "mweb" }, 0))
        assertEquals("", RaceLogic.soloClient(List(5) { "default" }, 3))
        assertNull(RaceLogic.soloClient(List(5) { "mweb" }, RaceLogic.SOLO_RUNS))
        assertNull(RaceLogic.soloClient(listOf("mweb", "default", "mweb", "mweb", "mweb"), 0))
        assertNull(RaceLogic.soloClient(List(5) { "tv" }, 0)) // مش من المتسابقين
    }

    @Test fun pushWinKeepsLastFive() {
        var h = emptyList<String>()
        repeat(7) { h = RaceLogic.pushWin(h, if (it < 2) "default" else "mweb") }
        assertEquals(List(5) { "mweb" }, h)
    }

    @Test fun timeoutsLongerOnMobileData() {
        assertTrue(RaceLogic.fastTimeout(true) > RaceLogic.fastTimeout(false))
        assertTrue(RaceLogic.retryTimeout(true) > RaceLogic.retryTimeout(false))
        assertEquals("", RaceLogic.clientOf(RaceLogic.clientName("")))
        assertEquals("mweb", RaceLogic.clientOf(RaceLogic.clientName("mweb")))
    }

    @Test fun morePreviewSites() {
        assertNotNull(QuickPreviewLogic.endpoint("https://www.dailymotion.com/video/x8abc12"))
        assertNotNull(QuickPreviewLogic.endpoint("https://streamable.com/abc12"))
        assertNull(QuickPreviewLogic.endpoint("https://streamable.com/e/abc12"))
    }

    @Test fun previewCacheRoundTrip() {
        val i = MediaInfo("Title", "https://x/t.jpg", "Chan", 125)
        assertEquals(i, PreviewCache.fromJson(PreviewCache.toJson(i)))
        val bare = MediaInfo("T", null, null, 0)
        assertEquals(bare, PreviewCache.fromJson(PreviewCache.toJson(bare)))
        assertNull(PreviewCache.fromJson("{}"))
        assertNull(PreviewCache.fromJson("not json"))
        assertTrue(PreviewCache.fresh(1000, 2000))
        assertFalse(PreviewCache.fresh(1000, 1000 + PreviewCache.TTL_MS))
    }

    @Test fun perfLogKeepsTwentyAndRoundTrips() {
        var list = emptyList<PerfEntry>()
        repeat(25) { list = PerfLogic.push(list, PerfEntry(it.toLong(), "youtube.com", 800, 4000L + it, "race:mweb", it == 0, true)) }
        assertEquals(PerfLogic.MAX, list.size)
        assertEquals(5L, list.first().ts)
        assertEquals(list, PerfLogic.fromJson(PerfLogic.toJson(list)))
        assertTrue(PerfLogic.fromJson("garbage").isEmpty())
    }

    @Test fun perfReportText() {
        val list = listOf(
            PerfEntry(1, "youtube.com", 700, 4000, "race:default", true, true),
            PerfEntry(2, "youtube.com", -1, 100, "cache", false, true),
            PerfEntry(3, "vimeo.com", -1, 9000, "", false, false, "timeout"),
        )
        val t = PerfLogic.format(list)
        assertTrue("avg analysis 4.0s (1 real)" in t)
        assertTrue("cache hits 1" in t)
        assertTrue("FAILED timeout" in t)
        assertTrue("cold" in t)
        assertEquals("", PerfLogic.format(emptyList()))
    }
}
