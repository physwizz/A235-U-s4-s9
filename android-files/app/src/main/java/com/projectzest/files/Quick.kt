package com.projectzest.files

import kotlin.math.abs

/**
 * Shell helpers and pure parsers for the "quick tools": reboot menu, system properties, ART / cache,
 * processes, kernel, temperatures, display, security status and crash logs.
 * The parsers take plain text, so they are covered by plain JVM unit tests (QuickToolsTest).
 */
/**
 * The output of `getprop`, kept for a short time. Reading it starts a process and returns a few hundred lines, and several screens
 * (security status, device info, system properties) need it. Properties rarely change while a screen is open; a manual refresh
 * or a successful `setprop` throws the copy away.
 */
object PropCache {
    private const val TTL_MS = 30_000L
    @Volatile private var text = ""
    @Volatile private var at = 0L

    private fun now() = System.nanoTime() / 1_000_000L

    /** The raw `getprop` output. [force] reads it again even when the saved copy is still fresh. */
    fun text(force: Boolean = false): String {
        val saved = text
        if (!force && saved.isNotEmpty() && now() - at < TTL_MS) return saved
        val fresh = Shell.run("getprop", false).out
        if (fresh.isNotBlank()) { text = fresh; at = now() }
        return fresh
    }

    fun map(force: Boolean = false): Map<String, String> = QuickSys.parseGetprop(text(force)).toMap()

    fun invalidate() { at = 0L }
}

object QuickSys {
    private fun q(s: String) = Shell.q(s)

    // ------------------------------------------------------------------ reboot menu
    enum class RebootMode(val cmd: String) {
        REBOOT("reboot"),
        SOFT("setprop ctl.restart zygote || kill \$(pidof zygote zygote64)"),
        SYSTEMUI("kill \$(pidof com.android.systemui)"),
        RECOVERY("reboot recovery"),
        BOOTLOADER("reboot bootloader"),
        DOWNLOAD("reboot download"),
        POWEROFF("reboot -p"),
    }

    /** For the real reboots a killed shell is normal (the phone is going down), so only the soft modes report errors. */
    fun reboot(mode: RebootMode): String? {
        val r = Shell.run(mode.cmd, true)
        return if (mode == RebootMode.SOFT || mode == RebootMode.SYSTEMUI) r.errText() else null
    }

    // ------------------------------------------------------------------ system properties
    private val PROP_LINE = Regex("""\[([^\]]+)\]: \[(.*)\]""")
    private val PROP_KEY = Regex("""[A-Za-z0-9._\-]+""")

    fun parseGetprop(text: String): List<Pair<String, String>> =
        text.lineSequence()
            .mapNotNull { line -> PROP_LINE.matchEntire(line.trim())?.let { it.groupValues[1] to it.groupValues[2] } }
            .sortedBy { it.first }
            .toList()

    /** [force] = read again (the refresh button); the first open of the screen may use the copy from the last 30 s. */
    fun props(force: Boolean = true): List<Pair<String, String>> = parseGetprop(PropCache.text(force))

    /** setprop exits 0 even when the property is read-only, so the value is read back to be sure. */
    fun setProp(key: String, value: String): String? {
        if (!PROP_KEY.matches(key)) return tr("Invalid property name", "اسم الخاصية غلط")
        val r = Shell.run("setprop ${q(key)} ${q(value)}", true)
        PropCache.invalidate()
        r.errText()?.let { return it }
        val now = Shell.run("getprop ${q(key)}", false).out.trim()
        return if (now == value.trim()) null
        else tr("Not changed (read-only property or blocked by SELinux)", "ما اتغيّرتش (خاصية للقراءة بس أو SELinux مانعها)")
    }

    // ------------------------------------------------------------------ ART and caches
    enum class ArtJob(val cmd: String) {
        COMPILE_PROFILE("cmd package compile -m speed-profile -a"),
        COMPILE_SPEED("cmd package compile -m speed -a"),
        RESET("cmd package compile --reset -a"),
        BG_DEXOPT("cmd package bg-dexopt-job"),
        TRIM_CACHES("pm trim-caches 999G"),
    }

    fun runArt(job: ArtJob): ShellResult = Shell.run("${job.cmd} 2>&1", true)

    // ------------------------------------------------------------------ processes
    data class Proc(val pid: Int, val user: String, val rssKb: Long, val name: String)

    fun parsePs(text: String): List<Proc> =
        text.lineSequence().mapNotNull { line ->
            val p = line.trim().split(Regex("\\s+"), limit = 4)
            if (p.size < 4) return@mapNotNull null
            val pid = p[0].toIntOrNull() ?: return@mapNotNull null
            val rss = p[2].toLongOrNull() ?: return@mapNotNull null
            Proc(pid, p[1], rss, p[3])
        }.sortedByDescending { it.rssKb }.toList()

