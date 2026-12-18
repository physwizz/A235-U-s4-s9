package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/** Integrity hashes, ROM audit parsing, zip / Magisk module building and write statistics. Plain JVM. */
class RomToolsTest {

    private val H1 = "a".repeat(64)
    private val H2 = "b".repeat(64)

    // ---------------------------------------------------------------- integrity check
    @Test fun sha256sum_lines_are_parsed_and_junk_is_skipped() {
        val m = SysHash.parseSums("$H1  /system/build.prop\nnot a line\n${H2.uppercase()} */system/etc/hosts\n123  /short\n")
        assertEquals(mapOf("/system/build.prop" to H1, "/system/etc/hosts" to H2), m)
    }

    @Test fun baseline_text_round_trips() {
        val m = mapOf("/b" to H2, "/a" to H1)
        assertEquals(m, SysHash.parseSums(SysHash.serialize(m)))
        assertTrue(SysHash.serialize(m).startsWith(H1))   // sorted by path
    }

    @Test fun compare_finds_changed_new_and_missing_files() {
        val base = mapOf("/a" to H1, "/b" to H1, "/c" to H1)
        val now = mapOf("/a" to H1, "/b" to H2, "/d" to H1)
        val d = SysHash.compare(base, now)
        assertEquals(listOf("/b"), d.changed)
        assertEquals(listOf("/d"), d.added)
        assertEquals(listOf("/c"), d.missing)
        assertEquals(1, d.same)
        assertFalse(d.clean)
        assertTrue(SysHash.compare(base, base).clean)
    }

    @Test fun unsafe_paths_never_reach_the_script() {
        val paths = SysHash.allPaths(listOf("/ok/file.txt", "/bad path", "/x/../etc", "/a;rm -rf /", "relative", " /ok/file.txt "))
        assertTrue("/ok/file.txt" in paths)
        assertEquals(1, paths.count { it == "/ok/file.txt" })
        assertTrue(paths.none { it.contains(' ') || it.contains(';') || it.contains("..") })
        val script = SysHash.script(listOf("/a/b", "/bad path"))
        assertTrue(script.contains("'/a/b'"))
        assertFalse(script.contains("bad path"))
        assertEquals("true", SysHash.script(listOf("/bad path")))
    }

    // ---------------------------------------------------------------- ROM audit
    @Test fun audit_output_becomes_ranked_findings() {
        val out = """
            SUID|/system/bin/run-as
            SUID|/system/xbin/su
            SGID|/system/bin/foo
            WWFILE|/system/etc/leak.conf
            WWDIR|/vendor/tmpdir
            PROP|ro.debuggable|1
            PROP|ro.secure|1
            PROP|ro.adb.secure|0
            PROP|ro.build.tags|release-keys,test-keys
            PROP|ro.boot.verifiedbootstate|orange
            SELINUX|Permissive
        """.trimIndent()
        val f = RomAudit.parse(out)
        val high = f.filter { it.level == RomAudit.Level.HIGH }.map { it.detail }
        assertTrue("/system/xbin/su" in high)
        assertTrue("/system/etc/leak.conf" in high)
        assertTrue(high.any { it.contains("debuggable") })
        assertTrue(high.any { it.contains("SELinux") })
        assertEquals(RomAudit.Level.INFO, f.first { it.detail == "/system/bin/run-as" }.level)
        assertTrue(f.any { it.kind == "BOOT" })
        assertTrue(f.any { it.detail.contains("test-keys") })
        assertFalse(f.any { it.detail.contains("ro.secure") })
        assertEquals(RomAudit.Level.HIGH, f.first().level)   // worst first
        assertEquals(RomAudit.Level.INFO, f.last().level)
    }

