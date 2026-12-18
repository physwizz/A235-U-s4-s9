package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {
    @Test fun searchMatchesAnyFieldIgnoringCase() {
        assertTrue(matches("", "x"))
        assertTrue(matches("  nova", "Midnight Drive", "Nova Echo"))
        assertFalse(matches("zzz", "Midnight Drive", "Nova Echo"))
    }

    @Test fun idsRoundTrip() {
        assertEquals(listOf(1L, 22L, 333L), decodeIds(encodeIds(listOf(1L, 22L, 333L))))
        assertEquals(emptyList<Long>(), decodeIds(null))
        assertEquals(emptyList<Long>(), decodeIds(""))
        assertEquals(listOf(5L, 7L), decodeIds("5, x ,7"))
    }

    @Test fun resumeMetaRoundTrip() {
        val m = ResumeMeta(index = 12, positionMs = 83_000, shuffle = true, repeat = 2)
        assertEquals(m, decodeMeta(encodeMeta(m)))
        assertEquals(ResumeMeta(0, 0, false, 0), decodeMeta(encodeMeta(ResumeMeta(0, 0, false, 0))))
    }

    @Test fun resumeMetaRejectsGarbage() {
        assertNull(decodeMeta(null))
        assertNull(decodeMeta(""))
        assertNull(decodeMeta("1;2;3"))
        assertNull(decodeMeta("a;2;1;0"))
        assertNull(decodeMeta("1;b;1;0"))
        assertEquals(0L, decodeMeta("1;-50;0;0")?.positionMs)
    }

    @Test fun remapIndexSkipsDeletedTracks() {
        val ids = listOf(10L, 20L, 30L, 40L)
        assertEquals(2, remapIndex(ids, 3, setOf(10L, 30L, 40L)))   // 20 اتمسحت فـ 40 بقت رقم 2
        assertEquals(0, remapIndex(ids, 0, setOf(10L, 20L, 30L, 40L)))
        assertNull(remapIndex(ids, 1, setOf(10L, 30L, 40L)))         // الحالية نفسها اتمسحت
        assertNull(remapIndex(ids, 9, setOf(10L)))                   // index بره الحدود
    }

    @Test fun errorSkipStopsWhenWholeQueueFailed() {
        assertTrue(shouldSkipAfterError(1, 5))
        assertTrue(shouldSkipAfterError(4, 5))
        assertFalse(shouldSkipAfterError(5, 5))   // جرّبنا الطابور كله
        assertFalse(shouldSkipAfterError(1, 1))   // أغنية واحدة بايظة: نقف
        assertFalse(shouldSkipAfterError(1, 0))
    }

    @Test fun folderHelpers() {
        assertEquals("/storage/emulated/0/Music/Rock", folderOf("/storage/emulated/0/Music/Rock/a.mp3"))
        assertEquals("", folderOf("a.mp3"))
        assertEquals("", folderOf(null))
        assertEquals("Rock", folderName("/storage/emulated/0/Music/Rock"))
        assertEquals("/", folderName(""))
    }

    @Test fun renameKeyKeepsOrderAndRejectsBadNames() {
        val m = linkedMapOf("a" to 1, "b" to 2, "c" to 3)
        assertEquals(listOf("a", "x", "c"), renameKey(m, "b", "x")!!.keys.toList())
        assertEquals(2, renameKey(m, "b", "x")!!["x"])
        assertEquals(m, renameKey(m, "b", "b"))
        assertNull(renameKey(m, "b", "c"))      // الاسم موجود
        assertNull(renameKey(m, "b", "  "))     // فاضي
        assertNull(renameKey(m, "zzz", "x"))    // القديم مش موجود
    }

    @Test fun topIdsOrdersByCountThenId() {
        val counts = mapOf(5L to 3, 2L to 3, 9L to 10, 1L to 0, 7L to 1)
        assertEquals(listOf(9L, 2L, 5L, 7L), topIds(counts, 10))
        assertEquals(listOf(9L, 2L), topIds(counts, 2))
        assertEquals(emptyList<Long>(), topIds(emptyMap(), 5))
    }

    @Test fun eqLevelsRoundTrip() {
        assertEquals(listOf(0, -300, 1500), decodeLevels(encodeLevels(listOf(0, -300, 1500))))
        assertEquals(emptyList<Int>(), decodeLevels(null))
        assertEquals(listOf(1, 2), decodeLevels("1,x,2"))
    }

    @Test fun labels() {
        assertEquals("1.0x", speedLabel(1f))
        assertEquals("1.25x", speedLabel(1.25f))
        assertEquals("0.75x", speedLabel(0.75f))
        assertEquals("1.5x", speedLabel(1.5f))
        assertEquals("2.0x", speedLabel(2f))
        assertEquals("60 Hz", hzLabel(60))
        assertEquals("3.6 kHz", hzLabel(3600))
        assertEquals("14 kHz", hzLabel(14000))
        assertEquals("+3.5 dB", dbLabel(350))
        assertEquals("-15.0 dB", dbLabel(-1500))
        assertEquals("0.0 dB", dbLabel(0))
    }
}
