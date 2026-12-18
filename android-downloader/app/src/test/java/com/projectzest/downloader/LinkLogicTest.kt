package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkLogicTest {
    @Test fun extractsUrlFromShareText() =
        assertEquals("https://youtu.be/abc123", LinkLogic.extractUrl("شوف الفيديو ده https://youtu.be/abc123"))

    @Test fun stripsTrailingPunctuation() =
        assertEquals("https://youtu.be/abc123", LinkLogic.extractUrl("(https://youtu.be/abc123)."))

    @Test fun keepsQueryString() =
        assertEquals("https://www.youtube.com/watch?v=abc&t=10s", LinkLogic.extractUrl("https://www.youtube.com/watch?v=abc&t=10s"))

    @Test fun takesTheFirstOfSeveralLinks() =
        assertEquals("https://a.example/x", LinkLogic.extractUrl("https://a.example/x و https://b.example/y"))

    @Test fun noLinkGivesNull() {
        assertNull(LinkLogic.extractUrl("مفيش لينك هنا"))
        assertNull(LinkLogic.extractUrl(null))
        assertNull(LinkLogic.extractUrl("http://"))
    }
}
