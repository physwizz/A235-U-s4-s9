package com.projectzest.downloader

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * تشفير النسخة الاحتياطية بباسورد (اختياري). AES-256-GCM، والمفتاح من PBKDF2-HMAC-SHA256.
 * الشكل: "ZB1" + iterations(4 bytes) + salt(16) + iv(12) + ciphertext+tag. الهيدر كله جزء من التحقق (AAD)،
 * فأي تعديل فيه بيفشّل فك التشفير. الباسورد الغلط وتلف الملف بيرجّعوا null من غير تفرقة.
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('Z'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    const val ITERATIONS = 200_000
    private const val MIN_ITER = 10_000
    private const val MAX_ITER = 2_000_000
    private const val SALT = 16
    private const val IV = 12
    private const val HEADER = 3 + 4 + SALT + IV

    fun isEncrypted(blob: ByteArray): Boolean = blob.size > HEADER && blob[0] == MAGIC[0] && blob[1] == MAGIC[1] && blob[2] == MAGIC[2]

    private fun key(pw: CharArray, salt: ByteArray, iter: Int): SecretKeySpec {
        val spec = PBEKeySpec(pw, salt, iter, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS, rnd: SecureRandom = SecureRandom()): ByteArray {
        require(password.isNotEmpty()) { "empty password" }
        val salt = ByteArray(SALT).also(rnd::nextBytes)
        val iv = ByteArray(IV).also(rnd::nextBytes)
        val header = ByteArray(HEADER)
        System.arraycopy(MAGIC, 0, header, 0, 3)
        for (i in 0..3) header[3 + i] = (iterations ushr (24 - 8 * i)).toByte()
        System.arraycopy(salt, 0, header, 7, SALT)
        System.arraycopy(iv, 0, header, 7 + SALT, IV)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        c.updateAAD(header)
        return header + c.doFinal(plain)
    }

    /** null لو مش مشفّر بالصيغة دي، أو الباسورد غلط، أو الملف اتعدّل. */
    fun decrypt(blob: ByteArray, password: CharArray): ByteArray? {
        if (!isEncrypted(blob) || password.isEmpty()) return null
        var iter = 0
        for (i in 0..3) iter = (iter shl 8) or (blob[3 + i].toInt() and 0xFF)
        if (iter !in MIN_ITER..MAX_ITER) return null // حماية من قيمة هيدر خبيثة بتعلّق الجهاز
        val salt = blob.copyOfRange(7, 7 + SALT)
        val iv = blob.copyOfRange(7 + SALT, HEADER)
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(password, salt, iter), GCMParameterSpec(128, iv))
            c.updateAAD(blob, 0, HEADER)
            c.doFinal(blob, HEADER, blob.size - HEADER)
        } catch (_: AEADBadTagException) {
            null
        } catch (_: javax.crypto.BadPaddingException) {
            null
        }
    }
}
