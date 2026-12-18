package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderCookieLogicTest {
    @Test fun folderOffOrEmptyGivesNull() {
        assertNull(FolderLogic.forUploader("Some Channel", false))
        assertNull(FolderLogic.forUploader(null, true))
        assertNull(FolderLogic.forUploader("   ", true))
    }

    @Test fun folderNameIsSafe() {
        assertEquals("AC_DC", FolderLogic.forUploader("AC/DC", true))
        assertEquals("قناة الأخبار", FolderLogic.forUploader("قناة الأخبار", true))
        assertNull(FolderLogic.forUploader("...", true))
    }

    @Test fun cookiesNetscapeAccepted() {
        assertTrue(CookieLogic.looksValid("# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t0\tSID\tabc\n"))
        assertTrue(CookieLogic.looksValid(".youtube.com\tTRUE\t/\tTRUE\t0\tSID\tabc"))
        assertTrue(CookieLogic.looksValid("#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t0\tSID\tabc"))
    }

    @Test fun cookiesGarbageRejected() {
        assertFalse(CookieLogic.looksValid(""))
        assertFalse(CookieLogic.looksValid("hello world\nnot cookies"))
        assertFalse(CookieLogic.looksValid("{\"json\": true}"))
    }
}
