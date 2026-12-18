package com.projectzest.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretStoreTest {
    private class MemKv(val m: MutableMap<String, String> = HashMap()) : KeyValue {
        override fun get(key: String) = m[key]
        override fun put(key: String, value: String) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }
    /** "تشفير" وهمي بيقلب النص عشان نتأكد إن القيمة المخزّنة مش هي الأصل. */
    private object Rev : SecretCrypto {
        override fun encrypt(plain: String) = "E:" + plain.reversed()
        override fun decrypt(blob: String) = if (blob.startsWith("E:")) blob.drop(2).reversed() else null
    }
    private object NoCrypto : SecretCrypto {
        override fun encrypt(plain: String): String? = null
        override fun decrypt(blob: String): String? = null
    }

    @Test fun putStoresEncryptedAndGetReadsBack() {
        val kv = MemKv()
        val s = SecretStore(kv, Rev)
        s.put("ai_key", "  abc123  ")
        assertEquals("abc123", s.get("ai_key"))
        assertEquals("E:321cba", kv.m["enc_ai_key"])
        assertNull(kv.m["ai_key"])
        assertEquals("abc123", SecretStore(kv, Rev).get("ai_key"))   // instance جديد = من غير كاش
    }

    @Test fun migrateMovesPlaintextAndDeletesIt() {
        val kv = MemKv(hashMapOf("gh_token" to "tok", "other" to "x"))
        val s = SecretStore(kv, Rev)
        s.migrate("gh_token", "ai_key")
        assertNull(kv.m["gh_token"])
        assertEquals("tok", s.get("gh_token"))
        assertEquals("x", kv.m["other"])
        assertEquals("", s.get("ai_key"))
    }

    @Test fun fallsBackToPlaintextWhenCryptoUnavailable() {
        val kv = MemKv()
        val s = SecretStore(kv, NoCrypto)
        s.put("webhook", "https://x")
        assertEquals("https://x", kv.m["webhook"])
        assertEquals("https://x", SecretStore(kv, NoCrypto).get("webhook"))
        kv.m["old"] = "keep"
        s.migrate("old")
        assertEquals("keep", kv.m["old"])   // مفيش تشفير: ما اتمسحش
    }

    @Test fun blankPutAndRemoveClear() {
        val kv = MemKv()
        val s = SecretStore(kv, Rev)
        s.put("k", "v")
        s.put("k", "   ")
        assertEquals("", s.get("k"))
        assertTrue(kv.m.isEmpty())
        s.put("k", "v"); s.remove("k")
        assertFalse(kv.m.containsKey("enc_k"))
        assertEquals("", s.get("k"))
    }
}