    @Test fun clean_audit_has_no_findings_and_junk_lines_are_ignored() {
        val clean = "PROP|ro.debuggable|0\nPROP|ro.secure|1\nPROP|ro.adb.secure|1\nPROP|ro.build.tags|release-keys\n" +
            "PROP|ro.boot.verifiedbootstate|green\nPROP|ro.boot.flash.locked|1\nSELINUX|Enforcing\nrandom text\n|\n"
        assertTrue(RomAudit.parse(clean).isEmpty())
        val f = RomAudit.parse("SUID|/system/bin/x\nSUID|/system/bin/x")
        assertEquals(1, f.size)
        assertEquals(Triple(1, 0, 0), RomAudit.counts(f))
        assertTrue(RomAudit.report(f).startsWith("ROM security audit: 1 high"))
    }

    // ---------------------------------------------------------------- zip builder
    private val meta = ZipBuild.Meta("my-mod", "My mod", "1.0", 1, "me", "does things")

    @Test fun entry_lines_accept_both_forms() {
        val e = ZipBuild.parseEntries("# comment\n\n/system/etc/hosts\n /sdcard/h -> /system/etc/hosts2 \n")
        assertEquals(listOf(ZipBuild.Entry("/system/etc/hosts", "/system/etc/hosts"), ZipBuild.Entry("/sdcard/h", "/system/etc/hosts2")), e)
    }

