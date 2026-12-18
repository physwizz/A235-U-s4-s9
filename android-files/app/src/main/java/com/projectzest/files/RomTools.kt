package com.projectzest.files

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Third batch of roadmap ideas (the quickest of the remaining ones):
 * 24 system integrity check, 34 ROM security auditor, 50 flashable zip builder, 22 Magisk module maker,
 * 42 top storage writers.
 * Parsers and builders take plain text or streams, so they are covered by plain JVM tests (RomToolsTest).
 * Shell scripts below use the marker character `§` for a dollar sign, so Kotlin does not try to expand it.
 */

internal fun sh(script: String) = script.replace('§', '$')

/** Path text that is safe to put inside a shell script and a text list. */
internal val SAFE_PATH = Regex("""^/[A-Za-z0-9_./+@-]+$""")

internal fun safePath(p: String) = SAFE_PATH.matches(p) && !p.contains("..") && !p.contains("//") && !p.endsWith("/")

// ============================================================================ 24: system integrity check
object SysHash {
    /** Files that rarely change on a healthy ROM. Paths that do not exist on the phone are skipped. */
    val DEFAULT_FILES = listOf(
        "/system/build.prop", "/vendor/build.prop", "/product/etc/build.prop", "/odm/etc/build.prop",
        "/system/etc/hosts", "/system/etc/init/hw/init.rc", "/system/etc/permissions/platform.xml",
        "/system/etc/selinux/plat_sepolicy.cil", "/vendor/etc/selinux/precompiled_sepolicy",
        "/system/bin/sh", "/system/bin/app_process64", "/system/bin/app_process32",
    )

    const val MAX_EXTRA = 100

    data class Diff(val changed: List<String>, val added: List<String>, val missing: List<String>, val same: Int) {
        val clean: Boolean get() = changed.isEmpty() && added.isEmpty() && missing.isEmpty()
    }

    fun validPath(p: String) = safePath(p.trim())

    /** Default list plus the user's own paths, without duplicates or unsafe paths. */
    fun allPaths(extra: List<String>): List<String> =
        (DEFAULT_FILES + extra.map { it.trim() }.filter { validPath(it) }.take(MAX_EXTRA)).distinct()

    fun script(paths: List<String>): String {
        val safe = paths.filter { validPath(it) }
        if (safe.isEmpty()) return "true"
        return sh("for f in ${safe.joinToString(" ") { Shell.q(it) }}; do [ -f \"§f\" ] && sha256sum \"§f\" 2>/dev/null; done; true")
    }

    private val LINE = Regex("""^([0-9a-fA-F]{64})\s+\*?(/.+)$""")

    /** Reads "hash  path" lines (the sha256sum output format). */
    fun parseSums(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in text.lineSequence()) {
            val m = LINE.matchEntire(line.trim()) ?: continue
            out[m.groupValues[2]] = m.groupValues[1].lowercase()
        }
        return out
    }

    fun serialize(sums: Map<String, String>): String =
        sums.toSortedMap().entries.joinToString("\n") { "${it.value}  ${it.key}" }

    fun compare(baseline: Map<String, String>, now: Map<String, String>): Diff {
        val changed = ArrayList<String>()
        val missing = ArrayList<String>()
        var same = 0
        for ((path, hash) in baseline) {
            val h = now[path]
            when {
                h == null -> missing.add(path)
                h != hash -> changed.add(path)
                else -> same++
            }
        }
        val added = now.keys.filter { it !in baseline }
        return Diff(changed.sorted(), added.sorted(), missing.sorted(), same)
    }

    fun check(paths: List<String>, root: Boolean): Map<String, String> = parseSums(Shell.run(script(paths), root).out)

    fun report(d: Diff): String = buildString {
        appendLine(if (d.clean) "OK: nothing changed (${d.same} files)" else "CHANGED")
        d.changed.forEach { appendLine("changed  $it") }
        d.added.forEach { appendLine("new      $it") }
        d.missing.forEach { appendLine("missing  $it") }
        if (!d.clean) appendLine("unchanged: ${d.same}")
    }.trimEnd()
}

