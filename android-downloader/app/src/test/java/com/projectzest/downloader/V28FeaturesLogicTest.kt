package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V28FeaturesLogicTest {
    @Test fun delayCycleAndArgs() {
        assertEquals(1, RequestTuneLogic.nextDelay(0))
        assertEquals(0, RequestTuneLogic.nextDelay(5))
        assertEquals(0, RequestTuneLogic.delay(3))
        assertTrue(RequestTuneLogic.delayArgs(0).isEmpty())
        assertEquals(listOf(listOf("--sleep-requests", "2")), RequestTuneLogic.delayArgs(2))
    }

    @Test fun chunkCycleAndArgs() {
        assertEquals("5M", RequestTuneLogic.nextChunk(""))
        assertEquals("", RequestTuneLogic.nextChunk("20M"))
        assertEquals("", RequestTuneLogic.chunk("1G"))
        assertTrue(RequestTuneLogic.chunkArgs("").isEmpty())
        assertEquals(listOf(listOf("--http-chunk-size", "10M")), RequestTuneLogic.chunkArgs("10M"))
    }

    @Test fun extractorRetries() {
        assertEquals(6, RequestTuneLogic.nextExtractorRetries(3))
        assertEquals(3, RequestTuneLogic.nextExtractorRetries(10))
        assertEquals(3, RequestTuneLogic.extractorRetries(99))
        assertTrue(RequestTuneLogic.extractorArgs(3).isEmpty())   // الافتراضي مبيتبعتش
        assertEquals(listOf(listOf("--extractor-retries", "10")), RequestTuneLogic.extractorArgs(10))
    }

    @Test fun gentleBackoff() {
        assertTrue(RequestTuneLogic.gentleArgs(false).isEmpty())
        assertEquals(listOf(listOf("--retry-sleep", "fragment:exp=1:30")), RequestTuneLogic.gentleArgs(true))
    }

    @Test fun skipLiveJoinsTheSingleMatchFilter() {
        assertEquals(listOf(listOf("--match-filter", "!is_live")), MinDurationLogic.filterArgs(0, 0, false, true))
        assertEquals(listOf(listOf("--match-filter", "!is_live&duration>=?60&duration<=?1800")), MinDurationLogic.filterArgs(60, 30, false, true))
        assertTrue(MinDurationLogic.filterArgs(0, 0, false, false).isEmpty())
        assertTrue(MinDurationLogic.filterArgs(0, 0, true, true).isEmpty()) // ملف محلي
        // الشكل القديم لسه شغّال
        assertEquals(listOf(listOf("--match-filter", "duration>=?60&duration<=?1800")), MinDurationLogic.filterArgs(60, 30, false))
    }

    @Test fun skipLiveMessages() {
        val m = MinDurationLogic.skippedMessage(0, 0, true)
        assertTrue(m.contains(MinDurationLogic.LIVE_MESSAGE))
        assertTrue(DurationCapLogic.isCapError(m))            // مبيتعاد
        assertEquals("output file not found", MinDurationLogic.skippedMessage(0, 0, false))
        val both = MinDurationLogic.skippedMessage(60, 0, true)
        assertTrue(both.contains(MinDurationLogic.MESSAGE) && both.contains(MinDurationLogic.LIVE_MESSAGE))
        assertFalse(DurationCapLogic.isCapError("HTTP Error 429"))
    }
}
