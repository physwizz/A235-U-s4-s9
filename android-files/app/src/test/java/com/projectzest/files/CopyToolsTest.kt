package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

/** Twelfth batch: Shizuku rules, junk finder, name clashes, copy / move / zip engine with hash check, speed text, readers, fonts. Plain JVM. */
class CopyToolsTest {
    private fun tmp(): File = Files.createTempDirectory("zile12").toFile().also { it.deleteOnExit() }
    private fun File.write(rel: String, text: String, time: Long? = null): File {
        val f = File(this, rel); f.parentFile.mkdirs(); f.writeText(text); if (time != null) f.setLastModified(time); return f
    }

    private fun engine(ctl: JobControl = JobControl(), verify: Boolean = true, min: Long = 0L, bytes: ((Long) -> Unit) = {}) =
        CopyEngine(ctl, verify, min, bytes)

    // ---------------------------------------------------------------- Shizuku
    @Test fun shizuku_status_order() {
        assertEquals(ShizukuStatus.NOT_INSTALLED, ShizukuLogic.status(false, false, false, false))
        assertEquals(ShizukuStatus.NOT_RUNNING, ShizukuLogic.status(true, false, false, false))
        assertEquals(ShizukuStatus.TOO_OLD, ShizukuLogic.status(true, true, true, true))
        assertEquals(ShizukuStatus.NEED_PERMISSION, ShizukuLogic.status(true, true, false, false))
        assertEquals(ShizukuStatus.READY, ShizukuLogic.status(true, true, false, true))
    }

    @Test fun android_data_needs_elevation_from_android_11() {
        assertTrue(ShizukuLogic.needsElevation("/storage/emulated/0/Android/data", 30))
        assertTrue(ShizukuLogic.needsElevation("/storage/emulated/0/Android/obb/com.x/main.obb", 33))
        assertFalse(ShizukuLogic.needsElevation("/storage/emulated/0/Android/media/com.x", 33))
        assertFalse(ShizukuLogic.needsElevation("/storage/emulated/0/Android/data", 29))
        assertFalse(ShizukuLogic.needsElevation("/storage/emulated/0/Download", 34))
        assertFalse(ShizukuLogic.needsElevation("/sdcard/MyAndroid/data", 34))
    }

    @Test fun shizuku_uid() {
        assertEquals(2000, ShizukuLogic.parseUid("uid=2000(shell) gid=2000(shell) groups=..."))
        assertEquals(0, ShizukuLogic.parseUid("uid=0(root) gid=0(root)"))
        assertNull(ShizukuLogic.parseUid("nothing"))
        assertEquals("shell (2000)", ShizukuLogic.uidLabel(2000))
        assertTrue(ShizukuLogic.canReachAppData(0))
        assertFalse(ShizukuLogic.canReachAppData(2000))
    }

    // ---------------------------------------------------------------- names, text
    @Test fun unique_names() {
        assertEquals("a.txt", Names.unique("a.txt") { false })
        assertEquals("a (1).txt", Names.unique("a.txt") { it == "a.txt" })
        assertEquals("a (2).txt", Names.unique("a.txt") { it == "a.txt" || it == "a (1).txt" })
        assertEquals("dir (1)", Names.unique("dir") { it == "dir" })
        assertEquals(".hidden (1)", Names.unique(".hidden") { it == ".hidden" })
    }

    @Test fun speed_and_eta() {
        var t = 0L
        val m = RateMeter(5000) { t }
        assertEquals(0L, m.speed())
        m.add(0); t = 1000; m.add(10_000_000)
        assertEquals(10_000_000L, m.speed())
        assertEquals(3L, m.etaSeconds(30_000_000))
        t = 20_000; m.add(10_000_000)   // stalled for a long time: the old fast samples fall out of the window
        t = 21_000; m.add(10_000_000)
        assertEquals(0L, m.speed())
        assertNull(m.etaSeconds(5))
    }

    @Test fun job_text() {
        assertEquals("45%  ·  12.3 MB/s  ·  2m 5s left", JobText.line(45, 100, (12.3 * 1024 * 1024).toLong(), 125))
        assertEquals("0%", JobText.line(0, 0, 0, null))
        assertEquals("5s", JobText.duration(5))
        assertEquals("1h 1m", JobText.duration(3700))
        assertEquals("1.5 KB", Sizes.human(1536))
        assertEquals("100 MB", Sizes.human(100L * 1024 * 1024))
    }

    // ---------------------------------------------------------------- clashes
    private fun clash(name: String, srcDir: Boolean = false, dstDir: Boolean = false) = ConflictPlan.Clash("/s/$name", name, srcDir, dstDir)

