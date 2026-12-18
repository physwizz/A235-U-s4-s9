package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Root centre: status, module manager, superuser, DenyList, logs, emergency button, live SELinux rules. Plain JVM. */
class RootCenterToolsTest {
    // ---------------------------------------------------------------- root status
    private fun kv(vararg p: Pair<String, String>) = mapOf(*p)

    @Test fun detect_prefers_the_su_text() {
        assertEquals(RootEnv.Kind.MAGISK, RootEnv.detect(kv("suv" to "27.0:MAGISKSU")))
        assertEquals(RootEnv.Kind.KERNELSU, RootEnv.detect(kv("suv" to "11998:KernelSU")))
        assertEquals(RootEnv.Kind.APATCH, RootEnv.detect(kv("suv" to "APatch 10672")))
        // a leftover ksud file must not win over a su that says Magisk
        assertEquals(RootEnv.Kind.MAGISK, RootEnv.detect(kv("suv" to "27.0:MAGISKSU", "ksud" to "ksud 11000")))
    }

    @Test fun detect_falls_back_to_binaries() {
        assertEquals(RootEnv.Kind.MAGISK, RootEnv.detect(kv("magisk_V" to "27000")))
        assertEquals(RootEnv.Kind.KERNELSU, RootEnv.detect(kv("ksud" to "ksud 11998")))
        assertEquals(RootEnv.Kind.APATCH, RootEnv.detect(kv("apd" to "apd 10672")))
        assertEquals(RootEnv.Kind.UNKNOWN, RootEnv.detect(kv()))
    }

    @Test fun parse_status_for_magisk() {
        val text = "id=uid=0(root) gid=0(root)\nmagisk_v=27.0:MAGISK:R\nmagisk_V=27000\nsu=/system/bin/su\nsuv=27.0:MAGISKSU\nselinux=Enforcing\nzygisk=value=1\ndeny=on\n"
        val s = RootEnv.parseStatus(RootEnv.parseKv(text))
        assertEquals(RootEnv.Kind.MAGISK, s.kind)
        assertEquals("27.0", s.version)
        assertEquals("27000", s.code)
        assertEquals(true, s.zygisk)
        assertEquals(true, s.denyEnforced)
        assertEquals("Enforcing", s.selinux)
        assertEquals("uid=0(root)", s.uid)
    }

    @Test fun parse_kv_keeps_equals_inside_values() {
        assertEquals("value=1", RootEnv.parseKv("zygisk=value=1")["zygisk"])
    }

    private fun status(kind: RootEnv.Kind = RootEnv.Kind.MAGISK, code: String = "27000", zy: Boolean? = true, deny: Boolean? = false, se: String = "Enforcing", su: String = "/system/bin/su") =
        RootEnv.Status(kind, "27.0", code, su, "x", se, zy, deny, "uid=0(root)")

    private fun mod(id: String, off: Boolean = false, rm: Boolean = false, zy: Boolean = false, name: String = id) =
        ModMgr.Mod(id, name, "", "", "", off, rm, zy, false)

    private fun titles(l: List<RootEnv.Issue>) = l.map { it.title }

    @Test fun diagnose_clean_system_only_reports_the_missing_companion() {
        val l = RootEnv.diagnose(status(), emptyList(), emptyList(), "com.projectzest.files", true)
        assertTrue(l.isEmpty())
        val l2 = RootEnv.diagnose(status(), emptyList(), emptyList(), "com.projectzest.files", false)
        assertEquals(1, l2.size)
        assertEquals(RootEnv.Level.INFO, l2[0].level)
    }

    @Test fun diagnose_zygisk_off_with_zygisk_module() {
        val l = RootEnv.diagnose(status(zy = false), listOf(mod("lsposed", zy = true)), emptyList(), "p", true)
        assertEquals(1, l.size)
        assertEquals(RootEnv.Level.HIGH, l[0].level)
        assertTrue(l[0].title.contains("lsposed"))
    }

    @Test fun diagnose_disabled_zygisk_module_is_not_a_problem() {
        val l = RootEnv.diagnose(status(zy = false), listOf(mod("lsposed", off = true, zy = true)), emptyList(), "p", true)
        assertTrue(l.none { it.level == RootEnv.Level.HIGH })
    }

