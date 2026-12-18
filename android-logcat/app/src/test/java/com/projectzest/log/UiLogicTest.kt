package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Test

/** منطق شريط الملخص والتجميع حسب التطبيق وصياغة الوقت والمصطلحات. */
class UiLogicTest {
    private fun f(kind: String, title: String, sev: Int = SEV_CRASH, idx: Int = 0, pkg: String = "") =
        Finding(kind, title, "", "why", "fix", null, "", severity = sev, index = idx, pkg = pkg)

    private val crash1 = f("Java crash", "a", SEV_CRASH, 1, "com.a")
    private val crash2 = f("Java crash", "b", SEV_CRASH, 2, "com.b")
    private val anr1 = f("ANR: التطبيق مش بيرد", "com.a", SEV_HANG, 3, "com.a")
    private val anr2 = f("ANR: التطبيق مش بيرد", "com.b", SEV_HANG, 4, "com.b")
    private val panic = f("Kernel panic", "x", SEV_CRASH, 5)

    @Test fun summaryLine() {
        assertEquals("٥ مشاكل: ٢ كراش، ٢ ANR، ١ كيرنل", Arrange.summary(listOf(crash1, crash2, anr1, anr2, panic)))
        assertEquals("١ مشكلة: ١ كراش", Arrange.summary(listOf(crash1)))
        assertEquals("", Arrange.summary(emptyList()))
    }

    @Test fun kernelKindsAreNotCountedAsCrashOrSystem() {
        assertEquals(Bucket.KERNEL, Arrange.bucket(panic))
        assertEquals(Bucket.KERNEL, Arrange.bucket(f("Kernel Oops", "x")))
        assertEquals(Bucket.KERNEL, Arrange.bucket(f("Watchdog / Lockup", "x", SEV_HANG)))
        assertEquals(Bucket.KERNEL, Arrange.bucket(f("نفاد الذاكرة", "x", SEV_SYSTEM)))
        assertEquals(Bucket.SYSTEM, Arrange.bucket(f("حرارة", "x", SEV_SYSTEM)))
        assertEquals(Bucket.PERF, Arrange.bucket(f("StrictMode", "x", SEV_PERF)))
        assertEquals(Bucket.ANR, Arrange.bucket(anr1))
    }

    @Test fun summaryOrderFollowsBucketOrderNotInputOrder() {
        assertEquals("٣ مشاكل: ١ كراش، ١ كيرنل، ١ أداء",
            Arrange.summary(listOf(f("StrictMode", "p", SEV_PERF), panic, crash1)))
    }

    @Test fun groupingOnlyWhenMoreThanOneApp() {
        assertFalse(Arrange.needsPkgGroups(listOf(crash1, anr1)))
        assertFalse(Arrange.needsPkgGroups(listOf(crash1, panic)))   // package واحد + بدون package
        assertTrue(Arrange.needsPkgGroups(listOf(crash1, crash2)))
    }

    @Test fun packageGroupsKeepSortedOrder() {
        val sorted = Arrange.apply(listOf(anr1, crash2, panic, crash1), SortMode.SEVERITY, null)
        val g = Arrange.byPackage(sorted)
        // الأخطر أولاً: crash1 (index 1) فـ com.a الأول، وبعده com.b، وبعدين اللي من غير package
        assertEquals(listOf("com.a", "com.b", ""), g.map { it.pkg })
        assertEquals(listOf("a", "com.a"), g[0].items.map { it.title })
        assertEquals(listOf("x"), g[2].items.map { it.title })
        assertEquals(sorted.size, g.sumOf { it.items.size })
    }

