package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V25FeaturesLogicTest {
    // ---------- صيغ الصوت: Opus و FLAC ----------
    @Test fun audioFormatsIncludeOpusAndFlac() {
        assertEquals(listOf("mp3", "m4a", "opus", "flac"), FormatLogic.AUDIO_FORMATS)
        assertEquals("flac", AudioFormatLogic.clamp("flac"))
        assertEquals("m4a", AudioFormatLogic.clamp("wav"))
        assertEquals("m4a", AudioFormatLogic.clamp(null))
        assertEquals("mp3", AudioFormatLogic.clamp("mp3"))
    }

    @Test fun opusAndFlacArgs() {
        val o = FormatLogic.args(Kind.AUDIO, "opus").flatten()
        assertTrue("-x" in o)
        assertEquals("opus", o[o.indexOf("--audio-format") + 1])
        assertTrue(o[o.indexOf("-f") + 1].startsWith("bestaudio[acodec=opus]"))
        assertFalse("--audio-quality" in o)      // مفيش bitrate للصيغ دي
        assertFalse("--embed-thumbnail" in o)    // الغلاف لـ MP3 بس
        val f = FormatLogic.args(Kind.AUDIO, "flac").flatten()
        assertEquals("flac", f[f.indexOf("--audio-format") + 1])
        assertEquals("bestaudio/best", f[f.indexOf("-f") + 1])
        // صيغة يدوية من القايمة المتقدّمة بتحل محل الاختيار
        val c = FormatLogic.args(Kind.AUDIO, "flac", formatId = "251").flatten()
        assertEquals("251", c[c.indexOf("-f") + 1])
    }

    @Test fun mp3AndM4aUnchanged() {
        val m = FormatLogic.args(Kind.AUDIO, "mp3").flatten()
        assertEquals("mp3", m[m.indexOf("--audio-format") + 1])
        assertTrue("--embed-thumbnail" in m)
        val a = FormatLogic.args(Kind.AUDIO, "m4a").flatten()
        assertEquals("m4a", a[a.indexOf("--audio-format") + 1])
    }

    @Test fun flacMimeAndNormalize() {
        assertEquals("audio/flac", FormatLogic.mimeFor("FLAC", Kind.AUDIO))
        // Opus بيتنسخ من المصدر فمفيش فلتر عليه، والباقي زي ما كان
        assertTrue(FormatLogic.normalizeArgs(Kind.AUDIO, true, "opus").isEmpty())
        assertFalse(FormatLogic.normalizeArgs(Kind.AUDIO, true, "flac").isEmpty())
        assertFalse(FormatLogic.normalizeArgs(Kind.AUDIO, true).isEmpty())
    }

    @Test fun audioSizeEstimate() {
        assertEquals(SizeEstimateLogic.mp3(100, 128), AudioFormatLogic.estimate("mp3", 100, 128, 999))
        assertEquals(999L, AudioFormatLogic.estimate("m4a", 100, 0, 999))
        assertEquals(999L, AudioFormatLogic.estimate("opus", 100, 0, 999))
        assertEquals(0L, AudioFormatLogic.estimate("flac", 100, 0, 999)) // مفيش تقدير صادق لـ FLAC
    }

    // ---------- الكودك المفضّل ----------
    @Test fun defaultSelectorIsUnchanged() {
        assertEquals("bv*[vcodec^=avc1]+ba[ext=m4a]/bv*+ba/b", FormatLogic.videoSelector(0))
        assertEquals(FormatLogic.videoSelector(720), FormatLogic.videoSelector(720, false, "h264"))
        assertEquals(FormatLogic.videoSelector(720), FormatLogic.videoSelector(720, false, "garbage"))
    }

    @Test fun vp9Av1SelectorsFallBack() {
        val vp9 = FormatLogic.videoSelector(1080, false, "vp9")
        assertTrue(vp9.startsWith("bv*[height<=1080][vcodec~='^(vp9|vp09)']+ba/"))
        assertFalse("avc1" in vp9)
        assertTrue(vp9.endsWith("/b")) // لو الكودك مش متاح التحميل مبيفشلش
        val av1 = FormatLogic.videoSelector(0, true, "av1")
        assertTrue(av1.startsWith("bv*[fps<=30][vcodec~='^(av01|av1)']+ba/"))
        assertTrue(av1.contains("bv*[fps<=30]+ba"))
    }

    @Test fun anyCodecSkipsCodecPreference() {
        assertEquals("bv*+ba/b", FormatLogic.videoSelector(0, false, "any"))
        assertEquals("bv*[height<=720]+ba/b[height<=720]/b", FormatLogic.videoSelector(720, false, "any"))
    }

    @Test fun mergeFormatFallsBackToMkvForOtherCodecs() {
        fun merge(codec: String) = FormatLogic.args(Kind.VIDEO, "720", codec = codec).first { it[0] == "--merge-output-format" }[1]
        assertEquals("mp4", merge("h264"))
        assertEquals("mp4/mkv", merge("vp9"))
        assertEquals("mp4/mkv", merge("av1"))
        assertEquals("mp4/mkv", merge("any"))
    }

    @Test fun codecStepsAndLabels() {
        assertEquals("vp9", VideoCodecLogic.next("h264"))
        assertEquals("av1", VideoCodecLogic.next("vp9"))
        assertEquals("any", VideoCodecLogic.next("av1"))
        assertEquals("h264", VideoCodecLogic.next("any"))
        assertEquals("vp9", VideoCodecLogic.next("bogus")) // قيمة غريبة = الافتراضي h264، وبعدها vp9
        assertEquals("H.264", VideoCodecLogic.label(null))
        assertEquals("AV1", VideoCodecLogic.label("av1"))
        assertNull(VideoCodecLogic.filter("h264"))
        assertNull(VideoCodecLogic.filter("any"))
    }

    // ---------- سقف توفير الباقة ----------
    @Test fun dataCapDefaultsTo480() {
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "1080", true, true))
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "0", true, true))
    }

    @Test fun dataCapCustomHeights() {
        assertEquals("360", FormatLogic.capQuality(Kind.VIDEO, "720", true, true, 360))
        assertEquals("360", FormatLogic.capQuality(Kind.VIDEO, "0", true, true, 360))
        assertEquals("720", FormatLogic.capQuality(Kind.VIDEO, "1080", true, true, 720))
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "480", true, true, 720)) // تحت السقف: زي ما هو
        assertEquals("360", FormatLogic.capQuality(Kind.VIDEO, "360", true, true, 720))
        assertEquals("1080", FormatLogic.capQuality(Kind.VIDEO, "1080", false, true, 360)) // واي فاي
        assertEquals("1080", FormatLogic.capQuality(Kind.VIDEO, "1080", true, false, 360)) // الميزة مقفولة
        assertEquals("mp3", FormatLogic.capQuality(Kind.AUDIO, "mp3", true, true, 360))
        assertEquals("480", FormatLogic.capQuality(Kind.VIDEO, "1080", true, true, 999)) // قيمة غريبة → الافتراضي
    }

    @Test fun dataCapSteps() {
        assertEquals(480, DataCapLogic.next(360))
        assertEquals(720, DataCapLogic.next(480))
        assertEquals(360, DataCapLogic.next(720))
        assertEquals(480, DataCapLogic.clamp(1234))
    }

    // ---------- فاصل بين التحميلات ----------
    @Test fun startGapWait() {
        assertEquals(0L, StartGapLogic.waitMs(0, 10_000, 15))          // أول تحميلة
        assertEquals(0L, StartGapLogic.waitMs(5_000, 10_000, 0))       // مقفول
        assertEquals(15_000L, StartGapLogic.waitMs(10_000, 10_000, 15)) // لسه بادية دلوقتي
        assertEquals(5_000L, StartGapLogic.waitMs(10_000, 20_000, 15))
        assertEquals(0L, StartGapLogic.waitMs(10_000, 25_000, 15))     // الفاصل عدّى بالظبط
        assertEquals(0L, StartGapLogic.waitMs(10_000, 90_000, 15))
    }

    @Test fun startGapNeverNegativeNorHuge() {
        assertEquals(0L, StartGapLogic.waitMs(10_000, 20_000, 5))
        // الساعة رجعت لورا: الانتظار محدود بدل ما يبقى ساعات
        assertEquals(15_000L * StartGapLogic.MAX_QUEUED, StartGapLogic.waitMs(1_000_000, 10_000, 15))
    }

    @Test fun startGapSteps() {
        assertEquals(5, StartGapLogic.next(0))
        assertEquals(15, StartGapLogic.next(5))
        assertEquals(30, StartGapLogic.next(15))
        assertEquals(0, StartGapLogic.next(30))
        assertEquals(0, StartGapLogic.clamp(7))
        assertEquals(5, StartGapLogic.next(7)) // قيمة غريبة بتتعامل كمقفول
    }

    @Test fun startGapSpacesSimultaneousStarts() {
        // 4 تحميلات بتبدأ في نفس اللحظة: كل واحدة بتتحجز بعد اللي قبلها بفاصل كامل
        var last = 0L
        val now = 100_000L
        val waits = (1..4).map {
            val w = StartGapLogic.waitMs(last, now, 15)
            last = now + w
            w
        }
        assertEquals(listOf(0L, 15_000L, 30_000L, 45_000L), waits)
    }

    // ---------- حد مدة التحميل ----------
    @Test fun durationCapExceeds() {
        assertFalse(DurationCapLogic.exceeds(7200, 0))      // مقفول
        assertTrue(DurationCapLogic.exceeds(1801, 30))
        assertFalse(DurationCapLogic.exceeds(1800, 30))     // على الحد بالظبط يعدّي
        assertFalse(DurationCapLogic.exceeds(0, 30))        // مدة مجهولة (بث) تعدّي
        assertTrue(DurationCapLogic.exceeds(7201, 120))
        assertFalse(DurationCapLogic.exceeds(5000, 999))    // قيمة غريبة = مقفول
    }

    @Test fun durationCapArgs() {
        assertEquals(listOf(listOf("--match-filter", "duration<=?3600")), DurationCapLogic.args(60, false))
        assertEquals(listOf(listOf("--match-filter", "duration<=?1800")), DurationCapLogic.args(30, false))
        assertTrue(DurationCapLogic.args(0, false).isEmpty())
        assertTrue(DurationCapLogic.args(60, true).isEmpty()) // تحويل ملف محلي
    }

    @Test fun durationCapSteps() {
        assertEquals(30, DurationCapLogic.next(0))
        assertEquals(60, DurationCapLogic.next(30))
        assertEquals(120, DurationCapLogic.next(60))
        assertEquals(0, DurationCapLogic.next(120))
        assertEquals(0, DurationCapLogic.clamp(45))
    }

    @Test fun durationCapMessageGetsItsHint() {
        assertEquals(ErrorHint.DURATION_LIMIT, ErrorHintLogic.of("Video is ${DurationCapLogic.MESSAGE} (60 min)"))
        assertTrue(DurationCapLogic.isCapError("Video is ${DurationCapLogic.MESSAGE} (60 min)"))
        assertFalse(DurationCapLogic.isCapError("HTTP Error 429"))
        assertFalse(DurationCapLogic.isCapError(null))
        // حد الحجم لسه بيتعرّف زي الأول
        assertEquals(ErrorHint.SIZE_LIMIT, ErrorHintLogic.of("File is ${SizeLimitLogic.MESSAGE} (500M)"))
    }
}
