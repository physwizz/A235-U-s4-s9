package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Freeze groups, fsck parsing, Widevine rows and the shareable config. Plain JVM, no phone needed. */
class FreezeToolsTest {

    // ---------------------------------------------------------------- freeze groups
    @Test fun freeze_groups_round_trip_and_drop_bad_entries() {
        val json = FreezeGroups.toJson(mapOf("Games" to listOf("com.a.b", "com.c.d")))
        assertEquals(mapOf("Games" to listOf("com.a.b", "com.c.d")), FreezeGroups.parse(json))
        val messy = """{"Bank":["com.bank.app","not a package","com.bank.app"],"":["com.x.y"],"Empty":[]}"""
        val parsed = FreezeGroups.parse(messy)
        assertEquals(listOf("com.bank.app"), parsed["Bank"])
        assertEquals(emptyList<String>(), parsed["Empty"])
        assertFalse(parsed.containsKey(""))
        assertEquals(emptyMap<String, List<String>>(), FreezeGroups.parse("garbage"))
    }

    @Test fun critical_packages_are_never_frozen() {
        assertTrue(FreezeGroups.isProtected("com.projectzest.files"))
        assertTrue(FreezeGroups.isProtected("com.android.systemui"))
        assertTrue(FreezeGroups.isProtected("com.android.providers.contacts"))
        assertFalse(FreezeGroups.isProtected("com.some.game"))
        val script = FreezeGroups.batchScript(listOf("com.some.game", "com.android.systemui", "bad name;rm -rf /"), true)
        assertTrue(script.contains("'com.some.game'"))
        assertFalse(script.contains("systemui"))
        assertFalse(script.contains("rm -rf"))
        assertTrue(script.contains("pm disable-user --user 0"))
        assertEquals("true", FreezeGroups.batchScript(listOf("android"), true))
    }

    @Test fun unfreeze_uses_pm_enable() {
        assertTrue(FreezeGroups.batchScript(listOf("com.some.game"), false).contains("pm enable"))
    }

    @Test fun batch_output_is_counted() {
        val (ok, failed) = FreezeGroups.parseBatch("OK com.a.b\nFAIL com.c.d\nOK com.e.f\nnoise\n")
        assertEquals(2, ok)
        assertEquals(listOf("com.c.d"), failed)
    }

    @Test fun group_names_are_validated() {
        assertTrue(FreezeGroups.validName("Games"))
        assertFalse(FreezeGroups.validName("   "))
        assertFalse(FreezeGroups.validName("x".repeat(41)))
    }

    // ---------------------------------------------------------------- fsck
    @Test fun partition_list_is_parsed() {
        val out = "userdata|/dev/block/sda30|f2fs|2|rw,seclabel\nmodem|/dev/block/sda5|ext4|0|\nbroken line\nboot|/dev/block/sda1||0|\n"
        val list = FsCheck.parseParts(out)
        assertEquals(listOf("boot", "modem", "userdata"), list.map { it.name })
        val user = list.first { it.name == "userdata" }
        assertTrue(user.mounted)
        assertEquals("f2fs", user.fs)
        assertEquals("rw,seclabel", user.opts)
        assertFalse(list.first { it.name == "modem" }.mounted)
    }

    @Test fun fsck_commands_per_filesystem() {
        val ext = FsCheck.command("ext4", "/dev/block/sda5", FsCheck.Mode.CHECK)!!
        assertTrue(ext.contains("e2fsck -f -n '/dev/block/sda5'"))
        assertTrue(FsCheck.command("ext4", "/dev/block/sda5", FsCheck.Mode.REPAIR)!!.contains("-f -y"))
        assertTrue(FsCheck.command("f2fs", "/dev/block/sda30", FsCheck.Mode.CHECK)!!.contains("--dry-run"))
        assertTrue(FsCheck.command("vfat", "/dev/block/mmcblk1p1", FsCheck.Mode.CHECK)!!.contains("-n"))
        assertNotNull(FsCheck.command("erofs", "/dev/block/sda9", FsCheck.Mode.CHECK))
    }

    @Test fun fsck_refuses_unsafe_input() {
        assertNull(FsCheck.command("erofs", "/dev/block/sda9", FsCheck.Mode.REPAIR))
        assertNull(FsCheck.command("ntfs", "/dev/block/sda9", FsCheck.Mode.CHECK))
        assertNull(FsCheck.command("ext4", "/dev/block/sda5; reboot", FsCheck.Mode.CHECK))
        assertNull(FsCheck.command("ext4", "/sdcard/file", FsCheck.Mode.CHECK))
        assertNull(FsCheck.command("ext4", "/dev/../data/x", FsCheck.Mode.CHECK))
        assertFalse(FsCheck.canRepair("erofs"))
        assertTrue(FsCheck.canRepair("f2fs"))
    }

    // ---------------------------------------------------------------- widevine
    @Test fun widevine_levels_are_rated() {
        val l1 = Integrity.widevineRows(mapOf("securityLevel" to "L1", "version" to "16.0", "maxHdcpLevel" to "HDCP-2.2"))
        assertEquals(QuickSys.Level.OK, l1.first().level)
        assertEquals(3, l1.size)
        val l3 = Integrity.widevineRows(mapOf("securityLevel" to "L3"))
        assertEquals(QuickSys.Level.WARN, l3.first().level)
        val none = Integrity.widevineRows(emptyMap())
        assertEquals(QuickSys.Level.WARN, none.first().level)
        assertEquals(1, none.size)
    }

    // ---------------------------------------------------------------- shareable config
    @Test fun config_round_trip() {
        val text = ConfigShare.build(listOf("dl=/sdcard/Download"), listOf("ls\tls -la"), mapOf("Games" to listOf("com.a.b")))
        val c = ConfigShare.parse(text)!!
        assertEquals(listOf("dl=/sdcard/Download"), c.aliases)
        assertEquals(listOf("ls\tls -la"), c.snippets)
        assertEquals(mapOf("Games" to listOf("com.a.b")), c.groups)
        assertEquals(3, c.count)
    }

    @Test fun config_rejects_other_files() {
        assertNull(ConfigShare.parse("not json"))
        assertNull(ConfigShare.parse("""{"aliases":["a=b"]}"""))
        assertNull(ConfigShare.parse("""{"type":"something-else"}"""))
        assertNull(ConfigShare.parse("x".repeat(300_000)))
    }

    @Test fun config_drops_malformed_lines() {
        val c = ConfigShare.parse("""{"type":"zest-files-config","aliases":["ok=/a","noequals"],"snippets":["no tab here","n\tcmd"]}""")!!
        assertEquals(listOf("ok=/a"), c.aliases)
        assertEquals(listOf("n\tcmd"), c.snippets)
    }

    @Test fun merge_replaces_same_key_and_keeps_the_rest() {
        val merged = ConfigShare.mergeLines(listOf("a=/1", "b=/2"), listOf("b=/9", "c=/3"), ConfigShare::aliasKey)
        assertEquals(listOf("a=/1", "b=/9", "c=/3"), merged)
        val groups = ConfigShare.mergeGroups(mapOf("Games" to listOf("com.a.b")), mapOf("Bank" to listOf("com.c.d")))
        assertEquals(listOf("Bank", "Games"), groups.keys.toList())
    }
}
