package com.projectzest.downloader

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SafeFileTest {
    @get:Rule val dir = TemporaryFolder()

    private val json: (String) -> Boolean = { runCatching { JSONArray(it) }.isSuccess }
    private fun readArr(f: File) = SafeFile.read(f) { JSONArray(it) }

    @Test fun roundTrip() {
        val f = File(dir.root, "history.json")
        SafeFile.write(f, "[1,2]", json)
        assertEquals(2, readArr(f)!!.length())
    }

    @Test fun missingFileIsNullAndLeavesNoCorruptCopy() {
        val f = File(dir.root, "history.json")
        assertNull(readArr(f))
        assertFalse(File(f.path + ".corrupt").exists())
    }

    @Test fun emptyButValidListIsNotTreatedAsFailure() {
        val f = File(dir.root, "history.json")
        SafeFile.write(f, "[]", json)
        assertNotNull(readArr(f))
        assertEquals(0, readArr(f)!!.length())
    }

    @Test fun secondWriteKeepsPreviousGoodCopyInBak() {
        val f = File(dir.root, "history.json")
        SafeFile.write(f, "[1]", json)
        SafeFile.write(f, "[1,2]", json)
        assertEquals("[1]", File(f.path + ".bak").readText())
        assertEquals("[1,2]", f.readText())
        assertFalse(File(f.path + ".tmp").exists())
    }

    @Test fun truncatedMainFallsBackToBak() {
        val f = File(dir.root, "history.json")
        SafeFile.write(f, "[1]", json)
        SafeFile.write(f, "[1,2]", json)
        f.writeText("[1,2") // الكتابة اتقطعت
        assertEquals(1, readArr(f)!!.length())
    }

    @Test fun completeTmpBeatsBrokenMain() {
        val f = File(dir.root, "history.json")
        f.writeText("garbage")
        File(f.path + ".tmp").writeText("[9,9,9]")
        assertEquals(3, readArr(f)!!.length())
    }

    @Test fun brokenMainNeverOverwritesGoodBak() {
        val f = File(dir.root, "history.json")
        SafeFile.write(f, "[1]", json)
        SafeFile.write(f, "[1,2]", json)
        f.writeText("garbage")
        SafeFile.write(f, "[1,2,3]", json)
        assertEquals("[1]", File(f.path + ".bak").readText())
        assertEquals(3, readArr(f)!!.length())
    }

    @Test fun everythingBrokenKeepsACorruptCopyAndReturnsNull() {
        val f = File(dir.root, "history.json")
        f.writeText("garbage")
        assertNull(readArr(f))
        assertTrue(File(f.path + ".corrupt").readText() == "garbage")
    }
}