    fun procs(root: Boolean): List<Proc> = parsePs(Shell.run("ps -A -o PID,USER,RSS,NAME 2>/dev/null", root).out)

    fun kill(pid: Int, force: Boolean): String? {
        if (pid <= 1) return tr("Refusing to touch PID $pid", "مش هلمس PID $pid")
        return Shell.run("kill ${if (force) "-9" else "-15"} $pid", true).errText()
    }

    fun renice(pid: Int, niceness: Int): String? {
        if (pid <= 1 || niceness !in -20..19) return tr("Bad PID or value", "PID أو قيمة غلط")
        return Shell.run("renice -n $niceness -p $pid", true).errText()
    }

    // ------------------------------------------------------------------ kernel
    fun dmesg(root: Boolean): String = Shell.run("dmesg 2>&1 | tail -n 1500", root).out
    fun modules(root: Boolean): String = Shell.run("(lsmod 2>/dev/null || cat /proc/modules) 2>&1", root).out
    fun kernelVersion(): String = Shell.run("uname -a", false).out.trim()

    // ------------------------------------------------------------------ temperatures
    data class Temp(val name: String, val celsius: Double)

    /** Zones report milli-degrees, plain degrees, or (battery) tenths of a degree. */
    fun normalizeTemp(name: String, raw: Long): Double = when {
        abs(raw) >= 1000 -> raw / 1000.0
        name == "battery" && abs(raw) >= 100 -> raw / 10.0
        else -> raw.toDouble()
    }

    fun parseThermal(text: String): List<Temp> =
        text.lineSequence().mapNotNull { line ->
            val name = line.substringBefore('|').trim()
            val raw = line.substringAfter('|', "").trim().toLongOrNull() ?: return@mapNotNull null
            if (name.isEmpty()) return@mapNotNull null
            val c = normalizeTemp(name, raw)
            if (c < -40.0 || c > 150.0) null else Temp(name, c)
        }.sortedByDescending { it.celsius }.toList()

    fun thermal(root: Boolean): List<Temp> {
        val script = "for z in /sys/class/thermal/thermal_zone*; do echo \"\$(cat \$z/type 2>/dev/null)|\$(cat \$z/temp 2>/dev/null)\"; done; " +
            "echo \"battery|\$(cat /sys/class/power_supply/battery/temp 2>/dev/null)\""
        return parseThermal(Shell.run(script, root).out)
    }

    // ------------------------------------------------------------------ display
    class DisplayInfo(val physDensity: Int?, val overrideDensity: Int?, val physSize: String?, val overrideSize: String?) {
        val density: Int? get() = overrideDensity ?: physDensity
        val size: String? get() = overrideSize ?: physSize
    }

    private val R_PHYS_D = Regex("""Physical density:\s*(\d+)""")
    private val R_OVR_D = Regex("""Override density:\s*(\d+)""")
    private val R_PHYS_S = Regex("""Physical size:\s*(\d+x\d+)""")
    private val R_OVR_S = Regex("""Override size:\s*(\d+x\d+)""")
    private val SIZE = Regex("""(\d{3,4})x(\d{3,4})""")

    fun parseDisplay(density: String, size: String) = DisplayInfo(
        R_PHYS_D.find(density)?.groupValues?.get(1)?.toIntOrNull(),
        R_OVR_D.find(density)?.groupValues?.get(1)?.toIntOrNull(),
        R_PHYS_S.find(size)?.groupValues?.get(1),
        R_OVR_S.find(size)?.groupValues?.get(1),
    )

    fun display(): DisplayInfo {
        val r = Shell.runAll("wm density 2>&1" to true, "wm size 2>&1" to true)
        return parseDisplay(r[0].out, r[1].out)
    }

    fun validSize(s: String): Boolean {
        val m = SIZE.matchEntire(s.trim()) ?: return false
        return m.groupValues[1].toInt() in 320..4000 && m.groupValues[2].toInt() in 320..4000
    }

    fun setDensity(dpi: Int): String? =
        if (dpi !in 120..800) tr("Density must be between 120 and 800", "الكثافة لازم تبقى بين 120 و 800")
        else Shell.run("wm density $dpi", true).errText()

    fun resetDensity(): String? = Shell.run("wm density reset", true).errText()

    fun setSize(size: String): String? =
        if (!validSize(size)) tr("Use a size like 1080x2340", "اكتب مقاس زي 1080x2340")
        else Shell.run("wm size ${size.trim()}", true).errText()

