package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicSortTest {
    private fun titles(vararg t: String) = sortItems(t.toList(), SongSort.TITLE, { it }, { "" }, { 0L }, { 0L })

    @Test fun arabicFollowsTheAlphabetNotUnicodeValues() =
        assertEquals(listOf("ابراهيم", "احمد", "بيتر", "تامر", "ياسر"), titles("ياسر", "احمد", "تامر", "ابراهيم", "بيتر"))

    @Test fun hamzaFormsSortLikeAlef() =
        assertEquals(listOf("ابراهيم", "أحمد", "آدم"), titles("آدم", "أحمد", "ابراهيم"))

    @Test fun diacriticsAreIgnored() =
        assertEquals(listOf("بَيت", "تمر"), titles("تمر", "بَيت"))

    @Test fun latinStillIgnoresCase() =
        assertEquals(listOf("A", "b", "c"), titles("c", "A", "b"))

    @Test fun groupsSortWithCollatorToo() {
        val g = listOf("ياسر" to listOf(1), "أحمد" to listOf(1), "بيتر" to listOf(1))
        assertEquals(listOf("أحمد", "بيتر", "ياسر"), sortGroups(g, GroupSort.NAME) { it.first }.map { it.first })
    }
}
