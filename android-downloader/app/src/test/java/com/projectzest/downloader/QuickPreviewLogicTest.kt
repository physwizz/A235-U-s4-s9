package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPreviewLogicTest {
    @Test fun onlyPlainYoutubeVideos() {
        assertNotNull(QuickPreviewLogic.endpoint("https://youtu.be/abcdefghijk?si=xyz"))
        assertNotNull(QuickPreviewLogic.endpoint("https://m.youtube.com/watch?app=m&v=abcdefghijk"))
        assertNotNull(QuickPreviewLogic.endpoint("https://youtube.com/shorts/abcdefghijk"))
        assertNull(QuickPreviewLogic.endpoint("https://youtube.com/live/abcdefghijk"))
        assertNull(QuickPreviewLogic.endpoint("https://youtube.com/playlist?list=abc"))
        assertNull(QuickPreviewLogic.endpoint("https://example.com/watch?v=abcdefghijk"))
    }

    @Test fun otherSites() {
        assertNotNull(QuickPreviewLogic.endpoint("https://www.tiktok.com/@a/video/123"))
        assertNotNull(QuickPreviewLogic.endpoint("https://vimeo.com/123456"))
        assertNotNull(QuickPreviewLogic.endpoint("https://soundcloud.com/a/b"))
        assertNull(QuickPreviewLogic.endpoint("https://soundcloud.com/a/sets/b"))
    }

    @Test fun prefetchSkipsPlaylists() {
        assertTrue(PrefetchLogic.eligible("https://m.youtube.com/watch?v=abcdefghijk"))
        assertFalse(PrefetchLogic.eligible("https://youtube.com/playlist?list=abc"))
        assertFalse(PrefetchLogic.eligible("https://example.com/a"))
    }

    @Test fun youtubeArgsMerged() {
        assertEquals(
            listOf(listOf("--extractor-args", "youtube:player_client=ios;skip=hls,translated_subs;player_skip=configs")),
            NetTuneLogic.requestArgs(false, "ios", true),
        )
    }

    @Test fun aria2Speed() {
        assertEquals("115KiB/s", ProgressLogic.speed("[#2089b0 400KiB/33MiB(1%) CN:4 DL:115KiB ETA:4m]"))
        assertNull(ProgressLogic.speed("[download] Destination: out.mp4"))
    }

    @Test fun parsesPreview() {
        assertEquals("T", QuickPreviewLogic.parse("""{"title":"T","author_name":"A"}""")?.title)
        assertNull(QuickPreviewLogic.parse("Not Found"))
    }

    @Test fun postProcessingLines() {
        assertTrue(StageLogic.isPostProcessing("[Merger] Merging formats into out.mp4"))
        assertFalse(StageLogic.isPostProcessing("[download] 100% of 5MiB"))
        assertFalse(StageLogic.isPostProcessing("[MetadataParser] Parsed"))
    }
}
