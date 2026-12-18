package com.projectzest.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What may be dragged out of the app and what may not. Plain JVM. */
class DragOutTest {
    private fun f(name: String, size: Long = 100, dir: Boolean = false) = FileItem(name, "/sdcard/$name", dir, size, 0L)

    private val a = f("a.jpg")
    private val b = f("b.pdf")
    private val c = f("c.txt")
    private val folder = f("Docs", dir = true)

    private fun go(p: DragOut.Plan) = p as DragOut.Plan.Go
    private fun no(p: DragOut.Plan) = (p as DragOut.Plan.No).reason

    @Test fun unselected_row_drags_alone_even_if_others_are_selected() {
        val p = go(DragOut.plan(a, listOf(a, b, c), setOf(b.path, c.path), false))
        assertEquals(listOf(a), p.files)
    }

    @Test fun selected_row_takes_the_whole_selection_in_list_order() {
        val p = go(DragOut.plan(c, listOf(a, b, c), setOf(c.path, a.path), false))
        assertEquals(listOf(a, c), p.files)
    }

    @Test fun selection_not_in_the_visible_list_falls_back_to_the_dragged_row() {
        val p = go(DragOut.plan(a, listOf(b, c), setOf(a.path), false))
        assertEquals(listOf(a), p.files)
    }

    @Test fun folders_are_skipped_and_counted() {
        val p = go(DragOut.plan(a, listOf(a, folder, b), setOf(a.path, folder.path, b.path), false))
        assertEquals(listOf(a, b), p.files)
        assertEquals(1, p.skippedFolders)
    }

    @Test fun only_folders_is_refused() {
        assertEquals(DragOut.Reason.ONLY_FOLDERS, no(DragOut.plan(folder, listOf(folder), emptySet(), false)))
        assertEquals(DragOut.Reason.ONLY_FOLDERS, no(DragOut.plan(folder, listOf(folder, a), setOf(folder.path), false)))
    }

    @Test fun too_many_files_is_refused() {
        val many = (1..DragOut.MAX_FILES + 1).map { f("f$it.txt") }
        assertEquals(DragOut.Reason.TOO_MANY, no(DragOut.plan(many[0], many, many.map { it.path }.toSet(), false)))
        val ok = many.take(DragOut.MAX_FILES)
        assertEquals(DragOut.MAX_FILES, go(DragOut.plan(ok[0], ok, ok.map { it.path }.toSet(), false)).files.size)
    }

    @Test fun root_mode_caps_the_total_size_but_normal_mode_does_not() {
        val big = f("big.zip", size = DragOut.ROOT_MAX_BYTES + 1)
        assertEquals(DragOut.Reason.ROOT_TOO_BIG, no(DragOut.plan(big, listOf(big), emptySet(), true)))
        assertEquals(listOf(big), go(DragOut.plan(big, listOf(big), emptySet(), false)).files)
        val half = f("half.bin", size = DragOut.ROOT_MAX_BYTES / 2 + 1)
        val half2 = f("half2.bin", size = DragOut.ROOT_MAX_BYTES / 2 + 1)
        val both = setOf(half.path, half2.path)
        assertEquals(DragOut.Reason.ROOT_TOO_BIG, no(DragOut.plan(half, listOf(half, half2), both, true)))
    }

    @Test fun unknown_size_counts_as_zero() {
        val unknown = f("x.bin", size = -1)
        assertEquals(listOf(unknown), go(DragOut.plan(unknown, listOf(unknown), emptySet(), true)).files)
    }

    @Test fun label_is_the_name_for_one_file_and_a_count_for_several() {
        assertEquals("a.jpg", DragOut.labelOf(listOf(a)))
        assertEquals("2 files", DragOut.labelOf(listOf(a, b)))
    }

    @Test fun every_refusal_has_a_message() {
        DragOut.Reason.values().forEach { assertTrue(DragOut.reasonText(it).isNotBlank()) }
    }
}