    fun resetSize(): String? = Shell.run("wm size reset", true).errText()

    /** Used by the "keep this setting?" countdown: puts back what was there before the trial. */
    fun revertDisplay(kind: String, previous: String?): String? = when {
        kind == "density" && previous == null -> resetDensity()
        kind == "density" -> setDensity(previous!!.toIntOrNull() ?: 0)
        previous == null -> resetSize()
        else -> setSize(previous.orEmpty())
    }

    val ANIM_VALUES = listOf("0", "0.5", "1", "1.5", "2")

    fun animScale(): String {
        val v = Shell.run("settings get global window_animation_scale", false).out.trim()
        return if (v.isEmpty() || v == "null") "1.0" else v
    }

    fun setAnimScale(v: String): String? {
        if (v !in ANIM_VALUES) return tr("Unsupported value", "قيمة مش مدعومة")
        val cmd = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .joinToString("; ") { "settings put global $it $v" }
        return Shell.run(cmd, true).errText()
    }

    // ------------------------------------------------------------------ security status (read-only)
    enum class Level { OK, WARN, INFO }
    data class SecRow(val label: String, val value: String, val level: Level)

    fun securityRows(p: Map<String, String>, enforce: String): List<SecRow> {
        val rows = ArrayList<SecRow>()
        fun add(label: String, value: String?, level: (String) -> Level) {
            if (value.isNullOrBlank()) return
            rows.add(SecRow(label, value, level(value)))
        }

        add(tr("Verified boot", "التحقق من الإقلاع"), p["ro.boot.verifiedbootstate"]) { if (it == "green") Level.OK else Level.WARN }

        val locked = p["ro.boot.flash.locked"]
        if (!locked.isNullOrBlank()) {
            val isLocked = locked == "1"
            rows.add(SecRow(tr("Bootloader", "البوتلودر"), if (isLocked) tr("locked", "مقفول") else tr("unlocked", "مفتوح"), if (isLocked) Level.OK else Level.WARN))
        } else {
            add(tr("Bootloader", "البوتلودر"), p["ro.boot.vbmeta.device_state"]) { if (it == "locked") Level.OK else Level.WARN }
        }

        add("dm-verity", p["ro.boot.veritymode"]) { if (it == "enforcing") Level.OK else Level.WARN }
        if (enforce.isNotBlank()) {
            rows.add(SecRow("SELinux", enforce, if (enforce.equals("Enforcing", true)) Level.OK else Level.WARN))
        }
        add(tr("A/B slot", "سلوت A/B"), p["ro.boot.slot_suffix"]) { Level.INFO }
        add(tr("Build type", "نوع البيلد"), p["ro.build.type"]) { if (it == "user") Level.OK else Level.WARN }
        add(tr("Build keys", "مفاتيح البيلد"), p["ro.build.tags"]) { if (it == "release-keys") Level.OK else Level.WARN }
        add("ro.debuggable", p["ro.debuggable"]) { if (it == "0") Level.OK else Level.WARN }
        add("ro.secure", p["ro.secure"]) { if (it == "1") Level.OK else Level.WARN }
        add("Knox warranty bit", p["ro.boot.warranty_bit"] ?: p["ro.warranty_bit"]) { if (it == "0") Level.OK else Level.WARN }
        add(tr("Encryption", "التشفير"), p["ro.crypto.state"]) { if (it == "encrypted") Level.OK else Level.WARN }
        add(tr("Encryption type", "نوع التشفير"), p["ro.crypto.type"]) { Level.INFO }
        add(tr("Security patch", "تحديث الأمان"), p["ro.build.version.security_patch"]) { Level.INFO }
        add(tr("Bootloader version", "إصدار البوتلودر"), p["ro.boot.bootloader"]) { Level.INFO }
        return rows
    }

    /** The two reads do not depend on each other, so they run at the same time. */
    fun security(): List<SecRow> {
        val (props, enforce) = Shell.both({ PropCache.map() }, { Shell.run("getenforce", false).out.trim() })
        return securityRows(props, enforce)
    }

    // ------------------------------------------------------------------ crash logs
    data class CrashFile(val path: String, val kind: String, val size: Long, val modifiedMs: Long)

    private val CRASH_DIRS = listOf("/data/anr", "/data/tombstones", "/data/system/dropbox")
    private val DROPBOX_KEEP = Regex("(crash|anr|wtf)", RegexOption.IGNORE_CASE)

    private fun inCrashDirs(path: String) = !path.contains("..") && CRASH_DIRS.any { path.startsWith("$it/") }