    @Test fun arabicDigitsAndPlurals() {
        assertEquals("٠", ArText.digits(0))
        assertEquals("١٢٠", ArText.digits(120))
        assertEquals("ساعة", ArText.unit(1, "ساعة", "ساعتين", "ساعات", "ساعة"))
        assertEquals("ساعتين", ArText.unit(2, "ساعة", "ساعتين", "ساعات", "ساعة"))
        assertEquals("٣ ساعات", ArText.unit(3, "ساعة", "ساعتين", "ساعات", "ساعة"))
        assertEquals("١٠ ساعات", ArText.unit(10, "ساعة", "ساعتين", "ساعات", "ساعة"))
        assertEquals("١١ ساعة", ArText.unit(11, "ساعة", "ساعتين", "ساعات", "ساعة"))
    }

    @Test fun agoText() {
        val now = 1_000_000_000_000L
        assertEquals("", ArText.ago(0L, now))
        assertEquals("من لحظات", ArText.ago(now - 20_000, now))
        assertEquals("من لحظات", ArText.ago(now + 5_000, now))   // ساعة الجهاز اتغيّرت: مبنطلعش سالب
        assertEquals("من دقيقة", ArText.ago(now - 60_000, now))
        assertEquals("من ٥ دقايق", ArText.ago(now - 5 * 60_000, now))
        assertEquals("من ٣ ساعات", ArText.ago(now - 3 * 3_600_000L, now))
        assertEquals("من ٢٣ ساعة", ArText.ago(now - 23 * 3_600_000L - 59_000, now))
        assertEquals("من يوم", ArText.ago(now - 86_400_000L, now))
        assertEquals("من يومين", ArText.ago(now - 2 * 86_400_000L, now))
        assertEquals("من ٦ أيام", ArText.ago(now - 6 * 86_400_000L, now))
    }

    @Test fun monitorStatusSentence() {
        val now = 1_000_000_000_000L
        assertEquals("المراقبة شغالة، التسجيل شغال، آخر كراش من ٣ ساعات",
            MonitorStatus.sentence(true, true, false, now - 3 * 3_600_000L, now))
        assertEquals("المراقبة واقفة، التسجيل واقف، مفيش كراش اتسجّل لسه",
            MonitorStatus.sentence(false, false, false, 0L, now))
        assertEquals("المراقبة شغالة، التسجيل واقف، اللوج الحي شغال، آخر كراش من يومين",
            MonitorStatus.sentence(true, false, true, now - 2 * 86_400_000L, now))
        assertEquals(listOf(true, false, false), MonitorStatus.lines(true, false, false, 0L, now).map { it.on })
    }

    @Test fun glossaryCoversTermsUsedInTheUi() {
        for (k in listOf("mapping", "symbols", "dropbox", "exitinfo", "tombstones", "pstore", "bugreport",
            "bootlogger", "record", "live", "readlogs", "root")) {
            assertNotNull("missing glossary key $k", Glossary.explain(k))
        }
        assertEquals(Glossary.explain("mapping"), Glossary.explain("MAPPING"))
        assertNull(Glossary.explain("nope"))
        assertTrue(Glossary.keys().all { Glossary.explain(it)!!.length > 20 })
    }

    @Test fun onAccentKeepsEveryAccentReadable() {
        fun contrast(a: Color, b: Color): Float {
            val hi = maxOf(a.luminance(), b.luminance()); val lo = minOf(a.luminance(), b.luminance())
            return (hi + 0.05f) / (lo + 0.05f)
        }
        for ((name, c) in ACCENTS) {
            assertTrue("contrast too low for $name", contrast(c, onAccent(c)) >= 3.0f)
        }
        assertEquals(Color.White, onAccent(accentColor("purple")))
        assertEquals(Color.White, onAccent(accentColor("red")))
        assertTrue(onAccent(accentColor("gray")) != Color.White)
        assertTrue(onAccent(accentColor("green")) != Color.White)
    }

    @Test fun monitorBadge() {
        assertNull(TabBadges.monitor(0, watching = false))
        assertEquals("", TabBadges.monitor(0, watching = true))
        assertEquals("3", TabBadges.monitor(3, watching = false))
        assertEquals("9+", TabBadges.monitor(12, watching = true))
    }
}
