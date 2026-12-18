package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class MoreIdeasLogicTest {
    @Test fun chapterSectionsMergeAdjacent() {
        val ch = listOf(ChapterPickLogic.Chapter("a", 0.0, 60.0), ChapterPickLogic.Chapter("b", 60.0, 120.0), ChapterPickLogic.Chapter("c", 300.0, 360.0))
        assertEquals(listOf("*0.00-120.00", "*300.00-360.00"), ChapterPickLogic.sections(ch, setOf(0, 1, 2)))
        assertEquals(listOf("*300.00-360.00"), ChapterPickLogic.sections(ch, setOf(2, 9)))
        assertTrue(ChapterPickLogic.sections(ch, emptySet()).isEmpty())
        assertEquals(120.0, ChapterPickLogic.totalSec(ch, setOf(0, 2)), 0.001)
        assertEquals(listOf("--download-sections", "*1.00-2.00"), ChapterPickLogic.args(listOf("*1.00-2.00")))
    }

    @Test fun speedQuality() {
        assertEquals(1080, SpeedQualityLogic.suggest(5_000_000, 600)) // 40Mbps
        assertEquals(360, SpeedQualityLogic.suggest(20_000, 3600)) // نت بطيء جدًا
        assertEquals(720, SpeedQualityLogic.suggest(0, 100)) // مفيش قياس
        assertEquals(0, SpeedQualityLogic.speed(1000, 100)); assertEquals(2000, SpeedQualityLogic.speed(1000, 500))
        assertTrue(SpeedQualityLogic.suggest(300_000, 1800) in SpeedQualityLogic.HEIGHTS)
    }

    @Test fun tags() {
        var t = TagsLogic.add(emptySet(), "  #Study, ")
        assertEquals(setOf("study"), t)
        for (i in 1..20) t = TagsLogic.add(t, "t$i")
        assertEquals(TagsLogic.MAX_TAGS, t.size)
        val items = mapOf("a" to setOf("x", "y"), "b" to setOf("x"), "c" to emptySet())
        assertEquals(listOf("a"), TagsLogic.filter(items, setOf("X", "y")))
        assertEquals(3, TagsLogic.filter(items, emptySet()).size)
        assertEquals("x" to 2, TagsLogic.counts(items)[0])
        assertEquals(items.filter { it.value.isNotEmpty() }, TagsLogic.parse(TagsLogic.serialize(items)))
    }

    @Test fun channelGroups() {
        val g = ChannelGroupLogic.groups(listOf(
            ChannelGroupLogic.Item("Foo", 10), ChannelGroupLogic.Item("foo ", 5), ChannelGroupLogic.Item("Bar", 1), ChannelGroupLogic.Item(null, 2), ChannelGroupLogic.Item("", 3),
        ))
        assertEquals(2, g[0].count); assertEquals(15L, g[0].sizeBytes) // Foo + foo بنفس الاسم
        assertEquals(2, g.first { it.channel == ChannelGroupLogic.UNKNOWN }.count)
    }

    @Test fun transcript() {
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello <c>world</c>\n\n00:00:03.000 --> 00:00:05.000\nHello world\n\n01:02:03.500 --> 01:02:05.000 align:start\nمرحبا بالعالم\n"
        val cues = TranscriptLogic.parse(vtt)
        assertEquals(2, cues.size) // المكرر اتشال
        assertEquals(1.0, cues[0].startSec, 0.001); assertEquals(3723.5, cues[1].startSec, 0.001)
        assertEquals(listOf(3723.5), TranscriptLogic.search(cues, "مرحبا").map { it.startSec })
        assertTrue(TranscriptLogic.search(cues, "  ").isEmpty()); assertTrue(TranscriptLogic.search(cues, "zzz").isEmpty())
        assertEquals("1:02:03", TranscriptLogic.stamp(3723.5)); assertEquals("0:05", TranscriptLogic.stamp(5.2))
        assertTrue(TranscriptLogic.parse("garbage").isEmpty())
    }

    @Test fun localShareIsTokenGated() {
        val tk = LocalShareLogic.token()
        assertEquals(24, tk.length); assertFalse(tk == LocalShareLogic.token())
        assertEquals("http://192.168.1.5:23456/$tk", LocalShareLogic.url("192.168.1.5", 23456, tk))
        assertNull(LocalShareLogic.url("evil.com", 23456, tk)); assertNull(LocalShareLogic.url("1.2.3.4", 80, tk)); assertNull(LocalShareLogic.url("1.2.3.4", 5000, "short"))
        assertTrue(LocalShareLogic.authorize("/$tk", tk)); assertTrue(LocalShareLogic.authorize("/$tk/?dl=1", tk))
        assertFalse(LocalShareLogic.authorize("/$tk/../etc/passwd", tk)); assertFalse(LocalShareLogic.authorize("/", tk)); assertFalse(LocalShareLogic.authorize("/x", "")); assertFalse(LocalShareLogic.authorize("/${tk}x", tk))
        assertTrue(LocalShareLogic.port(SecureRandom()) in LocalShareLogic.PORT_MIN until LocalShareLogic.PORT_MAX)
    }
}
