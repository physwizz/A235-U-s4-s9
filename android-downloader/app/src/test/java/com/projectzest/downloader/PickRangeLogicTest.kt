package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Test

class PickRangeLogicTest {
    private val urls = listOf("a", "b", "c", "d", "e")

    @Test fun rangeIsInclusiveAndOneBased() {
        assertEquals(setOf("b", "c", "d"), PickRangeLogic.range(urls, 2, 4))
        assertEquals(setOf("a"), PickRangeLogic.range(urls, 1, 1))
    }

    @Test fun reversedAndOutOfBoundsAreFixed() {
        assertEquals(setOf("b", "c", "d"), PickRangeLogic.range(urls, 4, 2))
        assertEquals(urls.toSet(), PickRangeLogic.range(urls, 0, 99))
        assertEquals(setOf("e"), PickRangeLogic.range(urls, 5, 50))
    }

    @Test fun emptyListGivesEmptySet() {
        assertEquals(emptySet<String>(), PickRangeLogic.range(emptyList(), 1, 3))
    }

    @Test fun invertFlipsSelection() {
        assertEquals(setOf("a", "c", "e"), PickRangeLogic.invert(urls, setOf("b", "d")))
        assertEquals(urls.toSet(), PickRangeLogic.invert(urls, emptySet()))
        assertEquals(emptySet<String>(), PickRangeLogic.invert(urls, urls.toSet()))
    }
}
