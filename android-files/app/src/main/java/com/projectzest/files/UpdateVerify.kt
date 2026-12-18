package com.projectzest.files

import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.zip.ZipFile

/**
 * Signature check for a Zile Companion zip that does NOT come from inside the APK (picked from storage, downloaded by hand,
 * or fetched by the Magisk app from `zile-companion-update.json`). The check runs before the zip is handed to the root manager,
 * so a hacked web host or a swapped download cannot get its customize.sh run as root through Zile.
 *
 * The zip carries its own signature in [SIG_ENTRY]: ECDSA P-256 + SHA-256 (works on every Android version Zile supports; Ed25519 needs
 * API 33) over [message], a digest of every other entry (names and contents), so adding, removing, renaming or editing any file breaks it.
 * The signing side is `tools/sign-companion.py`; the matching public key goes into [PUBLIC_KEY_B64].
 *
 * Fails closed: with no key configured, an outside zip is refused (the "Update Zile Companion" button installs the zip bundled in the APK,
 * which the APK signature already protects). Pure JVM code, covered by UpdateVerifyTest.
 */
object UpdateVerify {
    const val SIG_ENTRY = "META-INF/zile.sig"
    private const val MAGIC = "zile-companion-v1\n"
    private const val MAX_ENTRIES = 500
    private const val MAX_TOTAL_BYTES = 8L * 1024 * 1024

    /**
     * Base64 of the X.509 SubjectPublicKeyInfo of the update key. Empty until you run `tools/make-update-key.sh` and paste its output here.
     * It is a public key: it is safe to commit. The private key never goes into the repository.
     */
    const val PUBLIC_KEY_B64 = ""

    enum class Why { NO_KEY, BAD_KEY, NO_SIG, BAD_SIG, BAD_ZIP, TOO_BIG }

    /** The exact bytes that are signed. [digests] = entry name -> lower-case hex SHA-256 of its content. Names must be ASCII (sorted bytewise). */
    fun message(digests: Map<String, String>): ByteArray {
        val sb = StringBuilder(MAGIC)
        for (name in digests.keys.sorted()) sb.append(name).append('\n').append(digests.getValue(name)).append('\n')
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /** True only when [sigB64] (DER ECDSA, Base64) is a valid signature of [message] under [pubKeyB64]. Any error is false. */
    fun verify(message: ByteArray, sigB64: String, pubKeyB64: String): Boolean = runCatching {
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubKeyB64.trim())))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(pub)
            update(message)
            verify(Base64.getMimeDecoder().decode(sigB64.trim()))
        }
    }.getOrDefault(false)

    /** null = the zip is signed by the configured key and unchanged. Otherwise the reason it is refused. */
    fun verifyZip(file: File, pubKeyB64: String = PUBLIC_KEY_B64): Why? {
        if (pubKeyB64.isBlank()) return Why.NO_KEY
        if (runCatching { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubKeyB64.trim()))) }.isFailure) return Why.BAD_KEY
        return try {
            ZipFile(file).use { zf ->
                val entries = zf.entries().toList()
                if (entries.size > MAX_ENTRIES) return Why.TOO_BIG
                var total = 0L
                val digests = HashMap<String, String>()
                var sig: String? = null
                for (e in entries) {
                    val name = e.name
                    if (e.isDirectory) continue
                    if (name.startsWith("/") || name.split('/').any { it == ".." } || name.any { it.code !in 0x20..0x7e }) return Why.BAD_ZIP
                    if (name == SIG_ENTRY) { sig = zf.getInputStream(e).use { it.readNBytes(4096).toString(Charsets.UTF_8) }; continue }
                    if (digests.containsKey(name)) return Why.BAD_ZIP          // two entries with one name: which one would run?
                    val md = MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(8192)
                    zf.getInputStream(e).use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_TOTAL_BYTES) return Why.TOO_BIG      // the size in the header is not trusted, the bytes read are counted
                            md.update(buf, 0, n)
                        }
                    }
                    digests[name] = md.digest().joinToString("") { "%02x".format(it) }
                }
                if (sig == null) return Why.NO_SIG
                if (verify(message(digests), sig, pubKeyB64)) null else Why.BAD_SIG
            }
        } catch (e: Exception) { Why.BAD_ZIP }
    }

    fun explain(why: Why): Pair<String, String> = when (why) {
        Why.NO_KEY -> "No update key is set in this build, so a zip from outside the app is refused. Use \"Update Zile Companion\" (the zip inside the app)." to
            "مفيش مفتاح تحديث في النسخة دي، فأي zip من برّه التطبيق مرفوض. استخدم زرار \"حدّث موديول Zile المرافق\" (الـ zip اللي جوه التطبيق)."
        Why.BAD_KEY -> "The update key in this build is not valid." to "مفتاح التحديث في النسخة دي مش صالح."
        Why.NO_SIG -> "This zip is not signed, so it was not installed." to "الـ zip ده مش موقّع، فمتثبّتش."
        Why.BAD_SIG -> "The signature does not match: the zip was changed or is not from Zile. Not installed." to "التوقيع مش مطابق: الـ zip اتعدّل أو مش من Zile. متثبّتش."
        Why.BAD_ZIP -> "This zip could not be checked (unexpected file names or a damaged archive)." to "معرفتش أفحص الـ zip ده (أسماء ملفات غريبة أو أرشيف تالف)."
        Why.TOO_BIG -> "This zip is far bigger than the companion module, so it was refused." to "الـ zip ده أكبر بكتير من الموديول المرافق، فاترفض."
    }
}
