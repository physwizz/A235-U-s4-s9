package com.projectzest.files

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class AppIconsTest {
    @Test fun keysAndAliasesAreUnique() {
        assertEquals(AppIcon.entries.size, AppIcon.entries.map { it.key }.toSet().size)
        assertEquals(AppIcon.entries.size, AppIcon.entries.map { it.alias }.toSet().size)
        assertEquals(20, AppIcon.entries.size)
    }

    @Test fun manifestHasOneAliasPerIconAndOnlyTheDefaultIsEnabled() {
        val f = File("src/main/AndroidManifest.xml")
        assumeTrue(f.exists())
        val xml = f.readText()
        for (i in AppIcon.entries) {
            val at = xml.indexOf("android:name=\".${i.alias}\"")
            assertTrue("missing alias ${i.alias}", at >= 0)
            val block = xml.substring(at, xml.indexOf("</activity-alias>", at))
            val enabled = block.contains("android:enabled=\"true\"")
            assertEquals("${i.alias} enabled flag", i == AppIcon.DEFAULT, enabled)
            assertTrue("${i.alias} needs the launcher category", block.contains("android.intent.category.LAUNCHER"))
        }
        // MainActivity itself must no longer be a second launcher entry
        val main = xml.substring(xml.indexOf("android:name=\".MainActivity\""), xml.indexOf("<activity-alias"))
        assertTrue(!main.contains("category.LAUNCHER"))
    }
}
