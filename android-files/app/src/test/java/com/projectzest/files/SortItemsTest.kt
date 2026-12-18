package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Test

class SortItemsTest {
    private fun f(n: String, dir: Boolean = false, size: Long = 0L, m: Long = 0L) = FileItem(n, "/x/$n", dir, size, m)
    private val items = listOf(f("b.txt"), f("A.txt"), f("zdir", true), f(".hid"), f("adir", true))
    private fun names(hidden: Boolean, by: SortBy) = sortItems(items, hidden, Cat.ALL, by).map { it.name }

    @Test fun folders_first_then_name_ignoring_case() {
        assertEquals(listOf("adir", "zdir", "A.txt", "b.txt"), names(false, SortBy.NAME))
    }

    @Test fun hidden_files_only_when_asked() {
        assertEquals(listOf("adir", "zdir", ".hid", "A.txt", "b.txt"), names(true, SortBy.NAME))
    }

    @Test fun size_order_keeps_folders_first() {
        val l = listOf(f("small", size = 1), f("big", size = 9), f("d", true))
        assertEquals(listOf("d", "big", "small"), sortItems(l, false, Cat.ALL, SortBy.SIZE).map { it.name })
    }
}
