package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryDesignATest {
    @Test fun everySongSortHasItsOwnLabel() {
        val labels = SongSort.entries.map { songSortLabelRes(it) }
        assertEquals(SongSort.entries.size, labels.toSet().size)
    }

    @Test fun defaultSortIsByName() {
        assertEquals(R.string.sort_title, songSortLabelRes(songSortOf(null)))
    }
}