    @Test fun valid_input_passes_and_bad_input_is_named() {
        val ok = listOf(ZipBuild.Entry("/sdcard/h", "/system/etc/hosts"))
        assertTrue(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, ok).isEmpty())
        assertTrue(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, emptyList()).isNotEmpty())
        // outside the allowed roots, traversal, duplicates, odd characters
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, listOf(ZipBuild.Entry("/a", "/data/x"))).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, listOf(ZipBuild.Entry("/a", "/system/../data/x"))).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, listOf(ZipBuild.Entry("/a", "/system/a b"))).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, ok + ok).isEmpty())
        // /odm is fine for a recovery zip, not for a module
        val odm = listOf(ZipBuild.Entry("/a", "/odm/etc/x"))
        assertTrue(ZipBuild.validate(ZipBuild.Kind.RECOVERY, meta, odm).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta, odm).isEmpty())
    }

    @Test fun metadata_cannot_inject_lines_or_shell() {
        val ok = listOf(ZipBuild.Entry("/a", "/system/x"))
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta.copy(description = "a\nid=evil"), ok).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.RECOVERY, meta.copy(name = "x\"; rm -rf /; \""), ok).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.RECOVERY, meta.copy(version = "$(id)"), ok).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta.copy(id = "1bad id"), ok).isEmpty())
        assertFalse(ZipBuild.validate(ZipBuild.Kind.MAGISK, meta.copy(versionCode = 0), ok).isEmpty())
    }

    @Test fun zip_paths_follow_the_module_layout() {
        assertEquals("system/etc/hosts", ZipBuild.zipPath(ZipBuild.Kind.MAGISK, "/system/etc/hosts"))
        assertEquals("system/vendor/etc/x", ZipBuild.zipPath(ZipBuild.Kind.MAGISK, "/vendor/etc/x"))
        assertEquals("files/system/etc/hosts", ZipBuild.zipPath(ZipBuild.Kind.RECOVERY, "/system/etc/hosts"))
        assertEquals("755", ZipBuild.modeFor("/system/xbin/tool"))
        assertEquals("644", ZipBuild.modeFor("/system/etc/hosts"))
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out[e.name] = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        return out
    }

    @Test fun magisk_module_zip_has_the_expected_files() {
        val entries = listOf(ZipBuild.Entry("/sdcard/h", "/system/etc/hosts"))
        val out = ByteArrayOutputStream()
        val errors = ZipBuild.build(ZipBuild.Kind.MAGISK, meta, entries, { ByteArrayInputStream("127.0.0.1 x".toByteArray()) }, out)
        assertTrue(errors.isEmpty())
        val z = unzip(out.toByteArray())
        assertEquals("127.0.0.1 x", z["system/etc/hosts"])
        assertTrue(z["module.prop"]!!.contains("id=my-mod\n"))
        assertTrue(z["module.prop"]!!.contains("versionCode=1\n"))
        assertEquals("#MAGISK\n", z["META-INF/com/google/android/updater-script"])
        assertNotNull(z["META-INF/com/google/android/update-binary"])
    }

    @Test fun recovery_zip_lists_files_and_script_has_no_marker_left() {
        val entries = listOf(ZipBuild.Entry("/a", "/system/xbin/tool"), ZipBuild.Entry("/b", "/system/etc/hosts"))
        val out = ByteArrayOutputStream()
        val errors = ZipBuild.build(ZipBuild.Kind.RECOVERY, meta, entries, { ByteArrayInputStream("x".toByteArray()) }, out)
        assertTrue(errors.isEmpty())
        val z = unzip(out.toByteArray())
        assertEquals("755 /system/xbin/tool\n644 /system/etc/hosts\n", z["zest-files.list"])
        assertEquals("x", z["files/system/xbin/tool"])
        val script = z["META-INF/com/google/android/update-binary"]!!
        assertTrue(script.startsWith("#!/sbin/sh"))
        assertFalse(script.contains('§'))
        assertTrue(script.contains("\$ZIPFILE"))
        assertTrue(script.contains("My mod 1.0"))
    }

    @Test fun unreadable_source_is_reported_and_bad_input_writes_nothing() {
        val out = ByteArrayOutputStream()
        val errors = ZipBuild.build(ZipBuild.Kind.MAGISK, meta, listOf(ZipBuild.Entry("/missing", "/system/x")), { null }, out)
        assertEquals(1, errors.size)
        assertTrue(errors[0].contains("/missing"))
        val out2 = ByteArrayOutputStream()
        assertFalse(ZipBuild.build(ZipBuild.Kind.MAGISK, meta, emptyList(), { null }, out2).isEmpty())
        assertEquals(0, out2.size())
    }

    @Test fun file_names_are_safe() {
        assertEquals("my-mod-1.0-module.zip", ZipBuild.fileName(ZipBuild.Kind.MAGISK, meta))
        assertEquals("my-mod-v1_2-flash.zip", ZipBuild.fileName(ZipBuild.Kind.RECOVERY, meta.copy(version = "v1 2")))
    }

    // ---------------------------------------------------------------- top storage writers
    @Test fun process_names_are_reduced_to_the_app() {
        assertEquals("com.app", WriteStats.baseName("com.app:service"))
        assertEquals("logd", WriteStats.baseName("/system/bin/logd"))
        assertEquals("com.app", WriteStats.baseName(" com.app "))
    }

    @Test fun writes_of_one_app_are_added_up() {
        val m = WriteStats.parse("com.a|100\ncom.a:push|50\ncom.b|7\ngarbage\n|9\ncom.c|notanumber\ncom.d|-5\n")
        assertEquals(mapOf("com.a" to 150L, "com.b" to 7L), m)
    }

    @Test fun delta_handles_new_and_restarted_processes() {
        val before = mapOf("a" to 100L, "b" to 500L, "gone" to 10L)
        val after = mapOf("a" to 160L, "b" to 20L, "new" to 5L, "idle" to 0L)
        val d = WriteStats.delta(before, after)
        assertEquals(mapOf("a" to 60L, "b" to 20L, "new" to 5L), d)
        assertEquals(listOf("a" to 60L, "b" to 20L, "new" to 5L), WriteStats.top(d))
        assertEquals(2, WriteStats.top(d, 2).size)
    }

    @Test fun daily_projection() {
        assertEquals(86_400L * 10, WriteStats.perDay(10, 1))
        assertEquals(1_440L, WriteStats.perDay(1, 60))
        assertEquals(0L, WriteStats.perDay(100, 0))
    }
}
