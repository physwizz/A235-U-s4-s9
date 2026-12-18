package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/** Game saves, hosts lists, AppOps parsing, bind mounts and APK helpers. Plain JVM. */
class AppToolsTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---------------------------------------------------------------- game saves
    @Test fun save_names_are_checked_sorted_and_labelled() {
        assertTrue(GameSaves.validName("20261207_034412.tar.gz"))
        assertFalse(GameSaves.validName("../20261207_034412.tar.gz"))
        assertFalse(GameSaves.validName("notes.txt"))
        val l = GameSaves.parseSaves("20260101_000000.tar.gz\nnotes.txt\n20261207_034412.tar.gz\n")
        assertEquals(listOf("20261207_034412.tar.gz", "20260101_000000.tar.gz"), l)
        assertEquals("2026-12-07 03:44:12", GameSaves.label("20261207_034412.tar.gz"))
        assertEquals("junk", GameSaves.label("junk"))
    }

    @Test fun protected_and_malformed_packages_cannot_be_saved() {
        assertTrue(GameSaves.okPkg("com.game.x"))
        assertFalse(GameSaves.okPkg("com.android.systemui"))
        assertFalse(GameSaves.okPkg("android"))
        assertFalse(GameSaves.okPkg("com.x; rm -rf /"))
        assertEquals("/sdcard/ZestFiles/GameSaves/com.game.x", GameSaves.dir("/sdcard", "com.game.x"))
    }

    // ---------------------------------------------------------------- hosts
    @Test fun parse_list_reads_hosts_plain_and_adblock_lines() {
        val text = "127.0.0.1 localhost\n::1 localhost\n0.0.0.0 Ads.Example.com # comment\n||tracker.net^\nplain.org\n! note\n# note\n0.0.0.0 a.com b.com\nnot a domain line here\n"
        assertEquals(setOf("ads.example.com", "tracker.net", "plain.org", "a.com", "b.com"), HostsTool.parseList(text))
    }

    @Test fun build_sorts_removes_allowed_and_counts() {
        val h = HostsTool.build(listOf("b.com", "a.com", "c.com", "a.com"), setOf("c.com"))
        assertTrue(h.startsWith("127.0.0.1 localhost\n::1 localhost\n"))
        assertTrue(h.contains("# Zest Files: 2 blocked domains"))
        assertTrue(h.indexOf("0.0.0.0 a.com") < h.indexOf("0.0.0.0 b.com"))
        assertFalse(h.contains("c.com"))
        assertEquals(2, HostsTool.countBlocked(h))
    }

    @Test fun list_names_are_made_filesystem_safe() {
        assertEquals("My_List_.txt", HostsTool.listFileName("My List!"))
        assertEquals("list.txt", HostsTool.listFileName("  "))
        assertFalse(HostsTool.listFileName("../../etc").contains('/'))
    }

    @Test fun boot_script_waits_for_boot_and_binds_the_saved_file() {
        val s = HostsTool.bootScript()
        assertTrue(s.startsWith("#!/system/bin/sh"))
        assertTrue(s.contains("sys.boot_completed"))
        assertTrue(s.contains("mount -o bind ${HostsTool.ACTIVE} ${HostsTool.TARGET}"))
    }

    // ---------------------------------------------------------------- AppOps
    @Test fun appops_output_is_parsed() {
        val m = AppOpsTool.parseGet("COARSE_LOCATION: allow; time=+1d2h ago\nOP_WAKE_LOCK: ignore\nNo operations.\n")
        assertEquals(mapOf("COARSE_LOCATION" to "allow", "WAKE_LOCK" to "ignore"), m)
        assertEquals("ignore", AppOpsTool.modeOf(m, "WAKE_LOCK"))
        assertEquals("default", AppOpsTool.modeOf(m, "CAMERA"))
    }

    @Test fun appops_commands_are_only_built_for_allowed_input() {
        assertEquals("appops set --user 0 'com.game.x' CAMERA deny", AppOpsTool.setCommand("com.game.x", "CAMERA", "deny"))
        assertNull(AppOpsTool.setCommand("com.android.systemui", "CAMERA", "deny"))
        assertNull(AppOpsTool.setCommand("com.game.x", "CAMERA; reboot", "deny"))
        assertNull(AppOpsTool.setCommand("com.game.x", "CAMERA", "maybe"))
        assertNull(AppOpsTool.setCommand("bad pkg", "CAMERA", "deny"))
    }

    @Test fun doze_whitelist_keeps_only_user_entries() {
        val t = "system-excidle,com.android.x,1000\nsystem,com.android.y,1001\nuser,com.app.a,10123\nuser,com.app.b,10124\n"
        assertEquals(setOf("com.app.a", "com.app.b"), AppOpsTool.parseWhitelist(t))
    }

    // ---------------------------------------------------------------- bind mounts
    @Test fun bind_validation_rejects_loops_protected_and_duplicate_targets() {
        val ok = "/storage/1234-ABCD/data/com.game"
        val target = "/data/data/com.game"
        assertNull(BindMounts.validate(ok, target))
        assertNotNull(BindMounts.validate(ok, ok))
        assertNotNull(BindMounts.validate("relative/path", target))
        assertNotNull(BindMounts.validate("/sdcard/../etc", target))
        assertNotNull(BindMounts.validate(ok, "/system/etc"))
        assertNotNull(BindMounts.validate(ok, "/data/adb/modules"))
        assertNotNull(BindMounts.validate("/proc/1", target))
        assertNotNull(BindMounts.validate("/sdcard/a", "/sdcard/a/b"))
        assertNotNull(BindMounts.validate("/sdcard/a/b", "/sdcard/a"))
        assertNotNull(BindMounts.validate(ok, target, listOf(BindMounts.Bind("/sdcard/other", target))))
    }

    @Test fun bind_lines_round_trip_and_bad_lines_are_dropped() {
        val b = BindMounts.Bind("/sdcard/a", "/data/data/com.game")
        assertEquals(b, BindMounts.parse(BindMounts.toLine(b)))
        assertNull(BindMounts.parse("only-one-field"))
        assertNull(BindMounts.parse("/sdcard/a\t/system/bin"))
    }

    @Test fun mount_points_are_read_from_mountinfo() {
        val t = "36 35 98:0 /mnt1 /mnt2 rw,noatime master:1 - ext3 /dev/root rw\n40 35 8:1 / /mnt/with\\040space rw - ext4 /dev/x rw\nshort\n"
        assertEquals(setOf("/mnt2", "/mnt/with space"), BindMounts.mountPoints(t))
    }

    @Test fun mount_commands_and_boot_script() {
        val b = BindMounts.Bind("/sdcard/a", "/data/data/com.game")
        assertEquals("[ -e '/sdcard/a' ] && [ -e '/data/data/com.game' ] && mount -o bind '/sdcard/a' '/data/data/com.game'", BindMounts.mountCommand(b))
        assertEquals("umount '/data/data/com.game'", BindMounts.unmountCommand(b))
        assertNull(BindMounts.mountCommand(BindMounts.Bind("/sdcard/a", "/system/bin")))
        val s = BindMounts.bootScript(listOf(b, BindMounts.Bind("/x", "/system/bin")))
        assertTrue(s.contains("sys.boot_completed"))
        assertEquals(1, s.lines().count { it.contains("mount -o bind") })
    }

    // ---------------------------------------------------------------- APK tools
    @Test fun pm_path_output_gives_only_real_apk_paths() {
        val t = "package:/data/app/~~x/com.a-1/base.apk\npackage:/data/app/~~x/com.a-1/split_config.arm64_v8a.apk\npackage:/x/../evil.apk\npackage:relative.apk\npackage:/data/app/notanapk\nfoo\n"
        assertEquals(
            listOf("/data/app/~~x/com.a-1/base.apk", "/data/app/~~x/com.a-1/split_config.arm64_v8a.apk"),
            ApkTools.parsePmPath(t),
        )
    }

    @Test fun hashing_and_signer_comparison() {
        assertEquals("0aff", ApkTools.hex(byteArrayOf(0x0a, 0xff.toByte())))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ApkTools.sha256Hex("abc".toByteArray()))
        assertTrue(ApkTools.sameSigner(setOf("aa", "bb"), setOf("bb", "aa")))
        assertFalse(ApkTools.sameSigner(setOf("aa"), setOf("bb")))
        assertFalse(ApkTools.sameSigner(emptySet(), emptySet()))
        assertEquals(16, ApkTools.shortHash("a".repeat(64)).length)
        assertEquals("abc", ApkTools.shortHash("abc"))
        assertEquals("/sdcard/ZestFiles/apk/com.a", ApkTools.outDir("/sdcard", "com.a"))
    }

    @Test fun zip_packs_every_file_under_its_own_name() {
        val a = tmp.newFile("base.apk").apply { writeText("AAA") }
        val b = tmp.newFile("split_x.apk").apply { writeText("BBBB") }
        val out = ByteArrayOutputStream()
        ApkTools.zip(listOf(a, b), out)
        val seen = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                seen[e.name] = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertEquals(mapOf("base.apk" to "AAA", "split_x.apk" to "BBBB"), seen)
    }
}
