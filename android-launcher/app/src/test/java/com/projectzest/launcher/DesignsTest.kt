package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignsTest {
    /** تصميم تجريبي بس للاختبارات (مش جزء من DESIGNS). */
    private val sample = d("sample", "تجربة", "Sample", 0xFF06141E, 0xFF0C4A6E, 0xFF38BDF8, 0xFFE6F5FD, 0xFF7FA3B8)

    @Test fun onlyTheOneUiDesignExistsForNow() {
        assertEquals(listOf("oneui"), DESIGNS.map { it.id })
        assertEquals(null, designById("paper"))
        assertEquals(null, designById(""))
        assertEquals(null, designById(null))
    }

    @Test fun oneUiUsesTheDeviceWallpaperWithoutDimAndFourColumns() {
        val o = designById("oneui")!!
        assertEquals(LAYOUT_ONEUI, o.layout)
        assertTrue(o.wallpaper)
        assertEquals(0, o.dim)
        assertEquals(4, o.columns)
        assertEquals(1, o.iconShape)
        assertEquals(GLASS_CLASSIC, o.glass)
        assertEquals(SCENE_NONE, o.scene)
        assertEquals(FX_NONE, o.fx)
    }

    @Test fun oneUiTextIsReadable() {
        val p = designById("oneui")!!.palette
        assertTrue(contrastRatio(p.onBg, p.bg) >= 4.5f)
        assertTrue(contrastRatio(p.onVariant, p.bg) >= 4.5f)
    }

    @Test fun designBuilderKeepsEveryOption() {
        val x = d("x", "س", "X", 1, 2, 3, 4, 5, light = true, shape = 2, level = 70, sky = true,
            layout = LAYOUT_ORBIT, scene = SCENE_AURORA, fx = FX_DEPTH, glass = GLASS_LIQUID)
        assertEquals("x", x.id); assertEquals(2, x.iconShape); assertEquals(70, x.level)
        assertEquals(LAYOUT_ORBIT, x.layout); assertEquals(SCENE_AURORA, x.scene)
        assertEquals(FX_DEPTH, x.fx); assertEquals(GLASS_LIQUID, x.glass)
        assertEquals(false, x.wallpaper); assertEquals(-1, x.dim); assertEquals(0, x.columns)
        assertTrue(x.light); assertTrue(x.sky)
    }

    @Test fun textIsReadableOnTheSampleDesign() {
        val p = sample.palette
        assertTrue(contrastRatio(p.onBg, p.bg) >= 4.5f)
        assertTrue(contrastRatio(p.onVariant, p.bg) >= 4.5f)
        val look = Look(p, sample.accentColor)
        assertTrue(contrastRatio(look.heroColor(), look.heroInk()) >= 4.5f)
    }

    @Test fun frostedIsOffUnlessADesignTurnsItOn() {
        assertEquals(false, Look(sample.palette, sample.accentColor).frosted)
        assertEquals(true, Look(sample.palette, sample.accentColor, frosted = true).frosted)
    }
}

class HomeLayoutsTest {
    @Test fun orbitStartsAtTopAndStaysOnRadius() {
        val pts = orbitPoints(4, 100f)
        assertEquals(4, pts.size)
        assertEquals(0f, pts[0].first, 0.01f); assertEquals(-100f, pts[0].second, 0.01f)
        assertEquals(100f, pts[1].first, 0.01f); assertEquals(0f, pts[1].second, 0.01f)
        orbitPoints(7, 50f).forEach { (x, y) -> assertEquals(50f, kotlin.math.sqrt(x * x + y * y), 0.01f) }
    }

    @Test fun orbitWithNoItemsIsEmpty() = assertEquals(0, orbitPoints(0, 100f).size)

    @Test fun hourMinuteFormats() {
        val c = java.util.Calendar.getInstance().apply { set(2026, 0, 1, 15, 7, 0) }
        assertEquals("15" to "07", hourMinute(c.timeInMillis, true))
        assertEquals("03" to "07", hourMinute(c.timeInMillis, false))
    }

    @Test fun scenePhaseWraps() {
        assertEquals(0f, scenePhase(0L), 0.0001f)
        assertEquals(0f, scenePhase(60_000L), 0.0001f)
        assertTrue(scenePhase(30_000L) > 3f)
    }

    @Test fun blurAmountGrowsWithDragAndIsCapped() {
        assertEquals(0f, fxBlurAmount(FX_PULL, 0f, 0f, false, 320f, 18f), 0.001f)
        assertEquals(9f, fxBlurAmount(FX_PULL, 0f, -160f, false, 320f, 18f), 0.001f)
        assertEquals(18f, fxBlurAmount(FX_PULL, 0f, 999f, false, 320f, 18f), 0.001f)
        assertEquals(14.4f, fxBlurAmount(FX_MOTION, 999f, 0f, false, 320f, 18f), 0.001f)
        assertEquals(10.8f, fxBlurAmount(FX_DEPTH, 0f, 0f, true, 320f, 18f), 0.001f)
        assertEquals(0f, fxBlurAmount(FX_EDGE, 100f, 100f, true, 320f, 18f), 0.001f)
    }
}

class OneUiDrawerTest {
    @Test fun rowsFitTheHeightAndNeverDropBelowOne() {
        assertEquals(1, oneUiRows(0f))
        assertEquals(1, oneUiRows(120f))
        assertEquals(5, oneUiRows(28f + 104f * 5))
        assertEquals(4, oneUiRows(28f + 104f * 5 - 1f))
    }

    @Test fun pageCountRoundsUpAndIsAtLeastOne() {
        assertEquals(1, oneUiPageCount(0, 20))
        assertEquals(1, oneUiPageCount(20, 20))
        assertEquals(2, oneUiPageCount(21, 20))
        assertEquals(4, oneUiPageCount(61, 20))
    }
}
