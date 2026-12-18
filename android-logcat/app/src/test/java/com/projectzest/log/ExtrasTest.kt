package com.projectzest.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPOutputStream

class ExtrasTest {
    @After fun reset() { Analyzer.setExtraRules(emptyList()) }

    /** بيرجّع 7 بايت بس في كل read: بيكشف أي كود بيفترض إن read() واحدة بتقرا الملف كله. */
    private class Slow(val b: ByteArray) : InputStream() {
        var pos = 0
        override fun read(): Int = if (pos < b.size) b[pos++].toInt() and 0xff else -1
        override fun read(buf: ByteArray, off: Int, len: Int): Int {
            if (pos >= b.size) return -1
            val n = minOf(len, 7, b.size - pos)
            System.arraycopy(b, pos, buf, off, n)
            pos += n
            return n
        }
    }

    private fun gz(s: String): ByteArray {
        val o = ByteArrayOutputStream()
        GZIPOutputStream(o).use { it.write(s.toByteArray()) }
        return o.toByteArray()
    }

    private fun lines(n: Int) = (1..n).joinToString("\n") { "line$it" }

    private fun f(kind: String, title: String, sev: Int = SEV_CRASH, idx: Int = 0, pkg: String = "") =
        Finding(kind, title, "", "w", "f", null, "", severity = sev, index = idx, pkg = pkg)

    // ---------- Io ----------
    @Test fun readTextReadsWholeStreamEvenWhenReadReturnsSmallChunks() {
        val s = lines(5000)
        val r = Io.readText(Slow(s.toByteArray()))
        assertEquals(s, r.text)
        assertFalse(r.truncated)
        assertFalse(r.gzip)
    }

    @Test fun gzipIsDetectedByMagicBytesAndUnpacked() {
        val s = lines(3000)
        val r = Io.readText(Slow(gz(s)))
        assertTrue(r.gzip)
        assertEquals(s, r.text)
    }

    @Test fun bigFileKeepsTailForLogsAndHeadForMapping() {
        val s = lines(1000)
        val tail = Io.readText(ByteArrayInputStream(s.toByteArray()), max = 2000)
        assertTrue(tail.truncated)
        assertTrue(tail.text.length <= 2000)
        assertTrue(tail.text.endsWith("line1000"))
        assertTrue(tail.text.startsWith("line"))   // أول سطر مقطوع اتشال

        val head = Io.readText(ByteArrayInputStream(s.toByteArray()), max = 2000, keepTail = false)
        assertTrue(head.truncated)
        assertTrue(head.text.startsWith("line1\nline2"))
        assertEquals(2000, head.text.length)
    }

    @Test fun brokenGzipKeepsWhatWasRead() {
        val g = gz(lines(20000))
        val cut = g.copyOf(g.size / 2)
        val r = Io.readText(ByteArrayInputStream(cut))
        assertTrue(r.truncated)
        assertTrue(r.text.isNotEmpty())
    }

    @Test fun readBytesReturnsNullOverLimit() {
        assertNull(Io.readBytes(ByteArrayInputStream(ByteArray(100)), max = 50))
        assertEquals(100, Io.readBytes(ByteArrayInputStream(ByteArray(100)), max = 100)!!.size)
    }

    // ---------- RulesStore ----------
    @Test fun rulesParseSkipsBadRegexAndMissingPattern() {
        val p = RulesStore.parse(
            """[{"pattern":"abc","why":"w","fix":"f"},
                {"pattern":"([unclosed","why":"x","fix":"y"},
                {"why":"no pattern","fix":"y"},
                {"pattern":"payment failed","why":"w","fix":"f","scope":"LINE","title":"t","kind":"k"}]"""
        )!!
        assertEquals(2, p.rules.size)
        assertEquals(2, p.skipped)
        assertEquals("exception", p.rules[0].scope)
        assertEquals("line", p.rules[1].scope)
    }

    @Test fun rulesParseAcceptsRulesObjectAndRejectsGarbage() {
        assertEquals(1, RulesStore.parse("""{"rules":[{"pattern":"x","why":"w","fix":"f"}]}""")!!.rules.size)
        assertNull(RulesStore.parse("not json at all"))
        assertNull(RulesStore.parse("""{"other":1}"""))
    }

