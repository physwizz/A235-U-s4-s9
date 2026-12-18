package com.projectzest.files

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Fifth batch of roadmap ideas: 20 game saves, 2 hosts editor / ad blocking, 5 AppOps manager,
 * 44 bind mounts manager, 53 APK tools (split extraction and signature compare; zipalign needs a bundled binary and is not built).
 * Parsers and builders take plain text, so they are covered by plain JVM tests (AppToolsTest).
 */

// ============================================================================ 20: game saves
object GameSaves {
    private val NAME = Regex("""^\d{8}_\d{6}\.tar\.gz$""")

    fun dir(base: String, pkg: String) = "$base/ZestFiles/GameSaves/$pkg"

    fun okPkg(pkg: String) = FreezeGroups.cleanPkgs(listOf(pkg)).isNotEmpty() && !FreezeGroups.isProtected(pkg)

    fun validName(n: String) = NAME.matches(n)

    fun parseSaves(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { validName(it) }.sortedDescending().toList()

    /** "20261207_034412.tar.gz" -> "2026-12-07 03:44:12". */
    fun label(name: String): String {
        if (!validName(name)) return name
        val d = name.substring(0, 8)
        val t = name.substring(9, 15)
        return "${d.substring(0, 4)}-${d.substring(4, 6)}-${d.substring(6, 8)} ${t.substring(0, 2)}:${t.substring(2, 4)}:${t.substring(4, 6)}"
    }

    fun saves(base: String, pkg: String): List<String> =
        parseSaves(Shell.run("ls -1 ${Shell.q(dir(base, pkg))} 2>/dev/null", true).out)

    /** Saves the app's data folder as a new slot. Only the app's own data in /data/data is included. */
    fun save(base: String, pkg: String): String? {
        if (!okPkg(pkg)) return tr("This app cannot be backed up here", "التطبيق ده ما ينفعش ينسخ هنا")
        val d = dir(base, pkg)
        Fs.mkdir(d, true)?.let { return it }
        return Sys.backupAppData(pkg, "$d/${stamp()}.tar.gz")
    }

    fun restore(base: String, pkg: String, name: String): String? {
        if (!okPkg(pkg) || !validName(name)) return tr("Bad app or save name", "اسم التطبيق أو الحفظة غلط")
        return Sys.restoreAppData(pkg, "${dir(base, pkg)}/$name")
    }

    fun delete(base: String, pkg: String, name: String): String? {
        if (!okPkg(pkg) || !validName(name)) return tr("Bad app or save name", "اسم التطبيق أو الحفظة غلط")
        return Shell.run("rm -f ${Shell.q("${dir(base, pkg)}/$name")}", true).errText()
    }
}

// ============================================================================ 2: hosts editor and ad blocking
object HostsTool {
    const val DIR = "/data/adb/zest"
    const val ACTIVE = "$DIR/hosts"
    const val TARGET = "/system/etc/hosts"
    const val BOOT_SCRIPT = "/data/adb/service.d/zest-hosts.sh"
    const val MAX_DOMAINS = 300_000

    private val DOMAIN = Regex("""^(?=.{1,253}$)(?:[a-z0-9_](?:[a-z0-9_-]{0,61}[a-z0-9_])?\.)+[a-z0-9-]{2,63}$""")
    private val IP = Regex("""^(?:\d{1,3}(?:\.\d{1,3}){3}|[0-9a-fA-F:]+:[0-9a-fA-F:]*)$""")
    private val ADBLOCK = Regex("""^\|\|([^/^*|]+)\^.*$""")
    private val SKIP = setOf("localhost", "localhost.localdomain", "local", "broadcasthost", "ip6-localhost", "ip6-loopback", "ip6-localnet", "ip6-mcastprefix", "ip6-allnodes", "ip6-allrouters", "ip6-allhosts")

    fun validDomain(d: String) = DOMAIN.matches(d) && d !in SKIP

    /** Reads a hosts file, a plain domain list or an adblock-style list into a set of domains. */
    fun parseList(text: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (raw in text.lineSequence()) {
            if (out.size >= MAX_DOMAINS) break
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty() || line.startsWith("!")) continue
            val ab = ADBLOCK.matchEntire(line)
            val t = line.split(Regex("\\s+"))
            val names = when {
                ab != null -> listOf(ab.groupValues[1])
                IP.matches(t[0]) -> t.drop(1)
                t.size == 1 -> t
                else -> emptyList()
            }
            for (n in names) { val d = n.lowercase(); if (validDomain(d)) out.add(d) }
        }
        return out
    }

