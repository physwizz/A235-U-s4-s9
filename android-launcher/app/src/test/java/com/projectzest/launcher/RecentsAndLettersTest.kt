package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentsAndLettersTest {
    private fun app(label: String) = AppEntry("p.$label/.M", "p.$label", label)

    @Test fun recentGoesFirstWithoutDuplicates() {
        assertEquals(listOf("c", "a", "b"), pushRecent(listOf("a", "b", "c"), "c"))
        assertEquals(listOf("x", "a"), pushRecent(listOf("a"), "x"))
    }

    @Test fun recentIsCapped() {
        val l = (1..10).map { "k$it" }
        assertEquals(3, pushRecent(l, "new", 3).size)
        assertEquals("new", pushRecent(l, "new", 3).first())
    }

    @Test fun sectionLetterHandlesDigitsArabicAndBlank() {
        assertEquals("A", sectionLetter("apple"))
        assertEquals("#", sectionLetter("1Password"))
        assertEquals("#", sectionLetter("   "))
        assertEquals("ز", sectionLetter("زيست"))
    }

    @Test fun letterIndexesPointToFirstOfEachLetter() {
        val l = listOf(app("Alpha"), app("Apex"), app("Bravo"), app("Charlie"), app("Cam"))
        assertEquals(listOf("A" to 0, "B" to 2, "C" to 3), letterIndexes(l))
    }
}