    fun kindOf(path: String): String = when {
        path.startsWith("/data/anr/") -> "ANR"
        path.startsWith("/data/tombstones/") -> "Tombstone"
        else -> "Dropbox"
    }

    /** One line per file: "mtime-seconds|size|path". Anything outside the three crash folders is ignored. */
    fun parseCrashList(text: String): List<CrashFile> =
        text.lineSequence().mapNotNull { line ->
            val p = line.trim().split('|', limit = 3)
            if (p.size < 3) return@mapNotNull null
            val t = p[0].toLongOrNull() ?: return@mapNotNull null
            val s = p[1].toLongOrNull() ?: return@mapNotNull null
            val path = p[2]
            if (!inCrashDirs(path)) return@mapNotNull null
            if (path.startsWith("/data/system/dropbox/") && !DROPBOX_KEEP.containsMatchIn(path.substringAfterLast('/'))) return@mapNotNull null
            CrashFile(path, kindOf(path), s, t * 1000)
        }.sortedByDescending { it.modifiedMs }.take(200).toList()

    fun crashFiles(): List<CrashFile> {
        val script = "for f in /data/anr/* /data/tombstones/* /data/system/dropbox/*; do [ -f \"\$f\" ] && stat -c '%Y|%s|%n' \"\$f\"; done 2>/dev/null"
        return parseCrashList(Shell.run(script, true).out)
    }

    fun readCrash(path: String): String {
        if (!inCrashDirs(path)) return "?"
        if (path.endsWith(".pb")) {
            return tr("Binary (protobuf) tombstone. Open the matching text file next to it.", "تومبستون بصيغة بروتوبف (ثنائي). افتح ملف النص اللي جنبه.")
        }
        val cmd = if (path.endsWith(".gz")) "zcat ${q(path)} 2>&1 | head -c 300000" else "head -c 300000 ${q(path)} 2>&1"
        return Shell.run(cmd, true).out
    }

    private val CRASH_KEYS = Regex("""^(Process:|Subject:|Package:|Build fingerprint|pid:|signal \d+|Abort message:|Cmdline:|Reason:|backtrace:)|ANR in |Exception|Caused by:""")

    /** The handful of lines that say what crashed and why. */
    fun summarizeCrash(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && CRASH_KEYS.containsMatchIn(it) }
            .map { if (it.length > 160) it.take(160) + "…" else it }
            .distinct()
            .take(14)
            .toList()
}

/**
 * Looks at a terminal command before it runs and names the danger, if there is one.
 * It is a safety net for typos and copy-paste, not a sandbox: the user can always run the command anyway.
 */
object CommandGuard {
    data class Risk(val code: String, val en: String, val ar: String)

    private val CRITICAL = setOf(
        "/", "/*", "/data", "/data/*", "/data/data", "/data/data/*", "/data/system", "/data/adb", "/data/media", "/data/media/0",
        "/system", "/system/*", "/vendor", "/vendor/*", "/product", "/system_ext", "/odm", "/boot", "/efs", "/persist",
        "/sdcard", "/sdcard/*", "/storage", "/storage/emulated", "/storage/emulated/0", "/storage/emulated/0/*",
    )
    private val FORMAT_CMDS = setOf("mke2fs", "make_f2fs", "newfs_msdos", "fdisk", "parted", "sgdisk", "gdisk", "wipefs", "blkdiscard", "mkfs")
    private val POWER_CMDS = setOf("reboot", "poweroff", "shutdown", "halt")
    private val PERM_CMDS = setOf("chmod", "chown", "chgrp")

    private val SPLIT = Regex("""\s*(?:;|&&|\|\||\||\n)\s*""")
    private val TOKEN = Regex("""("[^"]*"|'[^']*'|\S+)""")
    private val SU = Regex("""su\s+(?:-c\s+)?(.+)""")
    private val FORK = Regex(""":\(\)\s*\{.*\|.*&.*\}""")
    private val DD_TARGET = Regex("""^of=/dev/(block|by-name|sd[a-z]|mmcblk|nvme|loop)""")
    private val REMOUNT_RW = Regex("""\bremount\b.*\brw\b""")
    private val WRITE_SYSTEM = Regex("""(?<![0-9&])>>?\s*/(system|vendor|product|odm|system_ext|efs|persist|boot)(/|\s|$)""")
    private val WRITE_BLOCK = Regex("""(?<![0-9&])>>?\s*/dev/block""")

