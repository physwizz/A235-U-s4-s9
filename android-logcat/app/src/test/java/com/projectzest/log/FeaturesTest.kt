package com.projectzest.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FeaturesTest {
    @After fun reset() { Analyzer.setExtraRules(emptyList()) }

    private fun tt(pid: Int, tid: Int, lvl: String, tag: String, msg: String, t: String = "10:21:05.101") =
        "12-11 $t  $pid  $tid $lvl $tag: $msg"

    // ---------- فكرة 6: pid:tid ----------
    @Test fun interleavedThreadsDoNotMixTraces() {
        val log = listOf(
            tt(100, 100, "E", "AndroidRuntime", "FATAL EXCEPTION: main"),
            tt(100, 100, "E", "AndroidRuntime", "Process: com.a.b, PID: 100"),
            tt(200, 201, "I", "Other", "java.lang.RuntimeException: not mine"),
            tt(100, 100, "E", "AndroidRuntime", "java.lang.IllegalStateException: boom"),
            tt(300, 300, "W", "System", "noise"),
            tt(100, 100, "E", "AndroidRuntime", "\tat com.a.b.Main.run(Main.kt:9)"),
        ).joinToString("\n")
        val r = Analyzer.analyze(log)
        assertEquals(1, r.size)
        assertEquals("java.lang.IllegalStateException", r[0].title)
        assertEquals("com.a.b.Main.run(Main.kt:9)", r[0].frame)
        assertFalse(r[0].trace.contains("not mine"))
    }

    // ---------- فكرة 4: صيغ تانية ----------
    @Test fun briefTimeAndLongFormatsAreParsed() {
        val brief = """
E/AndroidRuntime( 4821): FATAL EXCEPTION: main
E/AndroidRuntime( 4821): Process: com.x.y, PID: 4821
E/AndroidRuntime( 4821): java.lang.IllegalArgumentException: bad
E/AndroidRuntime( 4821):     at com.x.y.A.f(A.kt:1)
""".trim()
        assertEquals("java.lang.IllegalArgumentException", Analyzer.analyze(brief)[0].title)

        val time = """
12-11 10:00:00.000 E/AndroidRuntime( 4821): FATAL EXCEPTION: main
12-11 10:00:00.000 E/AndroidRuntime( 4821): Process: com.x.y, PID: 4821
12-11 10:00:00.000 E/AndroidRuntime( 4821): java.lang.IllegalArgumentException: bad
12-11 10:00:00.000 E/AndroidRuntime( 4821):     at com.x.y.A.f(A.kt:1)
""".trim()
        assertEquals("com.x.y.A.f(A.kt:1)", Analyzer.analyze(time)[0].frame)

        val long = """
[ 12-11 10:00:00.000  4821: 4821 E/AndroidRuntime ]
FATAL EXCEPTION: main
Process: com.x.y, PID: 4821
java.lang.IllegalArgumentException: bad
    at com.x.y.A.f(A.kt:1)

[ 12-11 10:00:01.000  1: 1 I/Other ]
hello
""".trim()
        val r = Analyzer.analyze(long)
        assertEquals(1, r.size)
        assertEquals("com.x.y", r[0].pkg)
    }

    @Test fun yearPrefixedThreadtimeWorks() {
        val l = "2026-12-11 10:00:00.000  7  7 E AndroidRuntime: FATAL EXCEPTION: main\n" +
            "2026-12-11 10:00:00.000  7  7 E AndroidRuntime: java.lang.IllegalStateException: x\n" +
            "2026-12-11 10:00:00.000  7  7 E AndroidRuntime:     at com.q.Z.y(Z.kt:3)"
        assertEquals("com.q.Z.y(Z.kt:3)", Analyzer.analyze(l)[0].frame)
    }

    // ---------- فكرة 5: السياق ----------
    @Test fun contextHoldsSamePidLinesBeforeCrash() {
        val lines = ArrayList<String>()
        for (k in 1..30) lines += tt(100, 100, "D", "App", "step $k")
        lines += tt(999, 999, "D", "Noise", "other process")
        lines += tt(100, 100, "E", "AndroidRuntime", "FATAL EXCEPTION: main")
        lines += tt(100, 100, "E", "AndroidRuntime", "java.lang.IllegalStateException: x")
        lines += tt(100, 100, "E", "AndroidRuntime", "    at com.q.Z.y(Z.kt:3)")
        val f = Analyzer.analyze(lines.joinToString("\n"))[0]
        assertEquals(20, f.context.size)
        assertTrue(f.context.last().endsWith("step 30"))
        assertTrue(f.context.none { it.contains("Noise") })
    }

    // ---------- فكرة 1: ANR ----------
    private val anrLog = """
12-11 10:22:40.300  1000  1100 E ActivityManager: ANR in com.example.notes (com.example.notes/.SyncActivity)
12-11 10:22:40.300  1000  1100 E ActivityManager: PID: 4821
12-11 10:22:40.300  1000  1100 E ActivityManager: Reason: Input dispatching timed out
12-11 10:22:40.300  1000  1100 E ActivityManager: CPU usage from 5000ms to 0ms ago:
12-11 10:22:40.300  1000  1100 E ActivityManager:   2% 4821/com.example.notes: 1% user + 1% kernel / faults: 10 minor
12-11 10:22:40.300  1000  1100 E ActivityManager: 12% TOTAL: 6% user + 5% kernel + 0.5% iowait
----- pid 4821 at 2026-12-11 10:22:39.000+0200 -----
Cmd line: com.example.notes

"main" prio=5 tid=1 Blocked
  | group="main" sCount=1
  at com.example.notes.Repo.load(Repo.kt:40)
  - waiting to lock <0x0a1b2c3d> (a java.lang.Object) held by thread 12
  at android.app.Activity.performCreate(Activity.java:1)

"DB-Writer" prio=5 tid=12 Runnable
  at com.example.notes.Db.writeAll(Db.kt:88)
  at java.lang.Thread.run(Thread.java:1)

""".trim()

    @Test fun anrLinksCpuAndThreadDump() {
        val r = Analyzer.analyze(anrLog)
        val a = r.first { it.kind.startsWith("ANR") }
        assertEquals("com.example.notes", a.title)
        assertEquals(SEV_HANG, a.severity)
        assertTrue(a.why.contains("DB-Writer"))
        assertTrue(a.why.contains("CPU"))
        assertTrue(a.frame!!.contains("Repo.load"))
        assertTrue(a.trace.contains("Db.writeAll"))
        // الـ dump اتربط بالـ ANR فمفيش finding تاني له
        assertEquals(1, r.count { it.kind.startsWith("ANR") })
    }

    @Test fun deadlockIsDetected() {
        val dump = """
----- pid 55 at 2026-12-11 10:00:00 -----
Cmd line: com.d.l

"main" prio=5 tid=1 Blocked
  at com.d.l.A.one(A.kt:1)
  - waiting to lock <0x01> (a java.lang.Object) held by thread 2

"worker" prio=5 tid=2 Blocked
  at com.d.l.B.two(B.kt:2)
  - waiting to lock <0x02> (a java.lang.Object) held by thread 1
""".trim()
        val r = Analyzer.analyze(dump)
        assertEquals(1, r.size)
        assertTrue(r[0].why.startsWith("Deadlock"))
        assertTrue(r[0].why.contains("worker"))
    }

    @Test fun idleHealthyDumpProducesNothing() {
        val dump = """
----- pid 55 at 2026-12-11 10:00:00 -----
Cmd line: com.ok

"main" prio=5 tid=1 Native
  at android.os.MessageQueue.nativePollOnce(Native Method)
  at android.os.MessageQueue.next(MessageQueue.java:335)
""".trim()
        assertTrue(Analyzer.analyze(dump).isEmpty())
    }

    // ---------- فكرة 2: tombstone ----------
    @Test fun tombstoneFileIsParsed() {
        val t = """
*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***
Build fingerprint: 'google/x/y:14/AP/1:user/release-keys'
pid: 6001, tid: 6020, name: RenderThread  >>> com.demo.app <<<
uid: 10123
signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr 0x0
Cause: null pointer dereference
    x0  0000000000000000
backtrace:
      #00 pc 000000000004f2c0  /apex/com.android.runtime/lib64/bionic/libc.so (strlen+16)
      #01 pc 0000000000012abc  /data/app/com.demo.app/lib/arm64/libnative.so
""".trim()
        val f = Analyzer.analyze(t).first()
        assertEquals("كراش Native", f.kind)
        assertEquals("SIGSEGV", f.title)
        assertEquals("com.demo.app", f.pkg)
        assertTrue(f.message.contains("SEGV_MAPERR"))
        assertTrue(f.message.contains("RenderThread"))
        assertTrue(f.why.contains("null pointer"))
        assertTrue(f.frame!!.contains("libnative.so"))   // أول frame من كود التطبيق مش libc
        assertTrue(f.fix.contains("llvm-addr2line -f -C -e libnative.so 0x12abc"))
    }

    @Test fun nativeLogcatDoesNotDuplicateWithDebugBlock() {
        val log = listOf(
            tt(6001, 6001, "F", "libc", "Fatal signal 6 (SIGABRT), code -1 (SI_QUEUE) in tid 6001 (main), pid 6001 (com.demo.app)"),
            tt(6050, 6050, "F", "DEBUG", "pid: 6001, tid: 6001, name: main  >>> com.demo.app <<<"),
            tt(6050, 6050, "F", "DEBUG", "signal 6 (SIGABRT), code -1 (SI_QUEUE), fault addr --------"),
            tt(6050, 6050, "F", "DEBUG", "Abort message: 'assertion failed: x > 0'"),
            tt(6050, 6050, "F", "DEBUG", "    #00 pc 0000000000012abc  /data/app/com.demo.app/lib/arm64/libnative.so"),
        ).joinToString("\n")
        val r = Analyzer.analyze(log)
        assertEquals(1, r.size)
        assertEquals("com.demo.app", r[0].pkg)
        assertTrue(r[0].why.contains("assertion failed"))
    }

    // ---------- فكرة 3: ELF ----------
    private fun elf64(funcs: List<Triple<String, Long, Long>>): ByteArray {
        val strtab = ByteArrayOutputStreamHelper()
        strtab.put(0)
        val nameOffs = funcs.map { (n, _, _) -> val o = strtab.size(); strtab.bytes(n.toByteArray()); strtab.put(0); o }
        val sym = ByteBuffer.allocate(24 * (funcs.size + 1)).order(ByteOrder.LITTLE_ENDIAN)
        sym.position(24)
        funcs.forEachIndexed { k, (_, v, s) ->
            sym.putInt(nameOffs[k]); sym.put(0x12); sym.put(0); sym.putShort(1); sym.putLong(v); sym.putLong(s)
        }
        val strBytes = strtab.toByteArray()
        val symOff = 64 + strBytes.size
        val shOff = symOff + sym.capacity()
        val out = ByteBuffer.allocate(shOff + 64 * 3).order(ByteOrder.LITTLE_ENDIAN)
        out.put(byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 2, 1, 1, 0))
        out.position(0x12); out.putShort(183)            // EM_AARCH64
        out.position(0x28); out.putLong(shOff.toLong())
        out.position(0x3A); out.putShort(64); out.putShort(3); out.putShort(0)
        out.position(64); out.put(strBytes)
        out.put(sym.array())
        // section 1 = symtab (type 2, link 2), section 2 = strtab (type 3)
        var o = shOff + 64
        out.putInt(o + 4, 2); out.putLong(o + 24, symOff.toLong()); out.putLong(o + 32, sym.capacity().toLong())
        out.putInt(o + 40, 2); out.putLong(o + 56, 24)
        o += 64
        out.putInt(o + 4, 3); out.putLong(o + 24, 64); out.putLong(o + 32, strBytes.size.toLong())
        return out.array()
    }

    private class ByteArrayOutputStreamHelper {
        private val b = java.io.ByteArrayOutputStream()
        fun put(x: Int) = b.write(x)
        fun bytes(x: ByteArray) = b.write(x)
        fun size() = b.size()
        fun toByteArray(): ByteArray = b.toByteArray()
    }

    @Test fun elfSymbolLookupAndDemangle() {
        val so = elf64(listOf(
            Triple("_ZN3foo3barEv", 0x1000L, 0x100L),
            Triple("plain_c", 0x2000L, 0x40L),
        ))
        val syms = ElfSymbols.parse(so)!!
        assertEquals(2, syms.count)
        assertEquals("foo::bar()+0x1c", syms.lookup(0x101c))
        assertEquals("plain_c", syms.lookup(0x2000))
        assertNull(syms.lookup(0x2100))
        assertNull(syms.lookup(0x10))
        assertNull(ElfSymbols.parse(byteArrayOf(1, 2, 3)))
    }

    @Test fun nativeFramesAreSymbolizedInsideTheApp() {
        val s = Symbolizer()
        assertTrue(s.add("/x/libnative.so", elf64(listOf(Triple("_ZN3foo3barEv", 0x12000L, 0x1000L)))))
        val log = """
signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr 0x10
backtrace:
    #00 pc 0000000000012abc  /data/app/x/lib/arm64/libnative.so
""".trim()
        val f = Analyzer.analyze(log, symbols = s)[0]
        assertTrue(f.frame!!.contains("=> foo::bar()+0xabc"))
        assertFalse(f.fix.contains("llvm-addr2line"))
    }

    @Test fun demangleFallsBackOnUnsupported() {
        assertEquals("_ZN3fooIiE3barEv", Demangle.name("_ZN3fooIiE3barEv"))
        assertEquals("foo()", Demangle.name("_Z3fooi"))
        assertEquals("std::abort()", Demangle.name("_ZSt5abortv").replace("std::abort()", "std::abort()"))
    }

    // ---------- فكرة 7: أداء ----------
    @Test fun performancePatternsAreAggregated() {
        val log = listOf(
            tt(5, 5, "I", "Choreographer", "Skipped 45 frames!  The application may be doing too much work on its main thread."),
            tt(5, 5, "I", "Choreographer", "Skipped 120 frames!  The application may be doing too much work on its main thread."),
            tt(5, 5, "I", "art", "Long monitor contention with owner Worker (1234) at void com.a.B.c() waiters=1 in void com.a.B.d() for 1.5s"),
            tt(5, 5, "W", "Looper", "Slow dispatch took 600ms main h=android.app.ActivityThread\$H c=x m=1"),
        ) + (1..6).map { tt(5, 5, "I", "art", "Alloc concurrent copying GC freed 10(1MB) AllocSpace objects, 0(0B) LOS objects, 40% free, 5MB/9MB, paused 50us total 12.5ms") }
        val r = Analyzer.analyze(log.joinToString("\n"))
        val frames = r.first { it.kind == "أداء: Frames متخطاة" }
        assertEquals(2, frames.count)
        assertTrue(frames.title.contains("120"))
        assertTrue(r.any { it.kind == "أداء: GC" && it.count == 6 })
        assertTrue(r.first { it.kind == "أداء: Lock contention" }.message.contains("1500"))
        assertTrue(r.any { it.kind.startsWith("أداء: رسائل") })
        assertTrue(r.all { it.severity == SEV_PERF })
    }

    @Test fun strictModeViolationKeepsAppFrame() {
        val log = listOf(
            tt(9, 9, "D", "StrictMode", "StrictMode policy violation; ~duration=42 ms: android.os.strictmode.DiskReadViolation"),
            tt(9, 9, "D", "StrictMode", "\tat android.os.StrictMode.onReadFromDisk(StrictMode.java:1)"),
            tt(9, 9, "D", "StrictMode", "\tat com.me.App.onCreate(App.kt:12)"),
        ).joinToString("\n")
        val f = Analyzer.analyze(log).first { it.kind == "StrictMode" }
        assertTrue(f.title.contains("DiskReadViolation"))
        assertEquals("com.me.App.onCreate(App.kt:12)", f.frame)
        assertTrue(f.why.contains("42"))
    }

    // ---------- فكرة 10: قواعد ----------
    @Test fun customRulesApplyToExceptionsAndLines() {
        val n = Analyzer.setExtraRules(listOf(
            RuleDef("IllegalStateException.*boom", "سبب مخصص", "حل مخصص"),
            RuleDef("payment failed code=\\d+", "الدفع فشل", "راجع البوابة", scope = "line", title = "فشل دفع", kind = "منطق"),
            RuleDef("([unclosed", "x", "y"),   // regex غلط يتجاهل
        ))
        assertEquals(2, n)
        val log = listOf(
            tt(1, 1, "E", "AndroidRuntime", "FATAL EXCEPTION: main"),
            tt(1, 1, "E", "AndroidRuntime", "java.lang.IllegalStateException: boom"),
            tt(1, 1, "E", "AndroidRuntime", "    at com.q.Z.y(Z.kt:3)"),
            tt(1, 2, "W", "Pay", "payment failed code=402"),
            tt(1, 2, "W", "Pay", "payment failed code=500"),
        ).joinToString("\n")
        val r = Analyzer.analyze(log)
        assertEquals("حل مخصص", r.first { it.kind.startsWith("كراش") }.fix)
        val line = r.first { it.kind == "منطق" }
        assertEquals("فشل دفع", line.title)
        assertEquals(2, line.count)
    }

    // ---------- الفلتر ----------
    @Test fun filterParamWorksInsideAnalyze() {
        val a = listOf(
            tt(1, 1, "E", "AndroidRuntime", "FATAL EXCEPTION: main"),
            tt(1, 1, "E", "AndroidRuntime", "java.lang.IllegalStateException: one"),
            tt(1, 1, "E", "AndroidRuntime", "    at com.q.Z.y(Z.kt:3)"),
            tt(2, 2, "E", "AndroidRuntime", "FATAL EXCEPTION: main"),
            tt(2, 2, "E", "AndroidRuntime", "java.lang.IllegalStateException: two"),
            tt(2, 2, "E", "AndroidRuntime", "    at com.q.W.y(W.kt:3)"),
        ).joinToString("\n")
        assertEquals(2, Analyzer.analyze(a).size)
        val only = Analyzer.analyze(a, filter = "2")
        assertEquals(1, only.size)
        assertTrue(only[0].message.contains("two"))
    }

    // ---------- Redact ----------
    @Test fun redactRemovesSecretsButKeepsPidsAndFrames() {
        val src = "12-11 10:21:05.101  4821  4821 E App: user a.b@mail.com token=abc123SECRET Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dBjftJeZ4CVPmB92K27uhbUJU1p1r_wW1gFWFOEjXk ip 192.168.1.20 tel +20 100 123 4567 at com.me.App.f(App.kt:12)"   // gitleaks:allow
        val r = Redact.apply(src)
        assertFalse(r.contains("a.b@mail.com"))
        assertFalse(r.contains("abc123SECRET"))
        assertFalse(r.contains("eyJhbGci"))
        assertFalse(r.contains("192.168.1.20"))
        assertFalse(r.contains("100 123 4567"))
        assertTrue(r.contains("4821  4821"))
        assertTrue(r.contains("com.me.App.f(App.kt:12)"))
    }

    // ---------- Report ----------
    @Test fun reportEscapesHtmlAndListsFindings() {
        val f = Analyzer.analyze(
            tt(1, 1, "E", "AndroidRuntime", "FATAL EXCEPTION: main") + "\n" +
                tt(1, 1, "E", "AndroidRuntime", "java.lang.IllegalStateException: <script>x</script>") + "\n" +
                tt(1, 1, "E", "AndroidRuntime", "    at com.q.Z.y(Z.kt:3)"))
        val h = Report.html(f, "1 سطر")
        assertTrue(h.contains("&lt;script&gt;"))
        assertFalse(h.contains("<script>"))
        assertTrue(h.contains("dir=\"rtl\""))
        assertTrue(Report.html(emptyList(), "x").contains("ما لقيتش"))
    }

    // ---------- Markdown / History helper ----------
    @Test fun mainPackageIsMostCommon() {
        val mk = { p: String -> Finding("k", "t$p", "", "w", "f", null, "", pkg = p) }
        assertEquals("b", Analyzer.mainPackage(listOf(mk("a"), mk("b"), mk("b"), mk(""))))
        assertEquals("", Analyzer.mainPackage(emptyList()))
    }

    // ---------- أداء ----------
    @Test fun largeLogAnalyzesFast() {
        val sb = StringBuilder()
        for (k in 0 until 200_000) sb.append(tt(k % 50, k % 50, "D", "Tag$k", "normal message number $k about nothing")).append('\n')
        sb.append(tt(7, 7, "E", "AndroidRuntime", "FATAL EXCEPTION: main")).append('\n')
        sb.append(tt(7, 7, "E", "AndroidRuntime", "java.lang.IllegalStateException: x")).append('\n')
        sb.append(tt(7, 7, "E", "AndroidRuntime", "    at com.q.Z.y(Z.kt:3)")).append('\n')
        val big = sb.toString()
        // تسخين الـ JIT على لوج صغير الأول: أول تشغيل على جهاز CI بطيء بيغلّط القياس
        Analyzer.analyze(big.lineSequence().take(20_000).joinToString("\n"))
        val t0 = System.nanoTime()
        val r = Analyzer.analyze(big)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(1, r.size)
        println("200k lines: ${ms}ms")
        // الحد واسع عن قصد: بيمسك أي كود تربيعي (دقايق) من غير ما يفشل على سرعة سيرفر CI المشترك
        assertTrue("slow: ${ms}ms", ms < 20_000)
        assertNotNull(r[0].frame)
    }
}
