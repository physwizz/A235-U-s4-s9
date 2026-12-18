package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V21FeaturesLogicTest {
    private val day = 86_400_000L
    private fun item(id: String, created: Long, kind: Kind = Kind.AUDIO, size: Long = 100, uploader: String? = null,
                     status: Status = Status.DONE, fav: Boolean = false, saved: String? = "content://x/$id") =
        DownloadItem(id, "https://e/$id", id, null, uploader, 0, kind, "mp3", status = status, createdAt = created, sizeBytes = size, favorite = fav, savedUri = saved)

    @Test fun aria2OnlyForRemoteNonLive() {
        assertTrue(Aria2Logic.args(false, true, false, false, 4).isEmpty())
        assertTrue(Aria2Logic.args(true, false, false, false, 4).isEmpty()) // المكتبة مجهّزتش
        assertTrue(Aria2Logic.args(true, true, true, false, 4).isEmpty())   // ملف محلي
        assertTrue(Aria2Logic.args(true, true, false, true, 4).isEmpty())   // بث مباشر
        val a = Aria2Logic.args(true, true, false, false, 8)
        assertEquals(listOf("--downloader", "libaria2c.so"), a[0])
        assertEquals("aria2c:-x 8 -s 8 -k 1M --summary-interval=1", a[1][1])
        // رقم غريب بيرجع للافتراضي (4)
        assertEquals("aria2c:-x 4 -s 4 -k 1M --summary-interval=1", Aria2Logic.args(true, true, false, false, 7)[1][1])
    }

    @Test fun fileCleanSteps() {
        assertEquals(30, FileCleanLogic.next(0))
        assertEquals(0, FileCleanLogic.next(90))
        assertEquals(0, FileCleanLogic.clamp(45))
    }

    @Test fun fileCleanPicksOldDoneUnpinned() {
        val now = 1_000 * day
        val items = listOf(
            item("old", now - 40 * day),
            item("new", now - 5 * day),
            item("pinned", now - 80 * day, fav = true),
            item("failed", now - 80 * day, status = Status.FAILED),
            item("nofile", now - 80 * day, saved = null),
            item("nodate", 0L),
        )
        assertEquals(listOf("old"), FileCleanLogic.candidates(items, 30, now).map { it.id })
        assertTrue(FileCleanLogic.candidates(items, 0, now).isEmpty())
        assertEquals(100L, FileCleanLogic.totalBytes(FileCleanLogic.candidates(items, 30, now)))
    }

    @Test fun storageSummary() {
        val items = listOf(
            item("a", 1, Kind.AUDIO, 100, "Ch1"),
            item("b", 1, Kind.VIDEO, 900, "Ch1"),
            item("c", 1, Kind.VIDEO, 500, "Ch2"),
            item("d", 1, Kind.VIDEO, 0, "Ch3"),                       // حجم مجهول
            item("e", 1, Kind.AUDIO, 50, null),                       // من غير قناة
            item("f", 1, Kind.VIDEO, 700, "Ch4", status = Status.FAILED),
        )
        val s = StorageLogic.summarize(items)
        assertEquals(150L, s.audioBytes)
        assertEquals(1400L, s.videoBytes)
        assertEquals(4, s.files)
        assertEquals(listOf("Ch1" to 1000L, "Ch2" to 500L), s.channels)
        assertEquals(1, StorageLogic.summarize(items, 1).channels.size)
        assertEquals(0f, StorageLogic.fraction(5, 0), 0f)
        assertEquals(1f, StorageLogic.fraction(9, 3), 0f)
    }
}