    @Test fun merge_only_for_folders() {
        assertTrue(Resolution.MERGE in ConflictPlan.choices(clash("d", true, true)))
        assertFalse(Resolution.MERGE in ConflictPlan.choices(clash("f")))
        assertFalse(Resolution.MERGE in ConflictPlan.choices(clash("m", true, false)))
    }

    @Test fun apply_to_all_covers_the_rest() {
        val ch = ConflictPlan.Chooser(listOf(clash("a"), clash("b"), clash("c")))
        assertEquals("a", ch.current?.name)
        ch.choose(Resolution.SKIP, true)
        assertTrue(ch.done)
        assertEquals(Resolution.SKIP, ch.decisions["/s/c"])
    }

    @Test fun without_apply_to_all_each_one_is_asked() {
        val ch = ConflictPlan.Chooser(listOf(clash("a"), clash("b")))
        ch.choose(Resolution.REPLACE, false)
        assertFalse(ch.done)
        assertEquals("b", ch.current?.name)
        ch.choose(Resolution.KEEP_BOTH, false)
        assertTrue(ch.done)
        assertEquals(Resolution.REPLACE, ch.decisions["/s/a"])
        assertEquals(Resolution.KEEP_BOTH, ch.decisions["/s/b"])
    }

    @Test fun merge_for_all_folders_still_asks_about_files() {
        val ch = ConflictPlan.Chooser(listOf(clash("d1", true, true), clash("f1"), clash("d2", true, true)))
        ch.choose(Resolution.MERGE, true)
        assertEquals("f1", ch.current?.name)           // a file is not covered by "merge for all"
        ch.choose(Resolution.SKIP, false)
        assertTrue(ch.done)
        assertEquals(Resolution.MERGE, ch.decisions["/s/d2"])
    }

    @Test fun a_file_answer_for_all_also_covers_folders_except_merge() {
        val ch = ConflictPlan.Chooser(listOf(clash("f1"), clash("d1", true, true)))
        ch.choose(Resolution.KEEP_BOTH, true)
        assertTrue(ch.done)
        assertEquals(Resolution.KEEP_BOTH, ch.decisions["/s/d1"])
    }

    @Test fun abort_and_no_clashes() {
        assertTrue(ConflictPlan.Chooser(emptyList()).done)
        val ch = ConflictPlan.Chooser(listOf(clash("a")))
        ch.abort()
        assertTrue(ch.aborted)
        assertFalse(ch.done)
    }

    // ---------------------------------------------------------------- engine
    @Test fun copy_file_with_hash_check_and_time() {
        val d = tmp(); val dst = File(d, "out").apply { mkdirs() }
        val src = d.write("src/a.bin", "x".repeat(10000), 1_000_000_000_000L)
        val seen = ArrayList<Long>()
        val e = engine(bytes = { seen.add(it) })
        e.run(listOf(src), dst, false, emptyMap())
        assertTrue(e.out.ok)
        assertEquals(1, e.out.verified)
        assertEquals(10000L, seen.sum())
        assertEquals("x".repeat(10000), File(dst, "a.bin").readText())
        assertEquals(1_000_000_000_000L, File(dst, "a.bin").lastModified())
        assertTrue(src.exists())
        assertTrue(dst.listFiles()!!.none { it.name.endsWith(".zile-part") })
    }

    @Test fun small_files_are_not_hashed_under_the_limit() {
        val d = tmp(); val dst = File(d, "out")
        val src = d.write("a.txt", "tiny")
        val e = engine(min = 1_000_000L)
        e.run(listOf(src), dst, false, emptyMap())
        assertEquals(0, e.out.verified)
        assertEquals(1, e.out.copied)
        val off = engine(verify = false, min = 0)
        off.run(listOf(src), File(d, "out2"), false, emptyMap())
        assertEquals(0, off.out.verified)
    }

    @Test fun move_removes_the_source_only_after_success() {
        val d = tmp(); val dst = File(d, "out")
        val src = d.write("a/f.txt", "data")
        val e = engine()
        e.run(listOf(File(d, "a")), dst, true, emptyMap())
        assertTrue(e.out.ok)
        assertFalse(src.exists())
        assertEquals("data", File(dst, "a/f.txt").readText())
    }

