package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Deep cleaner, automatic snapshots, flash wizard, boot guard scripts and quick settings tiles. Plain JVM. */
class DeepCleanToolsTest {
    // ---------------------------------------------------------------- deep cleaner
    @Test fun scan_output_keeps_only_safe_paths_biggest_first() {
        val t = "120\t/data/data/com.a.app/cache\n" +
            "5000\t/sdcard/Android/data/com.b.app/cache\n" +
            "0\t/data/data/com.zero.app/cache\n" +
            "900\t/data/data/com.evil/files\n" +
            "900\t/data/data/../system/cache\n" +
            "40\t/data/local/tmp/old.bin\n" +
            "x\t/data/anr/trace_1\n" +
            "7\t/data/tombstones/tombstone_03\n" +
            "8\t/sdcard/DCIM/.thumbnails\n"
        val items = DeepClean.parse(t)
        assertEquals(
            listOf("/sdcard/Android/data/com.b.app/cache", "/data/data/com.a.app/cache", "/data/local/tmp/old.bin", "/sdcard/DCIM/.thumbnails", "/data/tombstones/tombstone_03"),
            items.map { it.path },
        )
        assertEquals(DeepClean.Kind.TMP, items[2].kind)
        assertEquals(DeepClean.Kind.THUMBS, items[3].kind)
        assertEquals(DeepClean.Kind.CRASH, items[4].kind)
        assertEquals(5000L + 120 + 40 + 8 + 7, DeepClean.total(items))
    }

    @Test fun only_known_shapes_are_safe_to_delete() {
        assertTrue(DeepClean.isSafe("/data/user_de/0/com.x.y/code_cache"))
        assertFalse(DeepClean.isSafe("/data/data/com.x.y"))
        assertFalse(DeepClean.isSafe("/data/data/com.x.y/cache/extra"))
        assertFalse(DeepClean.isSafe("/data/local/tmp"))
        assertFalse(DeepClean.isSafe("/data/local/tmp/a b"))
        assertFalse(DeepClean.isSafe("/system/cache"))
    }

    @Test fun exclusions_match_by_package_or_path() {
        assertEquals("com.a.app", DeepClean.keepKey("/data/data/com.a.app/cache"))
        assertEquals("com.a.app", DeepClean.keepKey("/data/user_de/0/com.a.app/code_cache"))
        assertEquals("/data/local/tmp/old.bin", DeepClean.keepKey("/data/local/tmp/old.bin"))
        assertTrue(DeepClean.excluded("/data/data/com.a.app/cache", listOf("com.a.app")))
        assertTrue(DeepClean.excluded("/data/local/tmp/old.bin", listOf("/data/local/tmp/old.bin")))
        assertFalse(DeepClean.excluded("/data/data/com.a.app2/cache", listOf("com.a.app")))
    }

    @Test fun clean_command_empties_cache_folders_and_removes_files() {
        val items = listOf(
            DeepClean.Item("/data/data/com.a.app/cache", 10, DeepClean.Kind.CACHE),
            DeepClean.Item("/data/local/tmp/old.bin", 5, DeepClean.Kind.TMP),
            DeepClean.Item("/data/data/com.evil/files", 5, DeepClean.Kind.CACHE),
        )
        val c = DeepClean.command(items, true)!!
        assertTrue(c.contains("rm -rf '/data/data/com.a.app/cache'/* '/data/data/com.a.app/cache'/.[!.]*"))
        assertTrue(c.contains("rm -rf '/data/local/tmp/old.bin'"))
        assertFalse(c.contains("com.evil"))
        assertTrue(c.contains("fstrim -v /data"))
        assertFalse(DeepClean.command(items, false)!!.contains("fstrim"))
        assertNull(DeepClean.command(emptyList(), true))
    }

    // ---------------------------------------------------------------- automatic snapshot
    @Test fun only_protected_paths_get_a_snapshot() {
        assertTrue(AutoSnap.needs("/system/build.prop"))
        assertTrue(AutoSnap.needs("/data/adb/modules/x"))
        assertFalse(AutoSnap.needs("/sdcard/Download/a.txt"))
    }

    @Test fun snapshot_names_are_safe_and_recognised() {
        val n = AutoSnap.fileName("/system/etc/my file.xml", "20261207_034412")
        assertEquals("auto_20261207_034412_system_etc_my_file.xml.tar.gz", n)
        assertTrue(AutoSnap.isAuto("/sdcard/.ZestSnapshots/$n"))
        assertFalse(AutoSnap.isAuto("/sdcard/.ZestSnapshots/data_x_20261207_034412.tar.gz"))
    }

    @Test fun prune_drops_the_oldest_automatic_snapshots_only() {
        val files = listOf(
            "/s/auto_20260101_000000_a.tar.gz", "/s/auto_20260103_000000_c.tar.gz", "/s/auto_20260102_000000_b.tar.gz",
            "/s/manual_20250101_000000.tar.gz",
        )
        assertEquals(listOf("/s/auto_20260101_000000_a.tar.gz"), AutoSnap.prune(files, 2))
        assertEquals(emptyList<String>(), AutoSnap.prune(files, 5))
    }

    @Test fun newest_automatic_snapshot_is_picked_for_undo() {
        val all = listOf(
            "/s/auto_20260101_000000_a.tar.gz" to "/system/a",
            "/s/auto_20260103_000000_c.tar.gz" to "/system/c",
            "/s/other.tar.gz" to "/x",
            "/s/auto_20260105_000000_e.tar.gz" to "",
        )
        assertEquals("/system/c", AutoSnap.autos(all).first().second)
        assertEquals(2, AutoSnap.autos(all).size)
    }

