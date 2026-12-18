package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreFeaturesLogicTest {
    // ---- كذا لينك مع بعض ----
    @Test fun extractsAllLinksOnce() {
        val text = "شوف https://youtu.be/dQw4w9WgXcQ، وكمان\nhttps://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc\nhttps://example.com/a.mp4)."
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ", "https://example.com/a.mp4"), LinkLogic.extractUrls(text))
        assertEquals("https://youtu.be/dQw4w9WgXcQ", LinkLogic.extractUrl("شوف https://youtu.be/dQw4w9WgXcQ؟"))
    }

    @Test fun extractUrlsHandlesEmptyAndCap() {
        assertTrue(LinkLogic.extractUrls(null).isEmpty())
        assertTrue(LinkLogic.extractUrls("no links here").isEmpty())
        val many = (1..50).joinToString(" ") { "https://example.com/v$it" }
        assertEquals(30, LinkLogic.extractUrls(many).size)
    }

    // ---- الأخيرة ----
    @Test fun recentDedupesAndCaps() {
        var l = emptyList<String>()
        l = RecentLogic.add(l, "lofi")
        l = RecentLogic.add(l, "jazz")
        l = RecentLogic.add(l, "  LOFI  ")
        assertEquals(listOf("LOFI", "jazz"), l)
        (1..20).forEach { l = RecentLogic.add(l, "q$it") }
        assertEquals(RecentLogic.MAX, l.size)
        assertEquals("q20", l.first())
    }

    @Test fun recentIgnoresBlankAndRoundTrips() {
        assertEquals(emptyList<String>(), RecentLogic.add(emptyList(), "   "))
        assertEquals(listOf("a b"), RecentLogic.add(emptyList(), "a\n  b"))
        val l = listOf("x", "y z")
        assertEquals(l, RecentLogic.decode(RecentLogic.encode(l)))
        assertEquals(emptyList<String>(), RecentLogic.decode(null))
    }

    // ---- الترتيب ----
    private fun item(id: String, title: String, at: Long, size: Long) = DownloadItem(
        id = id, url = "u$id", title = title, thumbnail = null, uploader = null, durationSec = 0,
        kind = Kind.AUDIO, quality = "mp3", createdAt = at, sizeBytes = size,
    )

    @Test fun sortModes() {
        val l = listOf(item("1", "b", 10, 5), item("2", "A", 30, 50), item("3", "c", 20, 20))
        assertEquals(listOf("2", "3", "1"), SortLogic.sort(l, DlSort.NEWEST).map { it.id })
        assertEquals(listOf("1", "3", "2"), SortLogic.sort(l, DlSort.OLDEST).map { it.id })
        assertEquals(listOf("2", "1", "3"), SortLogic.sort(l, DlSort.TITLE).map { it.id })
        assertEquals(listOf("2", "3", "1"), SortLogic.sort(l, DlSort.SIZE).map { it.id })
    }

    @Test fun sortCyclesBackToStart() {
        assertEquals(DlSort.LONGEST, DlSort.SIZE.next())
        assertEquals(DlSort.NEWEST, DlSort.LONGEST.next())
        assertEquals(DlSort.OLDEST, DlSort.NEWEST.next())
    }

    // ---- لغات الترجمة ----
    @Test fun subtitleLanguagesCycleAndValidate() {
        assertEquals("ar", FormatLogic.nextSubLangs("ar,en"))
        assertEquals("en", FormatLogic.nextSubLangs("ar"))
        assertEquals("ar,en", FormatLogic.nextSubLangs("en"))
        assertEquals("ar,en", FormatLogic.nextSubLangs("garbage"))
        val args = FormatLogic.subtitleArgs(Kind.VIDEO, null, true, "en").flatten()
        assertEquals("en", args[args.indexOf("--sub-langs") + 1])
        val bad = FormatLogic.subtitleArgs(Kind.VIDEO, null, true, "xx;rm").flatten()
        assertEquals("ar,en", bad[bad.indexOf("--sub-langs") + 1])
    }

    // ---- تحديث تلقائي ----
    @Test fun outdatedEngineDetection() {
        assertTrue(FormatLogic.looksOutdated("ERROR: [youtube] x: Unable to extract player response"))
        assertTrue(FormatLogic.looksOutdated("nsig extraction failed: Some formats may be missing"))
        assertTrue(FormatLogic.looksOutdated("HTTP Error 403: Forbidden"))
        assertFalse(FormatLogic.looksOutdated("Video unavailable"))
        assertFalse(FormatLogic.looksOutdated(null))
    }
}

class EvenMoreLogicTest {
    @Test fun totalDurationSkipsUnknown() {
        assertEquals(0, DurationLogic.total(emptyList()))
        assertEquals(300, DurationLogic.total(listOf(120, 0, -1, 180)))
    }

