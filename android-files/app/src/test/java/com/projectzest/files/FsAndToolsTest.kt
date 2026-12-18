package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FsPathTest {
    @Test fun parent_of_root_is_null() = assertNull(Fs.parent("/"))
    @Test fun parent_of_top_level_is_root() = assertEquals("/", Fs.parent("/sdcard"))
    @Test fun parent_of_nested_path() = assertEquals("/a/b", Fs.parent("/a/b/c"))
    @Test fun parent_ignores_trailing_slash() = assertEquals("/a", Fs.parent("/a/b/"))

    @Test fun join_handles_root_and_folders() {
        assertEquals("/x", Fs.join("/", "x"))
        assertEquals("/a/x", Fs.join("/a", "x"))
    }

    @Test fun valid_and_invalid_names() {
        assertTrue(Fs.validName("a"))
        assertTrue(Fs.validName("..."))
        assertTrue(Fs.validName("file with spaces.txt"))
        assertFalse(Fs.validName(""))
        assertFalse(Fs.validName("   "))
        assertFalse(Fs.validName("a/b"))
        assertFalse(Fs.validName("."))
        assertFalse(Fs.validName(".."))
    }

    @Test fun protected_paths() {
        assertTrue(Fs.isProtected("/system"))
        assertTrue(Fs.isProtected("/system/etc/hosts"))
        assertTrue(Fs.isProtected("/data/data/com.app/files"))
        assertTrue(Fs.isProtected("/data/adb/modules"))
        assertFalse(Fs.isProtected("/systemx"))
        assertFalse(Fs.isProtected("/data"))
        assertFalse(Fs.isProtected("/storage/emulated/0/Download"))
    }

    @Test fun text_like_extensions() {
        assertTrue(Fs.isTextLike("build.prop"))
        assertTrue(Fs.isTextLike("NOTES.TXT"))
        assertTrue(Fs.isTextLike("floating_feature.xml"))
        assertFalse(Fs.isTextLike("photo.jpg"))
        assertFalse(Fs.isTextLike("noextension"))
    }

    @Test fun categories_match_by_extension() {
        assertTrue(Cat.ALL.matches("anything"))
        assertTrue(Cat.IMAGES.matches("A.JPG"))
        assertTrue(Cat.APPS.matches("x.apk"))
        assertFalse(Cat.VIDEO.matches("x.mp3"))
    }
}

class DiffTest {
    private fun d(a: String, b: String) = Diff.lines(a.split("\n"), b.split("\n"))

    @Test fun identical_text_has_no_changes() {
        assertEquals(0, Diff.changeCount(d("a\nb\nc", "a\nb\nc")))
    }

    @Test fun one_changed_line_is_one_removal_and_one_addition() {
        val r = d("1\n2\n3", "1\nX\n3")
        assertEquals(2, Diff.changeCount(r))
        assertTrue(r.contains(DiffLine('-', "2")))
        assertTrue(r.contains(DiffLine('+', "X")))
    }

    @Test fun appended_line() {
        val r = d("a", "a\nb")
        assertEquals(1, Diff.changeCount(r))
        assertTrue(r.contains(DiffLine('+', "b")))
    }

    @Test fun removed_line() {
        val r = d("a\nb\nc", "a\nc")
        assertEquals(1, Diff.changeCount(r))
        assertTrue(r.contains(DiffLine('-', "b")))
    }

    @Test fun far_away_lines_are_hidden_but_changes_keep_context() {
        val a = (1..20).map { "line$it" }
        val b = a.toMutableList().also { it[10] = "changed" }
        val r = Diff.lines(a, b)
        assertEquals(2, Diff.changeCount(r))
        assertTrue(r.size < a.size)
        assertTrue(r.contains(DiffLine(' ', "line10")))
        assertFalse(r.contains(DiffLine(' ', "line1")))
    }
}

class ViewersTest {
    @Test fun hex_dump_layout() {
        val out = Viewers.hex(byteArrayOf(0x41, 0x42))
        assertTrue(out.startsWith("00000000  41 42 "))
        assertTrue(out.endsWith(" |AB|\n"))
    }

