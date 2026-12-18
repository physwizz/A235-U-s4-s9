package com.projectzest.downloader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockLogicTest {
    @Test fun blocksKnownAdHostsAndSubdomains() {
        assertTrue(AdBlockLogic.isAdUrl("https://doubleclick.net/x"))
        assertTrue(AdBlockLogic.isAdUrl("https://pagead2.googlesyndication.com/pagead/js"))
        assertTrue(AdBlockLogic.isAdUrl("https://yua5.com/sm_tds8_2j7s.html?zoneid=1"))
        assertTrue(AdBlockLogic.isAdUrl("https://ads.example.com/a.js"))
    }

    @Test fun doesNotBlockNormalSites() {
        assertFalse(AdBlockLogic.isAdUrl("https://m.youtube.com/watch?v=abc"))
        assertFalse(AdBlockLogic.isAdUrl("https://notdoubleclick.net.example.org/"))
        assertFalse(AdBlockLogic.isAdUrl("https://roads.example.com/"))
        assertFalse(AdBlockLogic.isAdUrl(null))
        assertFalse(AdBlockLogic.isAdUrl("not a url"))
    }

    @Test fun blocksBettingAffiliateHosts() {
        assertTrue(AdBlockLogic.isAdUrl("https://1xlite-11151.pro/en/registration?tag=d_5544858"))
        assertFalse(AdBlockLogic.isAdUrl("https://example.com/1xlite"))
    }

    @Test fun userClickedAdPageStillOpens() {
        assertTrue(AdBlockLogic.shouldBlock("https://talofer.com/x", isMainFrame = false, hasGesture = false))
        assertTrue(AdBlockLogic.shouldBlock("https://talofer.com/x", isMainFrame = true, hasGesture = false))
        assertFalse(AdBlockLogic.shouldBlock("https://talofer.com/x", isMainFrame = true, hasGesture = true))
        assertFalse(AdBlockLogic.shouldBlock("https://example.com/", isMainFrame = false, hasGesture = false))
    }
}
