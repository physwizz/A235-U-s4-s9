package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertTest {
    @Test fun length() {
        assertEquals("3.10686 mi", convertUnits("5km to mi"))
        assertEquals("12.7 cm", convertUnits("5 in to cm"))
        assertEquals("12.7 cm", convertUnits("5 in cm"))
    }

    @Test fun mass() = assertEquals("2.20462 lb", convertUnits("1 kg to lb"))

    @Test fun temperature() {
        assertEquals("212 °F", convertUnits("100 c to f"))
        assertEquals("0 °C", convertUnits("32f to c"))
        assertEquals("-40 °F", convertUnits("-40 c to f"))
        assertEquals("273.15 K", convertUnits("0 c to k"))
    }

    @Test fun arabicDigits() = assertEquals("3.10686 mi", convertUnits("٥ km to mi"))

    @Test fun mismatchedOrUnknownIsNull() {
        assertNull(convertUnits("5 km to kg"))
        assertNull(convertUnits("5 foo to bar"))
        assertNull(convertUnits("camera"))
        assertNull(convertUnits("5+3"))
    }
}
