package com.projectzest.admin

import android.content.Context
import android.content.ContextWrapper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * "Remember password": the password (or team code) is encrypted with an AES-GCM key that lives in the Android Keystore
 * (it never leaves the secure hardware / system), and it is only decrypted after the phone's fingerprint / face / PIN / pattern
 * is confirmed with the system prompt. Nothing is stored when the phone has no screen lock.
 */
object SavedLogin {
    private const val ALIAS = "zadmin_saved_login"
    private const val KEY = "saved_login"
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** True when the phone has a fingerprint / face enrolled or a screen lock (PIN, pattern, password). */
    fun available(ctx: Context): Boolean = try {
        BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS
    } catch (e: Exception) { false }

    fun has(): Boolean = Store.str(KEY).isNotEmpty()

    fun clear() {
        Store.remove(KEY)
        try { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) } catch (e: Exception) { }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun save(secret: String): Boolean = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(secret.toByteArray(Charsets.UTF_8))
        Store.put(KEY, Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP))
        true
    } catch (e: Exception) { clear(); false }

    private fun load(): String? = try {
        val parts = Store.str(KEY).split(":")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (e: Exception) { null }

    fun activity(ctx: Context): FragmentActivity? {
        var c: Context? = ctx
        while (c is ContextWrapper) { if (c is FragmentActivity) return c; c = c.baseContext }
        return null
    }

    /** Shows the system prompt (fingerprint / face / phone PIN, pattern or password) and returns the saved secret on success. */
    fun unlock(act: FragmentActivity, onSecret: (String) -> Unit, onFail: (String) -> Unit = {}) {
        val cb = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val s = load()
                if (s == null) { clear(); onFail(tr("تعذر قراءة كلمة السر المحفوظة، اكتبها من جديد", "Could not read the saved password, please type it again")) }
                else onSecret(s)
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // user cancelled (negative / back / outside tap) is not an error worth showing
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON && errorCode != BiometricPrompt.ERROR_CANCELED) onFail(errString.toString())
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(tr("فتح Zest Admin", "Unlock Zest Admin"))
            .setSubtitle(tr("أكّد بصمتك أو كلمة سر التليفون", "Use your fingerprint or phone lock"))
            .setAllowedAuthenticators(AUTH)
            .build()
        BiometricPrompt(act, ContextCompat.getMainExecutor(act), cb).authenticate(info)
    }
}
