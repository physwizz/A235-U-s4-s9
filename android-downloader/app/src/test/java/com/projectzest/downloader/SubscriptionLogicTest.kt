package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionLogicTest {
    @Test fun channelsAndPlaylistsAreSubscribable() {
        assertTrue(SubscriptionLogic.isChannel("https://www.youtube.com/@mkbhd"))
        assertTrue(SubscriptionLogic.isChannel("https://m.youtube.com/@mkbhd/videos"))
        assertTrue(SubscriptionLogic.isChannel("https://www.youtube.com/channel/UC123abc/featured"))
        assertTrue(SubscriptionLogic.isChannel("https://www.youtube.com/c/SomeName"))
        assertTrue(SubscriptionLogic.isChannel("https://soundcloud.com/some-artist"))
        assertTrue(SubscriptionLogic.isPlaylist("https://www.youtube.com/playlist?list=PL123_abc"))
        assertTrue(SubscriptionLogic.isPlaylist("https://soundcloud.com/artist/sets/my-set"))
        assertTrue(SubscriptionLogic.isSubscribable("https://www.youtube.com/@x"))
    }

    @Test fun singleVideosAndOtherPagesAreNot() {
        assertFalse(SubscriptionLogic.isSubscribable("https://www.youtube.com/watch?v=abc123"))
        assertFalse(SubscriptionLogic.isSubscribable("https://youtu.be/abc123"))
        assertFalse(SubscriptionLogic.isSubscribable("https://www.youtube.com/"))
        assertFalse(SubscriptionLogic.isSubscribable("https://soundcloud.com/discover"))
        assertFalse(SubscriptionLogic.isSubscribable("https://soundcloud.com/artist/track-name"))
        assertFalse(SubscriptionLogic.isSubscribable("https://example.com/@x"))
        assertFalse(SubscriptionLogic.isSubscribable(null))
    }

    @Test fun feedUrlPointsYoutubeChannelsAtVideosTab() {
        assertEquals("https://www.youtube.com/@x/videos", SubscriptionLogic.feedUrl("https://www.youtube.com/@x"))
        assertEquals("https://www.youtube.com/@x/videos", SubscriptionLogic.feedUrl("https://www.youtube.com/@x/featured/"))
        assertEquals("https://www.youtube.com/@x/videos", SubscriptionLogic.feedUrl("https://www.youtube.com/@x/videos"))
        assertEquals("https://www.youtube.com/channel/UC1/videos", SubscriptionLogic.feedUrl("https://www.youtube.com/channel/UC1?si=abc"))
        val pl = "https://www.youtube.com/playlist?list=PL1"
        assertEquals(pl, SubscriptionLogic.feedUrl(pl))
    }

    @Test fun sameSourceInDifferentFormsHasOneKey() {
        assertEquals(
            SubscriptionLogic.sourceKey("https://www.youtube.com/@X"),
            SubscriptionLogic.sourceKey("https://www.youtube.com/@x/videos/"),
        )
    }

    @Test fun newEntriesSkipsSeenKeepsOrderAndCaps() {
        val a = "https://www.youtube.com/watch?v=aaaaaaaaaaa"
        val b = "https://www.youtube.com/watch?v=bbbbbbbbbbb"
        val c = "https://www.youtube.com/watch?v=ccccccccccc"
        val seen = listOf(DuplicateLogic.key(b))
        assertEquals(listOf(a, c), SubscriptionLogic.newEntries(listOf(a, b, c), seen))
        assertEquals(listOf(a), SubscriptionLogic.newEntries(listOf(a, a), emptyList()))
        val many = (1..25).map { "https://www.youtube.com/watch?v=" + "x".repeat(10) + it.toString().padStart(1, '0') + "zz$it" }
        assertEquals(SubscriptionLogic.MAX_PER_CHECK, SubscriptionLogic.newEntries(many, emptyList()).size)
    }

    @Test fun mergeSeenKeepsNewestFirstAndCaps() {
        val old = listOf("k1", "k2")
        val m = SubscriptionLogic.mergeSeen(old, listOf("https://www.youtube.com/watch?v=aaaaaaaaaaa"))
        assertEquals(DuplicateLogic.key("https://www.youtube.com/watch?v=aaaaaaaaaaa"), m.first())
        assertTrue(m.containsAll(old))
        val big = (1..600).map { "k$it" }
        assertEquals(SubscriptionLogic.MAX_SEEN, SubscriptionLogic.mergeSeen(big, listOf("https://a.b/c")).size)
    }

    @Test fun hoursCycle() {
        assertEquals(12, SubscriptionLogic.clampHours(7))
        assertEquals(12, SubscriptionLogic.nextHours(6))
        assertEquals(24, SubscriptionLogic.nextHours(12))
        assertEquals(6, SubscriptionLogic.nextHours(24))
    }

    @Test fun cleanTitle() {
        assertEquals("MKBHD", SubscriptionLogic.cleanTitle("MKBHD - Videos", "https://x/y"))
        assertEquals("@mkbhd", SubscriptionLogic.cleanTitle(null, "https://www.youtube.com/@mkbhd/"))
    }
}
