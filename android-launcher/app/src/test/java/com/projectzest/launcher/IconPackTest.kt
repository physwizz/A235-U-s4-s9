package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackTest {
    @Test fun componentKeyNormalizes() {
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("ComponentInfo{com.a/com.a.Main}"))
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("  ComponentInfo{com.a/.Main}  "))
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("com.a/com.a.Main"))
    }

    @Test fun componentKeyRejectsGarbage() {
        assertNull(AppFilter.componentKey(null))
        assertNull(AppFilter.componentKey(""))
        assertNull(AppFilter.componentKey("ComponentInfo{nocomponent}"))
        assertNull(AppFilter.componentKey("ComponentInfo{/Main}"))
        assertNull(AppFilter.componentKey("ComponentInfo{com.a/}"))
    }

    private fun tag(name: String, vararg a: Pair<String, String>) = Tag(name, a.toMap())

    @Test fun parseCollectsItemsBacksUponAndScale() {
        val f = AppFilter.parse(
            sequenceOf(
                tag("iconback", "img2" to "back_b", "img1" to "back_a"),
                tag("iconupon", "img1" to "upon"),
                tag("scale", "factor" to "0.7"),
                tag("item", "component" to "ComponentInfo{com.a/.Main}", "drawable" to "a_icon"),
                tag("item", "component" to "ComponentInfo{com.a/.Main}", "drawable" to "second_wins_not"),
                tag("item", "component" to "ComponentInfo{com.b/com.b.X}", "drawable" to ""),
                tag("item", "component" to "oops", "drawable" to "x"),
            ),
        )
        assertEquals(mapOf("com.a/com.a.Main" to "a_icon"), f.map)
        assertEquals(listOf("back_a", "back_b"), f.backs)   // img1 قبل img2
        assertEquals("upon", f.upon)
        assertEquals(0.7f, f.scale, 0.0001f)
    }

    @Test fun scaleIsClamped() {
        assertEquals(1f, AppFilter.parse(sequenceOf(tag("scale", "factor" to "3"))).scale, 0f)
        assertEquals(0.3f, AppFilter.parse(sequenceOf(tag("scale", "factor" to "0.01"))).scale, 0f)
        assertEquals(1f, AppFilter.parse(sequenceOf(tag("scale", "factor" to "abc"))).scale, 0f)
    }

    @Test fun backForIsStableAndWithinList() {
        val f = AppFilter(emptyMap(), listOf("b1", "b2", "b3"), null, 1f)
        val first = f.backFor("com.a/com.a.Main")
        assertTrue(first in f.backs)
        assertEquals(first, f.backFor("com.a/com.a.Main"))
        assertNull(AppFilter(emptyMap(), emptyList(), null, 1f).backFor("x"))
    }
}
