package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Performance profiles, boot.img viewer, system-app module, boot animation / fonts and app data helpers. Plain JVM. */
class BootTweaksToolsTest {

    // ================================================================ 4: performance profiles
    private val STATE_TEXT = """
        CPU|policy0|schedutil|conservative ondemand userspace powersave performance schedutil|300000|1800000|300000|1800000|300000 600000 900000 1200000 1800000
        CPU|policy6|walt|walt performance|500000|2400000|500000|2400000|
        CPU|bogus|x|x|1|2|1|2|
        VM|swappiness|60
        VM|vfs_cache_pressure|100
        IO|sda|none [mq-deadline] kyber
        IO|mmcblk0|[none] bfq
        ZRAM|2147483648|lzo [lz4] zstd
    """.trimIndent()

    private val state get() = PerfProfile.parse(STATE_TEXT)

    @Test fun state_lines_are_parsed_and_bad_ones_skipped() {
        val s = state
        assertEquals(listOf("policy0", "policy6"), s.cpus.map { it.policy })
        assertEquals(listOf(300000L, 600000L, 900000L, 1200000L, 1800000L), s.cpus[0].freqs)
        assertTrue(s.cpus[1].freqs.isEmpty())
        assertEquals(60, s.swappiness)
        assertEquals(100, s.cachePressure)
        assertEquals("mq-deadline", s.io["sda"]!!.current)
        assertEquals(listOf("none", "mq-deadline", "kyber"), s.io["sda"]!!.available)
        assertEquals(2147483648L, s.zramSize)
        assertEquals("lzo [lz4] zstd", s.zramAlgo)
    }

    @Test fun presets_are_valid_on_the_phone_they_were_built_from() {
        val s = state
        val presets = PerfProfile.presets(s)
        assertEquals(3, presets.size)
        for (p in presets) assertEquals(p.name, emptyList<String>(), PerfProfile.validate(p, s))
        val perf = presets.first { it.name == "Performance" }
        assertEquals("performance", perf.cpu["policy0"]!!.governor)
        val battery = presets.first { it.name == "Battery saver" }
        assertTrue(battery.cpu["policy0"]!!.max < 1800000L)
        assertTrue(battery.cpu["policy0"]!!.max in s.cpus[0].freqs)
    }

    @Test fun values_outside_what_the_kernel_offers_are_refused() {
        val s = state
        val base = PerfProfile.fromState("Mine", s)
        fun with(c: PerfProfile.CpuSet) = base.copy(cpu = mapOf("policy0" to c))
        assertTrue(PerfProfile.validate(with(PerfProfile.CpuSet("ondemand_x", 300000, 1800000)), s).isNotEmpty())
        assertTrue(PerfProfile.validate(with(PerfProfile.CpuSet("schedutil", 700000, 1800000)), s).isNotEmpty())   // not in the list
        assertTrue(PerfProfile.validate(with(PerfProfile.CpuSet("schedutil", 900000, 600000)), s).isNotEmpty())     // min above max
        assertTrue(PerfProfile.validate(with(PerfProfile.CpuSet("schedutil", 300000, 9999999)), s).isNotEmpty())    // above hardware
        assertTrue(PerfProfile.validate(base.copy(cpu = mapOf("policy9" to PerfProfile.CpuSet("walt", 1, 2))), s).isNotEmpty())
        assertTrue(PerfProfile.validate(base.copy(swappiness = 500), s).isNotEmpty())
        assertTrue(PerfProfile.validate(base.copy(io = "nope"), s).isNotEmpty())
        assertTrue(PerfProfile.validate(base.copy(name = "bad;name"), s).isNotEmpty())
        assertTrue(PerfProfile.validate(PerfProfile.Profile("Empty", emptyMap(), null, null, null), s).isNotEmpty())
        // a governor name that could carry shell text never gets through
        assertTrue(PerfProfile.validate(with(PerfProfile.CpuSet("a; reboot", 300000, 1800000)), s).isNotEmpty())
    }

