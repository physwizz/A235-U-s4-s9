package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    @Test fun calculates() {
        assertEquals("14", calc("2+3*4"))
        assertEquals("2.5", calc("(٢+٣)/٢"))
        assertNull(calc("1/0"))
        assertNull(calc("whatsapp"))
        assertNull(calc("5"))
    }
}