    internal fun norm(arg: String): String {
        var s = arg.trim().trim('"', '\'').replace(Regex("/+"), "/")
        if (s.endsWith("/.")) s = s.dropLast(1)
        if (s.length > 1) s = s.trimEnd('/')
        return s
    }

    private fun hasRecursive(flags: List<String>) = flags.any { f ->
        if (f.startsWith("--")) f.contains("recursive") else f.drop(1).any { it == 'r' || it == 'R' }
    }

    fun assess(command: String): Risk? {
        val raw = command.trim()
        if (raw.isEmpty()) return null
        if (FORK.containsMatchIn(raw)) {
            return Risk("fork-bomb", "This looks like a fork bomb. It freezes the phone until it is restarted.", "ده شكله fork bomb. بيجمّد الموبايل لحد ما يتعمله ريستارت.")
        }
        for (seg in raw.split(SPLIT)) {
            val r = assessSegment(seg.trim())
            if (r != null) return r
        }
        return null
    }

    private fun assessSegment(segment: String): Risk? {
        var cmd = segment.removePrefix("sudo ").trim()
        SU.matchEntire(cmd)?.let { cmd = it.groupValues[1].trim().trim('"', '\'') }
        val tokens = TOKEN.findAll(cmd).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        val name = tokens[0].substringAfterLast('/')
        val args = tokens.drop(1)
        val flags = args.filter { it.startsWith("-") }
        val targets = args.filter { !it.startsWith("-") }.map { norm(it) }

        if (name == "rm" && hasRecursive(flags) && targets.any { it in CRITICAL }) {
            return Risk("rm-critical",
                "This deletes a system or storage root folder. The phone may stop booting, or all your files may be lost.",
                "الأمر ده بيمسح مجلد أساسي في النظام أو التخزين. ممكن الموبايل ما يشتغلش تاني، أو كل ملفاتك تضيع.")
        }
        if (name == "mv" && targets.size >= 2 && targets.dropLast(1).any { it in CRITICAL }) {
            return Risk("mv-critical",
                "This moves or renames a system or storage root folder and can stop the phone from booting.",
                "الأمر ده بينقل أو بيغيّر اسم مجلد أساسي وممكن يوقّف الإقلاع.")
        }
        if (name in PERM_CMDS && hasRecursive(flags) && targets.any { it in CRITICAL }) {
            return Risk("perm-recursive",
                "Changing permissions or owner recursively on a system or storage root can break apps and booting.",
                "تغيير الصلاحيات أو المالك بشكل متكرر على مجلد أساسي ممكن يبوّظ التطبيقات والإقلاع.")
        }
        if (name == "dd" && args.any { DD_TARGET.containsMatchIn(it) }) {
            return Risk("dd-block",
                "dd is writing straight to a disk or partition. A wrong target can brick the phone.",
                "dd بيكتب مباشرة على قسم أو قرص. هدف غلط ممكن يعمل بريك للموبايل.")
        }
        if (name in FORMAT_CMDS || name.startsWith("mkfs")) {
            return Risk("format",
                "This formats or repartitions a disk and erases its data.",
                "الأمر ده بيفرمت أو بيعيد تقسيم قرص وبيمسح بياناته.")
        }
        if (name == "setenforce") {
            val a = args.firstOrNull()
            if (a != null && a.lowercase() in setOf("0", "permissive")) {
                return Risk("selinux-permissive",
                    "This switches SELinux to permissive until the next reboot and weakens security.",
                    "الأمر ده بيحوّل SELinux لوضع permissive لحد الريستارت وبيضعّف الأمان.")
            }
        }
        if (name == "mount" && REMOUNT_RW.containsMatchIn(cmd)) {
            return Risk("remount-rw",
                "This makes a partition writable. A wrong edit there can stop the phone from booting.",
                "الأمر ده بيخلّي القسم قابل للكتابة. أي تعديل غلط فيه ممكن يوقّف الإقلاع.")
        }
        if (WRITE_BLOCK.containsMatchIn(cmd)) {
            return Risk("redirect-block",
                "Redirecting output into a block device overwrites a partition.",
                "تحويل المخرجات لقسم بيكتب فوقه وبيبوّظه.")
        }
        if (WRITE_SYSTEM.containsMatchIn(cmd)) {
            return Risk("overwrite-system",
                "This overwrites a file in a system partition. Keep a backup first.",
                "الأمر ده بيكتب فوق ملف في قسم نظام. خُد نسخة احتياطية الأول.")
        }
        if (name in POWER_CMDS) {
            return Risk("reboot",
                "This restarts or powers off the phone right away.",
                "الأمر ده بيعيد تشغيل الموبايل أو بيقفله فورًا.")
        }
        return null
    }
}