    // ---------------------------------------------------------------- flash wizard
    @Test fun steps_have_unique_ids_and_both_phases() {
        val ids = FlashWizard.STEPS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(FlashWizard.steps(FlashWizard.Phase.PRE).isNotEmpty())
        assertTrue(FlashWizard.steps(FlashWizard.Phase.POST).isNotEmpty())
        assertTrue(FlashWizard.steps(FlashWizard.Phase.PRE).all { it.id.startsWith("pre-") })
    }

    @Test fun progress_and_next_step_follow_the_ticks() {
        val pre = FlashWizard.steps(FlashWizard.Phase.PRE)
        var done = emptyList<String>()
        assertEquals(0 to pre.size, FlashWizard.progress(done, FlashWizard.Phase.PRE))
        assertEquals(pre.first(), FlashWizard.nextStep(done, FlashWizard.Phase.PRE))
        done = FlashWizard.toggle(done, pre.first().id)
        done = FlashWizard.toggle(done, "nonsense")
        assertEquals(1 to pre.size, FlashWizard.progress(done, FlashWizard.Phase.PRE))
        assertEquals(pre[1], FlashWizard.nextStep(done, FlashWizard.Phase.PRE))
        assertEquals(0, FlashWizard.progress(done, FlashWizard.Phase.POST).first)
        assertEquals(emptyList<String>(), FlashWizard.toggle(done, pre.first().id))
        assertEquals(FlashWizard.Phase.POST, FlashWizard.phaseOf("POST"))
        assertEquals(FlashWizard.Phase.PRE, FlashWizard.phaseOf(null))
    }

    @Test fun disabled_app_lists_parse_from_pm_and_from_the_saved_file() {
        assertEquals(listOf("com.a.app", "com.b.app"), FlashWizard.parsePackages("package:com.a.app\npackage:com.b.app\n\nrubbish line\n"))
        assertEquals(listOf("com.a.app", "com.b.app"), FlashWizard.parsePackages("com.a.app\ncom.b.app\ncom.a.app\n"))
        assertEquals("/sdcard/ZestFiles/flash/disabled-apps.txt", FlashWizard.savedFile("/sdcard"))
    }

    // ---------------------------------------------------------------- boot guard
    @Test fun boot_guard_script_uses_the_limit_and_touches_disable() {
        val s = BootGuard.postFsScript(4)
        assertTrue(s.startsWith("#!/system/bin/sh"))
        assertTrue(s.contains("-ge 4 ]"))
        assertTrue(s.contains("touch \"\${M}disable\""))
        assertTrue(s.contains("/data/adb/service.d/zest-hosts.sh"))
        assertTrue(s.contains("echo \$N > \$D/count"))
        assertFalse(s.contains('§'))
        assertTrue(s.endsWith("\n"))
    }

    @Test fun boot_ok_script_waits_for_boot_then_resets() {
        val s = BootGuard.okScript()
        assertTrue(s.contains("sys.boot_completed"))
        assertTrue(s.contains("echo 0 > ${BootGuard.COUNT}"))
        assertFalse(s.contains('§'))
    }

    @Test fun boot_guard_limits_and_log_are_checked() {
        assertTrue(BootGuard.validLimit(3))
        assertFalse(BootGuard.validLimit(1))
        assertFalse(BootGuard.validLimit(9))
        val log = (1..15).joinToString("\n") { "line $it" } + "\n\n"
        assertEquals((6..15).map { "line $it" }, BootGuard.parseLog(log))
    }

    // ---------------------------------------------------------------- quick settings tiles
    @Test fun tile_lines_round_trip_and_bad_lines_are_dropped() {
        val t = QuickTiles.Tile("Wi-Fi", "svc wifi disable")
        assertEquals(t, QuickTiles.parse(QuickTiles.serialize(t)))
        assertNull(QuickTiles.parse(null))
        assertNull(QuickTiles.parse(""))
        assertNull(QuickTiles.parse("only a name"))
        assertNull(QuickTiles.parse("name\t  "))
        assertEquals("Wi Fi", QuickTiles.serialize(QuickTiles.Tile("Wi\tFi", "x")).substringBefore('\t'))
        assertEquals("QS1", QuickTiles.key(1).let { "QS" + (it.last() - '0') })
    }

    @Test fun tile_input_is_checked() {
        assertNull(QuickTiles.problem(QuickTiles.Tile("Drop caches", "sync; echo 3 > /proc/sys/vm/drop_caches")))
        assertNotNull(QuickTiles.problem(QuickTiles.Tile("", "ls")))
        assertNotNull(QuickTiles.problem(QuickTiles.Tile("x".repeat(21), "ls")))
        assertNotNull(QuickTiles.problem(QuickTiles.Tile("a", " ")))
        assertNotNull(QuickTiles.problem(QuickTiles.Tile("a", "x".repeat(QuickTiles.MAX_CMD + 1))))
    }

    @Test fun risky_tile_commands_ask_first_and_harmless_ones_run() {
        assertTrue(QuickTiles.decide(QuickTiles.Tile("a", "svc wifi disable")) is QuickTiles.Decision.Run)
        assertTrue(QuickTiles.decide(QuickTiles.Tile("a", "rm -rf /data/data")) is QuickTiles.Decision.Confirm)
    }
}
