package com.projectzest.downloader

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** مفتاح HMAC-SHA256 جوّا Android Keystore بيوقّع hash الـ PIN. المفتاح نفسه مبيخرجش من الجهاز. */
object PinVault {
    private const val ALIAS = "zest_pin_hmac_v1"
    private const val PROVIDER = "AndroidKeyStore"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVIDER)
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return gen.generateKey()
    }

    /** null لو الـ Keystore فشل (جهاز بعيوب)؛ الأعلى بيرجع للـ hash العادي في الحالة دي. */
    fun mac(data: ByteArray): ByteArray? = try {
        Mac.getInstance("HmacSHA256").apply { init(key()) }.doFinal(data)
    } catch (_: Exception) {
        null
    }

    fun deleteKey() {
        try { KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS) } catch (_: Exception) {}
    }
}
