package com.projectzest.files

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The saved folder listings: odd names must survive, and what cannot be saved must never come back wrong. */
class DirDiskCacheTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("zile-cache").toFile() }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun item(name: String, isDir: Boolean = false, size: Long = 1, mtime: Long = 2) =
        FileItem(name, "/d/$name", isDir, size, mtime)

    @Test fun odd_names_round_trip() {
        val items = listOf(
            item("plain.txt"), item("two words"), item("we|ird|name"), item("عربي ملف.txt"), item("emoji 😀.png"),
            item(" leading"), item("trailing "), item("quote'\"s"), item("sub", isDir = true, size = 0),
        )
        DirDiskCache.write(dir, "0|/d", items)
        assertEquals(items, DirDiskCache.read(dir, "0|/d"))
    }

    @Test fun a_name_with_a_newline_is_left_out_but_the_rest_is_kept() {
        DirDiskCache.write(dir, "0|/d", listOf(item("a"), item("bad\nname"), item("b")))
        assertEquals(listOf("a", "b"), DirDiskCache.read(dir, "0|/d")?.map { it.name })
    }

    @Test fun a_key_with_a_newline_is_never_saved() {
        DirDiskCache.write(dir, "0|/d\nx", listOf(item("a")))
        assertNull(DirDiskCache.read(dir, "0|/d\nx"))
    }

    @Test fun a_folder_too_big_to_keep_drops_the_older_copy() {
        DirDiskCache.write(dir, "0|/d", listOf(item("a")))
        assertNotNull(DirDiskCache.read(dir, "0|/d"))
        DirDiskCache.write(dir, "0|/d", List(12_001) { item("f$it") })
        assertNull(DirDiskCache.read(dir, "0|/d"))
    }

    @Test fun root_and_plain_listings_of_the_same_folder_are_separate() {
        DirDiskCache.write(dir, "0|/d", listOf(item("plain")))
        DirDiskCache.write(dir, "1|/d", listOf(item("root")))
        assertEquals("plain", DirDiskCache.read(dir, "0|/d")?.single()?.name)
        assertEquals("root", DirDiskCache.read(dir, "1|/d")?.single()?.name)
    }

    @Test fun only_the_ten_most_recent_folders_are_kept() {
        for (i in 1..12) DirDiskCache.write(dir, "0|/f$i", listOf(item("x$i")))
        val kept = (1..12).count { DirDiskCache.read(dir, "0|/f$it") != null }
        assertEquals(10, kept)
        assertNotNull(DirDiskCache.read(dir, "0|/f12"))
    }

    @Test fun remove_deletes_the_copy() {
        DirDiskCache.write(dir, "0|/d", listOf(item("a")))
        DirDiskCache.remove(dir, "0|/d")
        assertNull(DirDiskCache.read(dir, "0|/d"))
    }
}
