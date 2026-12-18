package com.projectzest.files

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Fourth batch of roadmap ideas: 23 ROM version compare, 70 encrypted vault, 33 boot time analyzer,
 * 1 Samsung debloater, 75 charging current monitor (the live monitor part only).
 * Everything that can be tested takes plain text, streams or files, so RomVaultToolsTest runs on a plain JVM.
 */

// ============================================================================ 23: ROM version compare
object RomCompare {
    /** Hashes every file under [dir]; paths come out relative ("./etc/hosts"), so two folders can be compared. */
    fun script(dir: String): String? {
        if (!safePath(dir)) return null
        return "cd ${Shell.q(dir)} && find . -xdev -type f -exec sha256sum {} + 2>/dev/null; true"
    }

    private val LINE = Regex("""^([0-9a-fA-F]{64})\s+\*?\.?(/.+)$""")

    /** Reads "hash  ./path" or "hash  /path" lines into path -> hash with paths starting at "/". */
    fun parse(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            val m = LINE.matchEntire(line.trim()) ?: continue
            out[m.groupValues[2]] = m.groupValues[1].lowercase()
        }
        return out
    }

    fun serialize(m: Map<String, String>) = SysHash.serialize(m)

    fun compare(older: Map<String, String>, newer: Map<String, String>): SysHash.Diff = SysHash.compare(older, newer)

    fun safeName(label: String): String = label.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifEmpty { "rom" }

    fun manifestDir(base: String) = File(base, "ZestFiles/manifests")

    fun manifests(base: String): List<File> =
        manifestDir(base).listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.sortedBy { it.name.lowercase() } ?: emptyList()

    /** Creates a manifest file for [dir]. Returns an error text or null. */
    fun create(dir: String, label: String, base: String, root: Boolean): String? {
        val script = script(dir) ?: return tr("Bad folder path", "مسار المجلد غلط")
        val r = Shell.run(script, root)
        val files = parse(r.out)
        if (files.isEmpty()) return tr("No readable files found in $dir", "ملقيتش ملفات تتقرا في $dir")
        val d = manifestDir(base)
        d.mkdirs()
        return runCatching { File(d, safeName(label) + ".txt").writeText(serialize(files)); null }.getOrElse { it.message ?: "error" }
    }

    fun summary(d: SysHash.Diff): String =
        "changed ${d.changed.size}, new ${d.added.size}, removed ${d.missing.size}, same ${d.same}"

    fun report(d: SysHash.Diff, limit: Int = 500): String = buildString {
        appendLine(summary(d))
        d.changed.take(limit).forEach { appendLine("changed  $it") }
        d.added.take(limit).forEach { appendLine("new      $it") }
        d.missing.take(limit).forEach { appendLine("removed  $it") }
    }.trimEnd()
}

// ============================================================================ 70: encrypted vault
object Vault {
    class WrongPassword : Exception("wrong password or damaged file")

    private val MAGIC = byteArrayOf('Z'.code.toByte(), 'V'.code.toByte(), 'T'.code.toByte(), '1'.code.toByte())
    private const val HEADER = 4 + 1 + 4 + 16 + 12
    const val ITER = 150_000
    private const val ALG_SHA256 = 1
    private const val ALG_SHA1 = 2     // only for phones older than Android 8 that lack PBKDF2-SHA256; the id is stored in the file

    fun passwordOk(pw: CharArray) = pw.size >= 8

