package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZplayerLogicTest {
    @Test fun cleanArtistStripsChannelSuffixes() {
        assertEquals("Adele", ZplayerLogic.cleanArtist("Adele - Topic"))
        assertEquals("Adele", ZplayerLogic.cleanArtist("  Adele – Topic "))
        assertEquals("Adele", ZplayerLogic.cleanArtist("AdeleVEVO"))
        assertEquals("Fairuz", ZplayerLogic.cleanArtist("Fairuz"))
        assertEquals("Topic Records", ZplayerLogic.cleanArtist("Topic Records"))
    }

    @Test fun cleanArtistEmptyIsNull() {
        assertNull(ZplayerLogic.cleanArtist(null))
        assertNull(ZplayerLogic.cleanArtist("   "))
        assertNull(ZplayerLogic.cleanArtist(" - Topic"))
    }

    @Test fun missingTags() {
        assertTrue(ZplayerLogic.missing(null))
        assertTrue(ZplayerLogic.missing(""))
        assertTrue(ZplayerLogic.missing("<unknown>"))
        assertTrue(ZplayerLogic.missing(" <UNKNOWN> "))
        assertFalse(ZplayerLogic.missing("Adele"))
    }

    @Test fun albumAndTrack() {
        assertEquals("My Mix", ZplayerLogic.album("  My Mix "))
        assertNull(ZplayerLogic.album(null))
        assertNull(ZplayerLogic.album("  "))
        assertEquals(3, ZplayerLogic.track(3, 10))
        assertNull(ZplayerLogic.track(0, 10))
        assertNull(ZplayerLogic.track(3, 0))
    }
}
