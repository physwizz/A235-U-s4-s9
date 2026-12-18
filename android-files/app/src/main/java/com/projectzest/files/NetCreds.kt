package com.projectzest.files

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM sealing of small secrets. Pure javax.crypto, so the format is testable on a JVM (NetCredsTest). Blob = IV (12) + ciphertext + tag. */
object Seal {
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    /** [aad] is authenticated but not stored: a blob sealed for one account cannot be moved to another. */
    fun encrypt(key: SecretKey, plain: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)           // the provider picks a fresh random IV (the Keystore insists on that)
        c.updateAAD(aad)
        return c.iv + c.doFinal(plain)
    }

    /** null when the key is wrong, the blob was changed or the [aad] differs. */
    fun decrypt(key: SecretKey, blob: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray? = runCatching {
        require(blob.size > IV_LEN)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob, 0, IV_LEN))
        c.updateAAD(aad)
        c.doFinal(blob, IV_LEN, blob.size - IV_LEN)
    }.getOrNull()
}

/**
 * Passwords and private-key passphrases for network storage (SFTP / SMB / WebDAV). They are sealed with an AES key that lives in the
 * Android Keystore (never exported) and only the sealed text goes to SharedPreferences. Nothing is stored in plain text, not in the
 * audit log either. Foundation for the network storage feature: see docs/NETWORK_STORAGE.md.
 */
internal object NetCreds {
    private const val ALIAS = "zile_net_creds_v1"
    private const val PREFS = "netcreds"

    private fun key(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }.getOrNull()

    /** False when the Keystore is unusable: the secret is then not stored at all (better than storing it in the clear). */
    fun put(ctx: Context, accountId: String, secret: String): Boolean {
        val k = key() ?: return false
        val blob = runCatching { Seal.encrypt(k, secret.toByteArray(Charsets.UTF_8), accountId.toByteArray()) }.getOrNull() ?: return false
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(accountId, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
        return true
    }

    fun get(ctx: Context, accountId: String): String? {
        val k = key() ?: return null
        val b64 = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(accountId, null) ?: return null
        val blob = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: return null
        return Seal.decrypt(k, blob, accountId.toByteArray())?.toString(Charsets.UTF_8)
    }

    fun delete(ctx: Context, accountId: String) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(accountId).apply() }
}
