package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V24FeaturesLogicTest {
    private fun item(id: String, duration: Int) =
        DownloadItem(id, "https://e/$id", id, null, null, duration, Kind.VIDEO, "720")

    @Test fun sortByLongest() {
        val l = listOf(item("a", 60), item("b", 3600), item("c", 0), item("d", 600))
        assertEquals(listOf("b", "d", "a", "c"), SortLogic.sort(l, DlSort.LONGEST).map { it.id })
    }

    @Test fun pickSizeWarning() {
        assertTrue(PickSizeLogic.warn(500, 100))
        assertFalse(PickSizeLogic.warn(100, 500))
        assertFalse(PickSizeLogic.warn(100, 100))
        assertFalse(PickSizeLogic.warn(0, 100))    // مفيش تقدير
        assertFalse(PickSizeLogic.warn(500, 0))    // المساحة مجهولة
    }

    @Test fun startTab() {
        assertEquals(1, StartTabLogic.next(0))
        assertEquals(2, StartTabLogic.next(1))
        assertEquals(0, StartTabLogic.next(2))
        assertEquals(0, StartTabLogic.clamp(3)) // الإعدادات مش شاشة بداية
        assertEquals(1, StartTabLogic.next(3))
    }
}