    @Test fun summaryOnlyForMoreThanOne() {
        assertFalse(SummaryLogic.shouldNotify(0, 0))
        assertFalse(SummaryLogic.shouldNotify(1, 0))
        assertFalse(SummaryLogic.shouldNotify(0, 1))
        assertTrue(SummaryLogic.shouldNotify(1, 1))
        assertTrue(SummaryLogic.shouldNotify(5, 0))
    }

    @Test fun lowSpaceDetection() {
        val mb = 1024L * 1024
        assertTrue(FormatLogic.lowSpace(100 * mb))
        assertFalse(FormatLogic.lowSpace(300 * mb))
        assertFalse(FormatLogic.lowSpace(5000 * mb))
        assertFalse(FormatLogic.lowSpace(0)) // مجهولة
    }

    @Test fun otherFormatSwitchesKind() {
        assertEquals(Kind.VIDEO to "720", FormatLogic.otherFormat(Kind.AUDIO))
        assertEquals(Kind.AUDIO to "mp3", FormatLogic.otherFormat(Kind.VIDEO))
    }
}

class ThirdBatchLogicTest {
    @Test fun normalizeOnlyForAudioAndOnlyExtractAudio() {
        assertTrue(FormatLogic.normalizeArgs(Kind.VIDEO, true).isEmpty())
        assertTrue(FormatLogic.normalizeArgs(Kind.AUDIO, false).isEmpty())
        val a = FormatLogic.normalizeArgs(Kind.AUDIO, true).flatten()
        assertEquals("--postprocessor-args", a[0])
        assertTrue(a[1].startsWith("ExtractAudio:") && "loudnorm" in a[1])
    }

    @Test fun dataSaverCapsOnlyMeteredVideo() {
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "1080", true, true))
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "0", true, true))
        assertEquals("360", FormatLogic.capQuality(Kind.VIDEO, "360", true, true))
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "480", true, true))
        assertEquals("1080", FormatLogic.capQuality(Kind.VIDEO, "1080", false, true))
        assertEquals("1080", FormatLogic.capQuality(Kind.VIDEO, "1080", true, false))
        assertEquals("mp3", FormatLogic.capQuality(Kind.AUDIO, "mp3", true, true))
    }

    @Test fun fileNameStyles() {
        assertEquals("Song", FileNameLogic.apply(NameStyle.TITLE, "Song", "Band"))
        assertEquals("Band - Song", FileNameLogic.apply(NameStyle.UPLOADER_TITLE, "Song", "Band"))
        assertEquals("Song - Band", FileNameLogic.apply(NameStyle.TITLE_UPLOADER, "Song", " Band "))
        assertEquals("Band - Song", FileNameLogic.apply(NameStyle.UPLOADER_TITLE, "Band - Song", "Band"))
        assertEquals("Song", FileNameLogic.apply(NameStyle.UPLOADER_TITLE, "Song", null))
        assertEquals("Song", FileNameLogic.apply(NameStyle.UPLOADER_TITLE, "Song", "  "))
    }

    @Test fun stylesAndSourcesCycle() {
        assertEquals(NameStyle.UPLOADER_TITLE, NameStyle.TITLE.next())
        assertEquals(NameStyle.TITLE, NameStyle.TITLE_UPLOADER.next())
        assertEquals(NameStyle.TITLE, NameStyle.fromPref("garbage"))
        assertEquals(SearchSource.SOUNDCLOUD, SearchSource.YOUTUBE.next())
        assertEquals(SearchSource.YOUTUBE, SearchSource.SOUNDCLOUD.next())
        assertEquals("scsearch10:lofi", SearchSource.SOUNDCLOUD.query("lofi"))
        assertEquals(SearchSource.YOUTUBE, SearchSource.fromPref(null))
    }

    @Test fun resumeOnlyInterruptedFailures() {
        assertTrue(ResumeLogic.shouldResume(Status.FAILED, ResumeLogic.MARK))
        assertFalse(ResumeLogic.shouldResume(Status.FAILED, "HTTP Error 404"))
        assertFalse(ResumeLogic.shouldResume(Status.CANCELED, ResumeLogic.MARK))
        assertFalse(ResumeLogic.shouldResume(Status.DONE, null))
    }
}

class FourthBatchLogicTest {
    @Test fun speedParsedFromYtDlpLine() {
        assertEquals("2.31MiB/s", ProgressLogic.speed("[download]  45.3% of   10.00MiB at    2.31MiB/s ETA 00:03"))
        assertEquals("850KiB/s", ProgressLogic.speed("[download]  10.0% of ~ 5.00MiB at 850KiB/s ETA 00:10 (frag 2/9)"))
        assertEquals("1.5MiB/s", ProgressLogic.speed("[download] 5% of 1GiB at 1.5 MiB/s ETA 10:00"))
    }

