package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatLogicTest {
    private fun flat(kind: Kind, q: String) = FormatLogic.args(kind, q).flatten()

    @Test fun mp3ExtractsAudioAndEmbedsCover() {
        val a = flat(Kind.AUDIO, "mp3")
        assertTrue("-x" in a)
        assertEquals("mp3", a[a.indexOf("--audio-format") + 1])
        assertTrue("--embed-thumbnail" in a)
    }

    @Test fun m4aSkipsThumbnailEmbedding() {
        val a = flat(Kind.AUDIO, "m4a")
        assertEquals("m4a", a[a.indexOf("--audio-format") + 1])
        assertFalse("--embed-thumbnail" in a)
    }

    @Test fun videoCapsHeightAndMergesToMp4() {
        val a = flat(Kind.VIDEO, "720")
        assertTrue(a[a.indexOf("-f") + 1].contains("height<=720"))
        assertEquals("mp4", a[a.indexOf("--merge-output-format") + 1])
    }

    @Test fun bestVideoHasNoHeightLimit() =
        assertFalse(FormatLogic.videoSelector(0).contains("height<="))

    @Test fun badVideoQualityFallsBackTo720() =
        assertTrue(flat(Kind.VIDEO, "abc").any { it.contains("height<=720") })

    @Test fun safeFileNameRemovesForbiddenCharacters() =
        assertEquals("a_b_c_d", FormatLogic.safeFileName("a/b:c*d"))

    @Test fun safeFileNameKeepsArabic() =
        assertEquals("أغنية جميلة", FormatLogic.safeFileName("  أغنية   جميلة.. "))

    @Test fun safeFileNameNeverEmptyAndBounded() {
        assertEquals("download", FormatLogic.safeFileName("..."))
        assertEquals(50, FormatLogic.safeFileName("x".repeat(200), 50).length)
    }

    @Test fun mimeTypes() {
        assertEquals("audio/mpeg", FormatLogic.mimeFor("MP3", Kind.AUDIO))
        assertEquals("video/mp4", FormatLogic.mimeFor("mp4", Kind.VIDEO))
        assertEquals("audio/webm", FormatLogic.mimeFor("webm", Kind.AUDIO))
        assertEquals("video/webm", FormatLogic.mimeFor("webm", Kind.VIDEO))
    }

    @Test fun cleanErrorKeepsLastErrorLineWithoutAnsi() {
        val raw = "WARNING: x\n\u001B[0;31mERROR:\u001B[0m [youtube] abc: Video unavailable\n"
        assertEquals("[youtube] abc: Video unavailable", FormatLogic.cleanError(raw))
    }

    @Test fun cleanErrorHandlesEmptyAndLong() {
        assertEquals("unknown error", FormatLogic.cleanError(null))
        assertEquals(221, FormatLogic.cleanError("ERROR: " + "y".repeat(500)).length)
    }

    @Test fun etaAndDurationFormatting() {
        assertEquals("45s", FormatLogic.formatEta(45))
        assertEquals("2m 5s", FormatLogic.formatEta(125))
        assertEquals("1h 1m", FormatLogic.formatEta(3660))
        assertEquals("3:05", FormatLogic.formatDuration(185))
        assertEquals("1:01:01", FormatLogic.formatDuration(3661))
        assertEquals("", FormatLogic.formatDuration(0))
    }
}