    @Test fun rulesMergeDedupesByScopeAndPatternNewestWins() {
        val old = listOf(RuleDef("a", "old", "f"), RuleDef("b", "w", "f"))
        val m = RulesStore.merge(old, listOf(RuleDef("a", "new", "f"), RuleDef("a", "line-one", "f", scope = "line")))
        assertEquals(3, m.size)
        assertEquals("new", m.first { it.pattern == "a" && it.scope == "exception" }.why)
    }

    @Test fun rulesJsonRoundTrips() {
        val rules = listOf(RuleDef("p1", "w1", "f1", "line", "T", "K"), RuleDef("p2", "w2", "f2"))
        assertEquals(rules, RulesStore.parse(RulesStore.toJson(rules))!!.rules)
    }

    @Test fun bundledRulesJsonIsValidAndActivates() {
        val text = File("src/main/assets/rules.json").readText()
        val p = RulesStore.parse(text)
        assertNotNull(p)
        assertEquals(0, p!!.skipped)
        assertTrue(p.rules.isNotEmpty())
        assertEquals(p.rules.size, Analyzer.setExtraRules(p.rules))
    }

    // ---------- History: ربط بالـ package ----------
    @Test fun historyDiffMarksNewAndFixed() {
        val a = f("k", "a"); val b = f("k", "b"); val c = f("k", "c")
        val prev = History.Entry(0, "x", listOf(a.sig, b.sig), listOf("k: a", "k: b"), "p1")
        val d = History.diff(prev, listOf(a, c))
        assertEquals(setOf(c.sig), d.isNew)
        assertEquals(listOf("k: b"), d.fixed)
        val first = History.diff(null, listOf(a))
        assertTrue(first.isNew.isEmpty() && first.fixed.isEmpty())
    }

    @Test fun historyComparesOnlyWithSamePackage() {
        val eA = History.Entry(2, "a", listOf("s1"), listOf("k: one"), "com.app.a")
        val eB = History.Entry(3, "b", listOf("s2"), listOf("k: two"), "com.app.b")
        val legacy = History.Entry(1, "old", listOf("s3"), listOf("k: three"), "")
        val list = listOf(eB, eA, legacy)   // الأحدث الأول
        assertEquals(eA, History.forPackage(list, "com.app.a"))
        assertEquals(eB, History.forPackage(list, "com.app.b"))
        assertNull(History.forPackage(list, "com.app.c"))
        assertEquals(legacy, History.forPackage(list, ""))
        // تحليل التطبيق A ما بيعتبرش مشاكل B "اتصلّحت"
        val d = History.diff(History.forPackage(list, "com.app.a"), emptyList())
        assertEquals(listOf("k: one"), d.fixed)
    }

    // ---------- Arrange ----------
    @Test fun sortAndGroupFilter() {
        val crash2 = f("c", "late", SEV_CRASH, 50)
        val crash1 = f("c", "early", SEV_CRASH, 5)
        val hang = f("h", "anr", SEV_HANG, 1)
        val perf = f("p", "slow", SEV_PERF, 0)
        val all = listOf(perf, crash2, hang, crash1)
        assertEquals(listOf("early", "late", "anr", "slow"), Arrange.apply(all, SortMode.SEVERITY, null).map { it.title })
        assertEquals(listOf("slow", "anr", "early", "late"), Arrange.apply(all, SortMode.OLDEST, null).map { it.title })
        assertEquals(listOf("early", "late"), Arrange.apply(all, SortMode.SEVERITY, "كراشات").map { it.title })
        assertEquals(listOf("كراشات" to 2, "تجمّد / ANR" to 1, "أداء" to 1), Arrange.groups(all))
    }

    @Test fun ownLinesAreOnlyAppCode() {
        assertTrue(Arrange.isOwnLine("    at com.me.App.f(App.kt:12)", "com.me"))
        assertFalse(Arrange.isOwnLine("    at android.os.Handler.dispatchMessage(Handler.java:106)", "com.me"))
        assertFalse(Arrange.isOwnLine("    at java.lang.Thread.run(Thread.java:1012)", ""))
        assertFalse(Arrange.isOwnLine("Caused by: java.lang.IllegalStateException: x", "com.me"))
        assertTrue(Arrange.isOwnLine("    #01 pc 0001a2b4  /data/app/~~x/com.me-1/lib/arm64/libfoo.so (foo+20)", "com.me"))
        assertFalse(Arrange.isOwnLine("    #01 pc 0001a2b4  /system/lib64/libc.so (abort+168)", "com.me"))
        assertFalse(Arrange.isOwnLine("    #01 pc 0001a2b4  /data/app/~~x/com.me-1/lib/arm64/libfoo.so", ""))
    }

