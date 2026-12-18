package com.projectzest.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesAndSuggestTest {
    @Test fun twoFingerSwipeDirections() {
        assertEquals(-1, twoFingerSwipe(500f, 380f, 72f))
        assertEquals(1, twoFingerSwipe(300f, 400f, 72f))
        assertEquals(0, twoFingerSwipe(300f, 340f, 72f))
        assertEquals(0, twoFingerSwipe(300f, 300f, 72f))
        assertEquals(-1, twoFingerSwipe(300f, 228f, 72f))   // بالظبط على الحد
    }

    @Test fun suggestEligibility() {
        assertTrue(WebSuggest.eligible("how to cook rice"))
        assertTrue(WebSuggest.eligible("طريقة عمل الكشري"))
        assertFalse(WebSuggest.eligible("a"))
        assertFalse(WebSuggest.eligible("   "))
        assertFalse(WebSuggest.eligible("me@example.com"))
        assertFalse(WebSuggest.eligible("my pin is 123456"))
        assertFalse(WebSuggest.eligible("01012345678"))
        assertFalse(WebSuggest.eligible("example.com/page"))
        assertFalse(WebSuggest.eligible("x".repeat(61)))
    }

    @Test fun suggestParseGoogleReply() {
        val reply = "[\"cat\",[\"cat\",\"cat food\",\"cat videos\",\"Cat\",\"cat food\",\"cats\",\"catalog\",\"cathay\"]]"
        // بنشيل نفس الاستعلام (بغض النظر عن الحروف) والتكرار، وبنقصّ على ٥
        assertEquals(listOf("cat food", "cat videos", "cats", "catalog", "cathay"), WebSuggest.parse(reply, "cat"))
        assertEquals(emptyList<String>(), WebSuggest.parse("not json", "x"))
        assertEquals(emptyList<String>(), WebSuggest.parse("[\"x\"]", "x"))
        assertEquals(emptyList<String>(), WebSuggest.parse("{}", "x"))
    }
}
