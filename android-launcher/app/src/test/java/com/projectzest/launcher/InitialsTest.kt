package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    private fun app(label: String) = AppEntry("com.x.${label.hashCode()}/.Main", "com.x.${label.hashCode()}", label)

    @Test fun spacesAndCamelCase() {
        assertEquals("gm", initials("Google Maps"))
        assertEquals("ytm", initials("YouTube Music"))
        assertEquals("gm", initials("GoogleMaps"))
        assertEquals("zf", initials("Zest Files"))
    }

    @Test fun searchByInitials() {
        val l = listOf(app("Google Maps"), app("Gmail"), app("Calendar"))
        assertEquals(listOf("Gmail", "Google Maps"), filterApps(l, "gm").map { it.label }.sorted())
        // البداية بالاسم لسه بتسبق الأوائل
        assertEquals("Gmail", filterApps(l, "gm").first().label)
    }
}
