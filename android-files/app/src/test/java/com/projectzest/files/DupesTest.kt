package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DupesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(name: String, bytes: ByteArray): File = File(tmp.root, name).also { it.parentFile.mkdirs(); it.writeBytes(bytes) }
    private fun big(seed: Int, n: Int, tailDiff: Boolean = false): ByteArray =
        ByteArray(n) { ((it * 31 + seed) and 0xff).toByte() }.also { if (tailDiff) it[n - 1] = (it[n - 1] + 1).toByte() }

    @Test fun small_identical_files_are_a_group_and_different_ones_are_not() {
        file("a.txt", "hello".toByteArray()); file("sub/b.txt", "hello".toByteArray())
        file("c.txt", "world".toByteArray())   // same size, different content
        val g = Dupes.scan(tmp.root)
        assertEquals(1, g.size)
        assertEquals(2, g[0].paths.size)
        assertEquals(5L, g[0].size)
        assertEquals(5L, g[0].wasted)
    }

    @Test fun files_with_same_head_but_different_tail_are_told_apart_by_the_full_hash() {
        val n = Dupes.HEAD * 2 + 100
        file("x1.bin", big(1, n)); file("x2.bin", big(1, n)); file("x3.bin", big(1, n, tailDiff = true))
        val g = Dupes.scan(tmp.root)
        assertEquals(1, g.size)
        assertEquals(setOf("x1.bin", "x2.bin"), g[0].paths.map { File(it).name }.toSet())
    }

    @Test fun different_size_never_groups() {
        file("a", big(1, 1000)); file("b", big(1, 1001))
        assertTrue(Dupes.scan(tmp.root).isEmpty())
    }

    @Test fun empty_files_are_ignored_by_default_and_trash_is_skipped() {
        file("e1", ByteArray(0)); file("e2", ByteArray(0))
        file(".ZestTrash/t1", "same".toByteArray()); file("t2", "same".toByteArray())
        assertTrue(Dupes.scan(tmp.root).isEmpty())
    }

    @Test fun groups_are_sorted_by_wasted_space() {
        file("s1", big(2, 100)); file("s2", big(2, 100))
        file("l1", big(3, 5000)); file("l2", big(3, 5000)); file("l3", big(3, 5000))
        val g = Dupes.scan(tmp.root)
        assertEquals(listOf(10000L, 100L), g.map { it.wasted })
    }

    @Test fun stop_returns_nothing() {
        file("a", "z".toByteArray()); file("b", "z".toByteArray())
        assertTrue(Dupes.scan(tmp.root, stop = { true }).isEmpty())
    }

    @Test fun head_hash_of_short_file_equals_hash_of_whole_file() {
        val f = file("short", "abc".toByteArray())
        assertEquals(Hash.sha256(f), Dupes.headHash(f))
    }
}
