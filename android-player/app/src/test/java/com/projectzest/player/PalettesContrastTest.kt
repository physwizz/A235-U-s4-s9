package com.projectzest.player

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test

/** الـ 5 ثيمات الثابتة لازم تبقى مقروءة في الداكن والـ AMOLED والفاتح، وعلى زرار التشغيل الملوّن. */
class PalettesContrastTest {
    private val darkBg = 0xFF0A0C18.toInt()
    private val amoledBg = 0xFF000000.toInt()
    private val lightBg = 0xFFF3F5FC.toInt()
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** نفس قاعدة onFill في Screens.kt (أسود أو أبيض حسب الـ luminance). */
    private fun onFill(fill: Int) = if (relativeLuminance(fill) > .18) black else white

    @Test fun darkAccentIsReadableOnDarkAndAmoled() {
        PALETTES.forEachIndexed { i, p ->
            val c = p[2].toArgb()
            assertTrue("palette $i on dark", contrastRatio(c, darkBg) >= MIN_TEXT_CONTRAST)
            assertTrue("palette $i on amoled", contrastRatio(c, amoledBg) >= MIN_TEXT_CONTRAST)
        }
    }

    @Test fun lightAccentIsReadableOnLightBackground() {
        PALETTES.forEachIndexed { i, p ->
            assertTrue("palette $i on light", contrastRatio(p[3].toArgb(), lightBg) >= MIN_TEXT_CONTRAST)
        }
    }

    @Test fun playIconIsReadableOnEveryAccentFill() {
        PALETTES.forEachIndexed { i, p ->
            for (fill in listOf(p[2].toArgb(), p[3].toArgb())) {
                assertTrue("palette $i icon on fill", contrastRatio(onFill(fill), fill) >= MIN_UI_CONTRAST)
            }
        }
    }
}