    @Test fun strings_keeps_only_runs_of_4_or_more() {
        val bytes = "ab\u0000hello\u0001world!".toByteArray(Charsets.ISO_8859_1)
        assertEquals("hello\nworld!\n", Viewers.strings(bytes))
    }

    @Test fun pretty_json() {
        val out = Viewers.prettyJson("{\"a\":1}")
        assertNotNull(out)
        // the layout differs between Android's org.json and the library used by tests (one-key objects stay on one line)
        assertTrue(out!!.contains("\"a\": 1"))
        assertNotNull(Viewers.prettyJson("[1,2]"))
        assertNull(Viewers.prettyJson("not json"))
    }

    @Test fun format_json_keeps_values_exactly() {
        val out = Viewers.formatJson("{\"a\":1.0,\"u\":\"x\\/y, z\",\"e\":{},\"l\":[],\"n\":[1,{\"k\":2}]}")
        val expected = "{\n  \"a\": 1.0,\n  \"u\": \"x\\/y, z\",\n  \"e\": {},\n  \"l\": [],\n" +
            "  \"n\": [\n    1,\n    {\n      \"k\": 2\n    }\n  ]\n}"
        assertEquals(expected, out)
        assertNull(Viewers.formatJson("not json"))
    }

    @Test fun xml_syntax_error_is_reported_with_a_line() {
        assertTrue(Viewers.checkXml("<a><b></a>").isNotEmpty())
        assertTrue(Viewers.checkXml("<a><b/></a>").isEmpty())
    }

    @Test fun floating_feature_duplicates_empties_and_odd_keys() {
        val xml = "<SecFloatingFeatureSet>" +
            "<SEC_FLOATING_FEATURE_A>1</SEC_FLOATING_FEATURE_A>" +
            "<SEC_FLOATING_FEATURE_A>2</SEC_FLOATING_FEATURE_A>" +
            "<SEC_FLOATING_FEATURE_EMPTY></SEC_FLOATING_FEATURE_EMPTY>" +
            "<odd>x</odd>" +
            "</SecFloatingFeatureSet>"
        val issues = Viewers.checkXml(xml)
        assertTrue(issues.any { it.contains("SEC_FLOATING_FEATURE_A") && it.contains("x2") })
        assertTrue(issues.any { it.contains("SEC_FLOATING_FEATURE_EMPTY") })
        assertTrue(issues.any { it.contains("odd") })
    }
}

class TrashAndArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun trash_paths() {
        assertEquals("/b/.ZestTrash", Trash.dir("/b"))
        assertTrue(Trash.isInside("/b", "/b/.ZestTrash"))
        assertTrue(Trash.isInside("/b", "/b/.ZestTrash/123_a.txt"))
        assertFalse(Trash.isInside("/b", "/b/.ZestTrashX"))
        assertFalse(Trash.isInside("/b", "/b/Download"))
    }

    @Test fun archive_names() {
        assertTrue(Archive.isZip("A.ZIP"))
        assertFalse(Archive.isZip("a.zip.txt"))
        assertTrue(Archive.isTar("a.tar.gz"))
        assertTrue(Archive.isTar("a.tgz"))
        assertFalse(Archive.isTar("a.rar"))
    }

    @Test fun zip_then_unzip_gives_the_same_files() {
        val src = tmp.newFolder("src")
        File(src, "a.txt").writeText("hello")
        File(src, "sub").mkdir()
        File(src, "sub/b.txt").writeText("world")
        val zip = File(tmp.root, "out.zip")
        assertNull(Archive.zip(listOf(src.path), zip))
        val dest = File(tmp.root, "dest")
        assertNull(Archive.unzip(zip, dest))
        assertEquals("hello", File(dest, "src/a.txt").readText())
        assertEquals("world", File(dest, "src/sub/b.txt").readText())
    }

    @Test fun zip_slip_entry_is_blocked() {
        val zip = File(tmp.root, "evil.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("../evil.txt"))
            z.write("x".toByteArray())
            z.closeEntry()
        }
        val dest = File(tmp.root, "dest")
        val err = Archive.unzip(zip, dest)
        assertNotNull(err)
        assertTrue(err!!.contains("Blocked"))
        assertFalse(File(tmp.root, "evil.txt").exists())
    }
}
