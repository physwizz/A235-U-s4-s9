package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayCountThresholdTest {
    @Test fun normalSongCountsAfterThirtySeconds() = assertEquals(30_000L, countThresholdMs(200_000))
    @Test fun unknownDurationUsesThirtySeconds() = assertEquals(30_000L, countThresholdMs(-1))
    @Test fun shortClipCountsAtHalfItsLength() = assertEquals(20_000L, countThresholdMs(40_000))
    @Test fun tinyClipNeverBelowOneSecond() = assertEquals(1_000L, countThresholdMs(500))
}
