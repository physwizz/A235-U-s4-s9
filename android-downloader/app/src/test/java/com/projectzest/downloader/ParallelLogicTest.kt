package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Test

class ParallelLogicTest {
    @Test fun nextCyclesOneToFive() {
        assertEquals(listOf(3, 4, 5, 1, 2), listOf(2, 3, 4, 5, 1).map { ParallelLogic.next(it) })
    }

    @Test fun badSavedValuesAreClamped() {
        assertEquals(1, ParallelLogic.clamp(0))
        assertEquals(5, ParallelLogic.clamp(99))
        assertEquals(1, ParallelLogic.next(-5))
    }

    @Test fun fiveAtOnceIsAllowedAndDefaultIsWithinRange() {
        assertEquals(5, ParallelLogic.MAX)
        assertEquals(5, ParallelLogic.clamp(5))
        assertEquals(true, ParallelLogic.DEFAULT in 1..ParallelLogic.MAX)
    }
}