    /** Final hosts text: localhost lines, then every blocked domain (minus the allow list) pointing to 0.0.0.0. */
    fun build(blocked: Collection<String>, allow: Set<String>): String {
        val list = blocked.asSequence().filter { it !in allow }.distinct().sorted().toList()
        return buildString {
            append("127.0.0.1 localhost\n::1 localhost\n")
            append("# Zest Files: ${list.size} blocked domains\n")
            for (d in list) append("0.0.0.0 ").append(d).append('\n')
        }
    }

    fun countBlocked(hosts: String): Int = hosts.lineSequence().count { it.startsWith("0.0.0.0 ") }

    fun listFileName(name: String): String = name.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifEmpty { "list" } + ".txt"

    fun bootScript(): String =
        "#!/system/bin/sh\n# Zest Files hosts: bind the saved hosts file over $TARGET at every boot\n" +
            "while [ \"\$(getprop sys.boot_completed)\" != \"1\" ]; do sleep 2; done\n" +
            "[ -f $ACTIVE ] && mount -o bind $ACTIVE $TARGET\n"

    fun isMounted(): Boolean = Shell.run("grep -c ' $TARGET ' /proc/mounts", true).out.trim().toIntOrNull()?.let { it > 0 } == true

    /** Systemless: /system is never written. The file lives in /data/adb/zest and is bind-mounted over the real hosts file. */
    fun apply(cacheDir: File, hosts: String): String? {
        val tmpHosts = File.createTempFile("hosts", ".txt", cacheDir)
        val tmpScript = File.createTempFile("hostsboot", ".sh", cacheDir)
        return try {
            tmpHosts.writeText(hosts)
            tmpScript.writeText(bootScript())
            val cmd = "mkdir -p $DIR /data/adb/service.d && cp -f ${Shell.q(tmpHosts.path)} $ACTIVE && chmod 644 $ACTIVE && " +
                "(chcon u:object_r:system_file:s0 $ACTIVE 2>/dev/null; true) && (umount $TARGET 2>/dev/null; true) && " +
                "mount -o bind $ACTIVE $TARGET && cp -f ${Shell.q(tmpScript.path)} $BOOT_SCRIPT && chmod 755 $BOOT_SCRIPT"
            Shell.run(cmd, true).errText()
        } catch (e: Exception) {
            e.message ?: "error"
        } finally {
            tmpHosts.delete(); tmpScript.delete()
        }
    }

    fun remove(): String? = Shell.run("(umount $TARGET 2>/dev/null; true) && rm -f $BOOT_SCRIPT $ACTIVE", true).errText()
}

// ============================================================================ 5: AppOps manager
object AppOpsTool {
    /** The operations worth showing: sensitive data, background work and wakelocks. */
    val OPS = listOf(
        "COARSE_LOCATION", "FINE_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_CLIPBOARD", "READ_CONTACTS", "READ_CALL_LOG", "READ_SMS",
        "WAKE_LOCK", "RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND", "START_FOREGROUND", "POST_NOTIFICATION",
        "SYSTEM_ALERT_WINDOW", "GET_USAGE_STATS", "WRITE_SETTINGS", "MANAGE_EXTERNAL_STORAGE", "REQUEST_INSTALL_PACKAGES",
    )
    val MODES = listOf("allow", "ignore", "deny", "foreground", "default")

    private val LINE = Regex("""^(?:OP_)?([A-Z][A-Z0-9_]+):\s*([a-z_]+)""")

    /** "WAKE_LOCK: allow; time=+3d ago" lines -> op -> mode. */
    fun parseGet(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (l in text.lineSequence()) { LINE.find(l.trim())?.let { out[it.groupValues[1]] = it.groupValues[2] } }
        return out
    }

    fun modeOf(m: Map<String, String>, op: String) = m[op] ?: "default"

    fun get(pkg: String): Map<String, String> =
        if (FreezeGroups.cleanPkgs(listOf(pkg)).isEmpty()) emptyMap() else parseGet(Shell.run("appops get ${Shell.q(pkg)}", true).out)

