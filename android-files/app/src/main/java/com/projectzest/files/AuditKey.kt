package com.projectzest.files

import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

/**
 * HMAC key for the audit chain, kept in the Android Keystore: the key material never leaves the secure hardware / keystore
 * daemon, so a copy of the log (or of the whole app folder) is not enough to forge matching tags.
 * [mac] is null when the Keystore cannot be used (some ROMs); the caller then falls back to plain SHA-256 (see [AuditChain]).
 */
internal object AuditKey {
    private const val ALIAS = "zile_audit_hmac_v1"

    private fun key(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
            generateKey()
        }
    }.getOrNull()

    fun mac(): AuditMac? {
        val k = key() ?: return null
        // prove once that it signs; a broken keystore throws here instead of in the middle of logging
        val ok = runCatching { Mac.getInstance("HmacSHA256").apply { init(k) }.doFinal(ByteArray(1)); true }.getOrDefault(false)
        if (!ok) return null
        return { data -> Mac.getInstance("HmacSHA256").apply { init(k) }.doFinal(data) }
    }
}