    @Test fun commands_lower_the_minimum_first_and_only_touch_devices_that_offer_the_scheduler() {
        val s = state
        val p = PerfProfile.Profile("T", mapOf("policy0" to PerfProfile.CpuSet("performance", 900000, 1200000)), 30, 80, "bfq")
        val c = PerfProfile.commands(p, s)
        val paths = c.map { it.path.substringAfterLast('/') + "=" + it.value }
        assertEquals(
            listOf("scaling_governor=performance", "scaling_min_freq=300000", "scaling_max_freq=1200000", "scaling_min_freq=900000", "swappiness=30", "vfs_cache_pressure=80", "scheduler=bfq"),
            paths,
        )
        assertEquals("/sys/block/mmcblk0/queue/scheduler", c.last().path)
    }

    @Test fun script_quotes_paths_and_reports_failures() {
        val sc = PerfProfile.script(listOf(PerfProfile.Cmd("/proc/sys/vm/swappiness", "30")))
        assertEquals("echo '30' > '/proc/sys/vm/swappiness' 2>/dev/null || echo 'FAIL /proc/sys/vm/swappiness'\ntrue", sc)
        assertEquals(listOf("/a", "/b"), PerfProfile.failures("ok\nFAIL /a\n FAIL /b \nxFAIL /c"))
        assertEquals("true", PerfProfile.script(emptyList()))
    }

    @Test fun boot_script_waits_for_boot_and_runs_in_background() {
        val b = PerfProfile.bootScript("Fast; rm -rf /", listOf(PerfProfile.Cmd("/proc/sys/vm/swappiness", "30")))
        assertTrue(b.startsWith("#!/system/bin/sh\n# Zest Files performance profile: Fast rm -rf\n"))
        assertTrue(b.contains("sys.boot_completed"))
        assertTrue(b.trimEnd().endsWith(") &"))
        assertFalse(b.contains('§'))
        assertTrue(PerfProfile.SCRIPT.contains("\$(cat "))
        assertFalse(PerfProfile.SCRIPT.contains('§'))
    }

    @Test fun profiles_round_trip_through_text() {
        val list = listOf(
            PerfProfile.Profile("Game", mapOf("policy0" to PerfProfile.CpuSet("performance", 600000, 1800000), "policy6" to PerfProfile.CpuSet("walt", 500000, 2400000)), 40, 50, "mq-deadline"),
            PerfProfile.Profile("Plain", emptyMap(), 60, null, null),
        )
        assertEquals(list, PerfProfile.parseProfiles(PerfProfile.serialize(list)))
        assertEquals(emptyList<PerfProfile.Profile>(), PerfProfile.parseProfiles("junk\ncpu policy0 x 1 2\n"))
        assertEquals(listOf("A"), PerfProfile.parseProfiles("[A]\nvm swappiness 10\n[bad;name]\nvm swappiness 5\n").map { it.name })
    }

    // ================================================================ 64: boot.img viewer
    private fun le(b: ByteArray, off: Int, v: Long) { for (i in 0..3) b[off + i] = ((v shr (8 * i)) and 0xFF).toByte() }

    private fun headerV2(kernel: Long, ramdisk: Long, page: Long = 2048, version: Int = 2): ByteArray {
        val b = ByteArray(4096)
        "ANDROID!".toByteArray().copyInto(b)
        le(b, 8, kernel); le(b, 16, ramdisk); le(b, 36, page); le(b, 40, version.toLong())
        le(b, 44, ((13L shl 14 or (0L shl 7) or 0L) shl 11) or ((22L shl 4) or 5L))   // Android 13.0.0, 2022-05
        "zestdev".toByteArray().copyInto(b, 48)
        "console=ttyS0 androidboot.selinux=permissive".toByteArray().copyInto(b, 64)
        return b
    }

    private fun headerV4(kernel: Long, ramdisk: Long, sig: Long): ByteArray {
        val b = ByteArray(4096)
        "ANDROID!".toByteArray().copyInto(b)
        le(b, 8, kernel); le(b, 12, ramdisk); le(b, 40, 4); le(b, 1580, sig)
        "bootconfig".toByteArray().copyInto(b, 44)
        return b
    }

    @Test fun header_v2_is_read_with_offsets_and_text_fields() {
        val i = BootImg.parse(headerV2(5000, 3000))
        assertEquals(2, i.version)
        assertEquals(2048, i.pageSize)
        assertEquals("zestdev", i.name)
        assertTrue(i.cmdline.startsWith("console=ttyS0"))
        assertEquals("13.0.0", i.osVersion)
        assertEquals("2022-05", i.osPatch)
        assertEquals(2048L, i.kernelOffset)
        assertEquals(2048L + 6144L, i.ramdiskOffset)       // kernel 5000 rounded up to 3 pages
        assertEquals(2048L + 6144L + 3000L, i.end)
    }

