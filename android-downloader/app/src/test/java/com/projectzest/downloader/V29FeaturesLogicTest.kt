package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V29FeaturesLogicTest {
    @Test fun hashtagsRemoved() {
        assertEquals("Song", NameTweakLogic.stripHashtags("Song #shorts #music"))
        assertEquals("أغنية جميلة", NameTweakLogic.stripHashtags("#جديد أغنية جميلة #ترند"))
        assertEquals("Title - Live", NameTweakLogic.stripHashtags("Title #hot - Live"))
    }

    @Test fun hashtagLookalikesKept() {
        assertEquals("C# tutorial", NameTweakLogic.stripHashtags("C# tutorial"))
        assertEquals("#1 Hit", NameTweakLogic.stripHashtags("#1 Hit"))
        assertEquals("#viral", NameTweakLogic.stripHashtags("#viral"))   // كله هاشتاج: الأصلي
    }

    @Test fun maxLenSteps() {
        assertEquals(50, NameTweakLogic.nextMax(0))
        assertEquals(80, NameTweakLogic.nextMax(50))
        assertEquals(0, NameTweakLogic.nextMax(80))
        assertEquals(0, NameTweakLogic.maxLen(33))
    }

    @Test fun cutCharsIsCodePointSafe() {
        assertEquals("abc", NameTweakLogic.cutChars("abc", 50))
        assertEquals(50, NameTweakLogic.cutChars("x".repeat(60), 50).length)
        assertEquals("x".repeat(60), NameTweakLogic.cutChars("x".repeat(60), 0)) // من غير حد
        val e = NameTweakLogic.cutChars("😀".repeat(60), 50)
        assertEquals(50, e.codePointCount(0, e.length))                          // مقطوعش زوج surrogate
    }

    @Test fun qualityTags() {
        assertEquals("MP3 320", NameTweakLogic.qualityTag(Kind.AUDIO, "mp3", 320))
        assertEquals("MP3", NameTweakLogic.qualityTag(Kind.AUDIO, "mp3", 0))
        assertEquals("FLAC", NameTweakLogic.qualityTag(Kind.AUDIO, "flac", 0))
        assertEquals("720p", NameTweakLogic.qualityTag(Kind.VIDEO, "720", 0))
        assertEquals("MP4", NameTweakLogic.qualityTag(Kind.VIDEO, "0", 0))
    }

    @Test fun finishCombinesInOrder() {
        assertEquals("abc def", NameTweakLogic.finish("abc def", 0, null, false))
        assertEquals("abc def [720p]", NameTweakLogic.finish("abc def", 0, "720p", false))
        assertEquals("abc_def_[720p]", NameTweakLogic.finish("abc def", 0, "720p", true))
        // القص قبل الوسم فالوسم مبيتقطعش
        val n = NameTweakLogic.finish("y".repeat(100), 50, "MP3 320", false)
        assertEquals("y".repeat(50) + " [MP3 320]", n)
        assertEquals("abc", NameTweakLogic.finish("abc", 0, "  ", false))
    }

    @Test fun powerSaveHold() {
        assertTrue(PowerSaveLogic.shouldHold(true, true))
        assertFalse(PowerSaveLogic.shouldHold(true, false))
        assertFalse(PowerSaveLogic.shouldHold(false, true))
    }
}
