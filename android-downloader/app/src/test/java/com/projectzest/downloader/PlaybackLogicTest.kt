package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLogicTest {
    private fun item(id: String, kind: Kind = Kind.AUDIO, status: Status = Status.DONE, uri: String? = "content://m/$id") =
        DownloadItem(id = id, url = "https://x/$id", title = id, thumbnail = null, uploader = null, durationSec = 10,
            kind = kind, quality = "mp3", status = status, savedUri = uri)

    @Test fun playableNeedsDoneAndUri() {
        assertTrue(PlaybackLogic.playable(item("a")))
        assertFalse(PlaybackLogic.playable(item("a", status = Status.DOWNLOADING)))
        assertFalse(PlaybackLogic.playable(item("a", uri = null)))
        assertFalse(PlaybackLogic.playable(item("a", uri = "  ")))
    }

    @Test fun audioQueueKeepsOrderAndSkipsOthers() {
        val shown = listOf(item("a"), item("v", Kind.VIDEO), item("b", status = Status.FAILED), item("c"), item("d"))
        val (q, start) = PlaybackLogic.queue(shown, "c")!!
        assertEquals(listOf("a", "c", "d"), q.map { it.id })
        assertEquals(1, start)
    }

    @Test fun videoPlaysAlone() {
        val shown = listOf(item("a"), item("v", Kind.VIDEO), item("c"))
        val (q, start) = PlaybackLogic.queue(shown, "v")!!
        assertEquals(listOf("v"), q.map { it.id })
        assertEquals(0, start)
    }

    @Test fun queueNullWhenNotPlayableOrMissing() {
        assertNull(PlaybackLogic.queue(listOf(item("a", status = Status.QUEUED)), "a"))
        assertNull(PlaybackLogic.queue(listOf(item("a")), "zzz"))
        assertNotNull(PlaybackLogic.queue(listOf(item("a")), "a"))
    }

    @Test fun speedCyclesAndLabels() {
        assertEquals(1.25f, PlaybackLogic.nextSpeed(1f), 0f)
        assertEquals(2f, PlaybackLogic.nextSpeed(1.5f), 0f)
        assertEquals(0.75f, PlaybackLogic.nextSpeed(2f), 0f)
        assertEquals(1f, PlaybackLogic.nextSpeed(0.75f), 0f)
        assertEquals(1f, PlaybackLogic.nextSpeed(3f), 0f) // قيمة غريبة ترجع لأول الدورة
        assertEquals("1x", PlaybackLogic.speedLabel(1f))
        assertEquals("1.5x", PlaybackLogic.speedLabel(1.5f))
        assertEquals("0.75x", PlaybackLogic.speedLabel(0.75f))
    }

    @Test fun clockAndFraction() {
        assertEquals("0:00", PlaybackLogic.clock(-5))
        assertEquals("1:05", PlaybackLogic.clock(65_000))
        assertEquals("1:01:01", PlaybackLogic.clock(3_661_000))
        assertEquals(0f, PlaybackLogic.fraction(500, 0), 0f)
        assertEquals(0.5f, PlaybackLogic.fraction(500, 1000), 0f)
        assertEquals(1f, PlaybackLogic.fraction(2000, 1000), 0f)
    }
}
