package com.projectzest.files

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** Contrast checks (WCAG ratios) for the colours the design kit adds on top of every theme. */
class DesignKitTest {
    private fun lin(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    private fun lum(c: Long) = 0.2126 * lin(((c shr 16) and 255).toInt()) + 0.7152 * lin(((c shr 8) and 255).toInt()) + 0.0722 * lin((c and 255).toInt())
    private fun ratio(a: Long, b: Long): Double {
        val x = lum(a)
        val y = lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
    private fun argb(c: Color): Long = c.toArgb().toLong() and 0xFFFFFFFFL

    private val white = 0xFFFFFFFFL
    private val lightSurfaces = listOf(0xFFF6F1E7L, 0xFFFFFFFFL, 0xFFFAFBFEL, 0xFFF0E9DAL)
    private val darkSurfaces = listOf(0xFF1B1813L, 0xFF0B0F14L, 0xFF000000L, 0xFF11131FL)

    @Test fun accentKeysAreUnique() {
        assertEquals(Accent.all.size, Accent.all.map { it.key }.toSet().size)
    }

    @Test fun accentTextIsReadable() {
        for (a in Accent.all) {
            assertTrue("${a.key} light primary / white", ratio(a.light, white) >= 4.5)
            assertTrue("${a.key} light container", ratio(a.lightOnContainer, a.lightContainer) >= 7.0)
            assertTrue("${a.key} dark primary / its text", ratio(a.dark, a.darkOnPrimary) >= 4.5)
            assertTrue("${a.key} dark container", ratio(a.darkOnContainer, a.darkContainer) >= 4.5)
        }
    }

    @Test fun fileKindColoursShowOnEverySurface() {
        for (k in FileKind.values().filter { it != FileKind.DIR && it != FileKind.OTHER }) {
            for (bg in lightSurfaces) assertTrue("$k light on ${bg.toString(16)}", ratio(argb(kindColor(k, false, Color.Black)), bg) >= 3.0)
            for (bg in darkSurfaces) assertTrue("$k dark on ${bg.toString(16)}", ratio(argb(kindColor(k, true, Color.White)), bg) >= 3.0)
        }
    }

    @Test fun dangerColourIsTheSameInEveryTheme() {
        val l = Semantic.apply(lightColorScheme(), false)
        assertTrue(ratio(argb(l.onError), argb(l.error)) >= 4.5)
        assertTrue(ratio(argb(l.onErrorContainer), argb(l.errorContainer)) >= 7.0)
        val d = Semantic.apply(lightColorScheme(), true)
        assertTrue(ratio(argb(d.onError), argb(d.error)) >= 4.5)
        assertTrue(ratio(argb(d.onErrorContainer), argb(d.errorContainer)) >= 4.5)
        for (bg in lightSurfaces) assertTrue(ratio(argb(Semantic.danger(false)), bg) >= 4.5)
        for (bg in darkSurfaces) assertTrue(ratio(argb(Semantic.danger(true)), bg) >= 4.5)
    }
}