    @Test fun clash_keep_both_skip_replace() {
        val d = tmp(); val dst = File(d, "out")
        dst.write("a.txt", "old")
        val src = d.write("src/a.txt", "new")
        // keep both
        engine().also { it.run(listOf(src), dst, false, mapOf(src.path to Resolution.KEEP_BOTH)) }
        assertEquals("old", File(dst, "a.txt").readText())
        assertEquals("new", File(dst, "a (1).txt").readText())
        // skip
        val e = engine(); e.run(listOf(src), dst, false, mapOf(src.path to Resolution.SKIP))
        assertEquals(1, e.out.skipped)
        assertFalse(File(dst, "a (2).txt").exists())
        // replace
        engine().run(listOf(src), dst, false, mapOf(src.path to Resolution.REPLACE))
        assertEquals("new", File(dst, "a.txt").readText())
        assertTrue(dst.listFiles()!!.none { it.name.contains(".zile-") })
    }

    @Test fun a_clash_without_a_decision_never_overwrites() {
        val d = tmp(); val dst = File(d, "out")
        dst.write("a.txt", "old")
        val src = d.write("src/a.txt", "new")
        engine().run(listOf(src), dst, false, emptyMap())
        assertEquals("old", File(dst, "a.txt").readText())
        assertEquals("new", File(dst, "a (1).txt").readText())
    }

    @Test fun merge_replaces_only_when_the_source_is_newer() {
        val d = tmp(); val dst = File(d, "out")
        dst.write("p/old_wins.txt", "dst-new", 2_000_000_000_000L)
        dst.write("p/src_wins.txt", "dst-old", 1_000_000_000_000L)
        dst.write("p/only_dst.txt", "keep")
        d.write("s/p/old_wins.txt", "src-old", 1_500_000_000_000L)
        d.write("s/p/src_wins.txt", "src-new", 1_800_000_000_000L)
        d.write("s/p/only_src.txt", "added")
        val src = File(d, "s/p")
        val e = engine(); e.run(listOf(src), dst, false, mapOf(src.path to Resolution.MERGE))
        assertEquals("dst-new", File(dst, "p/old_wins.txt").readText())
        assertEquals("src-new", File(dst, "p/src_wins.txt").readText())
        assertEquals("keep", File(dst, "p/only_dst.txt").readText())
        assertEquals("added", File(dst, "p/only_src.txt").readText())
        assertTrue(File(d, "s/p/only_src.txt").exists())   // copy, not move
    }

    @Test fun merge_move_keeps_the_source_files_that_were_skipped() {
        val d = tmp(); val dst = File(d, "out")
        dst.write("p/same.txt", "dst-new", 2_000_000_000_000L)
        d.write("s/p/same.txt", "src-old", 1_000_000_000_000L)
        d.write("s/p/moved.txt", "m")
        val src = File(d, "s/p")
        engine().run(listOf(src), dst, true, mapOf(src.path to Resolution.MERGE))
        assertEquals("m", File(dst, "p/moved.txt").readText())
        assertTrue(File(d, "s/p/same.txt").exists())        // skipped: still in the source folder
        assertFalse(File(d, "s/p/moved.txt").exists())
    }

    @Test fun folder_into_itself_is_refused() {
        val d = tmp()
        d.write("a/f.txt", "x")
        val e = engine(); e.run(listOf(File(d, "a")), File(d, "a/sub"), false, emptyMap())
        assertEquals(1, e.out.errors.size)
        assertFalse(File(d, "a/sub/a").exists())
    }

    @Test fun cancel_leaves_no_part_file() {
        val d = tmp(); val dst = File(d, "out")
        val src = d.write("big.bin", "y".repeat(2_000_000))
        val ctl = JobControl()
        var n = 0L
        val e = engine(ctl, bytes = { n += it; if (n > 300_000) ctl.cancel() })
        try { e.run(listOf(src), dst, false, emptyMap()); org.junit.Assert.fail("should cancel") } catch (c: JobCancelled) { }
        assertTrue(dst.listFiles().orEmpty().isEmpty())
        assertTrue(src.exists())
    }

    @Test fun pause_waits_and_resume_continues() {
        val d = tmp(); val dst = File(d, "out")
        val src = d.write("a.bin", "z".repeat(1_000_000))
        val ctl = JobControl()
        ctl.pause()
        var finished = false
        val t = Thread { engine(ctl).run(listOf(src), dst, false, emptyMap()); finished = true }
        t.start()
        Thread.sleep(400)
        assertFalse(finished)
        ctl.resume()
        t.join(5000)
        assertTrue(finished)
        assertEquals(1_000_000L, File(dst, "a.bin").length())
    }

