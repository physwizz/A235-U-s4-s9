package com.projectzest.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockLogicTest {
    @Test fun pinValidation() {
        assertTrue(LockLogic.validPin("1234"))
        assertTrue(LockLogic.validPin("12345678"))
        assertFalse(LockLogic.validPin("123"))
        assertFalse(LockLogic.validPin("123456789"))
        assertFalse(LockLogic.validPin("12a4"))
        assertFalse(LockLogic.validPin(""))
    }

    @Test fun hashAndVerify() {
        val salt = LockLogic.newSalt()
        val h = LockLogic.hash(salt, "4821")
        assertTrue(LockLogic.verify(salt, h, "4821"))
        assertFalse(LockLogic.verify(salt, h, "4822"))
        assertFalse(LockLogic.verify(null, h, "4821"))
        assertFalse(LockLogic.verify(salt, null, "4821"))
        assertNotEquals(h, LockLogic.hash(LockLogic.newSalt(), "4821")) // الملح بيغيّر الهاش
        assertNotEquals("4821", h)
    }

    @Test fun lockoutGrowsAfterFiveFailsAndCaps() {
        assertEquals(0L, LockLogic.lockoutMs(4))
        assertEquals(30_000L, LockLogic.lockoutMs(5))
        assertEquals(60_000L, LockLogic.lockoutMs(6))
        assertEquals(300_000L, LockLogic.lockoutMs(50))
    }

    @Test fun relockOnlyAfterGracePeriod() {
        val t = 1_000_000L
        assertFalse(LockLogic.shouldLock(false, t, t + 999_999))
        assertFalse(LockLogic.shouldLock(true, 0L, t))                       // أول فتح: ما راحش للخلفية
        assertFalse(LockLogic.shouldLock(true, t, t + LockLogic.GRACE_MS - 1))
        assertTrue(LockLogic.shouldLock(true, t, t + LockLogic.GRACE_MS))
    }

    // HMAC تجريبي بدل الـ Keystore (مش موجود في اختبارات JVM)
    private val fakeMac: (ByteArray) -> ByteArray? = { d ->
        javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec("device-key".toByteArray(), "HmacSHA256")) }.doFinal(d)
    }
    private val otherDeviceMac: (ByteArray) -> ByteArray? = { d ->
        javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec("other-key".toByteArray(), "HmacSHA256")) }.doFinal(d)
    }

    @Test fun v2VerifiesOnlyWithTheSameDeviceKey() {
        val salt = LockLogic.newSalt()
        val h = LockLogic.hashV2(salt, "4821", fakeMac)!!
        assertTrue(LockLogic.verifyV2(salt, h, "4821", fakeMac))
        assertFalse(LockLogic.verifyV2(salt, h, "4822", fakeMac))
        // نسخة ملف الإعدادات على جهاز تاني (مفتاح Keystore مختلف) متفتحش
        assertFalse(LockLogic.verifyV2(salt, h, "4821", otherDeviceMac))
        // الـ hash القديم لوحده ما بيطابقش v2
        assertNotEquals(LockLogic.hash(salt, "4821"), h)
        assertFalse(LockLogic.verifyV2(salt, LockLogic.hash(salt, "4821"), "4821", fakeMac))
    }

    @Test fun v2FailsClosedWhenKeystoreIsUnavailable() {
        val salt = LockLogic.newSalt()
        assertEquals(null, LockLogic.hashV2(salt, "4821") { null })
        val h = LockLogic.hashV2(salt, "4821", fakeMac)!!
        assertFalse(LockLogic.verifyV2(salt, h, "4821") { null })
        assertFalse(LockLogic.verifyV2(null, h, "4821", fakeMac))
        assertFalse(LockLogic.verifyV2(salt, null, "4821", fakeMac))
    }
}
