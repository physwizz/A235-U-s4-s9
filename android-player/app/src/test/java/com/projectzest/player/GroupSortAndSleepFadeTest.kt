package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Test

class GroupSortAndSleepFadeTest {
    private val groups = listOf("b" to listOf(1, 2), "A" to listOf(1), "c" to listOf(1, 2, 3), "d" to listOf(1, 2))
    private fun names(s: GroupSort) = sortGroups(groups, s) { it.first }.map { it.first }

    @Test fun nameSortIgnoresCase() = assertEquals(listOf("A", "b", "c", "d"), names(GroupSort.NAME))
    @Test fun countSortIsMostFirstThenName() = assertEquals(listOf("c", "b", "d", "A"), names(GroupSort.COUNT))
    @Test fun unknownSortNameFallsBackToName() = assertEquals(GroupSort.NAME, groupSortOf("nope"))
    @Test fun knownSortNameIsParsed() = assertEquals(GroupSort.COUNT, groupSortOf("COUNT"))

    @Test fun sleepFadeIsFullUntilTheLastSeconds() {
        assertEquals(1f, sleepFadeFactor(null), 0f)
        assertEquals(1f, sleepFadeFactor(60_000), 0f)
        assertEquals(1f, sleepFadeFactor(SLEEP_FADE_MS), 0f)
    }

    @Test fun sleepFadeFallsToZero() {
        assertEquals(0.25f, sleepFadeFactor(SLEEP_FADE_MS / 2), 0.0001f)   // نص المدة => 0.5 تربيع
        assertEquals(0f, sleepFadeFactor(0), 0f)
        assertEquals(0f, sleepFadeFactor(-500), 0f)
        assertEquals(1f, sleepFadeFactor(5_000, fadeMs = 0), 0f)   // fade مقفول
    }
}