    @Test fun diagnose_denylist_without_zygisk_and_zile_in_denylist() {
        val deny = listOf(DenyList.Entry("com.projectzest.files", "com.projectzest.files"))
        val l = RootEnv.diagnose(status(zy = false, deny = true), emptyList(), deny, "com.projectzest.files", true)
        assertEquals(2, l.count { it.level == RootEnv.Level.HIGH })
    }

    @Test fun diagnose_permissive_selinux_and_missing_su_and_old_magisk() {
        val l = RootEnv.diagnose(status(se = "Permissive", su = "", code = "23000"), emptyList(), emptyList(), "p", true)
        assertEquals(3, l.size)
        assertTrue(l.any { it.level == RootEnv.Level.HIGH })
    }

    @Test fun diagnose_kernelsu_needs_a_zygisk_provider() {
        val s = status(kind = RootEnv.Kind.KERNELSU, zy = null, deny = null)
        val bad = RootEnv.diagnose(s, listOf(mod("lsposed", zy = true)), emptyList(), "p", true)
        assertEquals(1, bad.count { it.level == RootEnv.Level.HIGH })
        val ok = RootEnv.diagnose(s, listOf(mod("lsposed", zy = true), mod("zygisksu")), emptyList(), "p", true)
        assertTrue(ok.none { it.level == RootEnv.Level.HIGH })
    }

    @Test fun diagnose_reports_pending_removal_and_disabled_counts() {
        val l = RootEnv.diagnose(status(), listOf(mod("a", rm = true), mod("b", off = true), mod("c")), emptyList(), "p", true)
        assertEquals(2, l.size)
        assertTrue(l.all { it.level == RootEnv.Level.INFO })
    }

    // ---------------------------------------------------------------- module manager
    @Test fun module_ids_are_checked() {
        assertTrue(ModMgr.validId("zile-companion"))
        assertTrue(ModMgr.validId("lsposed_v1.2"))
        assertFalse(ModMgr.validId(""))
        assertFalse(ModMgr.validId("."))
        assertFalse(ModMgr.validId(".."))
        assertFalse(ModMgr.validId("a/b"))
        assertFalse(ModMgr.validId("a b"))
        assertFalse(ModMgr.validId("a;rm -rf /"))
        assertFalse(ModMgr.validId("-x"))
        assertFalse(ModMgr.validId("x".repeat(65)))
    }

    @Test fun relative_paths_cannot_leave_the_module() {
        assertTrue(ModMgr.validRel("system/bin/tool"))
        assertFalse(ModMgr.validRel("../other/module.prop"))
        assertFalse(ModMgr.validRel("a/../../b"))
        assertFalse(ModMgr.validRel("/etc/passwd"))
        assertFalse(ModMgr.validRel(""))
        assertNull(ModMgr.filePath("zile", "../x"))
        assertNull(ModMgr.filePath("../zile", "x"))
        assertEquals("/data/adb/modules/zile/service.sh", ModMgr.filePath("zile", "service.sh"))
    }

    @Test fun module_list_is_parsed_with_flags() {
        val text = """
@@zile-companion
#action=1
id=zile-companion
name=Zile Companion
version=v1.0
author=Zile
description=Gives Zile its permissions.

@@lsposed
#disable=1
#zygisk=1
id=lsposed
name=LSPosed
version=v1.9

@@zz-broken
#remove=1

@@bad/id
name=Evil
"""
        val l = ModMgr.parseList(text)
        assertEquals(3, l.size)   // bad/id is dropped
        assertEquals(setOf("zile-companion", "lsposed", "zz-broken"), l.map { it.id }.toSet())
        val z = l.first { it.id == "zile-companion" }
        assertEquals("Zile Companion", z.name)
        assertEquals("v1.0", z.version)
        assertTrue(z.hasAction)
        assertFalse(z.disabled)
        val ls = l.first { it.id == "lsposed" }
        assertTrue(ls.disabled)
        assertTrue(ls.zygisk)
        val b = l.first { it.id == "zz-broken" }
        assertTrue(b.remove)
        assertEquals("zz-broken", b.name)    // no module.prop: falls back to the id
    }

    @Test fun module_list_sorts_by_name_ignoring_case() {
        val l = ModMgr.parseList("@@a\nname=banana\n\n@@b\nname=Apple\n\n@@c\nname=cherry\n")
        assertEquals(listOf("b", "a", "c"), l.map { it.id })
    }

