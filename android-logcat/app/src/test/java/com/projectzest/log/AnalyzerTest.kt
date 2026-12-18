package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyzerTest {
    private val npe = """
12-11 10:21:05.101  4821  4821 E AndroidRuntime: FATAL EXCEPTION: main
12-11 10:21:05.101  4821  4821 E AndroidRuntime: Process: com.example.notes, PID: 4821
12-11 10:21:05.101  4821  4821 E AndroidRuntime: java.lang.NullPointerException: Attempt to invoke virtual method 'void android.widget.TextView.setText(java.lang.CharSequence)' on a null object reference
12-11 10:21:05.101  4821  4821 E AndroidRuntime:     at com.example.notes.MainActivity.showTitle(MainActivity.kt:58)
12-11 10:21:05.101  4821  4821 E AndroidRuntime:     at android.app.Activity.performCreate(Activity.java:7994)
""".trim()

    @Test fun javaCrashFindsAppFrameAndCause() {
        val r = Analyzer.analyze(npe)
        assertEquals(1, r.size)
        assertEquals("java.lang.NullPointerException", r[0].title)
        assertTrue(r[0].frame!!.startsWith("com.example.notes.MainActivity.showTitle"))
        assertTrue(r[0].why.contains("null"))
    }

    @Test fun duplicatesAreGrouped() {
        val r = Analyzer.analyze(npe + "\n" + npe)
        assertEquals(1, r.size)
        assertEquals(2, r[0].count)
    }

    @Test fun retraceRestoresNames() {
        val mapping = "com.example.notes.MainActivity -> a.b:\n    1:5:void showTitle():50:54 -> c\n"
        val log = """
12-11 10:00:00.000  1  1 E AndroidRuntime: FATAL EXCEPTION: main
12-11 10:00:00.000  1  1 E AndroidRuntime: Process: com.example.notes, PID: 1
12-11 10:00:00.000  1  1 E AndroidRuntime: java.lang.IllegalStateException: boom
12-11 10:00:00.000  1  1 E AndroidRuntime:     at a.b.c(SourceFile:3)
""".trim()
        val r = Analyzer.analyze(log, Retrace(mapping))
        assertNotNull(r[0].frame)
        assertTrue(r[0].frame!!.contains("MainActivity.showTitle"))
    }

    @Test fun nativeCrashSuggestsAddr2line() {
        val log = """
12-11 10:00:00.000  1  1 F libc    : Fatal signal 11 (SIGSEGV), code 1 in tid 5 (main)
12-11 10:00:00.000  1  1 F DEBUG   : #00 pc 0000000000012abc  /data/app/x/lib/arm64/libfoo.so
""".trim()
        val r = Analyzer.analyze(log)
        assertEquals("SIGSEGV", r[0].title)
        assertTrue(r[0].fix.contains("addr2line") && r[0].fix.contains("libfoo.so"))
    }

    @Test fun kernelPanicGivesBootDiagnosis() {
        val log = """
[  955.120345] Unable to handle kernel NULL pointer dereference at virtual address 00000008
[  955.120500] pc : foo_touch_irq_handler+0x3c/0x120
[  955.120700] Kernel panic - not syncing: Fatal exception in interrupt
[  955.120800] androidboot.bootreason=kernel_panic
""".trim()
        val kinds = Analyzer.analyze(log).map { it.kind }
        assertTrue("Kernel panic" in kinds)
        assertTrue("Kernel Oops" in kinds)
        assertEquals("تشخيص الإقلاع", kinds.first())
    }

    @Test fun initServiceLoopIsDetected() {
        val line = "init: Service 'vendor.foo' (pid 99) exited with status 1"
        val r = Analyzer.analyze(listOf(line, line, line).joinToString("\n"))
        assertTrue(r.any { it.kind == "حلقة خدمة init" && it.title == "vendor.foo" })
    }

    @Test fun anrReasonIsExplained() {
        val log = """
12-11 10:22:40.300  1000  1100 E ActivityManager: ANR in com.example.notes (com.example.notes/.SyncActivity)
12-11 10:22:40.300  1000  1100 E ActivityManager: Reason: Input dispatching timed out
""".trim()
        val r = Analyzer.analyze(log)
        assertEquals("com.example.notes", r[0].title)
        assertTrue(r[0].why.contains("اللمس"))
    }

    @Test fun filterKeepsAllLinesOfMatchingPid() {
        val log = "12-11 10:00:00.000  10  10 E A: hello\n12-11 10:00:00.000  10  10 E A: world\n12-11 10:00:00.000  20  20 E B: other"
        assertEquals(2, Analyzer.filter(log, "hello").lines().size)
        assertEquals(1, Analyzer.filter(log, "20").lines().size)
    }
}
