package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Archive bombs: too many bytes or too many entries stop the extraction with a message instead of filling the phone. */
class ArchiveLimitsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): File {
        val f = File(tmp.root, "t.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, d) in entries) { z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() }
        }
        return f
    }

    @Test fun a_zip_that_expands_past_the_limit_is_stopped() {
        val zip = zipOf("big.bin" to ByteArray(2 * 1024 * 1024)) // 2 MB of zeros: tiny as a zip, big when unpacked
        val err = Archive.unzip(zip, File(tmp.root, "d"), maxBytes = 100_000)
        assertNotNull(err)
        assertTrue(err!!.contains("too big"))
    }

    @Test fun a_normal_zip_passes_under_the_default_limit() {
        val zip = zipOf("a.txt" to "hello".toByteArray())
        val dest = File(tmp.root, "d")
        assertNull(Archive.unzip(zip, dest))
        assertEquals("hello", File(dest, "a.txt").readText())
    }

    @Test fun the_entry_counter_stops_at_the_limit() {
        val b = ExtractBudget(tmp.root, maxBytes = 1_000)
        for (i in 1..ExtractBudget.MAX_ENTRIES) b.entry("e$i")
        val ex = runCatching { b.entry("one too many") }.exceptionOrNull()
        assertTrue(ex is SecurityException)
    }

    @Test fun the_byte_counter_adds_up_across_files() {
        val b = ExtractBudget(tmp.root, maxBytes = 150)
        b.copy(ByteArray(100).inputStream(), java.io.ByteArrayOutputStream(), "one")
        val ex = runCatching { b.copy(ByteArray(100).inputStream(), java.io.ByteArrayOutputStream(), "two") }.exceptionOrNull()
        assertTrue(ex is SecurityException)
    }
}
