package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SongSortTest {
    private data class S(val id: Long, val title: String, val artist: String, val dur: Long, val added: Long)

    private val list = listOf(S(1, "b", "Zed", 100, 5), S(2, "A", "Zed", 300, 9), S(3, "c", "amy", 200, 1))
    private fun sorted(s: SongSort) = sortItems(list, s, { it.title }, { it.artist }, { it.added }, { it.dur }).map { it.id }

    @Test fun sortsByTitleIgnoringCase() = assertEquals(listOf(2L, 1L, 3L), sorted(SongSort.TITLE))
    @Test fun sortsByArtistThenTitle() = assertEquals(listOf(3L, 2L, 1L), sorted(SongSort.ARTIST))
    @Test fun newestFirst() = assertEquals(listOf(2L, 1L, 3L), sorted(SongSort.NEWEST))
    @Test fun longestFirst() = assertEquals(listOf(2L, 3L, 1L), sorted(SongSort.LONGEST))
    @Test fun unknownNameFallsBackToTitle() = assertEquals(SongSort.TITLE, songSortOf("nope"))

    @Test fun totalFormatsMinutesAndHours() {
        assertEquals("0m", formatTotal(-5))
        assertEquals("42m", formatTotal(42 * 60_000L + 30_000))
        assertEquals("1h 00m", formatTotal(60 * 60_000L))
        assertEquals("3h 05m", formatTotal((3 * 60 + 5) * 60_000L))
    }

    @Test fun speedSnapsToFiveHundredths() {
        assertEquals(1.25f, snapSpeed(1.26f), 0.0001f)
        assertEquals(0.5f, snapSpeed(0.1f), 0.0001f)
        assertEquals(3f, snapSpeed(9f), 0.0001f)
    }

    @Test fun nextUpFollowsQueueOrder() {
        assertEquals(1, nextUpIndex(0, 3, false, RepeatMode.OFF))
        assertEquals(null, nextUpIndex(2, 3, false, RepeatMode.OFF))
        assertEquals(0, nextUpIndex(2, 3, false, RepeatMode.ALL))
        assertEquals(null, nextUpIndex(0, 3, true, RepeatMode.OFF))
        assertEquals(null, nextUpIndex(0, 3, false, RepeatMode.ONE))
        assertEquals(null, nextUpIndex(-1, 3, false, RepeatMode.OFF))
    }
}