    @Test fun symlinks_are_skipped_not_followed() {
        val d = tmp(); val dst = File(d, "out")
        d.write("s/real.txt", "r")
        try { Files.createSymbolicLink(File(d, "s/link").toPath(), File(d, "s").toPath()) } catch (e: Exception) { return }
        val e = engine(); e.run(listOf(File(d, "s")), dst, false, emptyMap())
        assertTrue(File(dst, "s/real.txt").exists())
        assertFalse(File(dst, "s/link").exists())
        assertEquals(1, e.out.skipped)
        assertEquals(1L, Sizes.total(File(d, "s")))
    }

    @Test fun zip_with_progress_and_cancel() {
        val d = tmp()
        d.write("src/a.txt", "aaa"); d.write("src/sub/b.txt", "bbbb")
        val out = File(d, "x.zip")
        var n = 0L
        assertNull(CopyEngine.zip(listOf(File(d, "src")), out, JobControl(), { n += it }))
        assertEquals(7L, n)
        ZipFile(out).use { z ->
            val names = z.entries().asSequence().map { it.name }.toSet()
            assertTrue("src/a.txt" in names && "src/sub/b.txt" in names && "src/sub/" in names)
        }
        assertFalse(File(d, "x.zip.zile-part").exists())
        val ctl = JobControl(); ctl.cancel()
        try { CopyEngine.zip(listOf(File(d, "src")), File(d, "y.zip"), ctl, {}); org.junit.Assert.fail() } catch (c: JobCancelled) { }
        assertFalse(File(d, "y.zip").exists() || File(d, "y.zip.zile-part").exists())
    }

