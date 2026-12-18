package com.projectzest.log

import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTest {
    private val crash = Finding(kind = "Crash", title = "t", message = "", why = "", fix = "", frame = null, trace = "", severity = SEV_CRASH)

    @Test fun headlineUsesAppName() {
        assertTrue(headline(crash, "Maps").startsWith("Maps "))
    }

    @Test fun headlineWithoutNameIsNotBlank() {
        assertTrue(headline(crash, "").isNotBlank())
    }
}