    @Test fun header_v4_uses_4k_pages_and_reads_signature_size() {
        val i = BootImg.parse(headerV4(4097, 10, 512))
        assertEquals(4, i.version)
        assertEquals(4096L, i.kernelOffset)
        assertEquals(4096L + 8192L, i.ramdiskOffset)
        assertEquals(512L, i.signatureSize)
        assertEquals("bootconfig", i.cmdline)
    }

    @Test fun bad_headers_give_clear_errors() {
        fun fails(b: ByteArray) = runCatching { BootImg.parse(b) }.exceptionOrNull() is IllegalArgumentException
        assertTrue(fails(ByteArray(100)))
        assertTrue(fails(ByteArray(4096)))                                   // no magic
        assertTrue(fails(headerV2(1, 1, version = 9)))
        assertTrue(fails(headerV2(1, 1, page = 3000)))                       // not a power of two
        val i = BootImg.parse(headerV2(4096, 100))
        assertNotNull(BootImg.sizeProblem(i, 1000))                          // shorter than the header says
        assertNull(BootImg.sizeProblem(i, 1_000_000))
        assertNotNull(BootImg.sizeProblem(BootImg.parse(headerV2(4096, 0)), 1_000_000))   // no ramdisk
    }

    private fun cpioOf(files: List<Triple<String, Int, ByteArray>>): ByteArray {
        val o = ByteArrayOutputStream()
        fun pad() { while (o.size() % 4 != 0) o.write(0) }
        var ino = 1
        for ((name, mode, data) in files + Triple("TRAILER!!!", 0, ByteArray(0))) {
            val nm = name.toByteArray() + 0
            fun h(v: Int) = "%08x".format(v)
            o.write(("070701" + h(ino++) + h(mode) + h(0) + h(0) + h(1) + h(0) + h(data.size) + h(0) + h(0) + h(0) + h(0) + h(nm.size) + h(0)).toByteArray())
            o.write(nm); pad(); o.write(data); pad()
        }
        return o.toByteArray()
    }

    private val SAMPLE = cpioOf(listOf(
        Triple("./init.rc", 0x81A4, "import /init.usb.rc\non init\n".toByteArray()),
        Triple("./sbin", 0x41ED, ByteArray(0)),
        Triple("./etc/fstab.zest", 0x81A4, "/dev/block/by-name/system /system ext4 ro wait\n".toByteArray()),
        Triple("./init", 0xA1FF, "/system/bin/init".toByteArray()),
        Triple("./bin/blob", 0x81ED, byteArrayOf(0, 1, 2, 3, 0, 5)),
    ))

    @Test fun cpio_entries_are_listed_and_text_files_shown() {
        val e = BootImg.cpio(SAMPLE)
        assertEquals(listOf("init.rc", "sbin", "etc/fstab.zest", "init", "bin/blob"), e.map { it.name })
        assertTrue(e[1].isDir)
        assertTrue(e[3].isLink)
        assertEquals("644", e[0].perm)
        assertEquals("import /init.usb.rc\non init\n", BootImg.content(SAMPLE, e[0]))
        assertEquals("-> /system/bin/init", BootImg.content(SAMPLE, e[3]))
        assertTrue(BootImg.content(SAMPLE, e[4]).contains("binary"))
        // rc and fstab files come first, folders are left out
        assertEquals(listOf("etc/fstab.zest", "init", "init.rc", "bin/blob"), BootImg.sortedEntries(e).map { it.name })
    }

    @Test fun cpio_damage_is_reported_not_crashed() {
        assertTrue(runCatching { BootImg.cpio("nothing".toByteArray().copyOf(200)) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { BootImg.cpio(SAMPLE.copyOf(150)) }.exceptionOrNull() is IllegalArgumentException)
    }

    private fun gzip(d: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(d) } }.toByteArray()

    /** One literal-only LZ4 block (valid: the last sequence of a block has literals only). */
    private fun lz4Literals(d: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        var lit = d.size
        if (lit < 15) o.write(lit shl 4) else {
            o.write(0xF0); lit -= 15
            while (lit >= 255) { o.write(255); lit -= 255 }
            o.write(lit)
        }
        o.write(d)
        return o.toByteArray()
    }

