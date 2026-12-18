package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class V23FeaturesLogicTest {
    private fun done(created: Long, status: Status = Status.DONE) =
        DownloadItem("i$created", "https://e/$created", "t", null, null, 0, Kind.AUDIO, "mp3", status = status, createdAt = created)

    @Test fun quietHours() {
        assertFalse(QuietLogic.suppress(DlWindow.OFF, 3))
        assertTrue(QuietLogic.suppress(DlWindow.LATE, 23))
        assertTrue(QuietLogic.suppress(DlWindow.LATE, 2))
        assertFalse(QuietLogic.suppress(DlWindow.LATE, 12))
        assertTrue(QuietLogic.suppress(DlWindow.NIGHT, 0))
        assertFalse(QuietLogic.suppress(DlWindow.NIGHT, 6))
    }

    @Test fun monthFolder() {
        val t = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 15, 12, 0) }.timeInMillis
        assertEquals("2026-12", FolderLogic.withMonth(null, true, t))
        assertEquals("Chan/2026-12", FolderLogic.withMonth("Chan", true, t))
        assertEquals("Chan", FolderLogic.withMonth("Chan", false, t))
        assertEquals(null, FolderLogic.withMonth(null, true, 0L)) // تاريخ مجهول
    }

    @Test fun lastSevenDays() {
        val day = 86_400_000L
        val now = 100 * day + 12 * 3_600_000L // منتصف النهار
        val items = listOf(
            done(now), done(now - 1_000), done(now - day), done(now - 6 * day),
            done(now - 7 * day),                 // برّه النافذة
            done(now - day, Status.FAILED),      // مش خلصان
            done(0L),                            // تاريخ مجهول
        )
        assertEquals(listOf(1, 0, 0, 0, 0, 1, 2), WeeklyLogic.lastSevenDays(items, now, 0L))
        // قايمة فاضية = سبعة أيام أصفار
        assertEquals(List(7) { 0 }, WeeklyLogic.lastSevenDays(emptyList(), now, 0L))
    }

    @Test fun pickFirst() {
        val urls = listOf("a", "b", "c", "d")
        assertEquals(setOf("a", "b"), PickFirstLogic.first(urls, 2))
        assertEquals(urls.toSet(), PickFirstLogic.first(urls, 50))
        assertTrue(PickFirstLogic.first(urls, -1).isEmpty())
    }
}
