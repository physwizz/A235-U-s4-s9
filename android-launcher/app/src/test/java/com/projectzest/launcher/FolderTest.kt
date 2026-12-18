package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderTest {
    @Test fun roundTripAndSingleFolder() {
        val a = addToFolder(emptyList(), "Work", "a/a")
        val b = addToFolder(a, "Play", "a/a")
        assertEquals(listOf(Folder("Play", listOf("a/a"))), b)
        assertEquals(b, decodeFolders(encodeFolders(b)))
    }

    @Test fun rename() {
        val l = listOf(Folder("Work", listOf("a/a")), Folder("Play", listOf("b/b")))
        assertEquals("Job", renameInFolders(l, "Work", " Job ")!![0].name)
        assertEquals(l, renameInFolders(l, "Work", "Work"))
        assertEquals(null, renameInFolders(l, "Work", "Play"))
        assertEquals(null, renameInFolders(l, "Work", "  "))
    }
}
