package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueReorderTest {
    @Test fun keysAreUniqueEvenForDuplicateSongs() {
        val keys = queueKeys(listOf(5L, 7L, 5L, 5L))
        assertEquals(listOf("5#1", "7#1", "5#2", "5#3"), keys)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun reorderMovesDownLikeMoveMediaItem() {
        assertEquals(listOf("b", "c", "a", "d"), reorderList(listOf("a", "b", "c", "d"), 0, 2))
    }

    @Test fun reorderMovesUp() {
        assertEquals(listOf("a", "d", "b", "c"), reorderList(listOf("a", "b", "c", "d"), 3, 1))
    }

    @Test fun reorderIgnoresBadOrEqualPositions() {
        val l = listOf(1, 2, 3)
        assertSame(l, reorderList(l, 1, 1))
        assertSame(l, reorderList(l, -1, 2))
        assertSame(l, reorderList(l, 0, 3))
    }

    @Test fun playNextFromBelowGoesRightAfterCurrent() {
        // الحالية 1، الأغنية في 4 -> تتنقل لـ 2
        assertEquals(2, playNextMoveTarget(from = 4, current = 1))
    }

    @Test fun playNextFromAboveLandsAtCurrentSlotAfterShift() {
        // الحالية 3 والأغنية في 0: بعد ما تتشال الحالية بتبقى 2 فالأغنية تتحط في 3
        assertEquals(3, playNextMoveTarget(from = 0, current = 3))
        val q = listOf("a", "b", "c", "cur", "e")
        val moved = reorderList(q, 0, playNextMoveTarget(0, 3)!!)
        assertEquals(listOf("b", "c", "cur", "a", "e"), moved)
    }

    @Test fun playNextNoOpCases() {
        assertNull(playNextMoveTarget(from = 2, current = 2))   // هي الحالية
        assertNull(playNextMoveTarget(from = 3, current = 2))   // أصلًا الجاية
        assertNull(playNextMoveTarget(from = 1, current = -1))  // مفيش أغنية حالية
    }

    @Test fun clampInsertIndexKeepsUndoInsideTheQueue() {
        assertEquals(0, clampInsertIndex(-3, 5))
        assertEquals(2, clampInsertIndex(2, 5))
        assertEquals(5, clampInsertIndex(9, 5))
        assertEquals(0, clampInsertIndex(4, 0))
        assertTrue(clampInsertIndex(1, -1) == 0)
    }
}
