package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private fun app(label: String, pkg: String = "com.x.${label.lowercase().replace(' ', '_')}") = AppEntry("$pkg/.Main", pkg, label)

    private val apps = listOf(app("Calendar"), app("Camera"), app("Chrome"), app("Zest Files"), app("Zest Log"), app("My Camera Roll"))

    @Test fun emptyQueryReturnsAll() = assertEquals(apps, filterApps(apps, "  "))

    @Test fun prefixMatchesFirst() {
        assertEquals(listOf("Camera", "My Camera Roll"), filterApps(apps, "cam").map { it.label })
    }

    @Test fun wordPrefixBeatsContains() {
        val l = listOf(app("Backfiles"), app("Zest Files"))
        assertEquals(listOf("Zest Files", "Backfiles"), filterApps(l, "files").map { it.label })
    }

    @Test fun matchesPackageNameLast() {
        val l = listOf(app("Notes", "com.projectzest.notes"), app("Zest Files"))
        assertEquals(listOf("Zest Files", "Notes"), filterApps(l, "zest").map { it.label })
    }

    @Test fun noMatchGivesEmpty() = assertEquals(emptyList<AppEntry>(), filterApps(apps, "qqq"))

    @Test fun caseInsensitive() = assertEquals(listOf("Chrome"), filterApps(apps, "CHR").map { it.label })
}