    @Test fun module_props_ignore_comments_and_crlf() {
        val p = ModMgr.parseProps("# comment\r\nid=x\r\nname = My Mod \r\nnoequals\r\n")
        assertEquals("x", p["id"])
        assertEquals("My Mod", p["name"])
        assertEquals(2, p.size)
    }

    @Test fun module_file_rows() {
        val rows = ModMgr.parseFiles("d ./system\nd ./system/bin\nf ./module.prop\nf ./system/bin/tool\nf ./../evil\ngarbage\n")
        assertEquals(listOf("module.prop", "system", "system/bin", "system/bin/tool"), rows.map { it.rel })
        assertTrue(rows.first { it.rel == "system" }.isDir)
        assertFalse(rows.first { it.rel == "module.prop" }.isDir)
    }

    @Test fun module_commands_refuse_bad_ids() {
        assertNull(ModMgr.filesCommand("a;b"))
        assertNull(ModMgr.logCommand("a b"))
        assertNull(ModMgr.actionCommand("../x"))
        assertNotNull(ModMgr.filesCommand("ok"))
        assertTrue(ModMgr.actionCommand("ok")!!.contains("'/data/adb/modules/ok'"))
    }

    @Test fun install_command_per_manager() {
        assertEquals("magisk --install-module '/data/local/tmp/a.zip'", ModMgr.installCommand(RootEnv.Kind.MAGISK, "/data/local/tmp/a.zip"))
        assertTrue(ModMgr.installCommand(RootEnv.Kind.KERNELSU, "/data/local/tmp/a.zip")!!.contains("module install '/data/local/tmp/a.zip'"))
        assertTrue(ModMgr.installCommand(RootEnv.Kind.APATCH, "/x.zip")!!.contains("/data/adb/apd"))
        assertNull(ModMgr.installCommand(RootEnv.Kind.UNKNOWN, "/x.zip"))
    }