// ============================================================================ 34: ROM security auditor
object RomAudit {
    enum class Level { HIGH, WARN, INFO }

    data class Finding(val level: Level, val kind: String, val detail: String)

    private val ROOTS = listOf("/system", "/vendor", "/product", "/system_ext", "/odm")

    /** setuid files that normal Android builds ship; shown as info, not as a problem. */
    private val SUID_KNOWN = setOf("run-as", "ping", "ping6")

    const val PER_KIND_LIMIT = 200

    /** One tagged line per finding: "SUID|path", "SGID|path", "WWFILE|path", "WWDIR|path", "PROP|key|value", "SELINUX|mode". */
    val SCRIPT: String = sh(
        "for r in ${ROOTS.joinToString(" ")}; do [ -d §r ] || continue; " +
            "find §r -xdev -type f -perm -4000 2>/dev/null | head -n $PER_KIND_LIMIT | while read -r f; do echo \"SUID|§f\"; done; " +
            "find §r -xdev -type f -perm -2000 2>/dev/null | head -n $PER_KIND_LIMIT | while read -r f; do echo \"SGID|§f\"; done; " +
            "find §r -xdev -type f -perm -0002 2>/dev/null | head -n $PER_KIND_LIMIT | while read -r f; do echo \"WWFILE|§f\"; done; " +
            "find §r -xdev -type d -perm -0002 ! -perm -1000 2>/dev/null | head -n $PER_KIND_LIMIT | while read -r f; do echo \"WWDIR|§f\"; done; " +
            "done; " +
            "for k in ro.debuggable ro.secure ro.adb.secure ro.build.tags ro.boot.verifiedbootstate ro.boot.flash.locked; do echo \"PROP|§k|§(getprop §k)\"; done; " +
            "echo \"SELINUX|§(getenforce 2>/dev/null)\"; true",
    )

    private fun levelOrder(l: Level) = when (l) { Level.HIGH -> 0; Level.WARN -> 1; Level.INFO -> 2 }

    fun parse(text: String): List<Finding> {
        val out = ArrayList<Finding>()
        val props = HashMap<String, String>()
        for (raw in text.lineSequence()) {
            val p = raw.trim().split('|', limit = 3)
            if (p.size < 2) continue
            when (p[0]) {
                "SUID" -> {
                    val name = p[1].substringAfterLast('/')
                    out.add(Finding(if (name in SUID_KNOWN) Level.INFO else Level.HIGH, "SUID", p[1]))
                }
                "SGID" -> out.add(Finding(Level.WARN, "SGID", p[1]))
                "WWFILE" -> out.add(Finding(Level.HIGH, "WORLD-WRITABLE", p[1]))
                "WWDIR" -> out.add(Finding(Level.WARN, "WORLD-WRITABLE DIR", p[1]))
                "PROP" -> if (p.size == 3) props[p[1]] = p[2].trim()
                "SELINUX" -> if (p[1].equals("Permissive", true)) {
                    out.add(Finding(Level.HIGH, "SELINUX", tr("SELinux is permissive", "SELinux في وضع permissive")))
                }
            }
        }
        if (props["ro.debuggable"] == "1") out.add(Finding(Level.HIGH, "PROP", tr("ro.debuggable=1 (debug build)", "ro.debuggable=1 (نسخة debug)")))
        if (props["ro.secure"] == "0") out.add(Finding(Level.HIGH, "PROP", tr("ro.secure=0 (adb runs as root)", "ro.secure=0 (adb بيشتغل كروت)")))
        if (props["ro.adb.secure"] == "0") out.add(Finding(Level.WARN, "PROP", tr("ro.adb.secure=0 (adb needs no authorisation)", "ro.adb.secure=0 (adb من غير تصريح)")))
        if (props["ro.build.tags"]?.contains("test-keys") == true) out.add(Finding(Level.WARN, "PROP", tr("Signed with test-keys", "موقّع بمفاتيح test-keys")))
        if (props["ro.boot.verifiedbootstate"] == "orange") out.add(Finding(Level.WARN, "BOOT", tr("Bootloader is unlocked (verified boot: orange)", "البوتلودر مفتوح (verified boot: orange)")))
        else if (props["ro.boot.flash.locked"] == "0") out.add(Finding(Level.WARN, "BOOT", tr("Bootloader is unlocked", "البوتلودر مفتوح")))
        return out.distinct().sortedWith(compareBy<Finding> { levelOrder(it.level) }.thenBy { it.kind }.thenBy { it.detail })
    }

