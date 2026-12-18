package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicSearchTest {
    @Test fun ignoresHamzaAndTaMarbuta() {
        val apps = listOf(AppEntry("a/a", "a", "أدوات"), AppEntry("b/b", "b", "الساعة"))
        assertEquals("a/a", filterApps(apps, "ادوات").single().key)
        assertEquals("b/b", filterApps(apps, "الساعه").single().key)
        assertEquals("ا", sectionLetter("إعدادات"))
    }
}