    @Test fun sha256_known_value() {
        val d = tmp()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Hash.sha256(d.write("a", "abc")))
    }

    // ---------------------------------------------------------------- junk finder
    @Test fun junk_parse_filters_protected_and_keep_files() {
        val out = """
            E|/sdcard/empty
            E|/sdcard
            Z|/sdcard/a.txt
            Z|/sdcard/Pictures/.nomedia
            Z|/sdcard/Android/data/com.x/files/z.txt
            E|/sdcard/.ZestTrash/e
            L|/sdcard/Download/broken
            E|/sdcard/empty
        """.trimIndent()
        val r = JunkFinder.parse(out, "/sdcard")
        assertEquals(
            listOf(JunkFinder.Junk(JunkFinder.Kind.EMPTY_DIR, "/sdcard/empty"), JunkFinder.Junk(JunkFinder.Kind.BROKEN_LINK, "/sdcard/Download/broken"),
                JunkFinder.Junk(JunkFinder.Kind.ZERO_FILE, "/sdcard/a.txt")),
            r,   // grouped by kind (folders, links, files), then by path
        )
        assertEquals(3, r.size)
    }

    @Test fun junk_script_quotes_the_root() {
        val s = JunkFinder.script("/sdcard/it's")
        assertTrue(s.contains("'/sdcard/it'\\''s'"))
        assertTrue(s.contains("-type d -empty") && s.contains("-type f -empty") && s.contains("-type l"))
    }

    @Test fun junk_script_really_finds_things() {
        val d = tmp()
        File(d, "emptydir").mkdirs()
        d.write("zero.txt", "").also { }
        d.write("keep/.nomedia", "")
        d.write("full.txt", "x")
        try { Files.createSymbolicLink(File(d, "dead").toPath(), File(d, "nowhere").toPath()) } catch (e: Exception) { return }
        val p = ProcessBuilder("sh", "-c", JunkFinder.script(d.path)).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText(); p.waitFor()
        val r = JunkFinder.parse(out, d.path)
        assertEquals(setOf(File(d, "emptydir").path, File(d, "zero.txt").path, File(d, "dead").path), r.map { it.path }.toSet())
    }

    @Test fun leftovers_are_uninstalled_package_names() {
        assertTrue(JunkFinder.looksLikePackage("com.example.app"))
        assertTrue(JunkFinder.looksLikePackage("org.a_b.c1"))
        assertFalse(JunkFinder.looksLikePackage("WhatsApp"))
        assertFalse(JunkFinder.looksLikePackage(".nomedia"))
        assertFalse(JunkFinder.looksLikePackage("1com.x"))
        val l = JunkFinder.leftovers("/sdcard/Android/data/", listOf("com.gone.app", "com.here.app", "cache", ".nomedia"), setOf("com.here.app"))
        assertEquals(listOf("/sdcard/Android/data/com.gone.app"), l.map { it.path })
        assertEquals(JunkFinder.Kind.LEFTOVER, l[0].kind)
    }

    @Test fun du_parse_and_sizes() {
        val m = JunkFinder.parseDu("12\t/a/b\n0\t/c\nbad\n4\t/d e")
        assertEquals(12L * 1024, m["/a/b"])
        assertEquals(4L * 1024, m["/d e"])
        val items = JunkFinder.withSizes(listOf(JunkFinder.Junk(JunkFinder.Kind.LEFTOVER, "/a/b")), m)
        assertEquals(12L * 1024, JunkFinder.totalSize(items))
        assertTrue(JunkFinder.duScript(listOf("/x y")).contains("'/x y'"))
    }

    // ---------------------------------------------------------------- readers
    @Test fun reader_kinds() {
        assertEquals(Reader.Kind.COMIC, Reader.kindOf("Book.CBZ"))
        assertEquals(Reader.Kind.PDF, Reader.kindOf("a.pdf"))
        assertEquals(Reader.Kind.FONT, Reader.kindOf("x.otf"))
        assertNull(Reader.kindOf("a.zip"))
        assertNull(Reader.kindOf("noext"))
    }

    @Test fun comic_pages_in_natural_order() {
        val names = listOf("p10.jpg", "p2.jpg", "p1.JPG", "__MACOSX/p1.jpg", "folder/", ".hidden.png", "readme.txt", "p02b.png")
        assertEquals(listOf("p1.JPG", "p2.jpg", "p02b.png", "p10.jpg"), Reader.pages(names))
        assertTrue(Reader.naturalCompare("a9", "a10") < 0)
        assertTrue(Reader.naturalCompare("a010", "a10") == 0)
        assertTrue(Reader.naturalCompare("a", "a1") < 0)
    }

    @Test fun sample_size_stays_at_least_screen_size() {
        assertEquals(1, Reader.sampleSize(1000, 1500, 1080, 2000))
        assertEquals(4, Reader.sampleSize(4000, 6000, 1000, 1500))
        assertEquals(1, Reader.sampleSize(0, 0, 100, 100))
    }

    private fun fakeFont(family: String, style: String, full: String, glyphs: Int, sfnt: Int = 0x00010000): ByteArray {
        fun utf16(s: String) = s.toByteArray(Charsets.UTF_16BE)
        val strings = listOf(1 to family, 2 to style, 4 to full, 5 to "Version 1.5")
        val strBlob = ByteArrayOutputStream()
        val recs = ArrayList<IntArray>()
        for ((id, s) in strings) { val b = utf16(s); recs.add(intArrayOf(3, 1, 0x409, id, b.size, strBlob.size())); strBlob.write(b) }
        val nameTab = ByteArrayOutputStream()
        DataOutputStream(nameTab).apply {
            writeShort(0); writeShort(recs.size); writeShort(6 + 12 * recs.size)
            recs.forEach { r -> r.forEach { writeShort(it) } }
            write(strBlob.toByteArray())
        }
        val maxp = ByteArrayOutputStream().also { DataOutputStream(it).apply { writeInt(0x00005000); writeShort(glyphs) } }
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(sfnt); writeShort(2); writeShort(0); writeShort(0); writeShort(0)
            val dirEnd = 12 + 2 * 16
            writeInt(0x6D617870); writeInt(0); writeInt(dirEnd); writeInt(maxp.size())
            writeInt(0x6E616D65); writeInt(0); writeInt(dirEnd + maxp.size()); writeInt(nameTab.size())
            write(maxp.toByteArray()); write(nameTab.toByteArray())
        }
        return out.toByteArray()
    }

    @Test fun font_info_is_read_from_the_name_table() {
        val d = tmp()
        val f = File(d, "a.ttf"); f.writeBytes(fakeFont("Zile Sans", "Bold", "Zile Sans Bold", 321))
        val i = FontInfo.parse(f)
        assertNotNull(i)
        assertEquals("Zile Sans", i!!.family)
        assertEquals("Bold", i.style)
        assertEquals("Zile Sans Bold", i.fullName)
        assertEquals("Version 1.5", i.version)
        assertEquals(321, i.glyphs)
        assertFalse(i.cff)
        val o = File(d, "b.otf"); o.writeBytes(fakeFont("X", "Regular", "X", 5, 0x4F54544F))
        assertTrue(FontInfo.parse(o)!!.cff)
    }

    @Test fun font_info_rejects_garbage() {
        val d = tmp()
        assertNull(FontInfo.parse(d.write("a.ttf", "this is not a font at all")))
        assertNull(FontInfo.parse(File(d, "missing.ttf")))
        assertNull(FontInfo.parse(d.write("short.ttf", "ab")))
        val cut = File(d, "cut.ttf"); cut.writeBytes(fakeFont("A", "B", "C", 1).copyOf(40))
        assertTrue(FontInfo.parse(cut)?.let { it.family.isEmpty() } ?: true)   // truncated: no crash, nothing invented
    }
}