    fun scan(root: Boolean): List<Finding> = parse(Shell.run(SCRIPT, root).out)

    fun counts(f: List<Finding>): Triple<Int, Int, Int> =
        Triple(f.count { it.level == Level.HIGH }, f.count { it.level == Level.WARN }, f.count { it.level == Level.INFO })

    fun report(f: List<Finding>): String {
        val (h, w, i) = counts(f)
        return buildString {
            appendLine("ROM security audit: $h high, $w warnings, $i info")
            f.forEach { appendLine("[${it.level}] ${it.kind}: ${it.detail}") }
        }.trimEnd()
    }
}

// ============================================================================ 50 + 22: flashable zip and Magisk module
object ZipBuild {
    enum class Kind { RECOVERY, MAGISK }

    data class Meta(val id: String, val name: String, val version: String, val versionCode: Int, val author: String, val description: String)

    /** src = file read now (any readable path), dest = where it lands on the phone. */
    data class Entry(val src: String, val dest: String)

    private val ID = Regex("""^[A-Za-z][A-Za-z0-9._-]{2,39}$""")
    private val MAGISK_ROOTS = listOf("/system", "/vendor", "/product", "/system_ext")
    private val RECOVERY_ROOTS = MAGISK_ROOTS + "/odm"
    const val MAX_FILES = 200

    /** Lines: "dest" (read from the same path) or "src -> dest". Blank lines and # comments are skipped. */
    fun parseEntries(text: String): List<Entry> = text.lineSequence().map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { l ->
            if (l.contains("->")) Entry(l.substringBefore("->").trim(), l.substringAfter("->").trim())
            else Entry(l, l)
        }.toList()

    /** Name and version end up inside a shell script, so quotes, dollar signs, backticks and backslashes are refused. */
    private val SHELL_CHARS = setOf('"', '$', '`', '\\', '\'')

    private fun oneLine(s: String, max: Int) =
        s.isNotBlank() && s.length <= max && s.none { it == '\n' || it == '\r' || it in SHELL_CHARS }

    fun validate(kind: Kind, meta: Meta, entries: List<Entry>): List<String> {
        val p = ArrayList<String>()
        if (!ID.matches(meta.id)) p.add(tr("ID: letters, digits, . _ - (3 to 40 characters, starts with a letter)", "المعرّف: حروف وأرقام و . _ - (من 3 لـ 40 حرف ويبدأ بحرف)"))
        if (!oneLine(meta.name, 60)) p.add(tr("Name is empty or too long", "الاسم فاضي أو طويل"))
        if (!oneLine(meta.version, 30)) p.add(tr("Version is empty or too long", "الإصدار فاضي أو طويل"))
        if (meta.versionCode < 1) p.add(tr("Version code must be 1 or more", "رقم الإصدار لازم يكون 1 أو أكتر"))
        if (meta.author.length > 40 || meta.author.any { it == '\n' || it == '\r' }) p.add(tr("Author is too long", "اسم المطوّر طويل"))
        if (meta.description.length > 200 || meta.description.any { it == '\n' || it == '\r' }) p.add(tr("Description: one line, 200 characters at most", "الوصف: سطر واحد و200 حرف بالكتير"))
        if (entries.isEmpty()) p.add(tr("Add at least one file", "ضيف ملف واحد على الأقل"))
        if (entries.size > MAX_FILES) p.add(tr("At most $MAX_FILES files", "$MAX_FILES ملف بالكتير"))
        val roots = if (kind == Kind.MAGISK) MAGISK_ROOTS else RECOVERY_ROOTS
        val seen = HashSet<String>()
        for (e in entries) {
            when {
                !safePath(e.src) -> p.add(tr("Bad source path: ${e.src}", "مسار المصدر غلط: ${e.src}"))
                !safePath(e.dest) -> p.add(tr("Bad target path: ${e.dest}", "مسار الوجهة غلط: ${e.dest}"))
                roots.none { e.dest.startsWith("$it/") } ->
                    p.add(tr("Target must be inside ${roots.joinToString(", ")}: ${e.dest}", "الوجهة لازم تكون جوه ${roots.joinToString("، ")}: ${e.dest}"))
                !seen.add(e.dest) -> p.add(tr("Target listed twice: ${e.dest}", "الوجهة متكررة: ${e.dest}"))
            }
        }
        return p
    }

