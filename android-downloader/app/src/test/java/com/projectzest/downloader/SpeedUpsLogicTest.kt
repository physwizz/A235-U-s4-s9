package com.projectzest.downloader

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedUpsLogicTest {
    // ---------- خيارات بدء العملية ----------
    @Test fun ignoreConfigAlways() {
        assertTrue("--ignore-config" in StartupLogic.args(null))
        assertTrue("--ignore-config" in StartupLogic.args("garbage"))
    }

    @Test fun noPluginDirsOnlyOnRecentVersions() {
        assertFalse(StartupLogic.supportsNoPluginDirs(null))
        assertFalse(StartupLogic.supportsNoPluginDirs("2024.11.04"))
        assertTrue(StartupLogic.supportsNoPluginDirs("2025.01.15"))
        assertTrue(StartupLogic.supportsNoPluginDirs("2025.06.30.232754"))
        assertTrue("--no-plugin-dirs" in StartupLogic.args("2026.01.01"))
        assertFalse("--no-plugin-dirs" in StartupLogic.args("2023.12.30"))
    }

    // ---------- تحليل مقدّم للطابور ----------
    @Test fun lookAheadKeepsFirstTwoDistinctSingleVideos() {
        val urls = listOf(
            "https://www.youtube.com/watch?v=aaaaaaaaaaa",
            "https://www.youtube.com/watch?v=aaaaaaaaaaa",
            "file:///data/x.mp4",
            "https://www.youtube.com/watch?v=bbbbbbbbbbb",
            "https://www.youtube.com/watch?v=ccccccccccc",
        )
        assertEquals(
            listOf("https://www.youtube.com/watch?v=aaaaaaaaaaa", "https://www.youtube.com/watch?v=bbbbbbbbbbb"),
            PrefetchLogic.lookAhead(urls),
        )
        assertEquals(emptyList<String>(), PrefetchLogic.lookAhead(emptyList()))
    }

    @Test fun prefetchNeedsFreeSlotAndEmptyQueue() {
        val d = Status.DOWNLOADING
        assertTrue(PrefetchLogic.hasFreeSlot(emptyList(), 3))
        assertTrue(PrefetchLogic.hasFreeSlot(listOf(d), 3))
        assertTrue(PrefetchLogic.hasFreeSlot(listOf(d, Status.PROCESSING), 3))
        assertFalse(PrefetchLogic.hasFreeSlot(listOf(d, d, d), 3))
        assertFalse(PrefetchLogic.hasFreeSlot(listOf(d), 1))
        assertFalse(PrefetchLogic.hasFreeSlot(listOf(d, Status.QUEUED), 3))
        assertTrue(PrefetchLogic.hasFreeSlot(listOf(Status.DONE, Status.FAILED, Status.PAUSED), 1))
        assertFalse(PrefetchLogic.hasFreeSlot(listOf(Status.PROCESSING), 0))
    }

    @Test fun pasteSkipsTypingDelay() {
        assertEquals(0L, PrefetchLogic.typedDelayMs(40))
        assertEquals(0L, PrefetchLogic.typedDelayMs(PrefetchLogic.PASTE_JUMP))
        assertEquals(PrefetchLogic.TYPED_DELAY_MS, PrefetchLogic.typedDelayMs(1))
        assertEquals(PrefetchLogic.TYPED_DELAY_MS, PrefetchLogic.typedDelayMs(-5))
    }

    @Test fun warmMeasurementOncePerVersion() {
        assertTrue(StartupLogic.measured("2025.06.30", "2025.06.30"))
        assertFalse(StartupLogic.measured(null, "2025.06.30"))
        assertFalse(StartupLogic.measured("2025.01.15", "2025.06.30"))
        assertFalse(StartupLogic.measured("2025.06.30", null))
    }

    @Test fun batchReadIsGentle() {
        assertEquals(2, BatchReadLogic.PARALLEL)
    }

    @Test fun dnsWarmHosts() {
        assertTrue("www.youtube.com" in NetWarm.hosts("https://youtu.be/aaaaaaaaaaa"))
        assertEquals(listOf("vimeo.com"), NetWarm.hosts("https://Vimeo.com/123"))
        assertEquals(emptyList<String>(), NetWarm.hosts(null))
        assertEquals(emptyList<String>(), NetWarm.hosts("file:///data/x.mp4"))
        assertEquals(emptyList<String>(), NetWarm.hosts("http://192.168.1.5/x.mp4"))
        assertEquals(emptyList<String>(), NetWarm.hosts("https://[::1]/x"))
        assertEquals(emptyList<String>(), NetWarm.hosts("http://localhost:8080/x"))
    }

    // ---------- معاينة og ----------
    @Test fun ogEligibility() {
        assertTrue(OgPreviewLogic.eligible("https://example.com/video/1"))
        assertFalse(OgPreviewLogic.eligible("http://example.com/video/1"))
        assertFalse(OgPreviewLogic.eligible("https://www.instagram.com/reel/abc/"))
        assertFalse(OgPreviewLogic.eligible("https://m.facebook.com/watch/?v=1"))
        assertFalse(OgPreviewLogic.eligible("https://x.com/u/status/1"))
    }

    @Test fun ogParsesTitleImageAndDuration() {
        val html = """<html><head><title>fallback</title>
            <meta property="og:title" content="Tom &amp; Jerry &#39;99">
            <meta content="//cdn.example.com/t.jpg" property="og:image">
            <meta property="og:site_name" content="Example TV">
            <meta property="video:duration" content="125">
            </head><body></body></html>"""
        val i = OgPreviewLogic.parse(html)!!
        assertEquals("Tom & Jerry '99", i.title)
        assertEquals("https://cdn.example.com/t.jpg", i.thumbnail)
        assertEquals("Example TV", i.uploader)
        assertEquals(125, i.durationSec)
    }

    @Test fun ogFallsBackToTitleTagAndRejectsInsecureImage() {
        val i = OgPreviewLogic.parse("<head><title> Hello   world </title><meta property='og:image' content='http://x.com/a.jpg'></head>")!!
        assertEquals("Hello world", i.title)
        assertNull(i.thumbnail)
        assertNull(OgPreviewLogic.parse("<head></head>"))
    }

    @Test fun readHeadStopsAtHeadEnd() {
        val html = "<html><head><title>t</title></head><body>" + "x".repeat(500_000) + "</body></html>"
        val head = OgPreviewLogic.readHead(ByteArrayInputStream(html.toByteArray()))
        assertTrue(head.contains("</head>"))
        assertTrue(head.length < 20_000)
    }
}