    private fun zip(vararg entries: Pair<String, String>): File {
        val f = File.createTempFile("mod", ".zip")
        f.deleteOnExit()
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, c) in entries) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
        return f
    }

    @Test fun zip_is_checked_before_install() {
        val ok = ModMgr.readZip(zip("module.prop" to "id=demo\nname=Demo\nversion=v2\n", "service.sh" to "#!/system/bin/sh\n"))
        assertNull(ok.error)
        assertEquals("demo", ok.id)
        assertEquals("Demo", ok.name)
        assertEquals("v2", ok.version)

        assertNotNull(ModMgr.readZip(zip("service.sh" to "x")).error)                          // no module.prop
        assertNotNull(ModMgr.readZip(zip("module.prop" to "name=No id\n")).error)              // no id
        assertNotNull(ModMgr.readZip(zip("module.prop" to "id=a/b\n")).error)                   // bad id
        assertNotNull(ModMgr.readZip(zip("module.prop" to "id=x\n", "../evil.sh" to "x")).error) // path traversal
        val notZip = File.createTempFile("not", ".zip").also { it.writeText("hello"); it.deleteOnExit() }
        assertNotNull(ModMgr.readZip(notZip).error)
    }

    // ---------------------------------------------------------------- superuser manager
    @Test fun policies_are_parsed_and_allowed_ones_come_first() {
        val text = "uid=10200|policy=1|until=0|logging=1|notification=1\nuid=10100|policy=2|until=0|logging=1|notification=0\nnoise\n"
        val l = SuMgr.parsePolicies(text)
        assertEquals(listOf(10100, 10200), l.map { it.uid })
        assertTrue(l[0].allowed)
        assertFalse(l[0].notification)
        assertFalse(l[1].allowed)
    }

    @Test fun pm_list_with_uids() {
        val l = SuMgr.parsePkgUids("package:com.a uid:10123\npackage:com.b uid:1000\nbroken\n")
        assertEquals(listOf("com.a" to 10123, "com.b" to 1000), l)
    }

    @Test fun grant_and_forget_sql_use_numbers_only() {
        assertEquals("INSERT OR REPLACE INTO policies (uid,policy,until,logging,notification) VALUES(10123,2,0,1,1)", SuMgr.grantSql(10123, true))
        assertTrue(SuMgr.grantSql(10123, false).contains("VALUES(10123,1,"))
        assertEquals("DELETE FROM policies WHERE uid=10123", SuMgr.forgetSql(10123))
        assertTrue(SuMgr.sql("SELECT 1").startsWith("magisk --sqlite '"))
    }

    @Test fun zile_cannot_change_its_own_root() {
        assertFalse(SuMgr.canChange(10150, 10150))
        assertFalse(SuMgr.canChange(0, 10150))
        assertTrue(SuMgr.canChange(10151, 10150))
    }

    // ---------------------------------------------------------------- DenyList
    @Test fun denylist_lines() {
        val l = DenyList.parse("com.bank|com.bank\ncom.bank|com.bank:remote\ncom.game\nmagisk: command not found\n\n")
        assertEquals(3, l.size)
        assertEquals(DenyList.Entry("com.game", "com.game"), l[2])
        assertEquals(listOf("com.bank" to 2, "com.game" to 1), DenyList.group(l))
    }

    @Test fun denylist_commands_are_quoted_and_checked() {
        assertEquals("magisk --denylist add 'com.a.b' 2>&1", DenyList.addCommand("com.a.b"))
        assertNull(DenyList.addCommand("com.a; reboot"))
        assertNull(DenyList.addCommand("a b"))
        assertEquals("magisk --denylist rm 'com.a' 'com.a:svc' 2>&1", DenyList.removeCommand(DenyList.Entry("com.a", "com.a:svc")))
        assertTrue(DenyList.enforceCommand(true).contains("enable"))
        assertTrue(DenyList.enforceCommand(false).contains("disable"))
    }

    // ---------------------------------------------------------------- logs
    @Test fun su_log_rows_survive_pipes_and_line_breaks_in_the_command() {
        val text = "from_uid=10100|package_name=com.termux|command=sh -c 'a | b'|action=2|time=1700000000\n" +
            "from_uid=10200|package_name=|command=echo one\ntwo|action=1|time=1700000100000\n"
        val l = RootLogs.parseSuLogs(text)
        assertEquals(2, l.size)
        assertEquals("com.termux", l[0].pkg)
        assertEquals("sh -c 'a | b'", l[0].cmd)
        assertEquals(SuMgr.ALLOW, l[0].action)
        assertEquals("echo one\ntwo", l[1].cmd)
        assertEquals(SuMgr.DENY, l[1].action)
        assertEquals(1700000100000L, l[1].time)
    }

    @Test fun log_time_accepts_seconds_and_milliseconds() {
        assertEquals(RootLogs.fmtTime(1700000000L), RootLogs.fmtTime(1700000000000L))
        assertEquals("-", RootLogs.fmtTime(0))
    }

    @Test fun manager_log_command_depends_on_the_manager() {
        assertTrue(RootLogs.managerLogCommand(RootEnv.Kind.MAGISK).contains("logcat"))
        assertTrue(RootLogs.managerLogCommand(RootEnv.Kind.KERNELSU).contains("dmesg"))
        assertTrue(RootLogs.managerLogCommand(RootEnv.Kind.APATCH).contains("apatch"))
    }

    // ---------------------------------------------------------------- emergency button
    @Test fun panic_script_records_what_it_turns_off_and_never_deletes() {
        val s = Panic.disableAllScript(true)
        assertTrue(s.contains("touch \"\$d/disable\""))
        assertTrue(s.contains("chmod 644"))
        assertTrue(s.contains(Panic.STATE))
        assertFalse(s.contains("rm -rf"))
        assertFalse(s.contains("§"))
        // modules only: the boot-script loop is not there
        assertFalse(Panic.disableAllScript(false).contains("chmod 644"))
    }

    @Test fun restore_script_turns_back_only_what_was_saved() {
        val s = Panic.restoreScript()
        assertTrue(s.contains("rm -f \"/data/adb/modules/\${l#m:}/disable\""))
        assertTrue(s.contains("chmod 755"))
        assertFalse(s.contains("§"))
    }

    @Test fun panic_counts_and_state() {
        assertEquals(Panic.Counts(3, 1), Panic.parseCounts("modules=3\nscripts=1\n"))
        assertEquals(Panic.Counts(0, 0), Panic.parseCounts(""))
        assertEquals(Panic.Counts(2, 1), Panic.parseState("m:a\nm:b\ns:/data/adb/service.d/x.sh\n"))
    }

    @Test fun rescue_script_is_standalone_and_has_a_hard_mode() {
        val s = Panic.rescueScript()
        assertTrue(s.startsWith("#!/system/bin/sh"))
        assertTrue(s.contains("\"\$1\" = \"hard\""))
        assertTrue(s.contains("/cache/.disable_magisk"))
        assertTrue(s.contains("touch \"\${m}disable\""))
        assertFalse(s.contains("rm -rf"))
        assertFalse(s.contains("§"))
    }

    // ---------------------------------------------------------------- live SELinux rules
    @Test fun sepolicy_plain_rule() {
        val p = SePolicy.parse("allow untrusted_app some_file file read")
        assertNull(p.error)
        assertEquals(listOf("allow untrusted_app some_file file read"), p.rules)
    }

    @Test fun sepolicy_audit2allow_line_becomes_one_rule_per_permission() {
        val p = SePolicy.parse("allow untrusted_app some_file:file { read open getattr };")
        assertNull(p.error)
        assertEquals(
            listOf("allow untrusted_app some_file file read", "allow untrusted_app some_file file open", "allow untrusted_app some_file file getattr"),
            p.rules,
        )
    }

    @Test fun sepolicy_permissive_type() {
        assertEquals(listOf("permissive vold"), SePolicy.parse("permissive vold").rules)
        assertNotNull(SePolicy.parse("permissive a b").error)
    }

    @Test fun sepolicy_refuses_wildcards_symbols_and_unknown_verbs() {
        assertNotNull(SePolicy.parse("allow * * * *").error)
        assertNotNull(SePolicy.parse("allow a b c *").error)
        assertNotNull(SePolicy.parse("allow a b c d && reboot").error)
        assertNotNull(SePolicy.parse("allow a b c d | reboot").error)
        assertNotNull(SePolicy.parse("deny a b c d").error)
        assertNotNull(SePolicy.parse("allow a b c d\nallow e f g h").error)
        assertNotNull(SePolicy.parse("allow a b c \$(reboot)").error)
        assertNotNull(SePolicy.parse("allow a b c 'x'").error)
        assertNotNull(SePolicy.parse("allow a b c").error)
        assertNotNull(SePolicy.parse("").error)
        assertNull(SePolicy.parse("   ").rules.firstOrNull())
    }

    @Test fun sepolicy_limits_the_number_of_permissions() {
        val many = (1..13).joinToString(" ") { "p$it" }
        assertNotNull(SePolicy.parse("allow a b c { $many }").error)
        assertNull(SePolicy.parse("allow a b c { ${(1..12).joinToString(" ") { "p$it" }} }").error)
    }

    @Test fun sepolicy_names_powerful_permissions() {
        val r = SePolicy.parse("allow a b c { read setenforce sys_module }").rules
        assertEquals(listOf("setenforce", "sys_module"), SePolicy.scary(r))
        assertTrue(SePolicy.scary(SePolicy.parse("allow a b c read").rules).isEmpty())
    }

    @Test fun sepolicy_apply_script_snapshots_first_and_reverts_by_itself() {
        val s = SePolicy.applyScript(listOf("allow a b c d"), 60)
        assertFalse(s.contains("§"))
        val snap = s.indexOf("cat /sys/fs/selinux/policy")
        val live = s.indexOf("--live 'allow a b c d'")
        val timer = s.indexOf("nohup sh -c")
        assertTrue(snap in 0 until live)
        assertTrue(live < timer)
        assertTrue(s.contains("--load \"\$3\" --live"))
        assertTrue(s.contains("sh 60 "))
        // a rejected rule loads the snapshot back at once
        assertTrue(s.contains("exit 4"))
    }

    @Test fun sepolicy_timer_is_clamped() {
        assertEquals(15, SePolicy.clampSeconds(1))
        assertEquals(300, SePolicy.clampSeconds(99999))
        assertEquals(60, SePolicy.clampSeconds(60))
        assertTrue(SePolicy.applyScript(listOf("allow a b c d"), 99999).contains("sh 300 "))
    }

    @Test fun sepolicy_pending_status() {
        assertEquals(45, SePolicy.parsePending("pending 1234 1700000145 1700000100"))
        assertEquals(0, SePolicy.parsePending("pending 1234 1700000100 1700000200"))
        assertNull(SePolicy.parsePending(""))
        assertNull(SePolicy.parsePending("pending 1 x y"))
    }
}