    /** Where a target lands inside the zip. */
    fun zipPath(kind: Kind, dest: String): String = when (kind) {
        Kind.RECOVERY -> "files$dest"
        Kind.MAGISK -> if (dest.startsWith("/system/")) dest.removePrefix("/") else "system$dest"
    }

    fun modeFor(dest: String) = if (dest.contains("/bin/") || dest.contains("/xbin/")) "755" else "644"

    fun moduleProp(m: Meta): String =
        "id=${m.id}\nname=${m.name}\nversion=${m.version}\nversionCode=${m.versionCode}\nauthor=${m.author.ifBlank { "Zile" }}\ndescription=${m.description}\n"

    /** One line per file: "mode target". Read by the update-binary script. */
    fun fileList(entries: List<Entry>): String = entries.joinToString("") { "${modeFor(it.dest)} ${it.dest}\n" }

    fun recoveryScript(m: Meta): String = sh(
        """
        |#!/sbin/sh
        |# Made by Zile - copies the files under files/ to their place on the phone.
        |OUTFD=§2
        |ZIPFILE=§3
        |ui_print() { echo "ui_print §1" > /proc/self/fd/§OUTFD; echo "ui_print" > /proc/self/fd/§OUTFD; }
        |TMP=/tmp/zest_files
        |rm -rf §TMP; mkdir -p §TMP
        |ui_print "${m.name} ${m.version}"
        |unzip -o "§ZIPFILE" 'files/*' 'zest-files.list' -d §TMP >&2 || { ui_print "Unzip failed"; exit 1; }
        |for m in /system /vendor /product /system_ext /odm; do mount §m 2>/dev/null; mount -o rw,remount §m 2>/dev/null; done
        |FAILED=0
        |while read -r mode dest; do
        |  [ -n "§dest" ] || continue
        |  src="§TMP/files§dest"
        |  [ -f "§src" ] || { ui_print "Missing in zip: §dest"; FAILED=1; continue; }
        |  mkdir -p "§(dirname "§dest")"
        |  cp -f "§src" "§dest" || { ui_print "Failed: §dest"; FAILED=1; continue; }
        |  chmod §mode "§dest"
        |  restorecon "§dest" 2>/dev/null
        |  ui_print "Installed §dest"
        |done < §TMP/zest-files.list
        |rm -rf §TMP
        |[ §FAILED = 0 ] || { ui_print "Some files failed"; exit 1; }
        |ui_print "Done"
        |exit 0
        |""".trimMargin(),
    )

    /** Magisk installs modules itself; from recovery this stub only explains what to do. */
    fun magiskStub(): String = sh(
        """
        |#!/sbin/sh
        |# Made by Zile. Install this zip from the Magisk app (Modules > Install from storage).
        |echo "ui_print Install this module from the Magisk app" > /proc/self/fd/§2
        |echo "ui_print" > /proc/self/fd/§2
        |exit 1
        |""".trimMargin(),
    )