    fun setCommand(pkg: String, op: String, mode: String): String? {
        if (FreezeGroups.cleanPkgs(listOf(pkg)).isEmpty() || FreezeGroups.isProtected(pkg)) return null
        if (op !in OPS || mode !in MODES) return null
        return "appops set --user 0 ${Shell.q(pkg)} $op $mode"
    }

    fun set(pkg: String, op: String, mode: String): String? {
        val c = setCommand(pkg, op, mode) ?: return tr("Not allowed for this app or operation", "مش مسموح للتطبيق أو العملية دي")
        return Shell.run(c, true).errText()
    }

    /** "user,com.app,10123" lines of `dumpsys deviceidle whitelist` -> packages the user exempted from Doze. */
    fun parseWhitelist(text: String): Set<String> =
        text.lineSequence().map { it.trim().split(',') }.filter { it.size >= 2 && it[0] == "user" }.map { it[1] }.toSet()

    fun dozeExempt(): Set<String> = parseWhitelist(Shell.run("dumpsys deviceidle whitelist", true).out)

    fun setDoze(pkg: String, exempt: Boolean): String? {
        if (FreezeGroups.cleanPkgs(listOf(pkg)).isEmpty() || FreezeGroups.isProtected(pkg)) return tr("Not allowed for this app", "مش مسموح للتطبيق ده")
        return Shell.run("cmd deviceidle whitelist ${if (exempt) "+" else "-"}${pkg}", true).errText()
    }
}

// ============================================================================ 44: bind mounts manager
object BindMounts {
    data class Bind(val src: String, val dest: String)

    private val BLOCKED = listOf(
        "/system", "/vendor", "/product", "/odm", "/system_ext", "/apex", "/boot", "/efs", "/persist", "/proc", "/sys", "/dev",
        "/data/system", "/data/adb", "/data/misc", "/data/vendor", "/data/dalvik-cache", "/data/app",
    )
    const val BOOT_SCRIPT = "/data/adb/service.d/zest-bind.sh"

    private fun under(path: String, root: String) = path == root || path.startsWith("$root/")

    /** Returns an error text, or null when the pair is acceptable. */
    fun validate(src: String, dest: String, existing: List<Bind> = emptyList()): String? {
        if (!safePath(src) || !safePath(dest)) return tr("Use plain absolute paths (letters, digits, . _ - + @ /)", "استخدم مسارات مطلقة بسيطة (حروف وأرقام و . _ - + @ /)")
        if (src == dest) return tr("Source and target are the same", "المصدر والوجهة نفس المسار")
        if (BLOCKED.any { under(dest, it) } || BLOCKED.any { under(src, it) && (src.startsWith("/proc") || src.startsWith("/sys") || src.startsWith("/dev")) })
            return tr("That path is protected", "المسار ده محمي")
        if (under(dest, src) || under(src, dest)) return tr("One path is inside the other (that would loop)", "مسار جوه التاني (هيعمل حلقة)")
        if (existing.any { it.dest == dest }) return tr("That target already has a bind mount", "الوجهة دي عليها bind mount بالفعل")
        return null
    }

    fun toLine(b: Bind) = "${b.src}\t${b.dest}"

    fun parse(line: String): Bind? {
        val p = line.split('\t')
        if (p.size != 2) return null
        return Bind(p[0].trim(), p[1].trim()).takeIf { validate(it.src, it.dest) == null }
    }

    /** Mount points from /proc/self/mountinfo (fifth field, octal escapes decoded). */
    fun mountPoints(mountinfo: String): Set<String> =
        mountinfo.lineSequence().mapNotNull { l ->
            val p = l.split(' ')
            if (p.size < 5) null else p[4].replace("\\040", " ").replace("\\011", "\t").replace("\\134", "\\")
        }.toSet()

    fun active(): Set<String> = mountPoints(Shell.run("cat /proc/self/mountinfo", true).out)

    fun mountCommand(b: Bind): String? =
        if (validate(b.src, b.dest) != null) null
        else "[ -e ${Shell.q(b.src)} ] && [ -e ${Shell.q(b.dest)} ] && mount -o bind ${Shell.q(b.src)} ${Shell.q(b.dest)}"

