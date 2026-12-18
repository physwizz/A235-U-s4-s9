package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecorderTest {
    private fun dir(): File = Files.createTempDirectory("rec").toFile()
    private fun RotatingLog.text() = openAll()?.bufferedReader()?.use { it.readText() }

    @Test fun rotatesAndKeepsNewestInOrder() {
        val d = dir()
        val log = RotatingLog(d, maxBytes = 12, maxFiles = 3)   // سطرين لكل ملف
        for (i in 1..9) log.write("line$i")
        assertEquals("line5\nline6\nline7\nline8\nline9\n", log.text())
        assertEquals(3, d.listFiles()!!.size)
        log.close()
    }

    @Test fun appendsAfterReopenAndClears() {
        val d = dir()
        RotatingLog(d).apply { write("a"); close() }
        val log = RotatingLog(d)
        log.write("b")
        assertEquals("a\nb\n", log.text())
        log.clear()
        assertNull(log.text())
        log.write("c")
        assertEquals("c\n", log.text())
    }

    @Test fun detectsOnlyCrashStartLines() {
        assertTrue(CrashLines.isCrashStart("12-11 07:00:00.000  100  100 E AndroidRuntime: FATAL EXCEPTION: main"))
        assertTrue(CrashLines.isCrashStart("12-11 07:00:00.000  100  100 E AndroidRuntime: *** FATAL EXCEPTION IN SYSTEM PROCESS: main"))
        assertTrue(CrashLines.isCrashStart("12-11 07:00:00.000  100  101 F libc    : Fatal signal 11 (SIGSEGV), code 1"))
        assertFalse(CrashLines.isCrashStart("12-11 07:00:00.000  100  100 D MyApp: searching for FATAL EXCEPTION"))
        assertFalse(CrashLines.isCrashStart("12-11 07:00:00.000  100  100 E AndroidRuntime: java.lang.RuntimeException"))
    }

    @Test fun dayCountResetsOnNewDay() {
        val d = DayCount("", 0).hit("2026-12-11").hit("2026-12-11")
        assertEquals(2, d.on("2026-12-11"))
        assertEquals(0, d.on("2026-12-12"))
        assertEquals(1, d.hit("2026-12-12").count)
    }

    @Test fun purgesOnlyFilesOlderThanMaxAge() {
        val d = dir()
        val log = RotatingLog(d, maxBytes = 12, maxFiles = 3)
        for (i in 1..6) log.write("line$i")
        log.close()
        val files = d.listFiles()!!.sortedBy { it.name }
        val now = 10_000_000L
        files[0].setLastModified(now)              // log.0 جديد
        files[1].setLastModified(now - 5_000)      // log.1 لسه جوه الحد
        files[2].setLastModified(now - 20_000)     // log.2 قديم
        assertEquals(1, log.purgeOlderThan(maxAgeMs = 10_000, now = now))
        assertEquals(2, d.listFiles()!!.size)
        log.write("after")                         // الكتابة تكمّل بعد المسح
        assertTrue(log.text()!!.endsWith("after\n"))
    }
}