    fun fileName(kind: Kind, m: Meta): String {
        val v = m.version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return (if (kind == Kind.MAGISK) "${m.id}-$v-module.zip" else "${m.id}-$v-flash.zip")
    }

    private fun put(z: ZipOutputStream, name: String, data: ByteArray) {
        z.putNextEntry(ZipEntry(name))
        z.write(data)
        z.closeEntry()
    }

    /**
     * Writes the zip. [open] returns a stream for a source path (null = cannot read it).
     * Returns the list of problems; when it is not empty the caller should delete the output file.
     */
    fun build(kind: Kind, meta: Meta, entries: List<Entry>, open: (String) -> InputStream?, out: OutputStream): List<String> {
        val problems = validate(kind, meta, entries)
        if (problems.isNotEmpty()) return problems
        val errors = ArrayList<String>()
        ZipOutputStream(out).use { z ->
            put(z, "META-INF/com/google/android/update-binary", (if (kind == Kind.MAGISK) magiskStub() else recoveryScript(meta)).toByteArray())
            put(z, "META-INF/com/google/android/updater-script", (if (kind == Kind.MAGISK) "#MAGISK\n" else "# Zest Files: update-binary does the work\n").toByteArray())
            if (kind == Kind.MAGISK) put(z, "module.prop", moduleProp(meta).toByteArray())
            else put(z, "zest-files.list", fileList(entries).toByteArray())
            for (e in entries) {
                val input = open(e.src)
                if (input == null) { errors.add(tr("Cannot read ${e.src}", "مقدرتش أقرا ${e.src}")); continue }
                input.use {
                    z.putNextEntry(ZipEntry(zipPath(kind, e.dest)))
                    it.copyTo(z)
                    z.closeEntry()
                }
            }
        }
        return errors
    }
}

// ============================================================================ 42: top storage writers
object WriteStats {
    /** One line per process: "name|write_bytes" (needs root to see other apps' processes). */
    val SCRIPT: String = sh(
        "for d in /proc/[0-9]*; do w=§(grep -m1 '^write_bytes' \"§d/io\" 2>/dev/null | cut -d' ' -f2); [ -n \"§w\" ] || continue; " +
            "n=§(tr '\\0' ' ' < \"§d/cmdline\" 2>/dev/null | cut -d' ' -f1); [ -n \"§n\" ] || continue; echo \"§n|§w\"; done",
    )

    /** "com.app:service" -> "com.app", "/system/bin/logd" -> "logd". */
    fun baseName(cmd: String): String {
        val c = cmd.trim().substringBefore(':')
        return if (c.startsWith("/")) c.substringAfterLast('/') else c
    }

    /** Total written bytes per app / process name. */
    fun parse(text: String): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (line in text.lineSequence()) {
            val i = line.lastIndexOf('|')
            if (i <= 0) continue
            val name = baseName(line.substring(0, i))
            val bytes = line.substring(i + 1).trim().toLongOrNull() ?: continue
            if (name.isEmpty() || bytes < 0) continue
            out[name] = (out[name] ?: 0L) + bytes
        }
        return out
    }

    /** Bytes written between two samples. A new or restarted process counts from zero. */
    fun delta(before: Map<String, Long>, after: Map<String, Long>): Map<String, Long> {
        val out = HashMap<String, Long>()
        for ((name, now) in after) {
            val old = before[name] ?: 0L
            val d = if (now >= old) now - old else now
            if (d > 0) out[name] = d
        }
        return out
    }

    fun top(m: Map<String, Long>, n: Int = 50): List<Pair<String, Long>> =
        m.entries.filter { it.value > 0 }.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key }).take(n).map { it.key to it.value }

    /** Bytes per day if the app keeps writing at the same speed. */
    fun perDay(bytes: Long, seconds: Int): Long = if (seconds <= 0) 0 else bytes * 86_400L / seconds

    fun sample(): Map<String, Long> = parse(Shell.run(SCRIPT, true).out)
}
