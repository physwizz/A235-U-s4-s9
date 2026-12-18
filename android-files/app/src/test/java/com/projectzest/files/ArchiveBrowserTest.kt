package com.projectzest.files

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.GZIPOutputStream

class ArchiveBrowserTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun supported_formats() {
        assertTrue(ArcReader.supported("a.zip"))
        assertTrue(ArcReader.supported("a.7z"))
        assertTrue(ArcReader.supported("a.TAR.GZ"))
        assertTrue(ArcReader.supported("a.tar.xz"))
        assertTrue(!ArcReader.supported("a.txt"))
    }

    @Test fun base_name_drops_archive_extensions() {
        assertEquals("proj", ArcReader.baseName("proj.tar.gz"))
        assertEquals("proj", ArcReader.baseName("proj.zip"))
        assertEquals("a.b", ArcReader.baseName("a.b.7z"))
    }

    @Test fun children_shows_one_level_with_made_up_folders() {
        val all = listOf(
            ArcEntry("a/b/c.txt", false, 3), ArcEntry("a/d.txt", false, 1), ArcEntry("top.txt", false, 2),
        )
        assertEquals(listOf("a", "top.txt"), ArcReader.children(all, "").map { it.path })
        assertEquals(listOf("a/b", "a/d.txt"), ArcReader.children(all, "a/").map { it.path })
    }

    @Test fun zip_list_and_selective_extract() {
        val src = tmp.newFolder("src").also { File(it, "x").mkdirs(); File(it, "x/one.txt").writeText("1"); File(it, "two.txt").writeText("2") }
        val zip = File(tmp.root, "t.zip")
        assertNull(Archive.zip(listOf(File(src, "x").path, File(src, "two.txt").path), zip))
        val names = ArcReader.list(zip).map { it.path }.toSet()
        assertTrue("x/one.txt" in names && "two.txt" in names)
        val out = File(tmp.root, "out")
        assertNull(ArcReader.extract(zip, out, setOf("x")))
        assertEquals("1", File(out, "x/one.txt").readText())
        assertTrue(!File(out, "two.txt").exists())
    }

    @Test fun tar_gz_list_and_extract() {
        val tgz = File(tmp.root, "t.tar.gz")
        TarArchiveOutputStream(GZIPOutputStream(tgz.outputStream())).use { t ->
            val data = "hello".toByteArray()
            t.putArchiveEntry(TarArchiveEntry("d/f.txt").also { it.size = data.size.toLong() })
            t.write(data); t.closeArchiveEntry()
        }
        assertEquals(listOf("d/f.txt"), ArcReader.list(tgz).map { it.path })
        val out = File(tmp.root, "o2")
        assertNull(ArcReader.extract(tgz, out, null))
        assertEquals("hello", File(out, "d/f.txt").readText())
    }
}