    private fun legacy(vararg blocks: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(byteArrayOf(0x02, 0x21, 0x4c, 0x18))
        for (b in blocks) { val n = ByteArray(4); le(n, 0, b.size.toLong()); o.write(n); o.write(b) }
        return o.toByteArray()
    }

    @Test fun gzip_and_plain_ramdisks_unpack() {
        assertEquals(SAMPLE.toList(), BootImg.decompress(gzip(SAMPLE)).toList())
        assertEquals(SAMPLE.toList(), BootImg.decompress(SAMPLE).toList())
    }

    @Test fun lz4_legacy_ramdisks_unpack_including_matches_and_long_literals() {
        assertEquals(SAMPLE.toList(), BootImg.decompress(legacy(lz4Literals(SAMPLE))).toList())
        // "abc" + match(offset 3, length 9) + literal "X"
        val block = byteArrayOf(0x35, 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 3, 0, 0x10, 'X'.code.toByte())
        // the cpio magic must come first for the result to be accepted later, so test the raw decoder through a tiny archive
        val text = String(BootImg.decompress(legacy(lz4Literals("070701".toByteArray()), block)))
        assertEquals("070701abcabcabcabcX", text)
        // two blocks end to end
        val two = BootImg.decompress(legacy(lz4Literals("0707010".toByteArray()), lz4Literals("123".toByteArray())))
        assertEquals("0707010123", String(two))
    }

    @Test fun lz4_frame_with_uncompressed_block_unpacks() {
        val payload = SAMPLE
        val o = ByteArrayOutputStream()
        o.write(byteArrayOf(0x04, 0x22, 0x4d, 0x18, 0x60, 0x40, 0x00))      // magic, FLG (v1, independent), BD, header check byte
        val n = ByteArray(4); le(n, 0, payload.size.toLong() or 0x80000000L); o.write(n); o.write(payload)
        o.write(byteArrayOf(0, 0, 0, 0))
        assertEquals(payload.toList(), BootImg.decompress(o.toByteArray()).toList())
    }

    @Test fun bad_or_unsupported_ramdisks_are_refused_with_a_message() {
        fun fails(d: ByteArray, limit: Int = BootImg.MAX_RAMDISK) = runCatching { BootImg.decompress(d, limit) }.exceptionOrNull() is IllegalArgumentException
        assertTrue(fails(byteArrayOf(0xFD.toByte(), '7'.code.toByte(), 'z'.code.toByte(), 'X'.code.toByte(), 'Z'.code.toByte(), 0)))
        assertTrue(fails("garbage garbage".toByteArray()))
        assertTrue(fails(gzip(SAMPLE).copyOf(20)))                              // cut gzip
        assertTrue(fails(legacy(byteArrayOf(0x35, 'a'.code.toByte()))))          // truncated block
        assertTrue(fails(gzip(ByteArray(2_000_000)), limit = 1_000_000))         // expands past the cap
        // a match that points before the start of the output
        assertTrue(fails(legacy(byteArrayOf(0x14, 'a'.code.toByte(), 9, 0, 0x10, 'b'.code.toByte()))))
    }

    @Test fun whole_image_can_be_loaded_from_a_file() {
        val ramdisk = gzip(SAMPLE)
        val hdr = headerV2(100, ramdisk.size.toLong())
        val img = ByteArrayOutputStream()
        img.write(hdr, 0, 2048)                              // header page
        img.write(ByteArray(2048))                           // kernel, one page
        img.write(ramdisk)
        val f = File.createTempFile("boot", ".img")
        try {
            f.writeBytes(img.toByteArray())
            val r = BootImg.load(f.path, false, f.parentFile!!)
            assertTrue(r.exceptionOrNull()?.message, r.isSuccess)
            assertEquals(5, r.getOrThrow().entries.size)
            f.writeBytes(img.toByteArray().copyOf(img.size() - 10))      // cut file
            assertTrue(BootImg.load(f.path, false, f.parentFile!!).isFailure)
            assertTrue(BootImg.load("/no/such/boot.img", false, f.parentFile!!).isFailure)
        } finally { f.delete() }
    }

    @Test fun saved_names_are_flat_and_safe() {
        assertEquals("etc_fstab.zest", BootImg.saveName("etc/fstab.zest"))
        assertEquals("file", BootImg.saveName(""))
        assertFalse(BootImg.saveName("../../x").contains('/'))
    }

