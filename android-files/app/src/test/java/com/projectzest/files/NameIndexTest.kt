package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NameIndexTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(name: String, text: String = "x"): File = File(tmp.root, name).also { it.parentFile.mkdirs(); it.writeText(text) }

    @Test fun walk_lists_files_and_folders_but_not_the_root_trash_or_android_data() {
        file("a.txt"); file("docs/b.pdf"); file(".ZestTrash/old.bin"); file("Android/data/com.x/f.db"); file("Android/media/m.jpg")
        val names = NameWalk.walk(tmp.root).map { it.name }.toSet()
        assertEquals(setOf("a.txt", "docs", "b.pdf", "Android", "media", "m.jpg"), names)
        assertTrue("com.x" !in names && "old.bin" !in names && "f.db" !in names)
    }

    @Test fun rows_carry_parent_folder_size_and_kind() {
        file("docs/b.pdf", "12345")
        val r = NameWalk.walk(tmp.root).first { it.name == "b.pdf" }
        assertEquals(File(tmp.root, "docs").path, r.dir)
        assertEquals(5L, r.size)
        assertEquals(false, r.isDir)
        assertEquals(true, NameWalk.walk(tmp.root).first { it.name == "docs" }.isDir)
    }

    @Test fun words_are_lowercased_and_split() {
        assertEquals(listOf("holiday", "jpg"), NameWalk.words("  Holiday   JPG "))
        assertTrue(NameWalk.words("   ").isEmpty())
    }

    @Test fun like_wildcards_in_the_query_are_escaped() {
        assertEquals("100\\%\\_a\\\\b", NameWalk.escapeLike("100%_a\\b"))
    }

    @Test fun where_clause_has_one_condition_per_word_and_the_folder_limit() {
        val (sql, args) = NameWalk.where(listOf("a", "b"), "/storage/emulated/0/Download/")
        assertEquals("lname LIKE ? ESCAPE '\\' AND lname LIKE ? ESCAPE '\\' AND path LIKE ? ESCAPE '\\'", sql)
        assertEquals(listOf("%a%", "%b%", "/storage/emulated/0/Download/%"), args.toList())
    }

    @Test fun where_without_folder_limit_for_root_or_null() {
        assertEquals(1, NameWalk.where(listOf("a"), "/").second.size)
        assertEquals(1, NameWalk.where(listOf("a"), null).second.size)
    }
}
