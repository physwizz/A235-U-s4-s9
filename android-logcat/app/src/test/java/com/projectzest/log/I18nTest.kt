package com.projectzest.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class I18nTest {
    private val npe = """
12-11 10:21:05.101  4821  4821 E AndroidRuntime: FATAL EXCEPTION: main
12-11 10:21:05.101  4821  4821 E AndroidRuntime: Process: com.example.notes, PID: 4821
12-11 10:21:05.101  4821  4821 E AndroidRuntime: java.lang.NullPointerException: Attempt to invoke virtual method 'void android.widget.TextView.setText(java.lang.CharSequence)' on a null object reference
12-11 10:21:05.101  4821  4821 E AndroidRuntime:     at com.example.notes.MainActivity.showTitle(MainActivity.kt:58)
""".trim()

    @Before fun en() { Lang.ar = false }
    @After fun back() { Lang.ar = true }

    private fun hasArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }

    @Test fun analyzerOutputIsEnglish() {
        val f = Analyzer.analyze(npe).single()
        assertFalse(hasArabic(f.why)); assertFalse(hasArabic(f.fix)); assertFalse(hasArabic(f.group))
        assertTrue(f.why.contains("null"))
    }

    @Test fun markdownIsEnglish() {
        val md = Analyzer.analyze(npe).single().markdown()
        assertTrue(md.contains("**Likely cause:**"))
        assertFalse(hasArabic(md))
    }

    @Test fun digitsAreLatin() {
        assertEquals("12", ArText.digits(12))
    }

    @Test fun agoIsEnglish() {
        assertEquals("3 hours ago", ArText.ago(0L + 1, 1 + 3 * 3600_000L))
        assertEquals("moments ago", ArText.ago(1, 5_000))
    }

    @Test fun bucketLabelsFollowLanguage() {
        assertEquals("Crash", Bucket.CRASH.label)
        Lang.ar = true
        assertEquals("كراش", Bucket.CRASH.label)
    }

    @Test fun trPicksLanguage() {
        assertEquals("b", tr("a", "b"))
        Lang.ar = true
        assertEquals("a", tr("a", "b"))
    }
}
