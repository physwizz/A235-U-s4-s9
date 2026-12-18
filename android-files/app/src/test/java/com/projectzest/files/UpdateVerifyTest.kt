package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateVerifyTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun newPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private fun pubB64(k: KeyPair) = Base64.getEncoder().encodeToString(k.public.encoded)
    private fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun sign(k: KeyPair, files: Map<String, ByteArray>): String {
        val msg = UpdateVerify.message(files.mapValues { hex(it.value) })
        val s = Signature.getInstance("SHA256withECDSA").apply { initSign(k.private); update(msg) }
        return Base64.getEncoder().encodeToString(s.sign())
    }

    private fun zip(files: Map<String, ByteArray>, sig: String?, extra: List<Pair<String, ByteArray>> = emptyList()): File {
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
            if (sig != null) { z.putNextEntry(ZipEntry(UpdateVerify.SIG_ENTRY)); z.write(sig.toByteArray()); z.closeEntry() }
            extra.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
        }
        return f
    }

    private val files = mapOf("module.prop" to "id=zile-companion\nversion=v1".toByteArray(), "customize.sh" to "echo hi".toByteArray())

    @Test fun a_signed_zip_passes() {
        val k = newPair()
        assertNull(UpdateVerify.verifyZip(zip(files, sign(k, files)), pubB64(k)))
    }

    @Test fun no_key_means_refused() {
        val k = newPair()
        assertEquals(UpdateVerify.Why.NO_KEY, UpdateVerify.verifyZip(zip(files, sign(k, files)), ""))
    }

    @Test fun an_unsigned_zip_is_refused() {
        assertEquals(UpdateVerify.Why.NO_SIG, UpdateVerify.verifyZip(zip(files, null), pubB64(newPair())))
    }

    @Test fun a_changed_file_breaks_the_signature() {
        val k = newPair()
        val sig = sign(k, files)
        val evil = files + ("customize.sh" to "rm -rf /data".toByteArray())
        assertEquals(UpdateVerify.Why.BAD_SIG, UpdateVerify.verifyZip(zip(evil, sig), pubB64(k)))
    }

    @Test fun an_added_or_removed_file_breaks_the_signature() {
        val k = newPair()
        val sig = sign(k, files)
        assertEquals(UpdateVerify.Why.BAD_SIG, UpdateVerify.verifyZip(zip(files, sig, listOf("extra.sh" to "x".toByteArray())), pubB64(k)))
        assertEquals(UpdateVerify.Why.BAD_SIG, UpdateVerify.verifyZip(zip(files - "customize.sh", sig), pubB64(k)))
    }

    @Test fun a_signature_from_another_key_is_refused() {
        val mine = newPair()
        val theirs = newPair()
        assertEquals(UpdateVerify.Why.BAD_SIG, UpdateVerify.verifyZip(zip(files, sign(theirs, files)), pubB64(mine)))
    }

    @Test fun a_renamed_file_breaks_the_signature() {
        val k = newPair()
        val sig = sign(k, files)
        val renamed = mapOf("module.prop" to files.getValue("module.prop"), "post-fs-data.sh" to files.getValue("customize.sh"))
        assertEquals(UpdateVerify.Why.BAD_SIG, UpdateVerify.verifyZip(zip(renamed, sig), pubB64(k)))
    }

    @Test fun unsafe_and_non_ascii_names_are_refused() {
        val k = newPair()
        val sig = sign(k, files)
        assertEquals(UpdateVerify.Why.BAD_ZIP, UpdateVerify.verifyZip(zip(files + ("../evil.sh" to ByteArray(1)), sig), pubB64(k)))
        assertEquals(UpdateVerify.Why.BAD_ZIP, UpdateVerify.verifyZip(zip(files + ("ملف.sh" to ByteArray(1)), sig), pubB64(k)))
    }

    @Test fun garbage_in_gives_a_reason_not_a_crash() {
        val k = newPair()
        assertEquals(UpdateVerify.Why.BAD_ZIP, UpdateVerify.verifyZip(tmp.newFile().also { it.writeText("not a zip") }, pubB64(k)))
        assertEquals(UpdateVerify.Why.BAD_KEY, UpdateVerify.verifyZip(zip(files, "x"), "AAAA"))
        assertFalse(UpdateVerify.verify(ByteArray(3), "!!!not base64!!!", pubB64(k)))
    }

    @Test fun the_message_does_not_depend_on_the_order_of_the_entries() {
        val a = UpdateVerify.message(linkedMapOf("b" to "2", "a" to "1"))
        val b = UpdateVerify.message(linkedMapOf("a" to "1", "b" to "2"))
        assertTrue(a.contentEquals(b))
    }

    @Test fun every_reason_has_a_text_in_both_languages() {
        UpdateVerify.Why.values().forEach { w -> val (en, ar) = UpdateVerify.explain(w); assertTrue(en.isNotBlank() && ar.isNotBlank()) }
    }
}
