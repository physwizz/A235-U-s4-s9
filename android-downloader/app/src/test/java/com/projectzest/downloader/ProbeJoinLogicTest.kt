package com.projectzest.downloader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeJoinLogicTest {
    @Test fun youngAnalysisIsAbandoned() {
        assertTrue(ProbeJoinLogic.abandon(0))
        assertTrue(ProbeJoinLogic.abandon(ProbeJoinLogic.ABANDON_BELOW_MS - 1))
    }

    @Test fun olderAnalysisIsWaitedFor() {
        assertFalse(ProbeJoinLogic.abandon(ProbeJoinLogic.ABANDON_BELOW_MS))
        assertFalse(ProbeJoinLogic.abandon(30_000))
    }

    @Test fun waitIsBounded() {
        assertTrue(ProbeJoinLogic.WAIT_MAX_SEC in 10L..120L)
    }
}