    // ================================================================ 48: system app module
    @Test fun package_names_and_module_ids_are_checked() {
        assertTrue(SysApp.validPkg("com.example.app_2"))
        assertFalse(SysApp.validPkg("com"))
        assertFalse(SysApp.validPkg("com.ex ample"))
        assertFalse(SysApp.validPkg("com.example;rm"))
        assertEquals("zestsys-com.example.app", SysApp.moduleId("com.example.app"))
        assertTrue(SysApp.moduleId("com.very.long.package.name.that.keeps.going.forever").length <= 40)
        assertFalse(SysApp.moduleId("com.very.long.package.name.that.keeps.going.forever").endsWith("."))
    }

    @Test fun entries_put_base_apk_in_its_own_folder() {
        val e = SysApp.entries("com.a.b", listOf("/data/app/~~x==/com.a.b-y==/split_config.en.apk", "/data/app/~~x==/com.a.b-y==/base.apk"), true, true)
        assertEquals("/system/priv-app/com.a.b/split_config.en.apk", e[0].dest)
        assertEquals("/system/priv-app/com.a.b/com.a.b.apk", e[1].dest)
        assertEquals("/system/etc/permissions/privapp-permissions-com.a.b.xml", e[2].dest)
        assertEquals(3, e.size)
        assertEquals(1, SysApp.entries("com.a.b", listOf("/x/base.apk"), false, true).size)   // no permissions file for a plain /system/app
        assertEquals("/system/app/com.a.b/com.a.b.apk", SysApp.entries("com.a.b", listOf("/x/base.apk"), false, true)[0].dest)
        // every generated source key passes the zip builder's own path check
        assertTrue(e.all { safePath(it.src) })
    }

    @Test fun permission_file_lists_framework_permissions_only() {
        val perms = listOf("android.permission.CAMERA", "com.google.android.c2dm.permission.RECEIVE", "android.permission.CAMERA", "android.permission.INTERNET\"><x")
        assertEquals(listOf("android.permission.CAMERA"), SysApp.platformPerms(perms))
        val xml = SysApp.privappXml("com.a.b", perms)
        assertTrue(xml.contains("<privapp-permissions package=\"com.a.b\">"))
        assertTrue(xml.contains("<permission name=\"android.permission.CAMERA\"/>"))
        assertFalse(xml.contains("c2dm"))
    }

