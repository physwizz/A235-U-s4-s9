package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V30FeaturesLogicTest {
    private fun item(id: String, status: Status, created: Long, fav: Boolean = false) =
        DownloadItem(id, "https://e/$id", id, null, null, 60, Kind.AUDIO, "mp3", status = status, createdAt = created, favorite = fav)

    @Test fun stabilityArgs() {
        assertTrue(StabilityLogic.args(false, false, true, "").isEmpty())
        assertEquals(listOf(listOf("--abort-on-unavailable-fragments")), StabilityLogic.args(true, false, false, null))
        assertEquals(listOf(listOf("--sleep-subtitles", "3")), StabilityLogic.args(false, true, true, ""))
        assertTrue(StabilityLogic.args(false, true, false, "").isEmpty())      // من غير ترجمة مفيش تهدئة
        assertEquals(listOf(listOf("--buffer-size", "256K")), StabilityLogic.args(false, false, false, "256K"))
        assertTrue(StabilityLogic.args(false, false, false, "bogus").isEmpty())
        assertEquals(3, StabilityLogic.args(true, true, true, "1M").size)
    }

    @Test fun bufferCycle() {
        assertEquals("64K", StabilityLogic.nextBuffer(""))
        assertEquals("", StabilityLogic.nextBuffer("1M"))
        assertEquals("", StabilityLogic.buffer("9G"))
    }

    @Test fun historyCapKeepsNewestFinished() {
        val items = (1..5).map { item("d$it", Status.DONE, it.toLong() * 1000) }
        // مفيش حد صالح غير 0/100/300/1000، فنختبر بالمنطق الداخلي عن طريق قايمة أكبر
        assertEquals(items, HistoryCapLogic.prune(items, 100))   // أقل من الحد: مفيش تغيير
        assertEquals(items, HistoryCapLogic.prune(items, 0))
        assertEquals(items, HistoryCapLogic.prune(items, 7))     // قيمة غريبة = مقفول
    }

    @Test fun historyCapTrimsAndProtects() {
        val finished = (1..150).map { item("d$it", Status.DONE, it.toLong() * 1000) }
        val fav = item("fav", Status.DONE, 1L, fav = true)       // أقدم واحد بس مثبّت
        val running = item("run", Status.DOWNLOADING, 2L)
        val paused = item("pau", Status.PAUSED, 3L)
        val all = listOf(running, fav, paused) + finished
        val out = HistoryCapLogic.prune(all, 100)
        assertEquals(100, out.count { it.status == Status.DONE && !it.favorite })
        assertTrue(out.any { it.id == "fav" } && out.any { it.id == "run" } && out.any { it.id == "pau" })
        assertTrue(out.any { it.id == "d150" })                  // الأحدث فضل
        assertTrue(out.none { it.id == "d1" })                   // الأقدم اتشال
        assertEquals(all.filter { it in out }, out)              // الترتيب محفوظ
    }

    @Test fun historyCapSteps() {
        assertEquals(100, HistoryCapLogic.next(0))
        assertEquals(0, HistoryCapLogic.next(1000))
        assertEquals(0, HistoryCapLogic.clamp(50))
    }
}
