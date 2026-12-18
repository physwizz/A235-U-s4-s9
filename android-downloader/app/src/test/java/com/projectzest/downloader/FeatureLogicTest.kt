package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLogicTest {
    // ---- فلتر التحميلات والبحث ----
    @Test fun filterMatchesStatuses() {
        assertTrue(Status.values().all { FilterLogic.matches(it, DlFilter.ALL) })
        assertEquals(
            setOf(Status.QUEUED, Status.DOWNLOADING, Status.PROCESSING, Status.PAUSED),
            Status.values().filter { FilterLogic.matches(it, DlFilter.ACTIVE) }.toSet(),
        )
        assertEquals(listOf(Status.DONE), Status.values().filter { FilterLogic.matches(it, DlFilter.DONE) })
        assertEquals(
            setOf(Status.FAILED, Status.CANCELED),
            Status.values().filter { FilterLogic.matches(it, DlFilter.FAILED) }.toSet(),
        )
    }

    @Test fun queryMatchesTitleOrUploaderIgnoringCase() {
        assertTrue(FilterLogic.matchesQuery("Lofi Beats", null, ""))
        assertTrue(FilterLogic.matchesQuery("Lofi Beats", null, "  "))
        assertTrue(FilterLogic.matchesQuery("Lofi Beats", null, "lofi"))
        assertTrue(FilterLogic.matchesQuery("x", "Cool Channel", "COOL"))
        assertTrue(FilterLogic.matchesQuery("أغنية جميلة", null, "جميلة"))
        assertFalse(FilterLogic.matchesQuery("Lofi Beats", "Cool", "jazz"))
        assertFalse(FilterLogic.matchesQuery("Lofi Beats", null, "jazz"))
    }

    // ---- ترقيم القوايم ومجلداتها ----
    @Test fun numberedPadsToAtLeastTwoDigits() {
        assertEquals("01 - Song", PlaylistLogic.numbered("Song", 1, 9))
        assertEquals("12 - Song", PlaylistLogic.numbered("Song", 12, 30))
        assertEquals("007 - Song", PlaylistLogic.numbered("Song", 7, 120))
        assertEquals("1000 - Song", PlaylistLogic.numbered("Song", 1000, 1000))
    }

    @Test fun numberedSkippedWhenNotFromPlaylist() {
        assertEquals("Song", PlaylistLogic.numbered("Song", 0, 0))
        assertEquals("Song", PlaylistLogic.numbered("Song", -1, 10))
    }

    @Test fun playlistFolderWinsOverChannelFolder() {
        assertEquals("My List", FolderLogic.choose("My List", true, "Chan", true))
        assertEquals("Chan", FolderLogic.choose("My List", false, "Chan", true))
        assertEquals("Chan", FolderLogic.choose(null, true, "Chan", true))
        assertNull(FolderLogic.choose("My List", false, "Chan", false))
        assertNull(FolderLogic.choose(null, true, null, true))
    }

    @Test fun playlistFolderNameIsSafe() {
        assertEquals("Rock_Pop", FolderLogic.forPlaylist("Rock/Pop", true))
        assertNull(FolderLogic.forPlaylist("...", true))
        assertNull(FolderLogic.forPlaylist("   ", true))
        // قايمة اسمها فاضي: بنرجع لمجلد القناة
        assertEquals("Chan", FolderLogic.choose("  ", true, "Chan", true))
    }

    // ---- حجم الملف ----
    @Test fun sizeFormatting() {
        assertEquals("", FormatLogic.formatSize(0))
        assertEquals("", FormatLogic.formatSize(-5))
        assertEquals("500 B", FormatLogic.formatSize(500))
        assertEquals("2 KB", FormatLogic.formatSize(2048))
        assertEquals("4.2 MB", FormatLogic.formatSize(4_404_019))
        assertEquals("150 MB", FormatLogic.formatSize(150L * 1024 * 1024))
        assertEquals("1.50 GB", FormatLogic.formatSize(1_610_612_736L))
    }
}
