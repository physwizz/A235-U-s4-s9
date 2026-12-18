package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCarouselTest {
    @Test fun currentSongComesFirstThenHistoryWithoutDuplicates() {
        assertEquals(listOf(5L, 1L, 2L, 3L), carouselIds(5L, listOf(1L, 5L, 2L, 3L), 10))
    }

    @Test fun noCurrentSongStartsFromNewestHistory() {
        assertEquals(listOf(4L, 2L), carouselIds(null, listOf(4L, 2L, 4L), 10))
    }

    @Test fun respectsTheLimit() {
        assertEquals(listOf(9L, 1L, 2L), carouselIds(9L, listOf(1L, 2L, 3L, 4L), 3))
        assertEquals(listOf(1L, 2L), carouselIds(null, listOf(1L, 2L, 3L), 2))
    }

    @Test fun emptyInputsGiveEmptyList() {
        assertEquals(emptyList<Long>(), carouselIds(null, emptyList(), 10))
        assertEquals(emptyList<Long>(), carouselIds(7L, listOf(1L), 0))
    }
}
