package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parser for the one-process folder listing (find + batched stat). */
class FastListTest {
    private val sample = listOf(
        "regular file|6|100|./a b.txt",
        "directory|4096|200|./sub dir",
        "symbolic link|7|300|./linkdir",
        "symbolic link|7|300|./linkfile",
        "regular file|2|400|./we|ird",
        "regular empty file|0|500|./.hidden",
        "@|./linkdir",
        "",
    ).joinToString("\n")

    private val items = Fs.parseFastList("/data", sample).associateBy { it.name }

    @Test fun every_entry_is_listed_without_the_dot_slash() {
        assertEquals(setOf("a b.txt", "sub dir", "linkdir", "linkfile", "we|ird", ".hidden"), items.keys)
    }

    @Test fun paths_are_joined_to_the_folder() {
        assertEquals("/data/a b.txt", items.getValue("a b.txt").path)
        assertEquals("/x", Fs.parseFastList("/", "regular file|1|1|./x").single().path)
    }

    @Test fun folders_and_symlinks_to_folders_are_folders() {
        assertTrue(items.getValue("sub dir").isDir)
        assertTrue(items.getValue("linkdir").isDir)
        assertFalse(items.getValue("linkfile").isDir)
        assertFalse(items.getValue("a b.txt").isDir)
    }

    @Test fun folders_have_size_zero_and_files_keep_theirs() {
        assertEquals(0L, items.getValue("sub dir").size)
        assertEquals(0L, items.getValue("linkdir").size)
        assertEquals(6L, items.getValue("a b.txt").size)
    }

    @Test fun time_is_in_milliseconds() {
        assertEquals(100_000L, items.getValue("a b.txt").modified)
    }

    @Test fun a_pipe_inside_a_name_is_harmless() {
        assertEquals(2L, items.getValue("we|ird").size)
    }

    @Test fun empty_or_broken_output_gives_an_empty_list() {
        assertTrue(Fs.parseFastList("/d", "").isEmpty())
        assertTrue(Fs.parseFastList("/d", "garbage\nno pipes here\n|||").isEmpty())
    }

    @Test fun arabic_emoji_and_padded_names_are_kept_exactly() {
        val out = "regular file|1|1|./عربي ملف.txt\nregular file|1|1|./emoji 😀.png\nregular file|1|1|./ lead\nregular file|1|1|./trail "
        assertEquals(listOf("عربي ملف.txt", "emoji 😀.png", " lead", "trail "), Fs.parseFastList("/d", out).map { it.name })
    }

    @Test fun garbage_lines_are_skipped_not_fatal() {
        val out = "total 5\nnot a row\nregular file|1|1|./ok\nregular file|x|y|./bad numbers"
        val names = Fs.parseFastList("/d", out).map { it.name }
        assertTrue("ok" in names)
        assertTrue("bad numbers" in names)
        assertEquals(2, names.size)
    }
}
