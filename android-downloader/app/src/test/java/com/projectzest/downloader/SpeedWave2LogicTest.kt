package com.projectzest.downloader

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedWave2LogicTest {
    private fun tmpDir(): File = java.nio.file.Files.createTempDirectory("zest").toFile()

    // ---------- قوايم التشغيل على دفعات ----------
    @Test fun needsMoreOnlyWhenFirstBatchIsFull() {
        assertTrue(PlaylistBatchLogic.needsMore(PlaylistBatchLogic.FIRST))
        assertFalse(PlaylistBatchLogic.needsMore(PlaylistBatchLogic.FIRST - 1))
        assertFalse(PlaylistBatchLogic.needsMore(0))
    }

    @Test fun mergeKeepsUserChoiceAndPicksOnlyNewDefaults() {
        val shown = listOf("a", "b", "c")
        val full = listOf("a", "b", "c", "d", "e")
        // المستخدم شال b ومسك a و c
        val merged = PlaylistBatchLogic.mergePicked(shown, full, setOf("a", "c")) { it != "e" }
        assertEquals(setOf("a", "c", "d"), merged)
    }

    @Test fun mergeDropsPicksThatVanished() {
        val merged = PlaylistBatchLogic.mergePicked(listOf("a", "b"), listOf("a", "x"), setOf("a", "b")) { true }
        assertEquals(setOf("a", "x"), merged)
    }

    // ---------- غلاف MP3 ----------
    @Test fun youtubeCoverCandidatesUseHq720ThenMq() {
        val c = CoverPlanLogic.candidates("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg")
        assertEquals(listOf("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"), c)
        assertEquals(c, CoverPlanLogic.candidates("https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/maxresdefault.webp"))
    }

    @Test fun otherSitesUseTheirOwnThumbnail() {
        assertEquals(listOf("https://cdn.example.com/a.jpg"), CoverPlanLogic.candidates("https://cdn.example.com/a.jpg"))
        assertTrue(CoverPlanLogic.candidates(null).isEmpty())
        assertTrue(CoverPlanLogic.candidates("file:///x.png").isEmpty())
    }

    @Test fun ytDlpEmbedsOnlyWhenWeDoNotHandleTheCover() {
        val t = "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"
        assertFalse(CoverPlanLogic.ytDlpEmbeds(false, true, false, t))   // إحنا بنجيبه
        assertTrue(CoverPlanLogic.ytDlpEmbeds(false, false, false, t))   // الميزة مقفولة
        assertTrue(CoverPlanLogic.ytDlpEmbeds(false, true, true, t))     // بروكسي
        assertTrue(CoverPlanLogic.ytDlpEmbeds(false, true, false, null)) // مفيش رابط صورة
        assertFalse(CoverPlanLogic.ytDlpEmbeds(true, false, false, t))   // المستخدم اختار غلاف
    }

    @Test fun mp3OnlyGetsCover() {
        assertTrue(CoverPlanLogic.isMp3(Kind.AUDIO, "mp3"))
        assertFalse(CoverPlanLogic.isMp3(Kind.AUDIO, "m4a"))
        assertFalse(CoverPlanLogic.isMp3(Kind.VIDEO, "720"))
    }

    @Test fun jpegMagic() {
        assertTrue(CoverPlanLogic.isJpeg(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertFalse(CoverPlanLogic.isJpeg("RIFFxxxxWEBP".toByteArray()))
    }

    @Test fun embedCoverFlagControlsYtDlpThumbnailArgs() {
        val on = FormatLogic.args(Kind.AUDIO, "mp3").map { it[0] }
        val off = FormatLogic.args(Kind.AUDIO, "mp3", embedCover = false).map { it[0] }
        assertTrue("--embed-thumbnail" in on && "--convert-thumbnails" in on)
        assertFalse("--embed-thumbnail" in off || "--convert-thumbnails" in off)
        assertTrue("--embed-metadata" in off && "--audio-format" in off)
    }

    private fun fakeMp3(): ByteArray {
        // ID3v2.3: إطار TIT2 واحد + "صوت"
        val title = byteArrayOf(0, 'H'.code.toByte(), 'i'.code.toByte())
        val frame = "TIT2".toByteArray() + byteArrayOf(0, 0, 0, title.size.toByte(), 0, 0) + title
        val tagSize = frame.size
        val head = "ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, 0, tagSize.toByte())
        return head + frame + ByteArray(5000) { (it % 251).toByte() }
    }

    @Test fun streamingApplyMatchesInMemoryReplace() {
        val dir = tmpDir()
        try {
            val mp3 = File(dir, "out.mp3").apply { writeBytes(fakeMp3()) }
            val jpg = File(dir, "cover.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { 7 }) }
            val expected = Id3Cover.replace(mp3.readBytes(), jpg.readBytes())
            Id3Cover.apply(mp3, jpg)
            assertArrayEquals(expected, mp3.readBytes())
            assertFalse(File(dir, "out.mp3.tmp").exists())
            // التاج القديم اتحفظ (TIT2) والغلاف دخل
            assertTrue(String(mp3.readBytes(), Charsets.ISO_8859_1).contains("TIT2"))
            assertTrue(String(mp3.readBytes(), Charsets.ISO_8859_1).contains("APIC"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun applyOnFileWithoutTagAddsOne() {
        val dir = tmpDir()
        try {
            val audio = ByteArray(4000) { 0x55 }
            val mp3 = File(dir, "out.mp3").apply { writeBytes(audio) }
            val jpg = File(dir, "c.jpg").apply { writeBytes(ByteArray(100) { 1 }) }
            Id3Cover.apply(mp3, jpg)
            val out = mp3.readBytes()
            assertEquals("ID3", String(out, 0, 3))
            assertArrayEquals(audio, out.copyOfRange(out.size - audio.size, out.size))
        } finally { dir.deleteRecursively() }
    }

    // ---------- التوازي الذكي ----------
    private fun sig(temp: Float = 30f, pct: Int = 80, charging: Boolean = false, saver: Boolean = false, running: Int = 3, waiting: Int = 2, speed: Float? = 5_000_000f) =
        AdaptiveParallelLogic.Signals(temp, pct, charging, saver, running, waiting, speed)

    @Test fun veryHotForcesSingle() = assertEquals(1, AdaptiveParallelLogic.effective(4, sig(temp = 46f)))

    @Test fun hotOrLowBatteryOrSaverEachReduceByOne() {
        assertEquals(2, AdaptiveParallelLogic.effective(3, sig(temp = 43f)))
        assertEquals(2, AdaptiveParallelLogic.effective(3, sig(pct = 10)))
        assertEquals(2, AdaptiveParallelLogic.effective(3, sig(saver = true)))
        assertEquals(1, AdaptiveParallelLogic.effective(3, sig(temp = 43f, pct = 10)))
        assertEquals(1, AdaptiveParallelLogic.effective(1, sig(temp = 43f)))
    }

    @Test fun lowBatteryWhileChargingIsFine() = assertEquals(3, AdaptiveParallelLogic.effective(3, sig(pct = 10, charging = true)))

    @Test fun slowAndCoolRaisesByOneOnly() {
        assertEquals(4, AdaptiveParallelLogic.effective(3, sig(speed = 100_000f)))
        assertEquals(3, AdaptiveParallelLogic.effective(3, sig(speed = 5_000_000f)))
        assertEquals(3, AdaptiveParallelLogic.effective(3, sig(speed = 100_000f, waiting = 0)))
        assertEquals(3, AdaptiveParallelLogic.effective(3, sig(speed = null)))
        assertEquals(ParallelLogic.MAX, AdaptiveParallelLogic.effective(ParallelLogic.MAX, sig(speed = 100_000f, running = ParallelLogic.MAX)))
    }

    @Test fun noRaiseWhenWarmOrBatteryMiddling() {
        assertEquals(3, AdaptiveParallelLogic.effective(3, sig(speed = 100_000f, temp = 39f)))
        assertEquals(3, AdaptiveParallelLogic.effective(3, sig(speed = 100_000f, pct = 30)))
    }

    // ---------- تفصيل المراحل ----------
    @Test fun stagesFormatAndExtractParse() {
        assertTrue(StageLogic2.analysis(40, 2100, 35, 412 * 1024L).endsWith(" · json 412KB"))
        assertEquals(StageLogic2.analysis(40, 2100, 35), StageLogic2.analysis(40, 2100, 35, -1))
        val s = StageLogic2.analysis(40, 2100, 35)
        assertEquals("engine 0.0s · extract 2.1s · sort 0.0s", s)
        assertEquals(2100L, PerfLogic.extractMs(s))
        assertEquals(0L, PerfLogic.extractMs(""))
    }

    @Test fun perfEntryKeepsStagesAcrossJson() {
        val e = PerfEntry(1, "youtube.com", 500, 3000, "race:mweb", false, true, stages = "engine 0.0s · extract 2.9s · sort 0.0s")
        assertEquals(listOf(e), PerfLogic.fromJson(PerfLogic.toJson(listOf(e))))
        val text = PerfLogic.format(listOf(e), "ENV")
        assertTrue(text.startsWith("ENV\n"))
        assertTrue("[engine 0.0s · extract 2.9s" in text)
        assertTrue("extract is 96% of analysis" in text)
    }

    @Test fun oldJsonWithoutStagesStillLoads() {
        val old = """[{"ts":1,"host":"a.com","pm":-1,"am":1000,"src":"single","cold":false,"ok":true,"note":""}]"""
        assertEquals("", PerfLogic.fromJson(old).single().stages)
    }

    @Test fun firstByteKeepsLastTenAndSummarises() {
        var csv: String? = null
        for (i in 1..12) csv = StageLogic2.pushFirstByte(csv, i * 100L)
        assertEquals(StageLogic2.FB_KEEP, csv!!.split(',').size)
        assertTrue(StageLogic2.firstByteSummary(csv).contains("n=10"))
        assertEquals("", StageLogic2.firstByteSummary(null))
        assertEquals("", StageLogic2.firstByteSummary("garbage"))
    }

    // ---------- كاش yt-dlp ----------
    @Test fun migrateMovesOldCacheOnce() {
        val root = tmpDir()
        try {
            val old = File(root, "cache/ytdlp").apply { mkdirs(); File(this, "a.json").writeText("x") }
            val new = File(root, "files/ytdlp")
            new.parentFile!!.mkdirs()
            CacheGuard.migrate(old, new)
            assertTrue(File(new, "a.json").isFile)
            assertFalse(old.exists())
            // لو الجديد موجود نمسح القديم من غير ما ندوس على الجديد
            val old2 = File(root, "cache2/ytdlp").apply { mkdirs(); File(this, "b.json").writeText("y") }
            CacheGuard.migrate(old2, new)
            assertFalse(old2.exists())
            assertFalse(File(new, "b.json").exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun trimOnlyWhenOverLimit() {
        val d = tmpDir()
        try {
            File(d, "a").writeBytes(ByteArray(1000))
            assertFalse(CacheGuard.trim(d, 5000))
            assertTrue(File(d, "a").exists())
            assertTrue(CacheGuard.trim(d, 500))
            assertFalse(d.exists())
        } finally { d.deleteRecursively() }
    }

    // ---------- فحص حزمة yt-dlp ----------
    private fun zip(f: File, vararg entries: String) {
        ZipOutputStream(f.outputStream()).use { z ->
            val rnd = java.util.Random(1)
            // بيانات عشوائية عشان الضغط ميصغّرش الملف تحت حد الفحص (200KB)
            entries.forEach { z.putNextEntry(ZipEntry(it)); z.write(ByteArray(300_000).also { b -> rnd.nextBytes(b) }); z.closeEntry() }
        }
    }

    @Test fun detectsLazyExtractorsInZip() {
        val d = tmpDir()
        try {
            zip(File(d, "yt-dlp"), "yt_dlp/__init__.py", PackageProbe.LAZY_ENTRY)
            assertEquals(true, PackageProbe.hasLazyExtractors(listOf(d)))
        } finally { d.deleteRecursively() }
    }

    @Test fun detectsMissingLazyExtractors() {
        val d = tmpDir()
        try {
            zip(File(d, "yt-dlp"), "yt_dlp/__init__.py")
            assertEquals(false, PackageProbe.hasLazyExtractors(listOf(d)))
        } finally { d.deleteRecursively() }
    }

    @Test fun unknownWhenNoPackageFound() {
        val d = tmpDir()
        try {
            File(d, "junk.bin").writeBytes(ByteArray(400_000))
            assertNull(PackageProbe.hasLazyExtractors(listOf(d, File(d, "missing"))))
            assertEquals("unknown", PackageProbe.label(null))
        } finally { d.deleteRecursively() }
    }
}