    @Test fun speedNullWhenUnknown() {
        assertNull(ProgressLogic.speed(null))
        assertNull(ProgressLogic.speed(""))
        assertNull(ProgressLogic.speed("[download] 100% of 10.00MiB in 00:04"))
        assertNull(ProgressLogic.speed("[download]  1.0% of 10.00MiB at Unknown B/s ETA Unknown"))
    }

    @Test fun exportLinksDedupesAndSkipsBlank() {
        assertEquals("", LinkExport.join(emptyList()))
        assertEquals("https://a.com/1\nhttps://a.com/2", LinkExport.join(listOf(" https://a.com/1 ", "", "https://a.com/2", "https://a.com/1")))
    }
}

class FifthBatchLogicTest {
    @Test fun onlyQueuedAndDownloadingCanPause() {
        assertEquals(
            setOf(Status.QUEUED, Status.DOWNLOADING),
            Status.values().filter { it.pausable }.toSet(),
        )
        // المتوقّف مؤقتًا مش "شغّال": مبيمسكش الـ Service ولا مكان في الطابور
        assertFalse(Status.PAUSED.active)
    }

    @Test fun pluggedDetection() {
        assertFalse(ChargeLogic.isPlugged(0))
        assertTrue(ChargeLogic.isPlugged(1)) // AC
        assertTrue(ChargeLogic.isPlugged(2)) // USB
        assertTrue(ChargeLogic.isPlugged(4)) // لاسلكي
    }

    @Test fun themeModes() {
        assertTrue(ThemeMode.DARK.isDark(false))
        assertFalse(ThemeMode.LIGHT.isDark(true))
        assertTrue(ThemeMode.SYSTEM.isDark(true))
        assertFalse(ThemeMode.SYSTEM.isDark(false))
        assertEquals(ThemeMode.AURORA, ThemeMode.fromPref(null))
        assertEquals(ThemeMode.AURORA, ThemeMode.fromPref("garbage"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromPref("DARK"))
        assertTrue(ThemeMode.AURORA.isDark(false))
        assertFalse(ThemeMode.PEARL.isDark(true))
        assertTrue(ThemeMode.EMERALD.fancy)
        assertFalse(ThemeMode.DARK.fancy)
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.next())
        assertEquals(ThemeMode.AMOLED, ThemeMode.SYSTEM.next())
        assertEquals(ThemeMode.DYNAMIC, ThemeMode.AMOLED.next())
        assertEquals(ThemeMode.AURORA, ThemeMode.DYNAMIC.next())
        assertEquals(0L, PlaybackLogic.resumeAt(60_000L, 120_000L))
        assertEquals(60_000L, PlaybackLogic.resumeAt(60_000L, 900_000L))
        assertFalse(BrowserLogic.desktopUa("A (Linux; Android 14; wv) Mobile Safari").contains("Android"))
        assertEquals(15, PlaybackLogic.nextSleep(0))
        assertEquals(0, PlaybackLogic.nextSleep(60))
        assertEquals(0L, PlaybackLogic.seekTarget(5_000L, -10_000L, 60_000L))
        assertEquals(60_000L, PlaybackLogic.seekTarget(55_000L, 10_000L, 60_000L))
    }
}

class SixthBatchLogicTest {
    @Test fun fragmentsCycleAndClamp() {
        assertEquals(4, FragmentLogic.next(1))
        assertEquals(8, FragmentLogic.next(4))
        assertEquals(16, FragmentLogic.next(8))
        assertEquals(1, FragmentLogic.next(16))
        assertEquals(4, FragmentLogic.clamp(7))
        assertEquals(8, FragmentLogic.next(99)) // قيمة غريبة = الافتراضي 4، وبعدها 8
    }

    private fun item(kind: Kind, status: Status, size: Long = 0) = DownloadItem(
        id = "x", url = "u", title = "t", thumbnail = null, uploader = null, durationSec = 0,
        kind = kind, quality = "q", status = status, sizeBytes = size,
    )

    @Test fun statsCountsOnlyWhatMatters() {
        val s = StatsLogic.of(listOf(
            item(Kind.AUDIO, Status.DONE, 1000), item(Kind.AUDIO, Status.DONE, 500), item(Kind.VIDEO, Status.DONE, 9000),
            item(Kind.VIDEO, Status.FAILED, 777), item(Kind.AUDIO, Status.CANCELED), item(Kind.AUDIO, Status.PAUSED),
        ))
        assertEquals(Stats(done = 3, failed = 1, audio = 2, video = 1, totalBytes = 10500), s)
        assertEquals(Stats(0, 0, 0, 0, 0), StatsLogic.of(emptyList()))
    }
}
