package com.projectzest.downloader

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiPolishLogicTest {
    // ---------- فك الصور على قد الحجم المطلوب ----------
    @Test fun sampleStaysOneWhenImageIsNotMuchBiggerThanTarget() {
        assertEquals(1, ImageCache.sampleFor(480, 480))
        assertEquals(1, ImageCache.sampleFor(700, 480))
    }

    @Test fun sampleHalvesWhileImageStaysAtLeastTarget() {
        assertEquals(2, ImageCache.sampleFor(1280, 480))
        assertEquals(4, ImageCache.sampleFor(1920, 400))
    }

    @Test fun squareCoverKeepsFullResolutionForBigTarget() {
        // غلاف 1:1 في المشغّل (عرض الشاشة ~1080px): مفيش تصغير زيادة
        assertEquals(1, ImageCache.sampleFor(1280, 1080))
    }

    @Test fun sampleNeverGoesBelowTarget() {
        for (w in listOf(320, 640, 1280, 2560)) for (t in listOf(96, 288, 480, 1080)) {
            val n = ImageCache.sampleFor(w, t)
            assertTrue("w=$w t=$t n=$n", n == 1 || w / n >= t)
        }
    }

    // ---------- تنسيق الأرقام ----------
    @Test fun numbersFollowDeviceLocale() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("1,234", zestNum(1234))
            assertEquals("7", zestNum(7))
        } finally {
            Locale.setDefault(old)
        }
    }
}
