package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryExtrasTest {
    private data class S(val id: Long, val title: String, val artist: String, val dur: Long)

    private fun dups(vararg s: S) = findDuplicateGroups(s.toList(), { it.title }, { it.artist }, { it.dur }).map { g -> g.map { it.id } }

    @Test fun sameTitleArtistAndDurationAreDuplicates() {
        assertEquals(listOf(listOf(1L, 2L)), dups(S(1, "Song", "Amy", 180_000), S(2, "  song ", "AMY", 180_500), S(3, "Other", "Amy", 180_000)))
    }

    @Test fun differentDurationOrArtistIsNotADuplicate() {
        assertTrue(dups(S(1, "Song", "Amy", 180_000), S(2, "Song", "Amy", 200_000)).isEmpty())
        assertTrue(dups(S(1, "Song", "Amy", 180_000), S(2, "Song", "Bob", 180_000)).isEmpty())
    }

    @Test fun blankTitlesAreIgnoredAndGroupsAreSortedByTitle() {
        val g = dups(S(1, "", "x", 1000), S(2, "", "x", 1000), S(3, "b", "x", 5000), S(4, "b", "x", 5000), S(5, "A", "x", 9000), S(6, "a", "x", 9000))
        assertEquals(listOf(listOf(5L, 6L), listOf(3L, 4L)), g)
    }

    @Test fun queueTimeCountsCurrentRemainderPlusTheRest() {
        val d = listOf(100_000L, 200_000L, 300_000L)
        assertEquals(30_000L + 200_000 + 300_000, queueTimeMs(d, index = 0, positionMs = 70_000, shuffle = false))
        assertEquals(300_000L, queueTimeMs(d, 2, 0, false))
        assertEquals(600_000L, queueTimeMs(d, 0, 70_000, shuffle = true))   // shuffle = الإجمالي
        assertEquals(600_000L, queueTimeMs(d, -1, 0, false))
        assertEquals(0L, queueTimeMs(emptyList(), 0, 0, false))
    }

    @Test fun fileExtensionIgnoresDotsInFolders() {
        assertEquals("MP3", fileExt("/storage/emulated/0/Music/song.mp3"))
        assertEquals("FLAC", fileExt("a/b.c/track.name.flac"))
        assertEquals("", fileExt("a/b.c/noext"))
        assertEquals("", fileExt(""))
    }
}