    fun unmountCommand(b: Bind): String? = if (validate(b.src, b.dest) != null) null else "umount ${Shell.q(b.dest)}"

    fun mount(b: Bind): String? {
        val c = mountCommand(b) ?: return tr("Bad path", "مسار غلط")
        val r = Shell.run(c, true)
        return if (r.ok) null else r.err.ifBlank { tr("Cannot mount: check that both paths exist", "مقدرتش أركّب: اتأكد إن المساران موجودين") }.trim()
    }

    fun unmount(b: Bind): String? {
        val c = unmountCommand(b) ?: return tr("Bad path", "مسار غلط")
        return Shell.run(c, true).errText()
    }

    fun bootScript(list: List<Bind>): String =
        "#!/system/bin/sh\n# Zest Files bind mounts, redone at every boot\n" +
            "while [ \"\$(getprop sys.boot_completed)\" != \"1\" ]; do sleep 2; done\n" +
            list.mapNotNull { mountCommand(it) }.joinToString("") { "$it\n" }

    /** Writes (or removes, when the list is empty) the boot script that remounts everything. */
    fun saveBootScript(list: List<Bind>, cacheDir: File): String? {
        if (list.isEmpty()) return Shell.run("rm -f $BOOT_SCRIPT", true).errText()
        val tmp = File.createTempFile("bind", ".sh", cacheDir)
        return try {
            tmp.writeText(bootScript(list))
            Shell.run("mkdir -p /data/adb/service.d && cp -f ${Shell.q(tmp.path)} $BOOT_SCRIPT && chmod 755 $BOOT_SCRIPT", true).errText()
        } catch (e: Exception) {
            e.message ?: "error"
        } finally {
            tmp.delete()
        }
    }
}

// ============================================================================ 53: APK tools
object ApkTools {
    fun parsePmPath(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }.map { it.removePrefix("package:").trim() }
            .filter { it.startsWith("/") && it.endsWith(".apk") && !it.contains("..") }.toList()

    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    fun sha256Hex(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** Same signer only when both have certificates and the sets are equal. */
    fun sameSigner(a: Set<String>, b: Set<String>) = a.isNotEmpty() && a == b

    fun shortHash(h: String) = if (h.length > 16) h.substring(0, 16) else h

    fun outDir(base: String, pkg: String) = "$base/ZestFiles/apk/$pkg"

    fun certsOf(info: android.content.pm.PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else @Suppress("DEPRECATION") info.signatures
        return sigs?.map { sha256Hex(it.toByteArray()) }?.toSet() ?: emptySet()
    }

    private fun flags(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    fun installedCerts(ctx: Context, pkg: String): Set<String> = try {
        certsOf(ctx.packageManager.getPackageInfo(pkg, flags()))
    } catch (e: Exception) {
        emptySet()
    }

    fun archiveCerts(ctx: Context, apk: String): Set<String> = try {
        certsOf(ctx.packageManager.getPackageArchiveInfo(apk, flags()))
    } catch (e: Exception) {
        emptySet()
    }

    fun splits(pkg: String): List<String> =
        if (FreezeGroups.cleanPkgs(listOf(pkg)).isEmpty()) emptyList() else parsePmPath(Shell.run("pm path ${Shell.q(pkg)}", false).out)

    fun zip(files: List<File>, out: OutputStream) {
        ZipOutputStream(out).use { z ->
            for (f in files) {
                z.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Copies every APK of the app (base and splits) to ZestFiles/apk/<pkg> and packs them as <pkg>.apks. Returns the folder or an error. */
    fun extract(base: String, pkg: String, root: Boolean): Pair<String?, String?> {
        val paths = splits(pkg)
        if (paths.isEmpty()) return null to tr("Could not find the APK of $pkg", "مش لاقي APK لـ $pkg")
        val dir = outDir(base, pkg)
        Fs.mkdir(dir, root)?.let { return null to it }
        for (p in paths) {
            val e = Shell.run("cp -f ${Shell.q(p)} ${Shell.q("$dir/${File(p).name}")}", root).errText()
            if (e != null) return null to e
        }
        if (paths.size > 1) {
            runCatching { File(dir, "$pkg.apks").outputStream().use { zip(paths.map { File(dir, File(it).name) }, it) } }
                .onFailure { return dir to (it.message ?: "pack failed") }
        }
        return dir to null
    }
}
