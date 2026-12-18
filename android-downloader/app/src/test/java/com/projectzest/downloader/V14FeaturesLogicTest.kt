package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V14FeaturesLogicTest {
    // ---- المجلد الأساسي ----
    @Test fun rootFolderFallsBackAndSanitizes() {
        assertEquals("ZestDownloads", RootFolderLogic.resolve(null))
        assertEquals("ZestDownloads", RootFolderLogic.resolve("   "))
        assertEquals("My Music", RootFolderLogic.resolve("  My Music "))
        assertEquals("a_b", RootFolderLogic.resolve("a/b"))      // مفيش مسارات متداخلة
        assertEquals("ZestDownloads", RootFolderLogic.resolve("..")) // مفيش حروف تنفع
    }

    // ---- الإشعارات ----
    @Test fun notifyModes() {
        assertTrue(NotifyLogic.perItem(NotifyMode.ALL))
        assertFalse(NotifyLogic.perItem(NotifyMode.SUMMARY))
        assertFalse(NotifyLogic.perItem(NotifyMode.OFF))
        assertTrue(NotifyLogic.summary(NotifyMode.ALL, 2, 0))
        assertTrue(NotifyLogic.summary(NotifyMode.SUMMARY, 1, 1))
        assertFalse(NotifyLogic.summary(NotifyMode.SUMMARY, 1, 0)) // واحدة بس
        assertFalse(NotifyLogic.summary(NotifyMode.OFF, 5, 5))
    }

    @Test fun notifyCyclesAndParses() {
        assertEquals(NotifyMode.SUMMARY, NotifyMode.ALL.next())
        assertEquals(NotifyMode.ALL, NotifyMode.OFF.next())
        assertEquals(NotifyMode.ALL, NotifyMode.fromPref(null))
        assertEquals(NotifyMode.OFF, NotifyMode.fromPref("OFF"))
    }

    // ---- CSV ----
    private fun item(title: String, uploader: String? = null, url: String = "https://x.com/v", at: Long = 0, size: Long = 0) = DownloadItem(
        id = "1", url = url, title = title, thumbnail = null, uploader = uploader, durationSec = 0,
        kind = Kind.AUDIO, quality = "mp3", status = Status.DONE, createdAt = at, sizeBytes = size,
    )

    @Test fun csvFieldEscaping() {
        assertEquals("plain", CsvLogic.field("plain"))
        assertEquals("\"a,b\"", CsvLogic.field("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvLogic.field("say \"hi\""))
        assertEquals("a b", CsvLogic.field("a\nb"))
        assertEquals("", CsvLogic.field(null))
    }

    @Test fun csvBlocksFormulaInjection() {
        assertEquals("'=HYPERLINK(1)", CsvLogic.field("=HYPERLINK(1)"))
        assertEquals("'@SUM", CsvLogic.field("@SUM"))
        assertEquals("'+1", CsvLogic.field("+1"))
    }

    @Test fun csvExportShape() {
        val out = CsvLogic.export(listOf(item("Song, Live", "Chan", at = 1_797_501_600_000L, size = 1234)))
        val lines = out.lines()
        assertEquals(CsvLogic.HEADER, lines[0])
        assertEquals("\"Song, Live\",Chan,https://x.com/v,audio,mp3,done,1234,2026-12-17 10:00", lines[1])
        assertEquals(2, lines.size)
        assertEquals(CsvLogic.HEADER, CsvLogic.export(emptyList()))
    }
}
