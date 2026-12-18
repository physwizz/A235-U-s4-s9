package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V10FeaturesLogicTest {
    private fun item(id: String, status: Status = Status.DONE, at: Long = 0, eta: Long = 0) = DownloadItem(
        id = id, url = "u$id", title = "t$id", thumbnail = null, uploader = null, durationSec = 0,
        kind = Kind.AUDIO, quality = "mp3", status = status, createdAt = at, etaSec = eta,
    )

    // ---- تلميحات الأخطاء ----
    @Test fun hintsForCommonErrors() {
        assertEquals(ErrorHint.SIGN_IN, ErrorHintLogic.of("Sign in to confirm you’re not a bot"))
        assertEquals(ErrorHint.SIGN_IN, ErrorHintLogic.of("Sign in to confirm your age. This video may be inappropriate"))
        assertEquals(ErrorHint.GEO, ErrorHintLogic.of("The uploader has not made this video available in your country"))
        assertEquals(ErrorHint.RATE_LIMIT, ErrorHintLogic.of("HTTP Error 429: Too Many Requests"))
        assertEquals(ErrorHint.UNAVAILABLE, ErrorHintLogic.of("Video unavailable"))
        assertEquals(ErrorHint.STORAGE, ErrorHintLogic.of("[Errno 28] No space left on device"))
        assertEquals(ErrorHint.NETWORK, ErrorHintLogic.of("Unable to download webpage: <urlopen error timed out>"))
        assertEquals(ErrorHint.OUTDATED, ErrorHintLogic.of("Unable to extract uploader id"))
        assertEquals(ErrorHint.INTERRUPTED, ErrorHintLogic.of(ResumeLogic.MARK))
    }

    @Test fun privateWinsOverSignIn() {
        assertEquals(ErrorHint.PRIVATE, ErrorHintLogic.of("Private video. Sign in if you've been granted access to this video"))
    }

    @Test fun noHintForUnknownOrEmpty() {
        assertNull(ErrorHintLogic.of(null))
        assertNull(ErrorHintLogic.of("   "))
        assertNull(ErrorHintLogic.of("something strange happened"))
    }

    // ---- نافذة التحميل ----
    @Test fun offAllowsEveryHour() {
        assertTrue((0..23).all { DlWindow.OFF.allows(it) })
    }

    @Test fun nightWindowIsMidnightToSix() {
        assertTrue(DlWindow.NIGHT.allows(0))
        assertTrue(DlWindow.NIGHT.allows(5))
        assertFalse(DlWindow.NIGHT.allows(6))
        assertFalse(DlWindow.NIGHT.allows(23))
    }

    @Test fun lateWindowWrapsPastMidnight() {
        assertTrue(DlWindow.LATE.allows(23))
        assertTrue(DlWindow.LATE.allows(0))
        assertTrue(DlWindow.LATE.allows(6))
        assertFalse(DlWindow.LATE.allows(7))
        assertFalse(DlWindow.LATE.allows(12))
    }

    @Test fun windowCyclesAndParses() {
        assertEquals(DlWindow.NIGHT, DlWindow.OFF.next())
        assertEquals(DlWindow.OFF, DlWindow.LATE.next())
        assertEquals(DlWindow.OFF, DlWindow.fromPref(null))
        assertEquals(DlWindow.LATE, DlWindow.fromPref("LATE"))
        assertEquals("23:00–07:00", DlWindow.LATE.label())
    }

    @Test fun outOfRangeHourIsClamped() {
        assertTrue(DlWindow.LATE.allows(99))   // 23
        assertTrue(DlWindow.NIGHT.allows(-5))  // 0
    }

    // ---- تنضيف السجل ----
    private val day = 86_400_000L

    @Test fun retentionOffKeepsEverything() {
        val l = listOf(item("1", at = 1), item("2", at = 2))
        assertEquals(l, RetentionLogic.prune(l, 0, 100 * day))
    }

    @Test fun retentionDropsOldFinishedOnly() {
        val now = 100 * day
        val l = listOf(
            item("old-done", Status.DONE, at = now - 40 * day),
            item("old-failed", Status.FAILED, at = now - 40 * day),
            item("old-canceled", Status.CANCELED, at = now - 40 * day),
            item("old-paused", Status.PAUSED, at = now - 40 * day),
            item("old-active", Status.DOWNLOADING, at = now - 40 * day),
            item("recent-done", Status.DONE, at = now - 5 * day),
            item("no-date", Status.DONE, at = 0),
        )
        assertEquals(listOf("old-paused", "old-active", "recent-done", "no-date"), RetentionLogic.prune(l, 30, now).map { it.id })
    }

    @Test fun retentionStepsCycleAndClamp() {
        assertEquals(listOf(7, 30, 90, 0), listOf(0, 7, 30, 90).map { RetentionLogic.next(it) })
        assertEquals(0, RetentionLogic.clamp(15))
        assertEquals(30, RetentionLogic.clamp(30))
    }

    // ---- الوقت المتبقي للطابور ----
    @Test fun queueEtaNeedsAtLeastTwoLiveDownloads() {
        assertNull(QueueEtaLogic.of(emptyList()))
        assertNull(QueueEtaLogic.of(listOf(item("1", Status.DOWNLOADING, eta = 30))))
        assertNull(QueueEtaLogic.of(listOf(item("1", Status.DOWNLOADING, eta = 30), item("2", Status.DOWNLOADING, eta = 0))))
    }

    @Test fun queueEtaUsesLongestAndSkipsOthers() {
        val l = listOf(
            item("1", Status.DOWNLOADING, eta = 30),
            item("2", Status.DOWNLOADING, eta = 90),
            item("3", Status.QUEUED, eta = 500),
            item("4", Status.DONE, eta = 500),
        )
        assertEquals(QueueEta(2, 90), QueueEtaLogic.of(l))
    }

    // ---- تقديم في الطابور ----
    @Test fun promoteMovesToFront() {
        assertEquals(listOf("c", "a", "b"), QueueLogic.promote(listOf("a", "b", "c"), "c"))
        assertEquals(listOf("a", "b", "c"), QueueLogic.promote(listOf("a", "b", "c"), "a"))
    }

    @Test fun promoteIgnoresUnknownId() {
        assertEquals(listOf("a", "b"), QueueLogic.promote(listOf("a", "b"), "zzz"))
        assertEquals(emptyList<String>(), QueueLogic.promote(emptyList(), "a"))
    }
}