    // ---------- Ai: المعاينة بعد الـ redaction ----------
    @Test fun aiPreviewIsRedactedAndCapped() {
        val fd = Finding("كراش", "IllegalStateException", "user a.b@mail.com token=abc123SECRET ip 192.168.1.20",   // gitleaks:allow
            "w", "f", "com.me.A.f(A.kt:1)", "at com.me.A.f(A.kt:1)\n" + "x".repeat(10))
        val p = Ai.preview(fd)
        assertFalse(p.contains("a.b@mail.com"))
        assertFalse(p.contains("abc123SECRET"))
        assertFalse(p.contains("192.168.1.20"))
        assertTrue(p.contains("com.me.A.f(A.kt:1)"))
        val big = fd.copy(trace = (1..5000).joinToString("\n") { "at com.me.A.f$it(A.kt:$it)" })
        assertTrue(Ai.preview(big).length <= Ai.MAX_SEND)
    }
}

class StreamingAndZipTest {
    @org.junit.Test fun zipTextEntriesAreConcatenated() {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bos).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("a.txt")); z.write("line1\n".toByteArray()); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("img.png")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("dir/b.log")); z.write("line2".toByteArray()); z.closeEntry()
        }
        val r = Io.readText(java.io.ByteArrayInputStream(bos.toByteArray()))
        org.junit.Assert.assertTrue(r.zip)
        org.junit.Assert.assertEquals(listOf("line1", "line2"), r.text.lines().filter { it.isNotBlank() })
    }

    @org.junit.Test fun retraceFromSequenceMatchesString() {
        val m = "com.example.Foo -> a.b:\n    1:1:void bar() -> c\n"
        org.junit.Assert.assertEquals(1, Retrace(m.lineSequence()).classCount)
        org.junit.Assert.assertEquals(1, Retrace(m).classCount)
    }

    @org.junit.Test fun findingsJsonRoundTrip() {
        val f = Finding("k", "t", "m", "w", "x", null, "tr", 2, 1, "p", 3, "time", listOf("c1"))
        val back = History.findingsFromJson(History.findingsToJson(listOf(f)))
        org.junit.Assert.assertEquals(listOf(f), back)
    }
}

class CorrelateTest {
    @org.junit.Test fun addsMemoryHint() {
        val f = Finding("كراش Java/Kotlin", "NPE", "", "w", "x", null, "", context = listOf("I/art: Clamp target GC heap from 300MB"))
        org.junit.Assert.assertTrue(Correlate.apply(listOf(f))[0].why.contains("🔗"))
    }
    @org.junit.Test fun noContextNoChange() {
        val f = Finding("k", "t", "", "w", "x", null, "")
        org.junit.Assert.assertEquals(listOf(f), Correlate.apply(listOf(f)))
    }
    @org.junit.Test fun compareHistory() {
        val a = History.Entry(1, "a", listOf("s1", "s2"), listOf("t1", "t2"))
        val b = History.Entry(2, "b", listOf("s2", "s3"), listOf("t2", "t3"))
        val (new, fixed, common) = History.compare(a, b)
        org.junit.Assert.assertEquals(listOf("t3"), new)
        org.junit.Assert.assertEquals(listOf("t1"), fixed)
        org.junit.Assert.assertEquals(1, common)
    }
}

class RefineTest {
    private val a = Finding("k", "NPE in Foo", "", "w", "x", null, "at com.app.Foo.bar(Foo.kt:1)\nat android.os.Handler.dispatch(Handler.java:1)", pkg = "com.app")
    private val b = Finding("k", "Other", "", "w", "x", null, "", pkg = "com.other")
    @org.junit.Test fun refineByPkgAndText() {
        org.junit.Assert.assertEquals(listOf(a), Arrange.refine(listOf(a, b), "", "com.app"))
        org.junit.Assert.assertEquals(listOf(a), Arrange.refine(listOf(a, b), "handler.dispatch", null))
        org.junit.Assert.assertEquals(2, Arrange.refine(listOf(a, b), "", null).size)
    }
    @org.junit.Test fun hideSystemFrames() {
        org.junit.Assert.assertEquals("at com.app.Foo.bar(Foo.kt:1)", Arrange.hideSystem(a.trace))
    }
}