    @Test fun module_zip_has_priv_app_apk_and_permissions_and_props() {
        val out = ByteArrayOutputStream()
        val problems = SysApp.build("com.a.b", "Bob's \"App\"", listOf("/data/app/~~q==/com.a.b-1==/base.apk"), true, listOf("android.permission.CAMERA"),
            { if (it.endsWith("base.apk")) ByteArrayInputStream("APKDATA".toByteArray()) else null }, out)
        assertEquals(emptyList<String>(), problems)
        val names = HashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; names[e.name] = String(z.readBytes()) }
        }
        assertEquals("APKDATA", names["system/priv-app/com.a.b/com.a.b.apk"])
        assertTrue(names["system/etc/permissions/privapp-permissions-com.a.b.xml"]!!.contains("CAMERA"))
        val prop = names["module.prop"]!!
        assertTrue(prop.contains("id=zestsys-com.a.b"))
        assertTrue(prop.contains("name=System app: Bobs App"))
        assertTrue(names.containsKey("META-INF/com/google/android/update-binary"))
    }

    @Test fun module_build_fails_cleanly_for_bad_input() {
        val sink = ByteArrayOutputStream()
        assertTrue(SysApp.build("bad", "x", listOf("/a/base.apk"), true, emptyList(), { null }, sink).isNotEmpty())
        // unreadable APK is reported
        assertTrue(SysApp.build("com.a.b", "x", listOf("/a/base.apk"), false, emptyList(), { null }, ByteArrayOutputStream()).isNotEmpty())
    }

    @Test fun warnings_cover_the_boot_risk_on_android_9_and_up() {
        val w = SysApp.warnings("com.a.b", false, true, true, 34, 3)
        assertTrue(w.size >= 4)
        assertTrue(SysApp.warnings("com.a.b", true, false, false, 26, 0).size == 2)
    }

    // ================================================================ 21: boot animation and fonts
    @Test fun desc_file_is_parsed() {
        val d = BootAnim.parseDesc("1080 2400 30\n# comment\np 1 0 part0\n p 0 10 loop #FFFFFF\nc 1 0 end\nz 1 1 bad\np 1 0 ../up\n")
        assertEquals(1080, d.width); assertEquals(2400, d.height); assertEquals(30, d.fps)
        assertEquals(listOf("part0", "loop", "end"), d.parts.map { it.folder })
        assertEquals('c', d.parts[2].type)
        assertEquals(10, d.parts[1].pause)
    }

    @Test fun bad_desc_files_are_refused() {
        fun fails(t: String) = runCatching { BootAnim.parseDesc(t) }.exceptionOrNull() is IllegalArgumentException
        assertTrue(fails(""))
        assertTrue(fails("abc def 30\np 1 0 a"))
        assertTrue(fails("100 100 0\np 1 0 a"))
        assertTrue(fails("100 100 30\n"))
    }

    private fun z(name: String, stored: Boolean = true, size: Long = 10) = BootAnim.ZEntry(name, stored, size)

    @Test fun check_finds_missing_frames_and_compressed_files() {
        val ok = listOf(z("desc.txt"), z("part0/0001.png"), z("part0/0002.png"), z("loop/a.jpg"))
        assertEquals(emptyList<String>(), BootAnim.check(ok, "800 600 24\np 1 0 part0\np 0 0 loop").problems)
        assertEquals(1, BootAnim.check(ok, "800 600 24\np 1 0 part0\np 0 0 missing").problems.size)
        assertEquals(1, BootAnim.check(ok + z("part0/0003.png", stored = false), "800 600 24\np 1 0 part0").problems.size)
        assertEquals(1, BootAnim.check(ok, null).problems.size)
        assertEquals(listOf("part0/0001.png", "part0/0002.png"), BootAnim.frames(ok, "part0"))
        assertTrue(BootAnim.frames(listOf(z("part0/sub/0001.png"), z("part0/readme.txt")), "part0").isEmpty())
    }

    @Test fun repack_stores_every_file_without_compression() {
        val src = File.createTempFile("anim", ".zip")
        val dst = File.createTempFile("anim2", ".zip")
        try {
            ZipOutputStream(src.outputStream()).use { zo ->
                zo.putNextEntry(ZipEntry("desc.txt")); zo.write("100 100 30\np 1 0 part0\n".toByteArray()); zo.closeEntry()
                zo.putNextEntry(ZipEntry("part0/")); zo.closeEntry()
                zo.putNextEntry(ZipEntry("part0/0001.png")); zo.write(ByteArray(5000) { 7 }); zo.closeEntry()
                zo.putNextEntry(ZipEntry("__MACOSX/junk")); zo.write(1); zo.closeEntry()
            }
            assertTrue(BootAnim.list(src).any { !it.stored && it.size > 0 })
            BootAnim.repackStored(src, dst)
            val l = BootAnim.list(dst)
            assertEquals(listOf("desc.txt", "part0/0001.png"), l.map { it.name })
            assertTrue(l.all { it.stored })
            assertEquals(emptyList<String>(), BootAnim.check(l, BootAnim.readDesc(dst)).problems)
            ZipFile(dst).use { zf -> assertEquals(5000, zf.getInputStream(zf.getEntry("part0/0001.png")).readBytes().size) }
        } finally { src.delete(); dst.delete() }
    }

    @Test fun module_places_the_animation_where_the_player_looks() {
        assertEquals("/product/media/bootanimation.zip", BootAnim.target(true))
        assertEquals("/system/media/bootanimation.zip", BootAnim.target(false))
        val f = File.createTempFile("anim0", ".zip")
        try {
            f.writeBytes(byteArrayOf(1, 2, 3))
            val out = ByteArrayOutputStream()
            assertEquals(emptyList<String>(), BootAnim.buildModule(f, BootAnim.target(true), out))
            val names = ArrayList<String>()
            ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zi -> while (true) { names.add((zi.nextEntry ?: break).name) } }
            assertTrue(names.contains("system/product/media/bootanimation.zip"))
        } finally { f.delete() }
    }

    @Test fun fonts_are_recognised_and_only_installed_targets_are_allowed() {
        assertTrue(FontMod.isFont(byteArrayOf(0, 1, 0, 0)))
        assertTrue(FontMod.isFont("OTTOxx".toByteArray()))
        assertTrue(FontMod.isFont("ttcf".toByteArray()))
        assertFalse(FontMod.isFont("PK\u0003\u0004".toByteArray()))
        val installed = listOf("Roboto-Regular.ttf", "NotoSansCJK-Regular.ttc", "Clock.ttf", "RobotoStatic-Bold.ttf")
        assertEquals(listOf("Roboto-Regular.ttf", "RobotoStatic-Bold.ttf"), FontMod.candidates(installed))
        assertTrue(FontMod.validTarget("Roboto-Regular.ttf", installed))
        assertFalse(FontMod.validTarget("../Roboto-Regular.ttf", installed))
        assertFalse(FontMod.validTarget("Other.ttf", installed))
        val f = File.createTempFile("font", ".ttf")
        try {
            f.writeBytes("not a font".toByteArray())
            assertTrue(FontMod.buildModule(f, "Roboto-Regular.ttf", installed, ByteArrayOutputStream()).isNotEmpty())
            f.writeBytes(byteArrayOf(0, 1, 0, 0, 9, 9))
            assertEquals(emptyList<String>(), FontMod.buildModule(f, "Roboto-Regular.ttf", installed, ByteArrayOutputStream()))
        } finally { f.delete() }
    }

    // ================================================================ 17: app data browser
    @Test fun package_and_file_lists_are_filtered() {
        assertEquals(listOf("com.a.b", "org.x.y"), AppData.parsePkgs("org.x.y\ncom.a.b\nnot a pkg\n../x\ncom.a.b\n"))
        assertEquals(listOf("main.db", "other.sqlite"), AppData.parseDbs("main.db\nmain.db-wal\nmain.db-shm\nmain.db-journal\nother.sqlite\nbad name\n"))
        assertFalse(AppData.validFile(".."))
        assertFalse(AppData.validFile("a/b"))
    }

    @Test fun sql_helpers_quote_names_and_keep_types() {
        assertEquals("\"my\"\"table\"", AppData.quote("my\"table"))
        assertEquals("SELECT rowid AS _zrid, * FROM \"t\" LIMIT 100 OFFSET 200", AppData.pageSql("t", 100, 200, true))
        assertEquals("SELECT * FROM \"t\" LIMIT 500 OFFSET 0", AppData.pageSql("t", 9999, -5, false))
        assertEquals("UPDATE \"t\" SET \"c d\" = ? WHERE rowid = ?", AppData.updateSql("t", "c d"))
        assertEquals(42L, AppData.parseValue(" 42 ", 7L))
        assertEquals("abc", AppData.parseValue("abc", 7L))
        assertEquals(1.5, AppData.parseValue("1.5", 2.0))
        assertEquals("12", AppData.parseValue("12", "text"))
        assertEquals("NULL", AppData.show(null))
        assertEquals("[blob 3 bytes]", AppData.show(byteArrayOf(1, 2, 3)))
    }

    @Test fun sqlite_header_is_checked() {
        val ok = "SQLite format 3".toByteArray() + 0 + ByteArray(20)
        assertTrue(AppData.isSqliteHeader(ok))
        assertFalse(AppData.isSqliteHeader("SQLite format 4".toByteArray() + 0))
        assertFalse(AppData.isSqliteHeader(ByteArray(4)))
    }

    @Test fun write_back_script_stops_the_app_backs_up_and_restores_owner() {
        val s = AppData.writeBackScript("com.a.b", "main.db", "/cache/x.db", "/sdcard/ZestFiles/AppDataBackups/com.a.b/main.db.1")
        assertTrue(s.startsWith("am force-stop 'com.a.b'; "))
        assertTrue(s.indexOf("cp -f '/data/data/com.a.b/databases/main.db' '/sdcard") < s.indexOf("cp -f '/cache/x.db'"))   // backup before overwrite
        assertTrue(s.contains("rm -f '/data/data/com.a.b/databases/main.db-wal'"))
        assertTrue(s.contains("chown \$u") && s.contains("chmod \$m") && s.contains("restorecon"))
        assertTrue(s.contains(AppData.WRITE_OK))
        assertFalse(s.contains('§'))
        assertEquals("/sdcard/ZestFiles/AppDataBackups/com.a.b/main.db.20240101", AppData.backupPath("/sdcard", "com.a.b", "main.db", "20240101"))
    }
}
