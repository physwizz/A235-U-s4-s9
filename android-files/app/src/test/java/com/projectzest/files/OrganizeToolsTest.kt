package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Organize rules, privacy scoring, SELinux denial parsing, battery values and batch backup names. Plain JVM. */
class OrganizeToolsTest {

    // ---------------------------------------------------------------- organize
    private fun item(name: String, dir: Boolean = false) = FileItem(name, "/sdcard/Download/$name", dir, 1, 0)

    @Test fun rule_line_round_trip() {
        val r = Organize.Rule("/sdcard/Download", listOf("pdf", "docx"), "/sdcard/Documents")
        assertEquals(r, Organize.parse(Organize.toLine(r)))
    }

    @Test fun bad_rules_are_rejected() {
        assertNull(Organize.parse("/a\tpdf\t/a"))
        assertNull(Organize.parse("relative\tpdf\t/b"))
        assertNull(Organize.parse("/a\t\t/b"))
        assertNull(Organize.parse("/a/../x\tpdf\t/b"))
        assertNull(Organize.parse("only two\tfields"))
    }

    @Test fun extensions_are_cleaned() {
        assertEquals(listOf("pdf", "docx", "jpg"), Organize.parseExts(".PDF, docx;jpg pdf"))
        assertEquals(emptyList<String>(), Organize.parseExts("../x, *"))
    }

    @Test fun plan_picks_only_matching_files() {
        val r = Organize.Rule("/sdcard/Download", listOf("pdf"), "/sdcard/Documents")
        val plan = Organize.plan(r, listOf(item("a.PDF"), item("b.txt"), item("c.pdf", dir = true), item("pdf"), item(".pdf")))
        assertEquals(listOf("a.PDF"), plan.map { it.name })
    }

    // ---------------------------------------------------------------- privacy
    @Test fun privacy_scores_only_sensitive_permissions() {
        val granted = listOf("android.permission.INTERNET", "android.permission.CAMERA", "android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.CAMERA")
        assertEquals(listOf("android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.CAMERA"), Privacy.risky(granted))
        assertEquals(5, Privacy.score(granted))
        assertEquals(0, Privacy.score(listOf("android.permission.INTERNET")))
    }

    @Test fun revoke_refuses_unknown_permissions() {
        assertTrue(Privacy.revoke("com.a.b", "android.permission.INTERNET") != null)
        assertTrue(Privacy.revoke("com.a.b", "x; reboot") != null)
    }

    // ---------------------------------------------------------------- selinux
    private val LOG = """
        12-07 10:00:00.000 I/auditd (1): type=1400 audit(0.0:1): avc:  denied  { read write } for  pid=10 comm="zygote" name="x" dev="tmpfs" ino=5 scontext=u:r:zygote:s0 tcontext=u:object_r:shell_data_file:s0 tclass=file permissive=0
        12-07 10:00:01.000 I/auditd (1): type=1400 audit(0.0:2): avc:  denied  { write read } for  pid=11 comm="zygote" name="y" dev="tmpfs" ino=6 scontext=u:r:zygote:s0 tcontext=u:object_r:shell_data_file:s0 tclass=file permissive=0
        [ 5.0] type=1400 audit: avc: denied { getattr } for comm="init" scontext=u:r:init:s0 tcontext=u:r:vendor_x:s0 tclass=dir permissive=1
        not an avc line
        avc: granted { read } for scontext=u:r:a:s0 tcontext=u:object_r:b:s0 tclass=file
    """.trimIndent()

    @Test fun denials_are_grouped_and_counted() {
        val g = Selinux.parse(LOG)
        assertEquals(2, g.size)
        assertEquals(2, g[0].count)
        assertEquals("zygote", g[0].source)
        assertEquals("shell_data_file", g[0].target)
        assertEquals(listOf("read", "write"), g[0].perms)
        assertEquals("allow zygote shell_data_file:file { read write };", Selinux.rule(g[0]))
        assertTrue(g[1].permissive)
        assertEquals("vendor_x", g[1].target)
    }

    // ---------------------------------------------------------------- battery
    @Test fun battery_values_are_formatted() {
        assertEquals("4.12 V", BatteryInfo.fmtVoltage("4123456"))
        assertEquals("4.12 V", BatteryInfo.fmtVoltage("4123"))
        assertEquals("-450 mA", BatteryInfo.fmtCurrent("-450000"))
        assertEquals("31.2 °C", BatteryInfo.fmtTemp("312"))
        assertNull(BatteryInfo.fmtVoltage("abc"))
    }

    @Test fun battery_health_and_limit_node() {
        val m = BatteryInfo.parse("capacity=80\ncharge_full=4500000\ncharge_full_design=5000000\nbatt_full_capacity=100\nnoise\n")
        assertEquals(90, BatteryInfo.healthPercent(m))
        assertEquals("batt_full_capacity", BatteryInfo.limitNode(m))
        assertNull(BatteryInfo.healthPercent(mapOf("charge_full" to "1")))
        assertNull(BatteryInfo.limitNode(mapOf("capacity" to "1")))
        assertTrue(BatteryInfo.setLimit("capacity", 80) != null)
        assertTrue(BatteryInfo.setLimit("batt_full_capacity", 20) != null)
    }

    // ---------------------------------------------------------------- batch backup
    @Test fun backup_sets_are_sorted_newest_first() {
        val sets = BatchBackup.parseSets("20261201_100000\nrandom\n20261207_090000\n")
        assertEquals(listOf("20261207_090000", "20261201_100000"), sets)
    }

    @Test fun packages_come_from_tar_names_only() {
        val pk = BatchBackup.packagesIn("com.a.b.tar.gz\ncom.a.b.apk\nnot a pkg.tar.gz\ncom.c.d.tar.gz\n")
        assertEquals(listOf("com.a.b", "com.c.d"), pk)
        assertFalse(pk.contains("not a pkg"))
    }
}
