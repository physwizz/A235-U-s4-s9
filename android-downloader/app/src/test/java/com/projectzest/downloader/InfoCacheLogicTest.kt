package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InfoCacheLogicTest {
    @Test fun expires() {
        assertTrue(InfoCacheLogic.fresh(1000, 2000))
        assertFalse(InfoCacheLogic.fresh(1000, 1000 + InfoCacheLogic.TTL_MS))
        assertFalse(InfoCacheLogic.fresh(0, 10))
    }

    @Test fun nameDependsOnSettings() {
        assertEquals(InfoCacheLogic.name("u", listOf("a")), InfoCacheLogic.name("u", listOf("a")))
        assertNotEquals(InfoCacheLogic.name("u", listOf("a")), InfoCacheLogic.name("u", listOf("b")))
    }

    @Test fun skipsLiveAndEmpty() {
        assertTrue(InfoCacheLogic.cacheable("not_live", false, 3))
        assertFalse(InfoCacheLogic.cacheable("is_upcoming", false, 3))
        assertFalse(InfoCacheLogic.cacheable(null, true, 3))
        assertFalse(InfoCacheLogic.cacheable(null, false, 0))
    }
}
