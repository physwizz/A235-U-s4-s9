package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Fs.uniqueName picks the first free "name (n).ext" in a folder (non-root mode = real files). */
class UniqueNameTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun dir() = tmp.root.absolutePath
    private fun touch(name: String) { File(tmp.root, name).writeText("x") }
    private fun unique(name: String) = Fs.uniqueName(dir(), name, false)

    @Test fun free_name_is_returned_unchanged() {
        assertEquals("a.txt", unique("a.txt"))
    }

    @Test fun taken_name_gets_1_before_the_extension() {
        touch("a.txt")
        assertEquals("a (1).txt", unique("a.txt"))
    }

    @Test fun numbers_that_are_taken_are_skipped() {
        touch("a.txt"); touch("a (1).txt")
        assertEquals("a (2).txt", unique("a.txt"))
    }

    @Test fun the_first_gap_is_reused() {
        touch("a.txt"); touch("a (2).txt")
        assertEquals("a (1).txt", unique("a.txt"))
    }

    @Test fun name_without_extension() {
        touch("notes")
        assertEquals("notes (1)", unique("notes"))
    }

    @Test fun folders_collide_like_files() {
        File(tmp.root, "photos").mkdir()
        assertEquals("photos (1)", unique("photos"))
    }

    @Test fun hidden_file_has_no_extension() {
        touch(".bashrc")
        assertEquals(".bashrc (1)", unique(".bashrc"))
    }

    @Test fun only_the_last_extension_is_kept_at_the_end() {
        touch("backup.tar.gz")
        assertEquals("backup.tar (1).gz", unique("backup.tar.gz"))
    }

    @Test fun names_with_spaces_and_quotes_work() {
        touch("it's mine.txt")
        assertEquals("it's mine (1).txt", unique("it's mine.txt"))
    }

    @Test fun arabic_names_work() {
        touch("ملف.txt")
        assertEquals("ملف (1).txt", unique("ملف.txt"))
    }
}
