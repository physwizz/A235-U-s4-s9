package com.projectzest.player

import androidx.media3.common.Player
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuffleNextTest {
    @Test fun itemIsPlacedRightAfterTheAnchor() {
        // ترتيب التشغيل 3,0,2,1,4 والحالية = 2: الجديدة (4) لازم تيجي بعد 2 على طول
        assertArrayEquals(intArrayOf(3, 0, 2, 4, 1), shuffleOrderWithNextAfter(intArrayOf(3, 0, 2, 1, 4), item = 4, anchor = 2))
    }

    @Test fun itemEarlierInTheOrderMovesForward() {
        assertArrayEquals(intArrayOf(3, 0, 2, 4, 1), shuffleOrderWithNextAfter(intArrayOf(4, 3, 0, 2, 1), item = 4, anchor = 2))
    }

    @Test fun alreadyRightAfterStaysTheSame() {
        assertArrayEquals(intArrayOf(3, 2, 4, 1, 0), shuffleOrderWithNextAfter(intArrayOf(3, 2, 4, 1, 0), item = 4, anchor = 2))
    }

    @Test fun anchorAtTheEndStillWorks() {
        assertArrayEquals(intArrayOf(0, 2, 3, 1), shuffleOrderWithNextAfter(intArrayOf(0, 1, 2, 3), item = 1, anchor = 3))
    }

    @Test fun resultIsAlwaysAPermutationOfTheInput() {
        val order = intArrayOf(5, 2, 7, 0, 3, 6, 1, 4)
        for (item in order) for (anchor in order) {
            val r = shuffleOrderWithNextAfter(order, item, anchor)
            assertEquals(order.toSet(), r.toSet())
            assertEquals(order.size, r.size)
            if (item != anchor) assertEquals(item, r[r.indexOf(anchor) + 1])
        }
    }

    @Test fun badInputReturnsAnUnchangedCopy() {
        val order = intArrayOf(2, 0, 1)
        assertArrayEquals(order, shuffleOrderWithNextAfter(order, item = 9, anchor = 0))   // item مش في الترتيب
        assertArrayEquals(order, shuffleOrderWithNextAfter(order, item = 1, anchor = 9))   // anchor مش في الترتيب
        assertArrayEquals(order, shuffleOrderWithNextAfter(order, item = 1, anchor = 1))   // نفس الموضع
        val r = shuffleOrderWithNextAfter(order, 9, 0)
        r[0] = 99
        assertEquals(2, order[0])   // نسخة، مش نفس المصفوفة
    }

    @Test fun itemGoesLast() {
        assertArrayEquals(intArrayOf(3, 0, 2, 1, 4), shuffleOrderWithItemLast(intArrayOf(4, 3, 0, 2, 1), item = 4))
        assertArrayEquals(intArrayOf(3, 0, 2, 4), shuffleOrderWithItemLast(intArrayOf(3, 0, 2, 4), item = 4))
        assertArrayEquals(intArrayOf(1, 2), shuffleOrderWithItemLast(intArrayOf(1, 2), item = 7))   // مش في الترتيب
    }

    @Test fun shareTextJoinsTitleAndArtist() {
        assertEquals("Song – Artist", shareText("Song", "Artist"))
        assertEquals("Song", shareText(" Song ", "  "))
        assertEquals("", shareText("", ""))
    }

    @Test fun uiPlayingMatchesWidgetAndTileRules() {
        assertTrue(uiPlaying(true, Player.STATE_READY))
        assertTrue(uiPlaying(true, Player.STATE_BUFFERING))
        assertFalse(uiPlaying(false, Player.STATE_READY))
        assertFalse(uiPlaying(true, Player.STATE_ENDED))
        assertFalse(uiPlaying(true, Player.STATE_IDLE))
    }
}
