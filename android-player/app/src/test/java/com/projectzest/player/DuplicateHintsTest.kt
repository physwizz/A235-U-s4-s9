package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicateHintsTest {
    @Test fun onlyRepeatedSongsGetAHint() {
        val hints = duplicateHintsOf(
            listOf(
                HintInput(1, "Acido", "U", "Download", "/m/acido_a.mp3"),
                HintInput(2, "acido", "u", "Download", "/m/acido_b.mp3"),
                HintInput(3, "Other", "U", "Download", "/m/other.mp3"),
            ),
        )
        assertEquals(mapOf(1L to "acido_a", 2L to "acido_b"), hints)
    }

    @Test fun differentAlbumsAreUsedWhenTheyTellSongsApart() {
        val hints = duplicateHintsOf(listOf(HintInput(1, "A", "B", "X", "/a.mp3"), HintInput(2, "A", "B", "Y", "/b.mp3")))
        assertEquals(mapOf(1L to "X", 2L to "Y"), hints)
    }
}
