package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V26FeaturesLogicTest {
    // ---------- حد أدنى للمدة ----------
    @Test fun minDurationSteps() {
        assertEquals(listOf(0, 30, 60, 180), MinDurationLogic.STEPS)
        assertEquals(30, MinDurationLogic.next(0))
        assertEquals(0, MinDurationLogic.next(180))
        assertEquals(0, MinDurationLogic.clamp(45))   // قيمة غريبة ترجع للافتراضي
        assertEquals(30, MinDurationLogic.next(45))
    }

    @Test fun tooShortOnlyWhenDurationKnown() {
        assertTrue(MinDurationLogic.tooShort(20, 60))
        assertFalse(MinDurationLogic.tooShort(60, 60))   // بالظبط على الحد يعدّي
        assertFalse(MinDurationLogic.tooShort(0, 60))    // مجهولة (بث مباشر) تعدّي
        assertFalse(MinDurationLogic.tooShort(20, 0))    // مقفول
    }

    @Test fun filterMergesMinAndMaxIntoOneFilter() {
        // yt-dlp بيعتبر كل --match-filter بديل للتاني، فلازم فلتر واحد بـ &
        val both = MinDurationLogic.filterArgs(60, 30, false)
        assertEquals(1, both.size)
        assertEquals(listOf("--match-filter", "duration>=?60&duration<=?1800"), both[0])
        assertEquals(listOf(listOf("--match-filter", "duration>=?30")), MinDurationLogic.filterArgs(30, 0, false))
        assertEquals(listOf(listOf("--match-filter", "duration<=?3600")), MinDurationLogic.filterArgs(0, 60, false))
        assertTrue(MinDurationLogic.filterArgs(0, 0, false).isEmpty())
        assertTrue(MinDurationLogic.filterArgs(60, 30, true).isEmpty()) // ملف محلي
    }

    @Test fun skippedMessagesAreRecognisedAsCapErrors() {
        val short = MinDurationLogic.skippedMessage(60, 0)
        val long = MinDurationLogic.skippedMessage(0, 30)
        val both = MinDurationLogic.skippedMessage(60, 30)
        assertTrue(short.contains(MinDurationLogic.MESSAGE))
        assertTrue(long.contains(DurationCapLogic.MESSAGE))
        assertTrue(both.contains(MinDurationLogic.MESSAGE) && both.contains(DurationCapLogic.MESSAGE))
        for (m in listOf(short, long, both)) assertTrue(DurationCapLogic.isCapError(m)) // مبيتعاد
        assertEquals("output file not found", MinDurationLogic.skippedMessage(0, 0))
    }

    @Test fun errorHintsForDurationLimits() {
        assertEquals(ErrorHint.SHORT_LIMIT, ErrorHintLogic.of(MinDurationLogic.skippedMessage(60, 0)))
        assertEquals(ErrorHint.DURATION_LIMIT, ErrorHintLogic.of(MinDurationLogic.skippedMessage(0, 30)))
        assertEquals(ErrorHint.DURATION_LIMIT, ErrorHintLogic.of(MinDurationLogic.skippedMessage(60, 30)))
    }

    // ---------- شيل الإيموجي ----------
    @Test fun stripsEmojiAndSymbols() {
        assertEquals("أغنية جميلة", EmojiNameLogic.strip("🔥 أغنية جميلة 🎵"))
        assertEquals("Song Name", EmojiNameLogic.strip("Song ⭐ Name ❤️"))
        assertEquals("Title", EmojiNameLogic.strip("🎵 - Title ♪"))
        assertEquals("Family", EmojiNameLogic.strip("👨‍👩‍👧 Family"))     // ZWJ sequence
        assertEquals("Flags", EmojiNameLogic.strip("🇪🇬 Flags 🇺🇸"))
    }

    @Test fun keepsNormalTextIntact() {
        assertEquals("أغنية - 2024 (Live) [HD]", EmojiNameLogic.strip("أغنية - 2024 (Live) [HD]"))
        assertEquals("Café déjà vu 100%", EmojiNameLogic.strip("Café déjà vu 100%"))
        assertEquals("گچپژ", EmojiNameLogic.strip("گچپژ"))
        assertEquals("نمي\u200Cشود", EmojiNameLogic.strip("نمي\u200Cشود")) // ZWNJ فارسي بيفضل
    }

    @Test fun allEmojiTitleFallsBackToOriginal() {
        assertEquals("🔥🔥", EmojiNameLogic.strip("🔥🔥"))
    }

    // ---------- حد اسم الملف بالبايت ----------
    @Test fun cutByBytesNeverBreaksCharacters() {
        assertEquals("abc", NameBytesLogic.cut("abc", 10))
        assertEquals("abcde", NameBytesLogic.cut("abcdefg", 5))
        // العربي بايتين: 5 بايت = حرفين بس
        assertEquals("أب", NameBytesLogic.cut("أبجد", 5))
        // الإيموجي 4 بايت (زوج surrogate): مبيتقطعش نصه
        assertEquals("a😀", NameBytesLogic.cut("a😀b", 5))
        assertEquals("a", NameBytesLogic.cut("a😀b", 4))
        for (n in 0..40) assertTrue(NameBytesLogic.cut("عنوان طويل 🔥 جدًا", n).toByteArray().size <= n)
    }

    @Test fun safeFileNameStaysUnder255BytesWithExtension() {
        val arabic = FormatLogic.safeFileName("ا".repeat(400))
        assertTrue(arabic.toByteArray().size <= NameBytesLogic.MAX_BYTES)
        val cjk = FormatLogic.safeFileName("漢".repeat(400))
        assertTrue(cjk.toByteArray().size <= NameBytesLogic.MAX_BYTES)
        val emoji = FormatLogic.safeFileName("😀".repeat(400))
        assertTrue(emoji.toByteArray().size <= NameBytesLogic.MAX_BYTES)
        // + ".flac" + " (1)" لسه جوّا 255
        assertTrue((cjk + ".flac (1)").toByteArray().size <= 255)
    }

    @Test fun safeFileNameUnchangedForNormalNames() {
        assertEquals("a_b_c_d", FormatLogic.safeFileName("a/b:c*d"))
        assertEquals("أغنية جميلة", FormatLogic.safeFileName("  أغنية   جميلة.. "))
        assertEquals(50, FormatLogic.safeFileName("x".repeat(200), 50).length)
        assertEquals("download", FormatLogic.safeFileName("..."))
    }

    // ---------- غلاف مدمج في الفيديو ----------
    @Test fun videoCoverArgs() {
        val on = VideoCoverLogic.args(true, Kind.VIDEO, null, false, false).flatten()
        assertTrue("--embed-thumbnail" in on)
        assertEquals("jpg", on[on.indexOf("--convert-thumbnails") + 1])
        assertTrue(VideoCoverLogic.args(false, Kind.VIDEO, null, false, false).isEmpty())
    }

    @Test fun videoCoverOnlyWhereItMakesSense() {
        assertTrue(VideoCoverLogic.args(true, Kind.AUDIO, null, false, false).isEmpty())   // MP3 له غلافه الأصلي
        assertTrue(VideoCoverLogic.args(true, Kind.VIDEO, "0:30-1:00", false, false).isEmpty())
        assertTrue(VideoCoverLogic.args(true, Kind.VIDEO, null, true, false).isEmpty())
        assertTrue(VideoCoverLogic.args(true, Kind.VIDEO, null, false, true).isEmpty())
    }

    @Test fun coverErrorDetection() {
        assertTrue(VideoCoverLogic.isCoverError("ERROR: Postprocessing: Unable to embed thumbnail"))
        assertFalse(VideoCoverLogic.isCoverError("HTTP Error 429"))
        assertFalse(VideoCoverLogic.isCoverError(null))
    }

    // ---------- تخطّي جغرافي ----------
    @Test fun geoSteps() {
        assertEquals("US", GeoLogic.next(""))
        assertEquals("", GeoLogic.next("JP"))
        assertEquals("", GeoLogic.clamp("XX"))
        assertEquals("", GeoLogic.clamp(null))
        assertEquals("GB", GeoLogic.clamp("GB"))
    }

    @Test fun geoArgs() {
        assertTrue(GeoLogic.args("").isEmpty())
        assertTrue(GeoLogic.args("nonsense").isEmpty())
        assertEquals(listOf(listOf("--geo-bypass-country", "DE")), GeoLogic.args("DE"))
    }
}
