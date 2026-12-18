package com.projectzest.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {
    // ───────── A-B ─────────
    @Test fun abCyclesAThenBThenClear() {
        val a = nextAb(AbRange(), 10_000)
        assertEquals(AbRange(a = 10_000), a)
        assertTrue(a.hasA && !a.active)
        val ab = nextAb(a, 25_000)
        assertEquals(AbRange(10_000, 25_000), ab)
        assertTrue(ab.active)
        assertEquals(AbRange(), nextAb(ab, 30_000))
    }

    @Test fun abResetsWhenBIsTooCloseToA() {
        assertEquals(AbRange(), nextAb(AbRange(a = 10_000), 10_200))
    }

    @Test fun abSeeksBackOnlyJustAfterB() {
        val r = AbRange(10_000, 20_000)
        assertNull(abSeekTarget(r, 19_900))
        assertEquals(10_000L, abSeekTarget(r, 20_050))
        assertNull(abSeekTarget(r, 20_000 + AB_WINDOW_MS + 1))   // المستخدم سحب لبعيد: منرجّعوش غصب
        assertNull(abSeekTarget(AbRange(a = 10_000), 50_000))     // B لسه متحددتش
    }

    // ───────── المجلدات المستبعدة ─────────
    @Test fun excludedFolderCoversSubfoldersButNotSiblings() {
        val ex = setOf("/sdcard/WhatsApp/Media/WhatsApp Audio")
        assertTrue(isExcluded("/sdcard/WhatsApp/Media/WhatsApp Audio", ex))
        assertTrue(isExcluded("/sdcard/WhatsApp/Media/WhatsApp Audio/Sent", ex))
        assertFalse(isExcluded("/sdcard/WhatsApp/Media/WhatsApp Audio Old", ex))
        assertFalse(isExcluded("/sdcard/Music", ex))
        assertFalse(isExcluded("/sdcard/Music", emptySet()))
    }

    @Test fun foldersRoundTrip() {
        val s = setOf("/a/b", "/c")
        assertEquals(s, decodeFolders(encodeFolders(s)))
        assertEquals(emptySet<String>(), decodeFolders(null))
        assertEquals(emptySet<String>(), decodeFolders(""))
    }

    // ───────── ثبات القوائم ─────────
    @Test fun pathsRoundTrip() {
        val m = mapOf(1L to "/m/a.mp3", 22L to "/m/b c.mp3")
        assertEquals(m, decodePaths(encodePaths(m)))
        assertEquals(emptyMap<Long, String>(), decodePaths(null))
        assertEquals(emptyMap<Long, String>(), decodePaths("garbage\nx\ty"))
    }

    @Test fun reconcileRemapsChangedIds() {
        val stored = mapOf(1L to "/m/a.mp3", 2L to "/m/b.mp3", 3L to "/m/c.mp3")
        // بعد إعادة الفحص: a بقت 101، b بقت 102، c اتمسحت، و id 3 بقى لملف تاني
        val idToPath = mapOf(101L to "/m/a.mp3", 102L to "/m/b.mp3", 3L to "/m/other.mp3")
        val pathToId = idToPath.entries.associate { it.value to it.key }
        assertEquals(listOf(101L, 102L, 3L), reconcileIds(listOf(1L, 2L, 3L), stored, idToPath, pathToId))
    }

    @Test fun reconcileKeepsHealthyAndUnknownIdsAndDedupes() {
        val stored = mapOf(1L to "/m/a.mp3")
        val idToPath = mapOf(1L to "/m/a.mp3")
        val pathToId = mapOf("/m/a.mp3" to 1L)
        assertEquals(listOf(1L, 9L), reconcileIds(listOf(1L, 9L, 1L), stored, idToPath, pathToId))
    }

    // ───────── M3U ─────────
    private val lib = listOf(
        M3uTrack(1, "/sdcard/Music/Rock/a.mp3", "Alpha", "Nova", 200_000),
        M3uTrack(2, "/sdcard/Music/Pop/b.mp3", "Beta", "Echo", 180_000),
        M3uTrack(3, "/sdcard/Music/Old/b.mp3", "Beta Live", "Echo", 190_000),
    )

    @Test fun buildThenParseRoundTrip() {
        val text = buildM3u(lib)
        assertTrue(text.startsWith("#EXTM3U\n"))
        assertTrue(text.contains("#EXTINF:200,Nova - Alpha\n/sdcard/Music/Rock/a.mp3\n"))
        val back = parseM3u(text)
        assertEquals(3, back.size)
        assertEquals(M3uEntry("/sdcard/Music/Rock/a.mp3", "Nova - Alpha"), back[0])
    }

    @Test fun parseHandlesBomCrlfBackslashesAndComments() {
        val t = "\uFEFF#EXTM3U\r\n# comment\r\n#EXTINF:10,X - Y\r\nC:\\Music\\y.mp3\r\n\r\nz.mp3\r\n"
        assertEquals(listOf(M3uEntry("C:/Music/y.mp3", "X - Y"), M3uEntry("z.mp3", "")), parseM3u(t))
    }

    @Test fun matchByPathThenNameThenTitle() {
        val entries = listOf(
            M3uEntry("/sdcard/Music/Rock/A.MP3"),               // مسار (مع اختلاف حالة الحروف)
            M3uEntry("D:/old/disk/b.mp3", "Echo - Beta"),       // اسم الملف مكرر => نرجع للعنوان
            M3uEntry("/other/path/none.mp3"),                   // مش موجودة
            M3uEntry("/x/a.mp3"),                               // اسم ملف فريد
        )
        val (ids, missed) = matchM3u(entries, lib)
        assertEquals(listOf(1L, 2L), ids)
        assertEquals(1, missed)
    }

    @Test fun safeFileNameStripsIllegalChars() {
        assertEquals("a_b_c", safeFileName("a/b:c"))
        assertEquals("playlist", safeFileName("  "))
    }

    // ───────── لون الغلاف ─────────
    private fun px(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun dominantColorPicksTheVividMajority() {
        val pixels = IntArray(100) { if (it < 70) px(220, 30, 40) else px(30, 40, 200) }
        val c = dominantColor(pixels)
        assertNotNull(c)
        assertEquals(220, (c!! shr 16) and 0xFF)
        assertEquals(40, c and 0xFF)
    }

    @Test fun dominantColorIgnoresGrayDarkAndTransparent() {
        val pixels = IntArray(50) { px(120, 120, 120) } + IntArray(50) { px(5, 5, 5) } + IntArray(10) { 0x00FF0000 }
        assertNull(dominantColor(pixels))
    }
}
