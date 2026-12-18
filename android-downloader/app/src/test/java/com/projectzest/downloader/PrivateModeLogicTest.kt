package com.projectzest.downloader

import com.projectzest.downloader.PrivateModeLogic.Isolation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateModeLogicTest {
    @Test fun multiProfileDevicesGetASeparateProfile() {
        assertEquals(Isolation.PROFILE, PrivateModeLogic.isolation(true))
        assertEquals(Isolation.NO_STORAGE, PrivateModeLogic.isolation(false))
    }

    @Test fun normalModeKeepsEverythingOn() {
        assertTrue(PrivateModeLogic.cookiesEnabled(null))
        assertTrue(PrivateModeLogic.domStorageEnabled(null))
        assertFalse(PrivateModeLogic.wipeOnExit(null))
    }

    @Test fun separateProfileKeepsSitesWorkingAndIsWipedOnExit() {
        assertTrue(PrivateModeLogic.cookiesEnabled(Isolation.PROFILE))
        assertTrue(PrivateModeLogic.domStorageEnabled(Isolation.PROFILE))
        assertTrue(PrivateModeLogic.wipeOnExit(Isolation.PROFILE))
    }

    @Test fun fallbackBlocksStorageAndNeverWipesNormalData() {
        assertFalse(PrivateModeLogic.cookiesEnabled(Isolation.NO_STORAGE))
        assertFalse(PrivateModeLogic.domStorageEnabled(Isolation.NO_STORAGE))
        // أهم نقطة: الخروج من الخاص ميمسحش كوكيز الوضع العادي
        assertFalse(PrivateModeLogic.wipeOnExit(Isolation.NO_STORAGE))
    }

    @Test fun normalCookiesAreNeverForwardedFromAPrivateTabWithoutItsOwnProfile() {
        assertTrue(PrivateModeLogic.forwardCookies(false, null))
        assertTrue(PrivateModeLogic.forwardCookies(true, Isolation.PROFILE))
        assertFalse(PrivateModeLogic.forwardCookies(true, Isolation.NO_STORAGE))
    }

    @Test fun profileNameIsStable() {
        // الاسم بيتخزّن على الجهاز؛ تغييره بيسيب بروفايل قديم يتيم
        assertEquals("zest_private", PrivateModeLogic.PROFILE_NAME)
    }
}
