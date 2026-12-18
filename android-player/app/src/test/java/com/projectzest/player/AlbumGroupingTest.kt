package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AlbumGroupingTest {
    @Test fun variousArtistsAlbumCollapsesIntoOneKeyEvenWithDifferentAlbumIds() {
        // MediaStore ممكن يدّي كل فنان albumId مختلف لنفس الألبوم؛ ALBUM_ARTIST بيوحّدهم
        val a = albumKeyOf(1, "Now 90", "Various Artists")
        val b = albumKeyOf(2, "now 90 ", "various artists")
        assertEquals(a, b)
    }

    @Test fun sameAlbumNameByDifferentAlbumArtistsStaysSeparate() {
        assertNotEquals(albumKeyOf(1, "Greatest Hits", "Queen"), albumKeyOf(2, "Greatest Hits", "ABBA"))
    }

    @Test fun withoutAlbumArtistFallsBackToAlbumId() {
        assertEquals("id:7", albumKeyOf(7, "Whatever", ""))
        assertEquals("id:7", albumKeyOf(7, "", "Someone"))
        assertNotEquals(albumKeyOf(7, "Same", ""), albumKeyOf(8, "Same", ""))
    }

    @Test fun albumArtistLabelPrefersTagThenVariousThenSingleArtist() {
        assertEquals("Various Artists", albumArtistLabel(listOf("", "Various Artists"), listOf("A", "B"), "Mixed"))
        assertEquals("Mixed", albumArtistLabel(listOf("", ""), listOf("A", "B"), "Mixed"))
        assertEquals("Mixed", albumArtistLabel(emptyList(), listOf("A", "B", "a"), "Mixed"))
        assertEquals("A", albumArtistLabel(listOf(""), listOf("A", " a "), "Mixed"))
        assertEquals("", albumArtistLabel(emptyList(), emptyList(), "Mixed"))
    }

    @Test fun albumYearTakesEarliestSaneYear() {
        assertEquals(1999, albumYear(listOf(0, 2005, 1999)))
        assertEquals(0, albumYear(listOf(0, 0)))
        assertEquals(0, albumYear(listOf(5, 99999)))
        assertEquals(0, albumYear(emptyList()))
    }
}
