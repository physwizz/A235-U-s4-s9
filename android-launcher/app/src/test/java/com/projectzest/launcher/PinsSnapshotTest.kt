package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinsSnapshotTest {
    private val a = Pin("com.a", "s1", "Compose")
    private val b = Pin("com.a", "s2", "Scan")

    @Test fun pinsRoundTripAndSanitize() {
        val l = listOf(a, Pin("com.b", "x", "Tab\tName\nHere"))
        val back = decodePins(encodePins(l))
        assertEquals(a, back[0])
        assertEquals("Tab Name Here", back[1].label)
        assertEquals(emptyList<Pin>(), decodePins(null))
        assertEquals(emptyList<Pin>(), decodePins("broken\tline"))
    }

    @Test fun toggleAddsRemovesAndCaps() {
        assertEquals(listOf(a), toggledPin(emptyList(), a))
        assertEquals(emptyList<Pin>(), toggledPin(listOf(a), a))
        assertEquals(listOf(a), toggledPin(listOf(a), b, max = 1))
        assertEquals(listOf(a, b), toggledPin(listOf(a), b))
    }

    @Test fun removesPinsOfPackage() {
        assertEquals(listOf(Pin("com.b", "x", "X")), pinsWithout(listOf(a, b, Pin("com.b", "x", "X")), "com.a"))
    }

    @Test fun snapshotPruneKeepsNewest() {
        val names = listOf("zest-launcher-20261201-100000.json", "zest-launcher-20261208-100000.json", "zest-launcher-20261210-100000.json",
            "zest-launcher-20261212-100000.json", "other.txt")
        assertEquals(listOf("zest-launcher-20261201-100000.json"), snapshotsToDelete(names))
    }

    @Test fun snapshotNameIsRecognized() {
        assertTrue(isSnapshot(snapshotName(0L)))
        assertFalse(isSnapshot("notes.json"))
    }

    @Test fun snapshotDueAfterAWeek() {
        val day = 86_400_000L
        assertTrue(snapshotDue(0L, 10 * day))
        assertFalse(snapshotDue(5 * day, 10 * day))
        assertTrue(snapshotDue(1 * day, 10 * day))
    }
}
