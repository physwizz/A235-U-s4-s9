package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class ForgetTest {
    @Test fun listDropsOnlyThatPackage() {
        val l = listOf("a.b/.Main", "a.b/.Other", "a.bc/.Main")
        assertEquals(listOf("a.bc/.Main"), l.withoutPackage("a.b"))
    }

    @Test fun mapDropsOnlyThatPackage() {
        val m = mapOf("a.b/.Main" to 3, "a.bc/.Main" to 1)
        assertEquals(mapOf("a.bc/.Main" to 1), m.withoutPackage("a.b"))
    }
}
