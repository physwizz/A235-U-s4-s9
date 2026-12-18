package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V13FeaturesLogicTest {
    // ---- اختيار بكلمة ----
    @Test fun keywordMatchesTitleOrChannelAllWords() {
        assertTrue(KeywordLogic.matches("Lofi Hip Hop Radio", "Chill Beats", "lofi radio"))
        assertTrue(KeywordLogic.matches("Song", "Chill Beats", "chill"))
        assertFalse(KeywordLogic.matches("Lofi Hip Hop", null, "lofi jazz"))
    }

    @Test fun keywordIgnoresArabicDiacriticsAndBlank() {
        assertTrue(KeywordLogic.matches("القُرآنُ الكَريم", null, "القرآن"))
        assertTrue(KeywordLogic.matches("ســـلام", null, "سلام"))
        assertFalse(KeywordLogic.matches("anything", null, "   "))
    }

    // ---- بروكسي ----
    @Test fun proxyAcceptsCommonForms() {
        assertEquals("http://127.0.0.1:8080", ProxyLogic.normalize("127.0.0.1:8080"))
        assertEquals("socks5://127.0.0.1:1080", ProxyLogic.normalize("  SOCKS5://127.0.0.1:1080 ".replace("SOCKS5", "socks5")))
        assertEquals("http://user:pass@proxy.example.com:3128", ProxyLogic.normalize("user:pass@proxy.example.com:3128"))
        assertEquals("socks5h://localhost:9050", ProxyLogic.normalize("socks5h://localhost:9050"))
    }

    @Test fun proxyRejectsBadInput() {
        assertNull(ProxyLogic.normalize(null))
        assertNull(ProxyLogic.normalize("   "))
        assertNull(ProxyLogic.normalize("example.com"))          // من غير بورت
        assertNull(ProxyLogic.normalize("host:0"))
        assertNull(ProxyLogic.normalize("host:70000"))
        assertNull(ProxyLogic.normalize("ftp://host:21"))
        assertNull(ProxyLogic.normalize("file:///etc/passwd"))
        assertNull(ProxyLogic.normalize("ho st:80"))
    }

    // ---- فتح المصدر ----
    @Test fun onlyHttpLinksOpen() {
        assertTrue(SourceLogic.openable("https://youtu.be/abc"))
        assertTrue(SourceLogic.openable(" HTTP://example.com "))
        assertFalse(SourceLogic.openable("file:///sdcard/a.mp3"))
        assertFalse(SourceLogic.openable("intent://x#Intent;end"))
        assertFalse(SourceLogic.openable(null))
    }
}
