package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueDesignATest {
    @Test fun upcomingStartsAfterCurrentWithoutShuffle() {
        assertEquals(3, queueUpcomingStart(2, 10, false))
        assertEquals(0, queueUpcomingStart(-1, 10, false))
    }

    @Test fun lastSongLeavesNothingUpcoming() {
        assertEquals(5, queueUpcomingStart(4, 5, false))
        assertEquals(5, queueUpcomingStart(9, 5, false))
    }

    @Test fun shuffleShowsWholeQueue() {
        assertEquals(0, queueUpcomingStart(3, 10, true))
    }

    @Test fun emptyQueue() {
        assertEquals(0, queueUpcomingStart(0, 0, false))
    }
}
