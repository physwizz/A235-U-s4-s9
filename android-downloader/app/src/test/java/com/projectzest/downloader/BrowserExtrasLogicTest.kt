package com.projectzest.downloader

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserExtrasLogicTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test fun stripsTrackingParams() {
        assertEquals("https://a.com/p?id=5#f", HistoryClean.stripTracking("https://a.com/p?utm_source=x&id=5&fbclid=z#f"))
        assertEquals("https://a.com/p", HistoryClean.stripTracking("https://a.com/p?utm_x=1"))
        assertEquals("https://a.com/p?q=1", HistoryClean.stripTracking("https://a.com/p?q=1"))
        assertEquals("https://a.com/p", HistoryClean.stripTracking("https://a.com/p"))
    }

    @Test fun junkTitlesAndPages() {
        assertTrue(HistoryClean.isJunkTitle("Processing ..."))
        assertTrue(HistoryClean.isJunkTitle("Just a moment..."))
        assertFalse(HistoryClean.isJunkTitle("Processing power explained"))
        assertFalse(HistoryClean.isJunkTitle(""))
        assertFalse(HistoryClean.isJunkTitle(null))
        assertFalse(HistoryClean.shouldRecord("https://1xlite-11151.pro/en/registration?tag=d_1"))
        assertFalse(HistoryClean.shouldRecord("https://yua5.com/x"))
        assertFalse(HistoryClean.shouldRecord("intent://foo"))
        assertTrue(HistoryClean.shouldRecord("https://example.com/video/1"))
    }

    @Test fun tidyDropsJunkAndDuplicates() {
        val l = listOf(
            WebEntry("https://example.com/a?utm_source=x", "A"),
            WebEntry("https://example.com/a", "A again"),
            WebEntry("https://talofer.com/x", "ad"),
            WebEntry("https://example.com/b", "Processing ..."),
            WebEntry("https://example.com/c", "C"),
        )
        assertEquals(listOf("https://example.com/a?utm_source=x", "https://example.com/c"), HistoryClean.tidy(l).map { it.url })
    }

    @Test fun webEntryTimestampRoundTrip() {
        val l = listOf(WebEntry("u1", "a", 1234L), WebEntry("u2", "b"))
        val back = WebListLogic.decode(WebListLogic.encode(l))
        assertEquals(l, back)
        // صيغة قديمة من غير تاريخ
        assertEquals(listOf(WebEntry("u", "t", 0L)), WebListLogic.decode("u\tt"))
        assertEquals(1234L, WebListLogic.add(emptyList(), "u", "t", 5, 1234L)[0].at)
    }

    @Test fun historyBuckets() {
        val now = 1_800_000_000_000L
        val dayStart = now - now % 86_400_000L
        assertEquals(0, HistoryGroups.bucket(now, now, utc))
        assertEquals(0, HistoryGroups.bucket(dayStart, now, utc))
        assertEquals(1, HistoryGroups.bucket(dayStart - 1, now, utc))
        assertEquals(2, HistoryGroups.bucket(dayStart - 86_400_000L - 1, now, utc))
        assertEquals(2, HistoryGroups.bucket(0L, now, utc))
        val g = HistoryGroups.group(listOf(WebEntry("a", "a", now), WebEntry("b", "b", 0L)), now, utc)
        assertEquals(listOf(0, 2), g.map { it.first })
    }

    @Test fun autoClearPrunesOldButKeepsUndated() {
        val now = 10 * 86_400_000L
        val l = listOf(WebEntry("new", "n", now - 86_400_000L), WebEntry("old", "o", now - 8 * 86_400_000L), WebEntry("undated", "u"))
        assertEquals(listOf("new", "old", "undated"), HistoryAutoClear.prune(l, 0, now).map { it.url })
        assertEquals(listOf("new", "undated"), HistoryAutoClear.prune(l, 7, now).map { it.url })
        var c = 0
        assertEquals(listOf(1, 7, 30, 0), List(4) { c = HistoryAutoClear.next(c); c })
        assertEquals(1, HistoryAutoClear.next(0))
        assertEquals(0, HistoryAutoClear.next(30))
    }

    @Test fun detectsMediaUrls() {
        assertTrue(MediaDetectLogic.isMediaUrl("https://cdn.site.com/v/master.m3u8?token=1"))
        assertTrue(MediaDetectLogic.isMediaUrl("https://cdn.site.com/v/clip.MP4"))
        assertFalse(MediaDetectLogic.isMediaUrl("https://cdn.site.com/v/seg1.ts"))
        assertFalse(MediaDetectLogic.isMediaUrl("https://cdn.site.com/v/preview.mp4"))
        assertFalse(MediaDetectLogic.isMediaUrl("https://doubleclick.net/ad.mp4"))
        assertFalse(MediaDetectLogic.isMediaUrl("https://site.com/page.html"))
        assertFalse(MediaDetectLogic.isMediaUrl(null))
    }

    @Test fun activeTabAfterClose() {
        assertEquals(1, TabLogic.activeAfterClose(2, 0, 3)) // قفلنا تبويب قبل النشط
        assertEquals(1, TabLogic.activeAfterClose(1, 2, 3)) // قفلنا تبويب بعد النشط
        assertEquals(1, TabLogic.activeAfterClose(2, 2, 3)) // قفلنا النشط وهو الأخير
        assertEquals(0, TabLogic.activeAfterClose(0, 0, 2)) // قفلنا النشط وهو الأول
        assertEquals(1, TabLogic.activeAfterClose(1, 1, 3)) // قفلنا النشط في النص: ياخد اللي بعده
    }

    @Test fun webHeadersExactHostFallbackAndExpiry() {
        WebHeaders.clear()
        val h = mapOf("Referer" to "https://site.com/watch/1", "Cookie" to "a=b\nx=y")
        WebHeaders.register("https://cdn.site.com/v/master.m3u8#frag", h, now = 1000L)
        // نفس الرابط (من غير fragment)
        assertEquals("https://site.com/watch/1", WebHeaders.forUrl("https://cdn.site.com/v/master.m3u8", now = 2000L).first { it.first == "Referer" }.second)
        // نفس الدومين، رابط تاني
        assertEquals("https://site.com/watch/1", WebHeaders.forUrl("https://www.cdn.site.com/other.mp4", now = 2000L).first { it.first == "Referer" }.second)
        // سطور جديدة بتتشال من القيم
        assertFalse(WebHeaders.forUrl("https://cdn.site.com/v/master.m3u8", now = 2000L).any { '\n' in it.second })
        // دومين تاني ملوش هيدرز
        assertTrue(WebHeaders.forUrl("https://other.com/x.mp4", now = 2000L).isEmpty())
        // بعد نص ساعة بتنتهي
        assertTrue(WebHeaders.forUrl("https://cdn.site.com/v/master.m3u8", now = 1000L + 31 * 60 * 1000L).isEmpty())
        WebHeaders.clear()
    }
}
