package com.projectzest.log

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** تشفير/فك نص. null من encrypt معناها إن التشفير مش متاح على الجهاز ده (بعض الرومات المعدّلة). */
interface SecretCrypto {
    fun encrypt(plain: String): String?
    fun decrypt(blob: String): String?
}

/** تخزين بسيط مفتاح/قيمة عشان [SecretStore] يتختبر من غير أندرويد. */
interface KeyValue {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

class PrefsKeyValue(private val p: SharedPreferences) : KeyValue {
    override fun get(key: String): String? = p.getString(key, null)
    override fun put(key: String, value: String) { p.edit().putString(key, value).apply() }
    override fun remove(key: String) { p.edit().remove(key).apply() }
}

/** AES-256-GCM بمفتاح جوه Android Keystore: المفتاح نفسه مبيخرجش من الجهاز، فنسخة الـ prefs لوحدها ملهاش لازمة. */
class KeystoreCrypto(private val alias: String = "zestlog_secrets_v1") : SecretCrypto {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    override fun encrypt(plain: String): String? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(out, Base64.NO_WRAP)
    } catch (e: Exception) { null }

    override fun decrypt(blob: String): String? = try {
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (e: Exception) { null }
}

/**
 * مفاتيح حساسة (مفتاح AI، GitHub token، رابط الـ webhook). بتتخزن مشفّرة تحت "enc_<name>".
 * - لو التشفير مش متاح بنرجع للتخزين القديم (نص عادي) عشان الميزة ما تتعطلش.
 * - [migrate] بينقل القيم القديمة المكتوبة نص عادي للشكل المشفّر مرة واحدة ويمسح الأصل.
 * - فيه كاش في الذاكرة عشان الـ UI ما يفكّش التشفير مع كل إعادة رسم.
 */
class SecretStore(private val kv: KeyValue, private val crypto: SecretCrypto) {
    private val cache = HashMap<String, String>()

    @Synchronized fun get(name: String): String {
        cache[name]?.let { return it }
        val v = kv.get("enc_$name")?.let { crypto.decrypt(it) } ?: kv.get(name).orEmpty()
        cache[name] = v
        return v
    }

    @Synchronized fun put(name: String, value: String) {
        val v = value.trim()
        if (v.isEmpty()) { remove(name); return }
        val enc = crypto.encrypt(v)
        if (enc != null) { kv.put("enc_$name", enc); kv.remove(name) } else kv.put(name, v)
        cache[name] = v
    }

    @Synchronized fun remove(name: String) {
        kv.remove("enc_$name"); kv.remove(name); cache.remove(name)
    }

    @Synchronized fun migrate(vararg names: String) {
        for (n in names) {
            val old = kv.get(n)?.takeIf { it.isNotBlank() } ?: continue
            val enc = crypto.encrypt(old) ?: continue      // مفيش تشفير: سيبه زي ما هو
            kv.put("enc_$n", enc); kv.remove(n)
        }
    }
}
