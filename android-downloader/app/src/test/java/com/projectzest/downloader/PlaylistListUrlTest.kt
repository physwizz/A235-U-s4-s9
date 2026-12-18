package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistListUrlTest {
    private val pl = "PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"

    @Test fun videoInsideListGivesListUrl() {
        assertEquals(
            "https://www.youtube.com/playlist?list=$pl",
            PlaylistLogic.listUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=$pl&index=3"),
        )
    }

    @Test fun shortLinkAndMusicHost() {
        assertEquals("https://www.youtube.com/playlist?list=$pl", PlaylistLogic.listUrl("https://youtu.be/dQw4w9WgXcQ?list=$pl"))
        assertEquals("https://www.youtube.com/playlist?list=$pl", PlaylistLogic.listUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=$pl"))
    }

    @Test fun mixAndPlainVideoGiveNull() {
        assertNull(PlaylistLogic.listUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ"))
        assertNull(PlaylistLogic.listUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(PlaylistLogic.listUrl("https://example.com/watch?v=1&list=$pl"))
        assertNull(PlaylistLogic.listUrl(null))
    }
}
