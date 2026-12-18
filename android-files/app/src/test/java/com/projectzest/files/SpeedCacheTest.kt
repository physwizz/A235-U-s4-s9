package com.projectzest.files

import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SpeedCacheTest {
    private fun temp(): File = Files.createTempDirectory("zile").toFile()
    private fun items(dir: String) = listOf(FileItem("a|b.txt", "$dir/a|b.txt", false, 5L, 7000L))

    @Test fun diskCacheKeepsTheTenLastUsedFolders() {
        val c = temp()
        for (i in 1..10) DirDiskCache.write(c, "0|/f$i", items("/f$i"))
        assertNotNull(DirDiskCache.read(c, "0|/f1")) // used again, so f2 is now the oldest
        DirDiskCache.write(c, "0|/f11", items("/f11"))
        assertNull(DirDiskCache.read(c, "0|/f2"))
        assertEquals(items("/f1"), DirDiskCache.read(c, "0|/f1"))
        assertEquals(items("/f11"), DirDiskCache.read(c, "0|/f11"))
        assertNull(DirDiskCache.read(c, "1|/f1")) // root view is a different folder
        DirDiskCache.remove(c, "0|/f1")
        assertNull(DirDiskCache.read(c, "0|/f1"))
        c.deleteRecursively()
    }

    @Test fun unchangedListingIsNotRewrittenAndBigFoldersAreKept() {
        val c = temp()
        DirDiskCache.write(c, "0|/same", items("/same"))
        val file = File(File(c, "dirs"), File(c, "dirs").list()!!.single())
        file.appendText("marker\n") // if the next write rewrote the file, this would be gone
        DirDiskCache.write(c, "0|/same", items("/same"))
        assertEquals(true, file.readText().endsWith("marker\n"))
        DirDiskCache.write(c, "0|/same", items("/other")) // a different listing is written
        assertEquals(false, file.readText().endsWith("marker\n"))
        val big = (1..10000).map { FileItem("f$it", "/big/f$it", false, 1L, 2L) }
        DirDiskCache.write(c, "0|/big", big)
        assertEquals(big, DirDiskCache.read(c, "0|/big"))
        c.deleteRecursively()
    }

    @Test fun folderTimeLineIsSplitOff() {
        assertEquals(1700000000L to "regular file|1|2|./x\n", Fs.splitStamp("#|1700000000\nregular file|1|2|./x\n"))
        assertEquals(1700000000L to "", Fs.splitStamp("#|1700000000\n"))
        assertEquals(null to "directory|0|2|./d\n", Fs.splitStamp("directory|0|2|./d\n"))
    }

    @Test fun kernelTreesGetNoStamp() {
        assertEquals(false, Fs.stampable("/proc/1"))
        assertEquals(false, Fs.stampable("/sys"))
        assertEquals(true, Fs.stampable("/system/etc"))
        assertEquals(true, Fs.stampable("/data"))
    }

    @Test fun sevenZIsListedFromItsIndex() {
        val c = temp()
        val src = File(c, "in.txt").apply { writeText("hello") }
        val z = File(c, "a.7z")
        SevenZOutputFile(z).use { out ->
            out.setContentCompression(SevenZMethod.DEFLATE)
            out.putArchiveEntry(out.createArchiveEntry(c, "d")); out.closeArchiveEntry()
            for (n in listOf("d/one.txt", "d/two.txt")) {
                out.putArchiveEntry(out.createArchiveEntry(src, n)); out.write(src.readBytes()); out.closeArchiveEntry()
            }
        }
        assertEquals(
            listOf(ArcEntry("d", true, 0L), ArcEntry("d/one.txt", false, 5L), ArcEntry("d/two.txt", false, 5L)),
            ArcReader.list(z),
        )
        c.deleteRecursively()
    }
}
