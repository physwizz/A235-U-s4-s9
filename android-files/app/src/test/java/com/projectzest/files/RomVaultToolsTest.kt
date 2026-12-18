package com.projectzest.files

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/** ROM compare, vault encryption, boot log parsing, debloat list and charging values. Plain JVM. */
class RomVaultToolsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val H1 = "a".repeat(64)
    private val H2 = "b".repeat(64)

    // ---------------------------------------------------------------- ROM compare
    @Test fun relative_and_absolute_manifest_lines_give_the_same_paths() {
        val m = RomCompare.parse("$H1  ./etc/hosts\n$H2  /bin/sh\njunk\n$H1  ./sp ace/file\n")
        assertEquals(mapOf("/etc/hosts" to H1, "/bin/sh" to H2, "/sp ace/file" to H1), m)
        assertEquals(m, RomCompare.parse(RomCompare.serialize(m)))
    }

    @Test fun compare_reports_changed_added_and_removed() {
        val older = mapOf("/a" to H1, "/b" to H1, "/gone" to H1)
        val newer = mapOf("/a" to H1, "/b" to H2, "/new" to H1)
        val d = RomCompare.compare(older, newer)
        assertEquals(listOf("/b"), d.changed)
        assertEquals(listOf("/new"), d.added)
        assertEquals(listOf("/gone"), d.missing)
        assertTrue(RomCompare.summary(d).startsWith("changed 1, new 1, removed 1"))
        assertTrue(RomCompare.report(d).contains("removed  /gone"))
    }

    @Test fun folder_must_be_a_safe_path_and_names_are_cleaned() {
        assertNull(RomCompare.script("/bad path"))
        assertNull(RomCompare.script("/a/../b"))
        assertTrue(RomCompare.script("/system")!!.startsWith("cd '/system' && find . -xdev -type f"))
        assertEquals("my_rom_v1", RomCompare.safeName(" my rom/v1 "))
        assertEquals("rom", RomCompare.safeName("  "))
    }

    // ---------------------------------------------------------------- vault
    private val pw = "correct horse".toCharArray()

    @Test fun encrypt_then_decrypt_returns_the_same_bytes() {
        val data = ByteArray(100_000) { (it * 31).toByte() }
        val enc = ByteArrayOutputStream()
        Vault.encrypt(ByteArrayInputStream(data), enc, pw, iter = 2_000)
        val blob = enc.toByteArray()
        assertTrue(blob.size > data.size)
        assertFalse(String(blob, Charsets.ISO_8859_1).contains(String(data.copyOf(32), Charsets.ISO_8859_1)))
        val dec = ByteArrayOutputStream()
        Vault.decrypt(ByteArrayInputStream(blob), dec, pw)
        assertArrayEquals(data, dec.toByteArray())
    }

    @Test fun two_encryptions_of_the_same_data_differ() {
        val a = ByteArrayOutputStream().also { Vault.encrypt(ByteArrayInputStream("x".toByteArray()), it, pw, 2_000) }.toByteArray()
        val b = ByteArrayOutputStream().also { Vault.encrypt(ByteArrayInputStream("x".toByteArray()), it, pw, 2_000) }.toByteArray()
        assertFalse(a.contentEquals(b))
    }

    private fun expectWrong(blob: ByteArray, password: CharArray) {
        try {
            Vault.decrypt(ByteArrayInputStream(blob), ByteArrayOutputStream(), password)
            fail("should not decrypt")
        } catch (e: Vault.WrongPassword) {
            // expected
        }
    }

    @Test fun wrong_password_and_tampering_are_refused() {
        val enc = ByteArrayOutputStream().also { Vault.encrypt(ByteArrayInputStream("secret data".toByteArray()), it, pw, 2_000) }.toByteArray()
        expectWrong(enc, "wrong password".toCharArray())
        val flippedBody = enc.copyOf().also { it[it.size - 3] = (it[it.size - 3].toInt() xor 1).toByte() }
        expectWrong(flippedBody, pw)
        val flippedHeader = enc.copyOf().also { it[30] = (it[30].toInt() xor 1).toByte() }   // inside the IV
        expectWrong(flippedHeader, pw)
        expectWrong(enc.copyOf(enc.size - 5), pw)      // truncated
        expectWrong("not a vault file at all, just text".toByteArray(), pw)
        expectWrong(ByteArray(3), pw)
    }

    @Test fun file_round_trip_keeps_the_original_and_refuses_to_overwrite() {
        val f = tmp.newFile("note.txt").also { it.writeText("hello vault") }
        assertNull(Vault.encryptPath(f, pw, tmp.newFolder("t")))
        val z = File(tmp.root, "note.txt.zvt")
        assertTrue(z.exists() && f.exists())
        assertNotNull(Vault.encryptPath(f, pw, tmp.newFolder("t2")))     // vault file already there
        f.delete()
        assertNull(Vault.decryptPath(z, pw))
        assertEquals("hello vault", File(tmp.root, "note.txt").readText())
        assertNotNull(Vault.decryptPath(z, pw))                          // target exists now
        assertFalse(File(tmp.root, "note.txt.part").exists())
    }

    @Test fun wrong_password_leaves_no_partial_file() {
        val f = tmp.newFile("a.bin").also { it.writeBytes(ByteArray(1000)) }
        assertNull(Vault.encryptPath(f, pw, tmp.newFolder("t")))
        f.delete()
        assertNotNull(Vault.decryptPath(File(tmp.root, "a.bin.zvt"), "wrong password".toCharArray()))
        assertFalse(File(tmp.root, "a.bin").exists())
        assertFalse(File(tmp.root, "a.bin.part").exists())
    }

    @Test fun short_passwords_are_refused_and_folders_become_zips() {
        val f = tmp.newFile("x.txt")
        assertNotNull(Vault.encryptPath(f, "short".toCharArray(), tmp.newFolder("t")))
        val dir = tmp.newFolder("docs")
        File(dir, "one.txt").writeText("1")
        File(dir, "sub").mkdirs()
        File(dir, "sub/two.txt").writeText("2")
        assertNull(Vault.encryptPath(dir, pw, tmp.newFolder("t3")))
        val z = File(tmp.root, "docs.zip.zvt")
        assertTrue(z.exists())
        assertNull(Vault.decryptPath(z, pw))
        val names = ArrayList<String>()
        ZipInputStream(File(tmp.root, "docs.zip").inputStream()).use { zi -> while (true) { names.add((zi.nextEntry ?: break).name) } }
        assertEquals(setOf("docs/one.txt", "docs/sub/two.txt"), names.toSet())
        assertEquals("a", Vault.decryptedName(File("/x/a.zvt")).name)
        assertEquals("b.dec", Vault.decryptedName(File("/x/b")).name)
    }

    // ---------------------------------------------------------------- boot time
    private val LOG = """
        <6>[    3.100000] init: starting service 'ueventd'...
        [    5.500000] init: Command 'mount_all /vendor/etc/fstab --early' action=early-init (/system/etc/init/hw/init.rc:30) took 1200ms and succeeded
        [    6.000000] init: Starting service 'zygote'...
        [    6.100000] init: Command 'start zygote' action=nonencrypted (/system/etc/init/hw/init.rc:900) took 80ms and succeeded
        [   20.250000] init: processing action (sys.boot_completed=1) from (/system/etc/init/hw/init.rc:1000)
        [   21.000000] init: starting service 'late'...
        [   25.000000] init: processing action (sys.boot_completed=1) from (again)
        [   30.000000] kernel noise without the keyword
    """.trimIndent()

    @Test fun boot_log_is_parsed() {
        val r = BootTime.parse(LOG)
        assertEquals(20.25, r.bootCompleted!!, 0.0001)
        assertEquals(listOf("mount_all /vendor/etc/fstab --early" to 1200, "start zygote" to 80), r.slow)
        assertEquals(listOf("ueventd", "zygote", "late"), r.services.map { it.first })
        assertEquals(3.1, r.services.first().second, 0.0001)
    }

    @Test fun empty_log_gives_an_empty_report() {
        val r = BootTime.parse("nothing here")
        assertNull(r.bootCompleted)
        assertTrue(r.slow.isEmpty() && r.services.isEmpty())
    }

    @Test fun runs_round_trip_and_compare() {
        val line = BootTime.serializeRun("2026-12-07 03:00", BootTime.parse(LOG))
        val run = BootTime.parseRun(line)!!
        assertEquals("2026-12-07 03:00", run.label)
        assertEquals(20.25, run.bootSec!!, 0.0001)
        assertEquals(1200, run.cmds["mount_all /vendor/etc/fstab --early"])
        val faster = BootTime.Run("b", 18.0, mapOf("mount_all /vendor/etc/fstab --early" to 900, "start zygote" to 85, "new" to 300))
        val c = BootTime.compare(run, faster)
        assertEquals(-2.25, c.bootDelta!!, 0.0001)
        assertEquals(listOf("mount_all /vendor/etc/fstab --early" to -300, "new" to 300), c.cmdDeltas.sortedBy { it.second })   // +5 ms ignored
        assertNull(BootTime.parseRun("broken line"))
        assertNull(BootTime.compare(run, BootTime.Run("c", null, emptyMap())).bootDelta)
    }

    @Test fun odd_characters_in_names_cannot_break_the_saved_line() {
        val r = BootTime.Report(1.0, listOf("a;b=c\td" to 50), emptyList())
        val run = BootTime.parseRun(BootTime.serializeRun("x\ty", r))!!
        assertEquals(mapOf("a_b_c_d" to 50), run.cmds)
    }

    // ---------------------------------------------------------------- debloat
    @Test fun debloat_list_has_no_duplicates_and_valid_names() {
        val pkgs = Debloat.LIST.map { it.pkg }
        assertEquals(pkgs.size, pkgs.toSet().size)
        assertTrue(pkgs.all { Regex("""^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$""").matches(it) })
        assertTrue(Debloat.LIST.all { it.en.isNotBlank() && it.ar.isNotBlank() })
    }

    @Test fun only_listed_non_keep_packages_can_be_disabled() {
        assertTrue(Debloat.canDisable("com.samsung.android.bixby.agent"))
        assertTrue(Debloat.canDisable("com.samsung.android.fmm"))              // caution, allowed
        assertFalse(Debloat.canDisable("com.sec.android.app.launcher"))        // keep
        assertFalse(Debloat.canDisable("com.android.systemui"))                // not in the list
        assertFalse(Debloat.canDisable("com.projectzest.files"))
        assertTrue(Debloat.LIST.none { it.risk != Debloat.Risk.KEEP && FreezeGroups.isProtected(it.pkg) })
    }

    @Test fun undo_note_lists_every_package() {
        val n = Debloat.undoNote(listOf("a.b", "c.d"), "t")
        assertTrue(n.contains("a.b\nc.d"))
        assertTrue(n.contains("pm enable"))
    }

    // ---------------------------------------------------------------- charging monitor
    @Test fun current_and_voltage_units_are_normalised() {
        assertEquals(1500L, ChargeMon.toMilliAmps("1500000"))
        assertEquals(-1500L, ChargeMon.toMilliAmps("-1500000"))
        assertEquals(900L, ChargeMon.toMilliAmps("900"))
        assertEquals(4200L, ChargeMon.toMilliVolts("4200000"))
        assertEquals(4200L, ChargeMon.toMilliVolts("4200"))
        assertNull(ChargeMon.toMilliAmps("abc"))
    }

    @Test fun reading_and_power() {
        val r = ChargeMon.reading(mapOf("current_now" to "-2000000", "voltage_now" to "4000000", "status" to "Charging"))
        assertEquals(-2000L, r.mA)
        assertEquals(8.0, r.watts!!, 0.0001)
        assertEquals("Charging", r.status)
        assertNull(ChargeMon.reading(emptyMap()).watts)
    }

    @Test fun history_keeps_the_last_values_as_positive_numbers() {
        var h = emptyList<Long>()
        for (v in listOf(-100L, 300L, -200L)) h = ChargeMon.push(h, v, max = 2)
        assertEquals(listOf(300L, 200L), h)
        assertEquals(300L, ChargeMon.peak(h))
        assertEquals(250L, ChargeMon.average(h))
        assertEquals(0L, ChargeMon.peak(emptyList()))
        assertEquals(0L, ChargeMon.average(emptyList()))
    }
}
