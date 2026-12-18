package com.projectzest.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoursTest {
    @Test fun handlesOvernight() {
        assertTrue(inHours(23, 22, 6))
        assertFalse(inHours(12, 22, 6))
        assertFalse(inHours(17, 9, 17))
    }
}
