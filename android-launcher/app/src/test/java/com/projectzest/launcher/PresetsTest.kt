package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    @Test fun presetsPointToRealOptions() {
        PRESETS.forEach {
            assertTrue(it.en, it.theme in PALETTES.indices)
            assertTrue(it.en, it.accent == ACCENT_SYSTEM || ACCENTS.any { a -> a.first == it.accent })
            assertTrue(it.en, it.glass == GLASS_CLASSIC || it.glass == GLASS_LIQUID)
            assertTrue(it.en, it.level in 0..100)
        }
    }

    @Test fun namesAreUnique() {
        assertEquals(PRESETS.size, PRESETS.map { it.en }.toSet().size)
    }

    @Test fun materialYouPresetNeedsAndroid12() {
        assertTrue(availablePresets(30).none { it.accent == ACCENT_SYSTEM })
        assertTrue(availablePresets(31).any { it.accent == ACCENT_SYSTEM })
        assertEquals(PRESETS.size, availablePresets(34).size)
    }

    @Test fun skyIsTheFirstPresetAndLight() {
        val sky = PRESETS.first()
        assertEquals("Sky", sky.en)
        assertTrue(PALETTES[sky.theme].light)
        assertEquals(THEME_SKY, sky.theme)
        assertTrue(ACCENTS.any { it.first == sky.accent })
    }

    @Test fun onlySkyIsLight() {
        assertEquals(listOf(THEME_SKY), PALETTES.indices.filter { PALETTES[it].light })
    }
}
