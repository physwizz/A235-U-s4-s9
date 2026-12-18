package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V27FeaturesLogicTest {
    @Test fun timeoutAndRetriesCycle() {
        assertEquals(60, NetTuneLogic.nextTimeout(30))
        assertEquals(30, NetTuneLogic.nextTimeout(120))
        assertEquals(30, NetTuneLogic.timeout(45))      // قيمة غريبة ترجع للافتراضي
        assertEquals(10, NetTuneLogic.nextRetries(5))
        assertEquals(5, NetTuneLogic.nextRetries(20))
        assertEquals(5, NetTuneLogic.retries(7))
    }

    @Test fun clientCycleAndClamp() {
        assertEquals("android", NetTuneLogic.nextClient(""))
        assertEquals("", NetTuneLogic.nextClient("tv"))
        assertEquals("", NetTuneLogic.client("bogus"))
        assertEquals("", NetTuneLogic.client(null))
        assertEquals("ios", NetTuneLogic.client("ios"))
    }

    @Test fun requestArgs() {
        assertTrue(NetTuneLogic.requestArgs(false, "").isEmpty())
        assertTrue(NetTuneLogic.requestArgs(false, "bogus").isEmpty())
        assertEquals(listOf(listOf("--force-ipv4")), NetTuneLogic.requestArgs(true, null))
        assertEquals(listOf(listOf("--extractor-args", "youtube:player_client=tv")), NetTuneLogic.requestArgs(false, "tv"))
        assertEquals(2, NetTuneLogic.requestArgs(true, "mweb").size)
    }

    @Test fun throttleArgs() {
        assertEquals(listOf(listOf("--throttled-rate", "100K")), NetTuneLogic.throttleArgs(true, false))
        assertTrue(NetTuneLogic.throttleArgs(false, false).isEmpty())
        assertTrue(NetTuneLogic.throttleArgs(true, true).isEmpty()) // ملف محلي
    }
}
