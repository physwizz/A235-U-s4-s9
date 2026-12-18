package com.projectzest.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater

// Same cases as tests/admin-gitpush.test.mjs (the web version), against the Kotlin port.

private class TF(val name: String, val data: ByteArray = ByteArray(0), val mode: Int = 0x81A4, val store: Boolean = false)

private fun deflate(raw: ByteArray): ByteArray {
    val d = Deflater(Deflater.DEFAULT_COMPRESSION, true)
    d.setInput(raw); d.finish()
    val buf = ByteArray(1024)
    val bo = ByteArrayOutputStream()
    while (!d.finished()) { val n = d.deflate(buf); bo.write(buf, 0, n) }
    d.end()
    return bo.toByteArray()
}

private fun buf(n: Int): ByteBuffer = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
private fun ByteBuffer.s(v: Int): ByteBuffer = putShort(v.toShort())
private fun ByteBuffer.i(v: Long): ByteBuffer = putInt(v.toInt())

private fun makeZip(files: List<TF>): ByteArray {
    val out = ByteArrayOutputStream()
    val central = ByteArrayOutputStream()
    for (f in files) {
        val name = f.name.toByteArray(Charsets.UTF_8)
        val data = if (f.store) f.data else deflate(f.data)
        val crc = CRC32().also { it.update(f.data) }.value
        val method = if (f.store) 0 else 8
        val off = out.size()
        out.write(buf(30).i(0x04034b50).s(20).s(0x800).s(method).s(0).s(0).i(crc).i(data.size.toLong()).i(f.data.size.toLong()).s(name.size).s(0).array())
        out.write(name); out.write(data)
        central.write(
            buf(46).i(0x02014b50).s((3 shl 8) or 20).s(20).s(0x800).s(method).s(0).s(0).i(crc).i(data.size.toLong()).i(f.data.size.toLong())
                .s(name.size).s(0).s(0).s(0).s(0).i((f.mode.toLong() shl 16) and 0xffffffffL).i(off.toLong()).array(),
        )
        central.write(name)
    }
    val cd = central.toByteArray()
    val cdOff = out.size()
    out.write(cd)
    out.write(buf(22).i(0x06054b50).s(0).s(0).s(files.size).s(files.size).i(cd.size.toLong()).i(cdOff.toLong()).s(0).array())
    return out.toByteArray()
}

class GitPushCoreTest {
    @Test fun readsStoredAndDeflatedEntriesWithUnicodeNamesAndModes() {
        val html = "<h1>مرحبا</h1>\n".repeat(50)
        val zip = makeZip(listOf(
            TF("proj/", mode = 0x41ED),
            TF("proj/index.html", html.toByteArray()),
            TF("proj/run.sh", "#!/bin/sh\n".toByteArray(), mode = 0x81ED, store = true),
            TF("proj/صورة.bin", byteArrayOf(0, 1, 2, -1)),
            TF("__MACOSX/proj/._x", "junk".toByteArray()),
        ))
        val entries = listZip(zip)
        assertEquals(5, entries.size)
        val files = selectFiles(entries)
        assertEquals(listOf("index.html" to "100644", "run.sh" to "100755", "صورة.bin" to "100644"), files.map { it.path to it.mode })
        assertEquals(html, String(readEntry(zip, files[0].entry), Charsets.UTF_8))
        assertEquals(listOf<Byte>(0, 1, 2, -1), readEntry(zip, files[2].entry).toList())
    }

    @Test fun symlinkModeAndFolderPrefix() {
        val zip = makeZip(listOf(TF("site/a/x.txt", "hello\n".toByteArray()), TF("site/link", "a/x.txt".toByteArray(), mode = 0xA1FF)))
        val files = selectFiles(listZip(zip), folder = "web/")
        assertEquals(listOf("web/a/x.txt" to "100644", "web/link" to "120000"), files.map { it.path to it.mode })
    }

    @Test fun stripKeepsPathsWhenThereIsNoSingleTopFolder() {
        val zip = makeZip(listOf(TF("a/x.txt", "1".toByteArray()), TF("b/y.txt", "2".toByteArray())))
        assertEquals(listOf("a/x.txt", "b/y.txt"), selectFiles(listZip(zip)).map { it.path })
    }

    @Test fun gitShaMatchesGitHashObject() {
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", gitSha("hello\n".toByteArray()))
        assertEquals("e69de29bb2d1d6434b8b29ae775ad8c2e48c5391", gitSha(ByteArray(0)))
    }

    @Test fun textDetectionKeepsBinaryAndInvalidUtf8OutOfInlineTrees() {
        assertEquals("سلام", asText("سلام".toByteArray()))
        assertNull(asText(byteArrayOf(0x89.toByte(), 0x50, 0x00)))
        assertNull(asText(byteArrayOf(0xff.toByte(), 0xfe.toByte(), 0x41)))
        assertNull(asText(ByteArray(10), 5))
    }

    @Test fun parsesRepoInputs() {
        val a = parseRepo("https://github.com/dayrdead-dev/Project-Zest.git")
        assertEquals("dayrdead-dev" to "Project-Zest", a.owner to a.name)
        val b = parseRepo("a/b")
        assertEquals("a" to "b", b.owner to b.name)
        val c = parseRepo("b", "a")
        assertEquals("a" to "b", c.owner to c.name)
    }

    @Test fun encodesBranchNamesKeepingSlashes() {
        assertEquals("feature/my%20branch", gpEnc("feature/my branch"))
    }

    private fun gf(path: String, sha: String, text: String?): GpFile =
        GpFile(path, "100644", ZipEntryInfo(path, false, 0, 0, false, 0, 0, 0)).also { it.sha = sha; it.text = text }

    @Test fun mirrorPlanReusesBlobsInlinesTextUploadsBinaryAndCountsRemovals() {
        val files = listOf(gf("same.txt", "s1", "x"), gf("moved.png", "k1", null), gf("new.js", "n1", "js"), gf("new.png", "n2", null))
        val existing = mapOf(
            "same.txt" to ExistingBlob("s1", "100644"), "old.png" to ExistingBlob("k1", "100644"), "gone.md" to ExistingBlob("g", "100644"),
        )
        val plan = planMirror(files, existing, setOf("s1", "k1", "g"))
        assertEquals(1, plan.unchanged)
        assertEquals(2, plan.removed)
        assertEquals(listOf("new.png"), plan.upload.map { it.path })
        assertEquals(listOf("same.txt" to "s1", "moved.png" to "k1", "new.js" to "inline"), plan.tree.map { it.path to (it.sha ?: "inline") })
    }

    @Test fun treeChunksRespectEntryAndByteLimits() {
        fun e(n: Int) = TreeEntry("f", "100644", content = "x".repeat(n))
        assertEquals(listOf(2, 1), chunkTree(listOf(e(1), e(1), e(1)), 2).map { it.size })
        assertEquals(listOf(1, 2), chunkTree(listOf(e(6), e(6), e(1)), 99, 10).map { it.size })
    }

    @Test fun badArchiveGivesAGpError() {
        try { listZip(ByteArray(100)); assertTrue("should throw", false) } catch (e: GpError) { assertEquals("bad_zip", e.code) }
    }
}
