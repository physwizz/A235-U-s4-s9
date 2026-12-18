package com.projectzest.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryKindTest {
    @Test fun detects() {
        assertTrue(isPhoneNumber("+20 100 1234567"))
        assertFalse(isPhoneNumber("2+3"))
        assertTrue(isWebAddress("example.com/a"))
        assertFalse(isWebAddress("2.5"))
    }
}
