package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    @Test fun gainStaysInRange() {
        assertEquals(0.4f, glassGain(0f), 1e-6f)
        assertEquals(1.3f, glassGain(1f), 1e-6f)
        // قيم برّه المدى بتتقصّ بدل ما تكسّر الرسم
        assertEquals(glassGain(0f), glassGain(-5f), 1e-6f)
        assertEquals(glassGain(1f), glassGain(9f), 1e-6f)
    }

    @Test fun gainGrowsWithLevel() {
        assertTrue(glassGain(0.35f) < glassGain(0.6f))
        assertTrue(glassGain(0.6f) < glassGain(0.9f))
    }

    @Test fun textOnAccentIsReadable() {
        ACCENTS.forEach { (name, c) ->
            assertTrue(name, contrastRatio(c, onSolid(c)) >= 4.5f)
        }
    }

    @Test fun heroInkIsReadableOnEveryTheme() {
        PALETTES.forEach { p ->
            ACCENTS.forEach { (_, a) ->
                val look = Look(p, a)
                assertTrue(p.en, contrastRatio(look.heroColor(), look.heroInk()) >= 4.5f)
            }
        }
    }
}
