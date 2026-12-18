package com.projectzest.downloader

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V15FeaturesLogicTest {
    // ---- حد السرعة ----
    @Test fun speedStepsCycleAndKeepOldValues() {
        assertEquals("500K", SpeedLogic.next(null))
        assertEquals("1M", SpeedLogic.next("500K"))
        assertEquals("3M", SpeedLogic.next("1M"))   // القيمة القديمة لسه صالحة
        assertEquals("5M", SpeedLogic.next("3M"))
        assertNull(SpeedLogic.next("5M"))
        assertNull(SpeedLogic.clamp("999M"))        // قيمة غريبة = من غير حد
        assertEquals("1M", SpeedLogic.clamp("1M"))
    }

    @Test fun mobileLimitCycles() {
        assertEquals("300K", SpeedLogic.nextMobile(null))
        assertNull(SpeedLogic.nextMobile("1M"))
        assertNull(SpeedLogic.clampMobile("5M"))    // 5M مش من خطوات الباقة
    }

    @Test fun bytesPerSecParses() {
        assertEquals(512_000L, SpeedLogic.bytesPerSec("500K"))
        assertEquals(1_048_576L, SpeedLogic.bytesPerSec("1M"))
        assertNull(SpeedLogic.bytesPerSec("fast"))
        assertNull(SpeedLogic.bytesPerSec(null))
        assertNull(SpeedLogic.bytesPerSec("--proxy"))
    }

    @Test fun effectiveSpeedUsesSlowerOneOnMeteredOnly() {
        assertEquals("3M", SpeedLogic.effective("3M", "500K", metered = false)) // واي فاي: الحد العام بس
        assertEquals("500K", SpeedLogic.effective("3M", "500K", metered = true))
        assertEquals("300K", SpeedLogic.effective("500K", "300K", metered = true))
        assertEquals("500K", SpeedLogic.effective("500K", "1M", metered = true)) // العام أبطأ فيكسب
        assertEquals("1M", SpeedLogic.effective(null, "1M", metered = true))
        assertEquals("3M", SpeedLogic.effective("3M", null, metered = true))
        assertNull(SpeedLogic.effective(null, null, metered = true))
        assertNull(SpeedLogic.effective(null, "1M", metered = false))
    }

    // ---- تقسيم الفصول ----
    @Test fun splitArgsOnlyWithoutClip() {
        val a = SplitLogic.args(null, true, "/cache/dl/x")
        assertEquals(listOf("--split-chapters"), a[0])
        assertEquals("--output", a[1][0])
        assertEquals("chapter:/cache/dl/x/chapters/%(section_number)03d - %(section_title)s.%(ext)s", a[1][1])
        assertTrue(SplitLogic.args("30-90", true, "/d").isEmpty())  // مع القص لأ
        assertTrue(SplitLogic.args("", false, "/d").isEmpty())
        assertEquals("chapter:/d/chapters/%(section_number)03d - %(section_title)s.%(ext)s", SplitLogic.args("", true, "/d/")[1][1])
    }

    @Test fun splitOrderingAndTitles() {
        val names = listOf("010 - J.mp3", "002 - B.mp3", "001 - A.mp3", "x.mp3")
        assertEquals(listOf("001 - A.mp3", "002 - B.mp3", "010 - J.mp3", "x.mp3"), SplitLogic.order(names))
        assertEquals(3, SplitLogic.numberOf("003 - Intro.mp3"))
        assertNull(SplitLogic.numberOf("Intro.mp3"))
        assertEquals("Intro - Part 1", SplitLogic.titleOf("003 - Intro - Part 1.mp3"))
        assertEquals("Intro", SplitLogic.titleOf("Intro.mp3"))
    }

    // ---- كلمات الأغنية ----
    @Test fun lyricsAllowedOnlyForPlainAudio() {
        assertTrue(LyricsLogic.allowed(Kind.AUDIO, "", false, false))
        assertTrue(LyricsLogic.allowed(Kind.AUDIO, null, false, false))
        assertFalse(LyricsLogic.allowed(Kind.VIDEO, "", false, false))
        assertFalse(LyricsLogic.allowed(Kind.AUDIO, "10-20", false, false)) // قص
        assertFalse(LyricsLogic.allowed(Kind.AUDIO, "", true, false))       // تخطي إعلانات
        assertFalse(LyricsLogic.allowed(Kind.AUDIO, "", false, true))       // تقسيم
    }

    @Test fun lyricsArgs() {
        val a = LyricsLogic.args(Kind.AUDIO, "", false, false, true, "ar,en").flatten()
        assertEquals(listOf("--write-subs", "--sub-langs", "ar,en", "--convert-subs", "lrc"), a)
        assertFalse("--write-auto-subs" in a) // الترجمة التلقائية مش كلمات
        assertTrue(LyricsLogic.args(Kind.AUDIO, "", false, false, false, "ar,en").isEmpty())
        assertTrue(LyricsLogic.args(Kind.VIDEO, "", false, false, true, "ar,en").isEmpty())
        assertEquals("ar,en", LyricsLogic.args(Kind.AUDIO, "", false, false, true, "fr").flatten()[2]) // لغة غريبة ترجع للافتراضي
    }

    @Test fun lyricsPickByLanguageOrder() {
        val names = listOf("out.mp3", "out.en.lrc", "out.ar.lrc", "out.en.vtt")
        assertEquals("out.ar.lrc", LyricsLogic.pick(names, "ar,en"))
        assertEquals("out.en.lrc", LyricsLogic.pick(names, "en"))
        assertEquals("out.en.lrc", LyricsLogic.pick(listOf("out.en-US.lrc", "out.en.lrc"), "en"))
        assertEquals("out.en-US.lrc", LyricsLogic.pick(listOf("out.en-US.lrc"), "en"))
        assertEquals("out.fr.lrc", LyricsLogic.pick(listOf("out.fr.lrc"), "ar,en")) // مفيش مطابق: أول واحد
        assertNull(LyricsLogic.pick(listOf("out.mp3", "out.en.vtt"), "en"))
        assertNull(LyricsLogic.pick(emptyList(), "en"))
    }

    @Test fun lyricsUsableNeedsTimedLines() {
        assertTrue(LyricsLogic.usable("[00:01.00]hello\n[00:05.20]world"))
        assertFalse(LyricsLogic.usable("[00:01.00]one line only"))
        assertFalse(LyricsLogic.usable("just words\nno times"))
        assertFalse(LyricsLogic.usable(null))
        assertEquals("My Song.lrc", LyricsLogic.fileName("My Song"))
        assertEquals("a_b.lrc", LyricsLogic.fileName("a/b"))
    }

    // ---- الصيغ المتقدّمة ----
    private val sample = """[
      {"format_id":"sb0","ext":"mhtml","format_note":"storyboard","vcodec":"none","acodec":"none"},
      {"format_id":"140","ext":"m4a","vcodec":"none","acodec":"mp4a.40.2","abr":129.5,"tbr":129.5,"filesize":3400000},
      {"format_id":"251","ext":"webm","vcodec":"none","acodec":"opus","abr":135.0,"tbr":135.0,"filesize_approx":3600000},
      {"format_id":"137","ext":"mp4","vcodec":"avc1.640028","acodec":"none","height":1080,"fps":30,"tbr":4300.5,"filesize":47000000},
      {"format_id":"248","ext":"webm","vcodec":"vp9","acodec":"none","height":1080,"fps":30,"tbr":2000.0},
      {"format_id":"299","ext":"mp4","vcodec":"avc1.64002a","acodec":"none","height":1080,"fps":60,"tbr":7000.0},
      {"format_id":"18","ext":"mp4","vcodec":"avc1.42001E","acodec":"mp4a.40.2","height":360,"fps":30,"tbr":500.0},
      {"format_id":"22","ext":"mp4","vcodec":"avc1.64001F","acodec":"mp4a.40.2","height":720,"fps":30,"tbr":1200.0,"filesize":null}
    ]"""

    @Test fun parseFormatsFiltersAndSorts() {
        val l = FormatPickLogic.parse(JSONArray(sample), 600)
        assertFalse(l.any { it.id == "sb0" })                          // storyboard اتشال
        assertEquals(listOf("299", "137", "248", "22", "18", "251", "140"), l.map { it.id })
        val best = l.first()
        assertTrue(best.hasVideo && !best.hasAudio)
        assertEquals(1080, best.height); assertEquals(60, best.fps); assertEquals("H.264", best.vcodec)
        val a = l.first { it.id == "251" }
        assertTrue(!a.hasVideo && a.hasAudio); assertEquals("Opus", a.acodec); assertEquals(3_600_000L, a.sizeBytes)
        assertEquals(3_400_000L, l.first { it.id == "140" }.sizeBytes)
    }

    @Test fun parseEstimatesSizeFromBitrateAndHandlesNulls() {
        val l = FormatPickLogic.parse(JSONArray(sample), 600)
        // 1200 kbps × 600s ÷ 8 = 90,000,000 بايت (filesize null → تقدير)
        assertEquals(90_000_000L, l.first { it.id == "22" }.sizeBytes)
        assertEquals(0L, FormatPickLogic.parse(JSONArray(sample), 0).first { it.id == "22" }.sizeBytes) // المدة مجهولة
        assertTrue(FormatPickLogic.parse(null, 0).isEmpty())
    }

    @Test fun parseDeduplicatesSameQuality() {
        val dup = JSONArray("""[
          {"format_id":"a","ext":"mp4","vcodec":"avc1","acodec":"none","height":720,"fps":30,"tbr":1000.0},
          {"format_id":"b","ext":"mp4","vcodec":"avc1","acodec":"none","height":720,"fps":30,"tbr":1500.0}]""")
        val l = FormatPickLogic.parse(dup, 0)
        assertEquals(listOf("b"), l.map { it.id })
    }

    @Test fun parseUnknownCodecsFallBackOnHeight() {
        val l = FormatPickLogic.parse(JSONArray("""[{"format_id":"x","ext":"mp4","height":480},{"format_id":"y","ext":"mp3"}]"""), 0)
        val v = l.first { it.id == "x" }
        assertTrue(v.hasVideo)
        val a = l.first { it.id == "y" }
        assertTrue(!a.hasVideo && a.hasAudio)
    }

    @Test fun selectorMergesVideoOnlyWithAudio() {
        val l = FormatPickLogic.parse(JSONArray(sample), 600)
        assertEquals("137+bestaudio[ext=m4a]/137+bestaudio/137", FormatPickLogic.selector(l.first { it.id == "137" }))
        assertEquals("22", FormatPickLogic.selector(l.first { it.id == "22" }))
        assertEquals("251", FormatPickLogic.selector(l.first { it.id == "251" }))
        assertEquals(Kind.VIDEO, FormatPickLogic.kindOf(l.first { it.id == "22" }))
        assertEquals(Kind.AUDIO, FormatPickLogic.kindOf(l.first { it.id == "251" }))
        assertEquals("1080", FormatPickLogic.qualityOf(l.first { it.id == "299" }, "mp3"))
        assertEquals("m4a", FormatPickLogic.qualityOf(l.first { it.id == "140" }, "m4a"))
    }

    @Test fun labelsAreReadable() {
        val l = FormatPickLogic.parse(JSONArray(sample), 600)
        assertEquals("1080p60 · H.264 · mp4 · ~501 MB", FormatPickLogic.label(l.first { it.id == "299" })) // حجم مقدّر من البت ريت
        assertEquals("1080p · H.264 · mp4 · ~44.8 MB", FormatPickLogic.label(l.first { it.id == "137" }))
        assertEquals("130k · AAC · m4a · ~3.2 MB", FormatPickLogic.label(l.first { it.id == "140" }))
        assertEquals("H.264", FormatPickLogic.codecLabel("avc1.640028"))
        assertEquals("AV1", FormatPickLogic.codecLabel("av01.0.08M.08"))
        assertEquals("", FormatPickLogic.codecLabel("none"))
    }

    @Test fun selectorValidationRejectsOptionInjection() {
        assertEquals("137+bestaudio[ext=m4a]/137", FormatPickLogic.valid("137+bestaudio[ext=m4a]/137"))
        assertNull(FormatPickLogic.valid("137 --exec rm"))   // مسافات ممنوعة
        assertNull(FormatPickLogic.valid("a;b"))
        assertNull(FormatPickLogic.valid(""))
        assertNull(FormatPickLogic.valid(null))
        assertNull(FormatPickLogic.valid("x".repeat(201)))
    }

    @Test fun customFormatReplacesQualityChoice() {
        val v = FormatLogic.args(Kind.VIDEO, "720", formatId = "137+bestaudio/137").flatten()
        assertEquals("137+bestaudio/137", v[v.indexOf("-f") + 1])
        assertEquals("mp4/mkv", v[v.indexOf("--merge-output-format") + 1])
        val plain = FormatLogic.args(Kind.VIDEO, "720").flatten()
        assertEquals("mp4", plain[plain.indexOf("--merge-output-format") + 1])
        val a = FormatLogic.args(Kind.AUDIO, "mp3", formatId = "251").flatten()
        assertEquals("251", a[a.indexOf("-f") + 1])
        val bad = FormatLogic.args(Kind.AUDIO, "mp3", formatId = "251 --exec x").flatten()
        assertEquals("bestaudio/best", bad[bad.indexOf("-f") + 1]) // selector مش آمن = بيتجاهل
    }

    // ---- البث المباشر ----
    @Test fun liveDetectionAndArgs() {
        assertTrue(LiveLogic.isLive("is_live", false))
        assertFalse(LiveLogic.isLive("was_live", true))
        assertFalse(LiveLogic.isLive("not_live", false))
        assertTrue(LiveLogic.isLive(null, true))
        assertEquals(listOf("--live-from-start", "--hls-use-mpegts"), LiveLogic.args(true).flatten())
        assertTrue(LiveLogic.args(false).isEmpty())
    }

    // ---- النموذج ----
    @Test fun itemJsonRoundTripsNewFields() {
        val i = DownloadItem(
            id = "1", url = "https://x.com/v", title = "t", thumbnail = null, uploader = null, durationSec = 0, kind = Kind.VIDEO, quality = "1080",
            splitChapters = true, lyrics = true, formatId = "137+bestaudio/137", liveStart = true, parts = 7,
        )
        val back = itemFromJson(i.toJson())
        assertTrue(back.splitChapters && back.lyrics && back.liveStart)
        assertEquals("137+bestaudio/137", back.formatId)
        assertEquals(7, back.parts)
    }

    @Test fun oldHistoryWithoutNewFieldsStillLoads() {
        val old = JSONObject("""{"id":"1","url":"https://x.com/v","title":"t","kind":"AUDIO","quality":"mp3","status":"DONE"}""")
        val i = itemFromJson(old)
        assertFalse(i.splitChapters || i.lyrics || i.liveStart)
        assertNull(i.formatId)
        assertEquals(0, i.parts)
    }

    @Test fun unsafeStoredSelectorIsDropped() {
        val o = DownloadItem(id = "1", url = "https://x.com/v", title = "t", thumbnail = null, uploader = null, durationSec = 0, kind = Kind.VIDEO, quality = "720").toJson()
        o.put("formatId", "137 --exec evil")
        assertNull(itemFromJson(o).formatId)
    }

    @Test fun quickActionConstant() {
        assertEquals("com.projectzest.downloader.QUICK_CLIPBOARD", QuickLogic.ACTION)
        assertEquals(0, QuickLogic.widgetCount(-3))
        assertEquals(2, QuickLogic.widgetCount(2))
    }
}
