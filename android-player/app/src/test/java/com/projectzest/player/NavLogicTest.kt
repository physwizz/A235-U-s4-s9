package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavLogicTest {
    @Test fun homeAndPlaylistsOwnTheirNavItems() {
        assertEquals(LibNav.HOME, navOf(LibTab.HOME, false))
        assertEquals(LibNav.PLAYLISTS, navOf(LibTab.PLAYLISTS, false))
        // البحث مش بيغيّر الاختيار لما نكون في Home أو Playlists
        assertEquals(LibNav.HOME, navOf(LibTab.HOME, true))
        assertEquals(LibNav.PLAYLISTS, navOf(LibTab.PLAYLISTS, true))
    }

    @Test fun libraryTabsAreLibraryUnlessSearching() {
        LIBRARY_TABS.forEach { assertEquals(LibNav.LIBRARY, navOf(it, false)) }
        LIBRARY_TABS.forEach { assertEquals(LibNav.SEARCH, navOf(it, true)) }
    }

    @Test fun foldersLiveInsideLibrary() {
        assertTrue(LibTab.FOLDERS in LIBRARY_TABS)
        assertFalse(LibTab.PLAYLISTS in LIBRARY_TABS)
        assertFalse(LibTab.HOME in LIBRARY_TABS)
    }

    @Test fun libraryAndSearchReturnToLastLibraryTab() {
        assertEquals(NavTarget(LibTab.ALBUMS, searchOpen = false, clearQuery = true), navTarget(LibNav.LIBRARY, LibTab.ALBUMS))
        assertEquals(NavTarget(LibTab.FOLDERS, searchOpen = true, clearQuery = false), navTarget(LibNav.SEARCH, LibTab.FOLDERS))
    }

    @Test fun badLastTabFallsBackToSongs() {
        assertEquals(LibTab.SONGS, navTarget(LibNav.LIBRARY, LibTab.HOME).tab)
        assertEquals(LibTab.SONGS, navTarget(LibNav.SEARCH, LibTab.PLAYLISTS).tab)
    }

    @Test fun homeAndPlaylistsCloseSearchAndClearQuery() {
        val h = navTarget(LibNav.HOME, LibTab.SONGS)
        assertEquals(LibTab.HOME, h.tab); assertFalse(h.searchOpen); assertTrue(h.clearQuery)
        val p = navTarget(LibNav.PLAYLISTS, LibTab.ARTISTS)
        assertEquals(LibTab.PLAYLISTS, p.tab); assertFalse(p.searchOpen); assertTrue(p.clearQuery)
    }

    @Test fun swipeStaysInsideLibraryTabs() {
        assertEquals(LibTab.ARTISTS, swipeTarget(LibTab.SONGS, true))
        assertEquals(LibTab.FOLDERS, swipeTarget(LibTab.ALBUMS, true))
        assertNull(swipeTarget(LibTab.FOLDERS, true))
        assertNull(swipeTarget(LibTab.SONGS, false))
        assertEquals(LibTab.ALBUMS, swipeTarget(LibTab.FOLDERS, false))
        // برّه المكتبة: مفيش سحب (قبل كده كان بيقفز لـ Songs)
        assertNull(swipeTarget(LibTab.HOME, true))
        assertNull(swipeTarget(LibTab.PLAYLISTS, false))
    }
}
