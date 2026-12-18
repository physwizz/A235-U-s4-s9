package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V22FeaturesLogicTest {
    private fun item(id: String, url: String = "https://e/$id", created: Long = 1, kind: Kind = Kind.AUDIO, quality: String = "mp3",
                     size: Long = 100, status: Status = Status.DONE, fav: Boolean = false, saved: String? = "content://x/$id", section: String? = null) =
        DownloadItem(id, url, id, null, null, 0, kind, quality, status = status, createdAt = created, sizeBytes = size, favorite = fav, savedUri = saved, section = section)

    @Test fun quota() {
        assertEquals(5, QuotaLogic.next(0))
        assertEquals(0, QuotaLogic.next(20))
        assertEquals(0, QuotaLogic.clamp(7))
        val gb = 1024L * 1024L * 1024L
        assertFalse(QuotaLogic.exceeded(100 * gb, 0)) // مقفول
        assertFalse(QuotaLogic.exceeded(5 * gb - 1, 5))
        assertTrue(QuotaLogic.exceeded(5 * gb, 5))
        assertEquals(300L, QuotaLogic.used(listOf(item("a", size = 100), item("b", size = 200), item("c", size = 999, status = Status.FAILED))))
    }

    @Test fun kindFilter() {
        assertEquals(1, KindFilterLogic.next(0)); assertEquals(0, KindFilterLogic.next(2))
        assertTrue(KindFilterLogic.matches(Kind.VIDEO, 0))
        assertTrue(KindFilterLogic.matches(Kind.AUDIO, 1)); assertFalse(KindFilterLogic.matches(Kind.VIDEO, 1))
        assertTrue(KindFilterLogic.matches(Kind.VIDEO, 2)); assertFalse(KindFilterLogic.matches(Kind.AUDIO, 2))
    }

    @Test fun usage() {
        assertEquals(10L to 0L, UsageLogic.add(0, 0, 10, false))
        assertEquals(0L to 10L, UsageLogic.add(0, 0, 10, true))
        assertEquals(5L to 7L, UsageLogic.add(5, 7, 0, true))
        assertEquals(5L to 7L, UsageLogic.add(5, 7, -3, false))
    }

    @Test fun duplicates() {
        val yt = "https://www.youtube.com/watch?v=abcdefghijk"
        val items = listOf(
            item("old", yt, created = 1),
            item("new", "https://youtu.be/abcdefghijk?si=zzz", created = 5),
            item("pinnedOld", yt, created = 2, fav = true),
            item("video", yt, created = 3, kind = Kind.VIDEO, quality = "720"), // نوع تاني = مش مكرّر
            item("clip", yt, created = 4, section = "0:10-0:20"),              // قص = مش مكرّر
            item("failed", yt, created = 9, status = Status.FAILED),
        )
        assertEquals(listOf("old"), DuplicateCleanLogic.extras(items).map { it.id })
        assertTrue(DuplicateCleanLogic.extras(listOf(item("solo"))).isEmpty())
    }

    @Test fun biggestFiles() {
        val items = listOf(item("a", size = 10), item("b", size = 30), item("c", size = 20), item("d", size = 99, saved = null), item("e", size = 0))
        assertEquals(listOf("b", "c", "a"), StorageLogic.biggest(items).map { it.id })
        assertEquals(listOf("b"), StorageLogic.biggest(items, 1).map { it.id })
    }
}