    private fun pickAlg(): Int = try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256"); ALG_SHA256
    } catch (e: GeneralSecurityException) {
        ALG_SHA1
    }

    private fun key(pw: CharArray, salt: ByteArray, iter: Int, alg: Int): SecretKeySpec {
        val f = SecretKeyFactory.getInstance(if (alg == ALG_SHA256) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1")
        return SecretKeySpec(f.generateSecret(PBEKeySpec(pw, salt, iter, 256)).encoded, "AES")
    }

    private fun header(alg: Int, iter: Int, salt: ByteArray, iv: ByteArray): ByteArray {
        val h = ByteArray(HEADER)
        System.arraycopy(MAGIC, 0, h, 0, 4)
        h[4] = alg.toByte()
        for (i in 0..3) h[5 + i] = (iter shr (24 - 8 * i)).toByte()
        System.arraycopy(salt, 0, h, 9, 16)
        System.arraycopy(iv, 0, h, 25, 12)
        return h
    }

    /** The password is never stored. The header is authenticated too, so it cannot be edited unnoticed. */
    fun encrypt(input: InputStream, output: OutputStream, pw: CharArray, iter: Int = ITER) {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val alg = pickAlg()
        val h = header(alg, iter, salt, iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(pw, salt, iter, alg), GCMParameterSpec(128, iv))
        cipher.updateAAD(h)
        output.write(h)
        CipherOutputStream(output, cipher).use { input.copyTo(it) }
    }

    /** Throws [WrongPassword] for a wrong password, a changed file or a file that is not a vault file. */
    fun decrypt(input: InputStream, output: OutputStream, pw: CharArray) {
        val h = ByteArray(HEADER)
        try {
            var n = 0
            while (n < HEADER) { val r = input.read(h, n, HEADER - n); if (r < 0) throw EOFException(); n += r }
        } catch (e: IOException) {
            throw WrongPassword()
        }
        if (!h.copyOfRange(0, 4).contentEquals(MAGIC)) throw WrongPassword()
        val alg = h[4].toInt()
        val iter = ((h[5].toInt() and 255) shl 24) or ((h[6].toInt() and 255) shl 16) or ((h[7].toInt() and 255) shl 8) or (h[8].toInt() and 255)
        if ((alg != ALG_SHA256 && alg != ALG_SHA1) || iter !in 1_000..2_000_000) throw WrongPassword()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(pw, h.copyOfRange(9, 25), iter, alg), GCMParameterSpec(128, h.copyOfRange(25, 37)))
            cipher.updateAAD(h)
            CipherInputStream(input, cipher).use { it.copyTo(output) }
        } catch (e: IOException) {
            throw WrongPassword()
        } catch (e: GeneralSecurityException) {
            throw WrongPassword()
        }
    }

    fun encryptedName(src: File) = File(src.parentFile, src.name + (if (src.isDirectory) ".zip" else "") + ".zvt")

    fun decryptedName(src: File): File =
        File(src.parentFile, if (src.name.endsWith(".zvt")) src.name.removeSuffix(".zvt") else src.name + ".dec")

    fun zipFolder(dir: File, out: OutputStream) {
        ZipOutputStream(out).use { z ->
            for (f in dir.walkTopDown()) {
                if (!f.isFile) continue
                z.putNextEntry(ZipEntry(dir.name + "/" + f.relativeTo(dir).path.replace(File.separatorChar, '/')))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Encrypts a file, or a folder (zipped first). The original is left alone. Returns an error text or null. */
    fun encryptPath(src: File, pw: CharArray, tmpDir: File): String? {
        if (!src.exists()) return tr("Not found: ${src.path}", "مش موجود: ${src.path}")
        if (!passwordOk(pw)) return tr("Use a password of at least 8 characters", "استخدم كلمة مرور 8 حروف على الأقل")
        val dest = encryptedName(src)
        if (dest.exists()) return tr("Already exists: ${dest.name}", "موجود بالفعل: ${dest.name}")
        val part = File(dest.path + ".part")
        var zipTmp: File? = null
        return try {
            val source = if (src.isDirectory) {
                tmpDir.mkdirs()
                File.createTempFile("vault", ".zip", tmpDir).also { zipTmp = it; it.outputStream().use { o -> zipFolder(src, o) } }
            } else src
            source.inputStream().use { i -> part.outputStream().use { o -> encrypt(i, o, pw) } }
            if (!part.renameTo(dest)) throw IOException("rename failed")
            null
        } catch (e: Exception) {
            part.delete()
            e.message ?: "error"
        } finally {
            zipTmp?.delete()
        }
    }

    /** Decrypts into a new file next to the vault file; a folder comes back as a .zip. Returns an error text or null. */
    fun decryptPath(src: File, pw: CharArray): String? {
        if (!src.isFile) return tr("Not found: ${src.path}", "مش موجود: ${src.path}")
        val dest = decryptedName(src)
        if (dest.exists()) return tr("Already exists: ${dest.name}", "موجود بالفعل: ${dest.name}")
        val part = File(dest.path + ".part")
        return try {
            src.inputStream().use { i -> part.outputStream().use { o -> decrypt(i, o, pw) } }
            if (!part.renameTo(dest)) throw IOException("rename failed")
            null
        } catch (e: WrongPassword) {
            part.delete()
            tr("Wrong password, or the file is damaged", "كلمة المرور غلط أو الملف تالف")
        } catch (e: Exception) {
            part.delete()
            e.message ?: "error"
        }
    }
}

// ============================================================================ 33: boot time analyzer
object BootTime {
    const val SCRIPT = "dmesg 2>/dev/null | grep 'init:' | head -n 6000"

    data class Report(val bootCompleted: Double?, val slow: List<Pair<String, Int>>, val services: List<Pair<String, Double>>)
    data class Run(val label: String, val bootSec: Double?, val cmds: Map<String, Int>)
    data class Change(val bootDelta: Double?, val cmdDeltas: List<Pair<String, Int>>)

    private val TS = Regex("""\[\s*(\d+\.\d+)\].*?\binit:\s+(.*)$""")
    private val SVC = Regex("""(?i)^starting service '([^']+)'""")
    private val CMD = Regex("""^Command '(.+?)' .*?took (\d+)ms""")
    private val DONE = Regex("""processing action \(sys\.boot_completed=1\)""")

    fun parse(dmesg: String): Report {
        var done: Double? = null
        val slow = HashMap<String, Int>()
        val services = LinkedHashMap<String, Double>()
        for (line in dmesg.lineSequence()) {
            val m = TS.find(line) ?: continue
            val t = m.groupValues[1].toDoubleOrNull() ?: continue
            val msg = m.groupValues[2]
            SVC.find(msg)?.let { services.putIfAbsent(it.groupValues[1], t) }
            CMD.find(msg)?.let { c ->
                val ms = c.groupValues[2].toIntOrNull() ?: return@let
                val name = c.groupValues[1]
                slow[name] = maxOf(slow[name] ?: 0, ms)
            }
            if (done == null && DONE.containsMatchIn(msg)) done = t
        }
        return Report(
            done,
            slow.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(30).map { it.key to it.value },
            services.entries.map { it.key to it.value },
        )
    }

    fun analyze(root: Boolean): Report = parse(Shell.run(SCRIPT, root).out)

    private fun clean(s: String) = s.replace(Regex("[\t;=\n\r]"), "_")

    /** "label TAB boot seconds TAB cmd=ms;cmd=ms" - one line per saved boot. */
    fun serializeRun(label: String, r: Report): String =
        listOf(clean(label), r.bootCompleted?.toString() ?: "", r.slow.take(20).joinToString(";") { "${clean(it.first)}=${it.second}" }).joinToString("\t")

    fun parseRun(line: String): Run? {
        val p = line.split('\t')
        if (p.size != 3 || p[0].isBlank()) return null
        val cmds = LinkedHashMap<String, Int>()
        for (part in p[2].split(';')) {
            val i = part.lastIndexOf('=')
            if (i <= 0) continue
            cmds[part.substring(0, i)] = part.substring(i + 1).toIntOrNull() ?: continue
        }
        return Run(p[0], p[1].toDoubleOrNull(), cmds)
    }

    /** Differences of [now] against [before]; commands that changed by less than 20 ms are ignored. */
    fun compare(before: Run, now: Run): Change {
        val bd = if (before.bootSec != null && now.bootSec != null) now.bootSec - before.bootSec else null
        val names = before.cmds.keys + now.cmds.keys
        val d = names.map { it to ((now.cmds[it] ?: 0) - (before.cmds[it] ?: 0)) }.filter { kotlin.math.abs(it.second) >= 20 }
            .sortedByDescending { kotlin.math.abs(it.second) }
        return Change(bd, d)
    }
}

// ============================================================================ 1: Samsung debloater
object Debloat {
    enum class Risk { SAFE, CAUTION, KEEP }

    data class Entry(val pkg: String, val risk: Risk, val en: String, val ar: String)

    private fun s(p: String, en: String, ar: String) = Entry(p, Risk.SAFE, en, ar)
    private fun c(p: String, en: String, ar: String) = Entry(p, Risk.CAUTION, en, ar)
    private fun k(p: String, en: String, ar: String) = Entry(p, Risk.KEEP, en, ar)

    /** A starting point for One UI, not a promise: packages differ between models and versions. Unknown packages are simply not shown. */
    val LIST = listOf(
        s("com.samsung.android.bixby.agent", "Bixby", "Bixby"),
        s("com.samsung.android.bixbyvision.framework", "Bixby Vision framework", "إطار Bixby Vision"),
        s("com.samsung.android.visionintelligence", "Bixby Vision", "Bixby Vision"),
        s("com.samsung.android.app.spage", "Samsung Free / Daily", "Samsung Free / Daily"),
        s("com.samsung.android.app.tips", "Tips", "النصائح"),
        s("com.samsung.android.arzone", "AR Zone", "AR Zone"),
        s("com.samsung.android.aremojieditor", "AR Emoji editor", "محرر AR Emoji"),
        s("com.samsung.android.stickercenter", "Sticker Center", "مركز الملصقات"),
        s("com.samsung.android.livestickers", "Live stickers", "الملصقات الحية"),
        s("com.samsung.android.kidsinstaller", "Kids installer", "مثبّت Kids"),
        s("com.samsung.android.app.watchmanagerstub", "Watch manager stub", "Watch manager stub"),
        s("com.facebook.appmanager", "Facebook app manager", "Facebook app manager"),
        s("com.facebook.services", "Facebook services", "Facebook services"),
        s("com.facebook.system", "Facebook installer", "Facebook installer"),
        s("com.microsoft.skydrive", "OneDrive", "OneDrive"),
        s("com.microsoft.office.officehubrow", "Microsoft 365", "Microsoft 365"),
        s("com.netflix.partner.activation", "Netflix activation", "Netflix activation"),
        c("com.sec.android.app.samsungapps", "Galaxy Store (updates for Samsung apps)", "Galaxy Store (تحديثات تطبيقات سامسونج)"),
        c("com.samsung.android.themestore", "Galaxy Themes", "Galaxy Themes"),
        c("com.samsung.android.app.galaxyfinder", "Finder", "Finder"),
        c("com.samsung.android.game.gamehome", "Game Launcher", "Game Launcher"),
        c("com.samsung.android.game.gametools", "Game Booster", "Game Booster"),
        c("com.samsung.android.app.sharelive", "Share Live", "Share Live"),
        c("com.samsung.android.fmm", "Find My Mobile", "Find My Mobile"),
        c("com.samsung.android.service.stplatform", "Samsung push platform", "منصة الإشعارات"),
        c("com.samsung.android.rubin.app", "Customization service", "خدمة التخصيص"),
        c("com.samsung.android.lool", "Device care", "Device care"),
        k("com.sec.android.app.launcher", "One UI Home (launcher)", "One UI Home (اللانشر)"),
        k("com.sec.android.inputmethod", "Samsung keyboard", "كيبورد سامسونج"),
        k("com.samsung.android.incallui", "In-call screen", "شاشة المكالمة"),
        k("com.samsung.android.app.telephonyui", "Phone settings UI", "واجهة إعدادات الاتصال"),
        k("com.samsung.android.knox.containercore", "Knox core", "Knox core"),
        k("com.samsung.android.authfw", "Authentication framework", "إطار المصادقة"),
        k("com.samsung.android.dialer", "Phone", "الهاتف"),
        k("com.samsung.android.messaging", "Messages", "الرسائل"),
    )

    private val byPkg = LIST.associateBy { it.pkg }

    fun entry(pkg: String): Entry? = byPkg[pkg]

    /** Keep-listed and core system packages can never be disabled from this tool. */
    fun canDisable(pkg: String): Boolean = entry(pkg)?.let { it.risk != Risk.KEEP } == true && !FreezeGroups.isProtected(pkg)

    fun disable(pkgs: List<String>): String? = FreezeGroups.apply(pkgs.filter { canDisable(it) }, true)

    fun restore(pkgs: List<String>): String? = FreezeGroups.apply(pkgs, false)

    /** Text kept in ZestFiles so you can see later what was switched off. */
    fun undoNote(pkgs: List<String>, time: String): String =
        "# Zest Files debloat $time\n# restore with: pm enable <package>\n" + pkgs.joinToString("\n") + "\n"
}

// ============================================================================ 75: charging current monitor
object ChargeMon {
    data class Reading(val mA: Long?, val mV: Long?, val status: String?) {
        /** Power in watts; the sign of the current differs between kernels, so the absolute value is used. */
        val watts: Double? get() = if (mA != null && mV != null) kotlin.math.abs(mA) * mV / 1_000_000.0 else null
    }

    fun toMilliAmps(raw: String): Long? {
        val v = raw.trim().toLongOrNull() ?: return null
        return if (kotlin.math.abs(v) >= 10_000) v / 1000 else v
    }

    fun toMilliVolts(raw: String): Long? {
        val v = raw.trim().toLongOrNull() ?: return null
        return if (v >= 100_000) v / 1000 else v
    }

    fun reading(m: Map<String, String>): Reading =
        Reading(m["current_now"]?.let { toMilliAmps(it) }, m["voltage_now"]?.let { toMilliVolts(it) }, m["status"])

    /** Keeps the last [max] absolute current values. */
    fun push(history: List<Long>, mA: Long, max: Int = 120): List<Long> = (history + kotlin.math.abs(mA)).takeLast(max)

    fun peak(h: List<Long>): Long = h.maxOrNull() ?: 0L

    fun average(h: List<Long>): Long = if (h.isEmpty()) 0L else h.sum() / h.size
}
