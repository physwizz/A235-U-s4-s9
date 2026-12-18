package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {
    private val darkBg = 0xFF0A0C18.toInt()
    private val lightBg = 0xFFF3F5FC.toInt()
    private val darkText = 0xFFF5F7FF.toInt()
    private val lightText = 0xFF12141F.toInt()

    @Test fun blackOnWhiteIsTwentyOne() = assertEquals(21.0, contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)

    @Test fun sameColorIsOne() = assertEquals(1.0, contrastRatio(darkBg, darkBg), 0.0001)

    @Test fun fineColorIsUntouched() {
        val c = 0xFFFFD166.toInt()
        assertEquals(c, ensureContrast(c, darkBg))
    }

    @Test fun darkNavyOnDarkBackgroundGetsLightened() {
        val navy = 0xFF101040.toInt()
        assertTrue(contrastRatio(navy, darkBg) < MIN_UI_CONTRAST)
        val fixed = ensureContrast(navy, darkBg)
        assertTrue(contrastRatio(fixed, darkBg) >= MIN_UI_CONTRAST)
    }

    @Test fun paleYellowOnLightBackgroundGetsDarkened() {
        val pale = 0xFFFFF3B0.toInt()
        assertTrue(contrastRatio(pale, lightBg) < MIN_UI_CONTRAST)
        val fixed = ensureContrast(pale, lightBg)
        assertTrue(contrastRatio(fixed, lightBg) >= MIN_UI_CONTRAST)
    }

    @Test fun brightTintBehindLightTextIsToneDownUntilReadable() {
        val yellow = 0xFFFFE600.toInt()
        val alpha = 0.50f
        assertTrue(contrastRatio(darkText, mixArgb(darkBg, yellow, alpha)) < MIN_TEXT_CONTRAST)
        val safe = legibleWashTint(yellow, darkBg, darkText, alpha)
        assertTrue(contrastRatio(darkText, mixArgb(darkBg, safe, alpha)) >= MIN_TEXT_CONTRAST)
    }

    @Test fun calmTintIsLeftAlone() {
        val navy = 0xFF2B3A8F.toInt()
        assertEquals(navy, legibleWashTint(navy, darkBg, darkText, 0.50f))
    }

    @Test fun lightModeWashKeepsDarkTextReadable() {
        val deepBlue = 0xFF000066.toInt()
        val safe = legibleWashTint(deepBlue, lightBg, lightText, 0.22f)
        assertTrue(contrastRatio(lightText, mixArgb(lightBg, safe, 0.22f)) >= MIN_TEXT_CONTRAST)
    }

    @Test fun mixEndpoints() {
        assertEquals(0xFF102030.toInt(), mixArgb(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), mixArgb(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 1f))
    }
}
