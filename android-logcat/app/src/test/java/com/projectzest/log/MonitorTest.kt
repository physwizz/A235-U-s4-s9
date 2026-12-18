package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class MonitorTest {
    @Test fun filterOnlyAndMuted() {
        assertTrue(AppFilter().allows(""))
        val f = AppFilter(only = setOf("com.example.myapplication"), muted = setOf("com.noisy"))
        assertTrue(f.allows("com.example.myapplication"))
        assertTrue(f.allows("com.example.myapplication:sync"))
        assertTrue(f.allows("le.myapplication"))   // اسم native مقصوص
        assertFalse(f.allows("com.other"))
        assertFalse(f.allows(""))
        assertFalse(AppFilter(muted = setOf("com.noisy")).allows("com.noisy"))
        assertEquals(setOf("a.b", "c.d"), AppFilter.parse(" a.b,\nc.d "))
    }

    @Test fun trackerNamesEachCrashOnce() {
        val t = CrashTracker()
        val p = "12-11 07:00:00.000  100  100"
        assertTrue(t.feed("$p E AndroidRuntime: FATAL EXCEPTION: main").isEmpty())
        assertEquals(listOf("com.a"), t.feed("$p E AndroidRuntime: Process: com.a, PID: 100"))
        assertTrue(t.feed("$p E AndroidRuntime: java.lang.RuntimeException").isEmpty())
        assertEquals(listOf("com.n"), t.feed("$p F libc    : Fatal signal 11 (SIGSEGV), code 1 in tid 101 (RenderThread), pid 100 (com.n)"))
        t.feed("$p E AndroidRuntime: FATAL EXCEPTION: main")
        assertEquals(listOf(""), t.flush())
    }

    @Test fun beforeKeepsOneMinute() {
        val lines = sequenceOf(
            "12-11 06:58:00.000 old", "12-11 06:59:30.000 near", "--------- marker",
            "12-11 07:00:00.000 crash", "12-11 07:00:01.000 after",
        )
        assertEquals(listOf("12-11 06:59:30.000 near", "--------- marker", "12-11 07:00:00.000 crash"),
            Timeline.before(lines, "12-11 07:00:00.000"))
        assertNull(Timeline.before(lines, "12-11 09:00:00.000"))
        val newYear = sequenceOf("12-31 23:59:50.000 a", "01-01 00:00:10.000 b")
        assertEquals(2, Timeline.before(newYear, "01-01 00:00:10.000")!!.size)
    }

    @Test fun weeklySummary() {
        val day = 86_400_000L
        val now = 100 * day
        val events = listOf(
            CrashStats.Event(now - 10 * day, "a", "1.0"), CrashStats.Event(now - day, "a", "2.0"),
            CrashStats.Event(now - 2 * day, "a", "2.0"), CrashStats.Event(now - 20 * day, "b", ""),
        )
        val r = CrashStats.summary(events, now).single()
        assertEquals(2, r.week)
        assertEquals(1, r.previous)
        assertEquals(mapOf("1.0" to 1, "2.0" to 2), r.versions)
        assertEquals(events[0], CrashStats.decode(events[0].encode()))
    }

    @Test fun exportIsRedacted() {
        val out = ByteArrayOutputStream()
        RecordExport.zip("user a@b.com\npassword=hunter2\n".byteInputStream(), out)   // gitleaks:allow
        val z = ZipInputStream(out.toByteArray().inputStream())
        z.nextEntry
        val text = z.readBytes().decodeToString()
        assertFalse(text.contains("a@b.com"))
        assertFalse(text.contains("hunter2"))
    }
}
