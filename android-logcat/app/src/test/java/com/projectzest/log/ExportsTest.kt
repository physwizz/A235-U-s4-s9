package com.projectzest.log

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportsTest {
    private val crash = Finding("كراش", "java.lang.IllegalStateException", "bad <state> & \"q\"", "سبب", "حل",
        "com.me.A.f(A.kt:12)", "at com.me.A.f(A.kt:12)", count = 3, severity = SEV_CRASH)
    private val perf = Finding("أداء", "Skipped frames", "", "w", "f", null, "", severity = SEV_PERF)

    @Test fun sarifIsValidJsonWithLocationsAndLevels() {
        val o = JSONObject(Exports.sarif(listOf(crash, perf), "app.log"))
        assertEquals("2.1.0", o.getString("version"))
        val results = o.getJSONArray("runs").getJSONObject(0).getJSONArray("results")
        assertEquals(2, results.length())
        val r0 = results.getJSONObject(0)
        assertEquals("error", r0.getString("level"))
        val loc = r0.getJSONArray("locations").getJSONObject(0).getJSONObject("physicalLocation")
        assertEquals("A.kt", loc.getJSONObject("artifactLocation").getString("uri"))
        assertEquals(12, loc.getJSONObject("region").getInt("startLine"))
        val r1 = results.getJSONObject(1)
        assertEquals("note", r1.getString("level"))
        assertEquals("app.log", r1.getJSONArray("locations").getJSONObject(0).getJSONObject("physicalLocation")
            .getJSONObject("artifactLocation").getString("uri"))
    }

    @Test fun sarifEmptyIsStillValid() {
        val o = JSONObject(Exports.sarif(emptyList()))
        assertEquals(0, o.getJSONArray("runs").getJSONObject(0).getJSONArray("results").length())
    }

    @Test fun junitEscapesAndCountsFailures() {
        val x = Exports.junit(listOf(crash, perf))
        assertTrue(x.contains("tests=\"2\" failures=\"2\""))
        assertTrue(x.contains("&lt;state&gt; &amp;"))
        assertFalse(x.contains("<state>"))
        val ok = Exports.junit(emptyList())
        assertTrue(ok.contains("tests=\"1\" failures=\"0\""))
    }

    @Test fun junitDropsControlChars() {
        val f = crash.copy(message = "a\u0001b")
        assertFalse(Exports.junit(listOf(f)).contains('\u0001'))
    }

    @Test fun reportHasDistributionBars() {
        val h = Report.html(listOf(crash, perf), "x")
        assertTrue(h.contains("class=\"dist\""))
        assertTrue(h.contains("width:75%"))   // 3 من 4 مرات حدوث كراشات
        assertFalse(Report.html(emptyList(), "x").contains("class=\"dist\""))
    }
}
