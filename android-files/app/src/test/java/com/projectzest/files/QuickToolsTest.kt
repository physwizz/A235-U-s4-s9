package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parsers behind the quick tools and the terminal command guard. Plain JVM, no phone needed. */
class QuickToolsTest {

    // ---------------------------------------------------------------- getprop
    @Test fun getprop_lines_become_sorted_pairs() {
        val out = "[ro.a]: [1]\n[b.c]: []\nnot a property line\n[x.y]: [hello world]\n"
        assertEquals(listOf("b.c" to "", "ro.a" to "1", "x.y" to "hello world"), QuickSys.parseGetprop(out))
    }

    // ---------------------------------------------------------------- ps
    @Test fun ps_is_sorted_by_memory_and_skips_the_header() {
        val out = "PID USER RSS NAME\n1 root 1200 init\n2000 u0_a12 150000 com.foo\nbroken line\n"
        val list = QuickSys.parsePs(out)
        assertEquals(listOf("com.foo", "init"), list.map { it.name })
        assertEquals(2000, list.first().pid)
        assertEquals(150000L, list.first().rssKb)
    }

    // ---------------------------------------------------------------- temperatures
    @Test fun temperatures_are_normalised() {
        assertEquals(45.0, QuickSys.normalizeTemp("cpu", 45000), 0.001)
        assertEquals(31.2, QuickSys.normalizeTemp("battery", 312), 0.001)
        assertEquals(38.0, QuickSys.normalizeTemp("gpu", 38), 0.001)
    }

    @Test fun thermal_output_skips_bad_lines_and_sorts_hottest_first() {
        val list = QuickSys.parseThermal("cpu|45000\nbattery|312\nbad|\n|123\nweird|-274000\n")
        assertEquals(listOf("cpu", "battery"), list.map { it.name })
    }

    // ---------------------------------------------------------------- display
    @Test fun wm_output_is_parsed() {
        val d = QuickSys.parseDisplay("Physical density: 420\nOverride density: 360", "Physical size: 1080x2408")
        assertEquals(420, d.physDensity)
        assertEquals(360, d.overrideDensity)
        assertEquals(360, d.density)
        assertEquals("1080x2408", d.size)
        assertNull(d.overrideSize)
    }

    @Test fun resolution_must_look_like_a_real_size() {
        assertTrue(QuickSys.validSize("1080x2400"))
        assertFalse(QuickSys.validSize("10x10"))
        assertFalse(QuickSys.validSize("5000x5000"))
        assertFalse(QuickSys.validSize("1080*2400"))
    }

    // ---------------------------------------------------------------- security rows
    @Test fun security_rows_flag_what_is_not_locked_down() {
        val rows = QuickSys.securityRows(
            mapOf("ro.boot.verifiedbootstate" to "orange", "ro.boot.flash.locked" to "1"),
            "Permissive",
        )
        assertEquals(2, rows.count { it.level == QuickSys.Level.WARN })
        assertEquals(1, rows.count { it.level == QuickSys.Level.OK })
    }

    // ---------------------------------------------------------------- crash logs
    @Test fun crash_list_keeps_only_crash_folders_and_real_crash_dropbox_entries() {
        val out = "1700000000|2048|/data/anr/anr_2024\n" +
            "1700000100|10|/data/system/dropbox/system_app_crash@1.txt\n" +
            "1700000200|10|/data/system/dropbox/SYSTEM_BOOT@1.txt\n" +
            "1|2|/etc/passwd\n" +
            "1|2|/data/anr/../../etc/shadow\n"
        val list = QuickSys.parseCrashList(out)
        assertEquals(listOf("/data/system/dropbox/system_app_crash@1.txt", "/data/anr/anr_2024"), list.map { it.path })
        assertEquals(1700000100L * 1000, list.first().modifiedMs)
    }

    @Test fun crash_summary_picks_the_key_lines() {
        val text = "Build fingerprint: 'samsung/a23'\n" +
            "pid: 1234, tid: 1234, name: foo  >>> com.foo <<<\n" +
            "signal 11 (SIGSEGV), code 1\n" +
            "Abort message: 'bad'\n" +
            "    #00 pc 000123  /system/lib/libc.so\n"
        val sum = QuickSys.summarizeCrash(text)
        assertEquals(4, sum.size)
        assertTrue(sum.none { it.startsWith("#00") })
    }

    // ---------------------------------------------------------------- command guard
    private fun code(cmd: String) = CommandGuard.assess(cmd)?.code

    @Test fun deleting_a_root_folder_is_flagged() {
        assertEquals("rm-critical", code("rm -rf /"))
        assertEquals("rm-critical", code("rm -rf /*"))
        assertEquals("rm-critical", code("rm -r '/data/data/'"))
        assertEquals("rm-critical", code("cd /sdcard && rm -rf /sdcard"))
        assertEquals("rm-critical", code("su -c \"rm -rf /system\""))
    }

    @Test fun normal_deletes_and_listings_are_not_flagged() {
        assertNull(code("rm -rf /sdcard/Download/old"))
        assertNull(code("rm file.txt"))
        assertNull(code("cd /sdcard && rm -rf *"))
        assertNull(code("ls -l /"))
        assertNull(code("cat /proc/cpuinfo 2>&1"))
    }

    @Test fun writing_to_partitions_is_flagged() {
        assertEquals("dd-block", code("dd if=/dev/zero of=/dev/block/mmcblk0p1"))
        assertNull(code("dd if=/dev/zero of=/sdcard/test.img bs=1M count=1"))
        assertEquals("format", code("mkfs.ext4 /dev/block/sda1"))
        assertEquals("redirect-block", code("cat x.img > /dev/block/by-name/boot"))
    }

    @Test fun system_edits_and_permission_sweeps_are_flagged() {
        assertEquals("overwrite-system", code("echo hi > /system/etc/hosts"))
        assertEquals("remount-rw", code("mount -o remount,rw /system"))
        assertEquals("perm-recursive", code("chmod -R 777 /"))
        assertNull(code("chmod 644 /system/build.prop"))
    }

    @Test fun selinux_reboot_and_fork_bomb() {
        assertEquals("selinux-permissive", code("setenforce 0"))
        assertNull(code("setenforce 1"))
        assertEquals("reboot", code("reboot"))
        assertEquals("fork-bomb", code(":(){ :|:& };:"))
    }

    @Test fun every_risk_has_both_languages() {
        val r = CommandGuard.assess("rm -rf /")
        assertNotNull(r)
        assertTrue(r!!.en.isNotBlank())
        assertTrue(r.ar.isNotBlank())
    }
}
