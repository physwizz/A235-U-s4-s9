package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumOrderTest {
    private data class S(val id: Long, val title: String, val no: Int)

    private fun order(vararg s: S) = albumOrder(s.toList(), { it.no }, { it.title }).map { it.id }

    @Test fun ordersByTrackNumberNotByTitle() {
        // العناوين بالترتيب الأبجدي هتدّي 1,2,3 لكن التراكات 3,1,2
        assertEquals(listOf(2L, 3L, 1L), order(S(1, "Alpha", 3), S(2, "Beta", 1), S(3, "Gamma", 2)))
    }

    @Test fun multiDiscAlbumsSortDiscThenTrack() {
        // MediaStore: ديسك×1000 + تراك
        assertEquals(listOf(1L, 2L, 3L, 4L), order(S(4, "d", 2002), S(2, "b", 1002), S(3, "c", 2001), S(1, "a", 1001)))
    }

    @Test fun tracksWithoutNumberGoLastSortedByTitleIgnoringCase() {
        // المرقّمة الأول (5 ثم 9)، وبعدها من غير رقم بالعنوان: zeta ثم Zulu
        assertEquals(listOf(1L, 2L, 3L, 4L), order(S(3, "zeta", 0), S(1, "x", 5), S(4, "Zulu", -1), S(2, "y", 9)))
    }

    @Test fun unnumberedTitleOrder() {
        assertEquals(listOf(2L, 1L, 3L), order(S(1, "beta", 0), S(2, "Alpha", 0), S(3, "gamma", 0)))
    }

    @Test fun sameNumberFallsBackToTitleAndEmptyListIsEmpty() {
        assertEquals(listOf(2L, 1L), order(S(1, "b", 4), S(2, "a", 4)))
        assertEquals(emptyList<Long>(), order())
    }
}
