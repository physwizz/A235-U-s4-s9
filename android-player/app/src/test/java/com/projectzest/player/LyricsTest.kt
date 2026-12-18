package com.projectzest.player

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {
    @Test fun parsesBasicTimestamps() {
        val l = parseLrc("[00:12.50]hello\n[01:02]world\n[ar:Someone]\n[ti:Song]")
        assertEquals(listOf(LyricLine(12_500, "hello"), LyricLine(62_000, "world")), l)
    }

    @Test fun supportsSeveralTimestampsOnOneLine() {
        val l = parseLrc("[00:10.00][00:40.00]chorus\n[00:20.00]verse")
        assertEquals(listOf(10_000L to "chorus", 20_000L to "verse", 40_000L to "chorus"), l.map { it.timeMs to it.text })
    }

    @Test fun appliesOffsetAndNeverGoesNegative() {
        val l = parseLrc("[offset:+500]\n[00:00.20]a\n[00:05.00]b")
        assertEquals(listOf(0L, 4_500L), l.map { it.timeMs })
        assertEquals(5_500L, parseLrc("[offset:-500]\n[00:05.00]b").first().timeMs)
    }

    @Test fun stripsEnhancedWordTags() =
        assertEquals("one two", parseLrc("[00:01.00]<00:01.00>one <00:01.50>two").first().text)

    @Test fun threeDigitFractionAndColonSeparator() {
        assertEquals(1_234L, parseLrc("[00:01.234]x").first().timeMs)
        assertEquals(1_340L, parseLrc("[00:01:34]x").first().timeMs)
    }

    @Test fun plainTextBecomesUnsyncedLines() {
        val l = parseLyricsText("first\n\n  second  \n")
        assertEquals(listOf(LyricLine(UNSYNCED, "first"), LyricLine(UNSYNCED, "second")), l)
        assertEquals(-1, currentLyricIndex(l, 10_000))
    }

    @Test fun currentLineFollowsPosition() {
        val l = parseLrc("[00:10.00]a\n[00:20.00]b")
        assertEquals(-1, currentLyricIndex(l, 5_000))
        assertEquals(0, currentLyricIndex(l, 10_000))
        assertEquals(1, currentLyricIndex(l, 99_000))
    }

    @Test fun decodesUtf8AndFallsBackToWindows1256() {
        assertEquals("أهلا", decodeLyricBytes("أهلا".toByteArray(Charsets.UTF_8)))
        assertEquals("أهلا", decodeLyricBytes("أهلا".toByteArray(java.nio.charset.Charset.forName("windows-1256"))))
        assertEquals("hi", decodeLyricBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hi".toByteArray()))
    }

    private fun syncsafe(n: Int) = byteArrayOf(((n shr 21) and 0x7F).toByte(), ((n shr 14) and 0x7F).toByte(), ((n shr 7) and 0x7F).toByte(), (n and 0x7F).toByte())

    private fun id3(vararg frames: Pair<String, ByteArray>, major: Int = 3): ByteArray {
        val body = ByteArrayOutputStream()
        for ((id, data) in frames) {
            body.write(id.toByteArray(Charsets.ISO_8859_1))
            if (major == 4) body.write(syncsafe(data.size)) else body.write(byteArrayOf(0, 0, ((data.size shr 8) and 0xFF).toByte(), (data.size and 0xFF).toByte()))
            body.write(byteArrayOf(0, 0))
            body.write(data)
        }
        body.write(ByteArray(16))   // padding
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray()); out.write(major); out.write(0); out.write(0)
        out.write(syncsafe(body.size())); out.write(body.toByteArray())
        out.write(byteArrayOf(1, 2, 3))   // بداية الصوت
        return out.toByteArray()
    }

    private fun uslt(text: String, enc: Int = 3): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(enc); o.write("eng".toByteArray()); o.write(0)   // descriptor فاضي
        o.write(text.toByteArray(Charsets.UTF_8))
        return o.toByteArray()
    }

    @Test fun readsUsltFromId3v23() {
        val tag = id3("TIT2" to byteArrayOf(3, 'x'.code.toByte()), "USLT" to uslt("[00:01.00]مرحبا"))
        assertEquals("[00:01.00]مرحبا", readEmbeddedLyrics(ByteArrayInputStream(tag)))
    }

    @Test fun readsUsltFromId3v24() {
        val tag = id3("USLT" to uslt("line one\nline two"), major = 4)
        assertEquals("line one\nline two", readEmbeddedLyrics(ByteArrayInputStream(tag)))
    }

    @Test fun noLyricsFrameReturnsNull() {
        assertNull(readEmbeddedLyrics(ByteArrayInputStream(id3("TIT2" to byteArrayOf(3, 'x'.code.toByte())))))
        assertNull(readEmbeddedLyrics(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6))))
    }

    private fun le32(n: Int) = byteArrayOf((n and 0xFF).toByte(), ((n shr 8) and 0xFF).toByte(), ((n shr 16) and 0xFF).toByte(), ((n shr 24) and 0xFF).toByte())

    @Test fun readsLyricsFromFlacVorbisComment() {
        val vendor = "zest".toByteArray()
        val c1 = "TITLE=Song".toByteArray()
        val c2 = "LYRICS=la la la".toByteArray()
        val vc = ByteArrayOutputStream().apply {
            write(le32(vendor.size)); write(vendor); write(le32(2))
            write(le32(c1.size)); write(c1); write(le32(c2.size)); write(c2)
        }.toByteArray()
        val flac = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray())
            write(byteArrayOf(0, 0, 0, 2, 9, 9))                                   // STREAMINFO وهمي (طوله 2)
            write(byteArrayOf((0x80 or 4).toByte(), 0, ((vc.size shr 8) and 0xFF).toByte(), (vc.size and 0xFF).toByte()))
            write(vc)
        }.toByteArray()
        assertEquals("la la la", readEmbeddedLyrics(ByteArrayInputStream(flac)))
    }
}
