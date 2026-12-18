package com.projectzest.files

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.text.DecimalFormat
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Eleventh batch (the "17 ideas" list): rename warning, live file tail, copy as commands, privacy page,
 * game mode, data usage per app, wake-lock finder, private DNS, per-app firewall, hidden settings editor,
 * low-space alert, config migration with QR, USB / SD manager, adaptive grid.
 * Parsers and builders take plain text so SystemToolsTest covers them on a normal JVM.
 */

// ============================================================================ rename: extension warning
object RenameGuard {
    /** Lower-case extension without the dot. A leading dot (".bashrc") or a trailing dot is not an extension. */
    fun ext(name: String): String {
        val d = name.lastIndexOf('.')
        return if (d <= 0 || d == name.length - 1) "" else name.substring(d + 1).lowercase()
    }

    fun changed(old: String, new: String, isDir: Boolean): Boolean = !isDir && ext(old) != ext(new)

    fun warning(old: String, new: String): String {
        val a = ext(old).ifEmpty { tr("none", "مفيش") }
        val b = ext(new).ifEmpty { tr("none", "مفيش") }
        return tr(
            "The extension changes from \"$a\" to \"$b\". The file may stop opening in its app. Rename anyway?",
            "الامتداد هيتغيّر من \"$a\" إلى \"$b\". ممكن الملف يبطّل يفتح في تطبيقه. تكمّل؟",
        )
    }
}

// ============================================================================ copy a file as commands
object FileCmds {
    data class Cmd(val label: String, val text: String)

    /** Backslash-escaped path for pasting into a shell line. A newline cannot be escaped that way, so quotes are used. */
    fun backslash(path: String): String {
        if (path.contains('\n')) return Shell.q(path)
        val sb = StringBuilder()
        for (c in path) {
            if (!(c.isLetterOrDigit() || c in "/._-+@%:,=")) sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

    fun commands(path: String, isDir: Boolean): List<Cmd> {
        val q = Shell.q(path)
        val name = path.trimEnd('/').substringAfterLast('/').ifEmpty { "file" }
        val out = ArrayList<Cmd>()
        out.add(Cmd("adb pull", "adb pull $q ."))
        out.add(Cmd("adb push", "adb push ${Shell.q(name)} $q"))
        out.add(Cmd(if (isDir) "cp -a" else "cp", (if (isDir) "cp -a " else "cp ") + q + " ."))
        out.add(Cmd(tr("Escaped path", "المسار بالـ escape"), backslash(path)))
        out.add(Cmd(tr("Quoted path", "المسار بين علامات تنصيص"), q))
        out.add(Cmd("ls -l", "ls -l $q"))
        if (!isDir) out.add(Cmd("cat", "cat $q"))
        return out
    }
}

// ============================================================================ live file tail
object LogTail {
    enum class Level { ERROR, WARN, INFO, OTHER }

    private val ERR_WORD = Regex("""(?i)\b(error|fatal|fail|failed|failure|exception|panic|critical|denied)\b""")
    private val WARN_WORD = Regex("""(?i)\b(warn|warning|deprecated|timeout)\b""")
    private val LOGCAT = Regex("""(?:^|\s)([EWIDVF])/[\w.$-]+""")
    private val THREADTIME = Regex("""^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+\d+\s+\d+\s+([EWIDVF])\s""")

    fun levelOf(line: String): Level {
        val c = THREADTIME.find(line)?.groupValues?.get(1)?.single() ?: LOGCAT.find(line)?.groupValues?.get(1)?.single()
        if (c != null) return when (c) { 'E', 'F' -> Level.ERROR; 'W' -> Level.WARN; 'I' -> Level.INFO; else -> Level.OTHER }
        return when {
            ERR_WORD.containsMatchIn(line) -> Level.ERROR
            WARN_WORD.containsMatchIn(line) -> Level.WARN
            else -> Level.OTHER
        }
    }

    /** [level] null = everything. [query] is a case-insensitive substring. */
    fun filter(lines: List<String>, level: Level?, query: String): List<String> {
        val q = query.trim()
        return lines.filter { (level == null || levelOf(it) == level) && (q.isEmpty() || it.contains(q, ignoreCase = true)) }
    }

    /** Adds [chunk] to [old]. The text after the last newline is kept in [partial] until its line is finished. Keeps the newest [max] lines. */
    fun merge(old: List<String>, partial: String, chunk: String, max: Int): Pair<List<String>, String> {
        val all = (partial + chunk).replace("\r\n", "\n")
        val parts = all.split('\n')
        val done = parts.dropLast(1)
        val rest = parts.last()
        val joined = old + done
        return (if (joined.size > max) joined.takeLast(max) else joined) to rest
    }

    fun looksText(sample: String): Boolean = !sample.contains('\u0000')

    data class Chunk(val text: String, val offset: Long, val reset: Boolean)

    const val MAX_READ = 64 * 1024L
    const val FIRST_READ = 16 * 1024L

    /** Pure offset maths: where to read from, given the file [size] and the last [offset] (-1 = first read). */
    fun startOffset(size: Long, offset: Long): Pair<Long, Boolean> = when {
        offset < 0 -> maxOf(0L, size - FIRST_READ) to false
        size < offset -> 0L to true   // the file was rotated or truncated
        else -> offset to false
    }

    fun read(path: String, offset: Long, root: Boolean): Chunk? {
        return if (root) readRoot(path, offset) else readPlain(path, offset)
    }

    private fun readPlain(path: String, offset: Long): Chunk? = try {
        RandomAccessFile(path, "r").use { f ->
            val size = f.length()
            val (from, reset) = startOffset(size, offset)
            val n = minOf(MAX_READ, size - from).toInt().coerceAtLeast(0)
            val buf = ByteArray(n)
            f.seek(from)
            f.readFully(buf)
            Chunk(String(buf, Charsets.UTF_8), from + n, reset)
        }
    } catch (e: Exception) { null }

    private fun readRoot(path: String, offset: Long): Chunk? {
        val q = Shell.q(path)
        val size = Shell.run("stat -c %s $q", true).takeIf { it.ok }?.out?.trim()?.toLongOrNull() ?: return null
        val (from, reset) = startOffset(size, offset)
        val n = minOf(MAX_READ, size - from).coerceAtLeast(0)
        if (n == 0L) return Chunk("", from, reset)
        val r = Shell.run("tail -c +${from + 1} $q | head -c $n", true)
        if (!r.ok && r.out.isEmpty()) return null
        return Chunk(r.out, from + n, reset)
    }
}

// ============================================================================ privacy page
object PrivacyInfo {
    /** Why each permission Zile declares is there. Unknown permissions get no text (the page shows them as "other"). */
    fun reason(perm: String): Pair<String, String>? = when (perm.substringAfterLast('.')) {
        "MANAGE_EXTERNAL_STORAGE", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE" ->
            "Browse, copy and edit your files" to "تصفّح ونسخ وتعديل ملفاتك"
        "REQUEST_INSTALL_PACKAGES" -> "Install an APK you tap in the list" to "تثبيت APK بتضغط عليه في القايمة"
        "QUERY_ALL_PACKAGES" -> "Show every installed app in the app tools" to "عرض كل التطبيقات المثبتة في أدوات التطبيقات"
        "SYSTEM_ALERT_WINDOW" -> "Draw the floating monitor over other apps" to "رسم المراقب العائم فوق التطبيقات"
        "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE" -> "Keep the floating monitor running" to "إبقاء المراقب العائم شغّال"
        "POST_NOTIFICATIONS" -> "Monitor Stop button, low-space and data-limit alerts" to "زرار إيقاف المراقب وتنبيهات المساحة وحد الإنترنت"
        "READ_LOGS" -> "Read logcat in the log tools" to "قراءة logcat في أدوات السجلات"
        "WRITE_SECURE_SETTINGS" -> "Private DNS tile and the hidden settings editor" to "تايل الـ Private DNS ومحرر الإعدادات المخفية"
        "DUMP" -> "dumpsys for battery, wake-lock and FPS tools" to "dumpsys لأدوات البطارية والـ wakelocks والـ FPS"
        "PACKAGE_USAGE_STATS" -> "Data usage per app" to "استهلاك الإنترنت لكل تطبيق"
        "RECEIVE_BOOT_COMPLETED" -> "Re-arm the low-space and data-limit checks after reboot" to "إعادة تشغيل فحص المساحة وحد الإنترنت بعد الريبوت"
        else -> null
    }

    const val INTERNET = "android.permission.INTERNET"

    /** The main claim of the page is only shown while it is true. */
    fun sendsNothing(requested: List<String>): Boolean = INTERNET !in requested

    fun shortName(perm: String): String = perm.substringAfterLast('.')
}

// ============================================================================ game mode
object GameMode {
    const val K_CFG = "game_cfg"
    const val K_SAVED = "game_saved"

    data class Cfg(val freezeGroup: String?, val perfProfile: String?, val fastAnim: Boolean, val muteNotif: Boolean)

    /** Everything needed to put the phone back exactly as it was. [perf] is PerfProfile.serialize of the profile read before the change. */
    data class Saved(val frozen: List<String>, val perf: String?, val anim: String?, val zen: String?, val at: Long)

    private val ANIM = Regex("""^\d(\.\d{1,2})?$""")
    private val ZEN = Regex("""^[0-3]$""")

    fun cfgToJson(c: Cfg): String = JSONObject()
        .put("group", c.freezeGroup ?: "").put("perf", c.perfProfile ?: "").put("anim", c.fastAnim).put("mute", c.muteNotif).toString()

    fun cfgFromJson(text: String?): Cfg {
        val o = runCatching { JSONObject(text ?: "") }.getOrNull() ?: return Cfg(null, null, true, true)
        return Cfg(o.optString("group").ifEmpty { null }, o.optString("perf").ifEmpty { null }, o.optBoolean("anim", true), o.optBoolean("mute", true))
    }

    fun savedToJson(s: Saved): String = JSONObject()
        .put("frozen", JSONArray(s.frozen)).put("perf", s.perf ?: JSONObject.NULL).put("anim", s.anim ?: JSONObject.NULL)
        .put("zen", s.zen ?: JSONObject.NULL).put("at", s.at).toString()

    fun savedFromJson(text: String?): Saved? {
        val o = runCatching { JSONObject(text ?: "") }.getOrNull() ?: return null
        val a = o.optJSONArray("frozen") ?: return null
        val pk = FreezeGroups.cleanPkgs((0 until a.length()).map { a.optString(it) })
        fun s(k: String): String? = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
        return Saved(pk, s("perf"), s("anim"), s("zen"), o.optLong("at"))
    }

    /** `pm list packages -d` output: "package:com.example". */
    fun parseDisabled(out: String): Set<String> =
        out.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }.map { it.removePrefix("package:").trim() }.toSet()

    /** Packages of the group that this session will freeze: not protected, not already disabled by the user. */
    fun toFreeze(group: List<String>, alreadyDisabled: Set<String>): List<String> =
        FreezeGroups.cleanPkgs(group).filter { !FreezeGroups.isProtected(it) && it !in alreadyDisabled }

    fun validAnim(v: String?): Boolean = v != null && ANIM.matches(v)
    fun validZen(v: String?): Boolean = v != null && ZEN.matches(v)

    fun animCommand(v: String): String? = if (!validAnim(v)) null else
        listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale").joinToString("; ") { "settings put global $it $v" }

    /** 3 = alarms only: everything is silent but an alarm still rings. */
    const val ZEN_PLAY = "3"

    fun zenCommand(v: String): String? = if (validZen(v)) "settings put global zen_mode $v" else null

    /** Normalises what `settings get` printed: "null" and empty mean "not set". */
    fun cleanGet(out: String): String? = out.trim().takeIf { it.isNotEmpty() && it != "null" }

    /** Read-only probe, one root call: disabled packages, animation scale, zen mode. */
    const val PROBE = "echo @@DIS; pm list packages -d 2>/dev/null\necho @@ANIM; settings get global window_animation_scale 2>/dev/null\necho @@ZEN; settings get global zen_mode 2>/dev/null\n"

    fun describe(c: Cfg): String = listOfNotNull(
        c.freezeGroup?.let { tr("freeze \"$it\"", "تجميد \"$it\"") },
        c.perfProfile?.let { tr("profile \"$it\"", "ملف أداء \"$it\"") },
        if (c.fastAnim) tr("fast animations", "أنيميشن سريع") else null,
        if (c.muteNotif) tr("notifications off", "إشعارات مطفية") else null,
    ).joinToString("  ·  ")
}

// ============================================================================ data usage per app
object NetUsage {
    const val K_LIMITS = "net_limits"
    const val K_ALERTED = "net_alerted"

    /** [dailyMb] / [monthlyMb]: 0 = no limit. */
    data class Limit(val pkg: String, val dailyMb: Long, val monthlyMb: Long)

    data class Use(val total: Long)

    fun parseLimits(text: String?): Map<String, Limit> {
        val out = LinkedHashMap<String, Limit>()
        for (l in (text ?: "").lineSequence()) {
            val p = l.trim().split('|')
            if (p.size != 3) continue
            val pkg = p[0]
            if (FreezeGroups.cleanPkgs(listOf(pkg)).isEmpty()) continue
            val d = p[1].toLongOrNull() ?: continue
            val m = p[2].toLongOrNull() ?: continue
            if (d < 0 || m < 0 || (d == 0L && m == 0L)) continue
            out[pkg] = Limit(pkg, d, m)
        }
        return out
    }

    fun serializeLimits(m: Map<String, Limit>): String = m.values.joinToString("\n") { "${it.pkg}|${it.dailyMb}|${it.monthlyMb}" }

    fun dayStart(now: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(tz); c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun monthStart(now: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(tz); c.timeInMillis = dayStart(now, tz)
        c.set(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    const val MB = 1024L * 1024L

    /** Which limits are over: "day", "month" or both. */
    fun exceeded(l: Limit, dayBytes: Long, monthBytes: Long): List<String> {
        val r = ArrayList<String>()
        if (l.dailyMb > 0 && dayBytes >= l.dailyMb * MB) r.add("day")
        if (l.monthlyMb > 0 && monthBytes >= l.monthlyMb * MB) r.add("month")
        return r
    }

    /** One alert per limit and period: the key changes when the day or the month changes. */
    fun alertKey(pkg: String, period: String, now: Long): String =
        pkg + ":" + period + ":" + (if (period == "day") dayStart(now) else monthStart(now))

    fun fmt(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val df = DecimalFormat("0.#")
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
        return df.format(v) + " " + units[i]
    }
}

// ============================================================================ wake locks
object WakeLocks {
    data class Lock(val uid: Int, val tag: String, val ms: Long, val times: Int)
    data class Held(val uid: Int, val tag: String, val type: String)

    private val UID_HEAD = Regex("""^\s*(?:Uid |UID )?(u(\d+)([ais])(\d+)|\d{3,9}):\s*$""")
    private val LOCK = Regex("""^\s*Wake lock (.+?): (?=\d)((?:\d+d ?)?(?:\d+h ?)?(?:\d+m(?!s) ?)?(?:\d+s ?)?(?:\d+ms)?)\s*(?:partial|full|window|draw)?\s*(?:\((\d+) times\))?""")
    private val HELD = Regex("""(PARTIAL_WAKE_LOCK|FULL_WAKE_LOCK|SCREEN_DIM_WAKE_LOCK|SCREEN_BRIGHT_WAKE_LOCK|PROXIMITY_SCREEN_OFF_WAKE_LOCK|DOZE_WAKE_LOCK|DRAW_WAKE_LOCK)\s+'([^']*)'.*?\(uid=(\d+)""")

    /** "u0a123" -> 10123, "u10a5" -> 1010005; isolated "i" uids start at 99000. */
    fun uidOf(name: String): Int? {
        val m = Regex("""^u(\d+)([ais])(\d+)$""").find(name)
        if (m == null) return name.toIntOrNull()
        val user = m.groupValues[1].toIntOrNull() ?: return null
        val n = m.groupValues[3].toIntOrNull() ?: return null
        val base = when (m.groupValues[2]) { "a" -> 10000; "i" -> 99000; else -> 1000 }
        return user * 100000 + base + n
    }

    /** "1h 2m 3s 400ms" -> milliseconds. */
    fun parseDuration(s: String): Long {
        var t = 0L
        for (m in Regex("""(\d+)(ms|d|h|m|s)""").findAll(s)) {
            val n = m.groupValues[1].toLongOrNull() ?: continue
            t += when (m.groupValues[2]) { "d" -> n * 86_400_000L; "h" -> n * 3_600_000L; "m" -> n * 60_000L; "s" -> n * 1000L; else -> n }
        }
        return t
    }

    /** Wake-lock time per app from `dumpsys batterystats`, longest first. Best effort: the text differs between Android versions. */
    fun parseStats(text: String): List<Lock> {
        val out = ArrayList<Lock>()
        var uid: Int? = null
        for (line in text.lineSequence()) {
            val h = UID_HEAD.find(line)
            if (h != null) { uid = uidOf(h.groupValues[1]); continue }
            val u = uid ?: continue
            val m = LOCK.find(line) ?: continue
            val ms = parseDuration(m.groupValues[2])
            if (ms <= 0) continue
            out.add(Lock(u, m.groupValues[1].trim(), ms, m.groupValues[3].toIntOrNull() ?: 0))
        }
        return out.sortedByDescending { it.ms }
    }

    /** Locks held right now, from `dumpsys power`. */
    fun parseHeld(text: String): List<Held> = text.lineSequence().mapNotNull { l ->
        val m = HELD.find(l) ?: return@mapNotNull null
        val uid = m.groupValues[3].toIntOrNull() ?: return@mapNotNull null
        Held(uid, m.groupValues[2], m.groupValues[1])
    }.toList()

    /** `pm list packages -U`: "package:com.x uid:10123". */
    fun parseUidMap(text: String): Map<Int, String> {
        val m = HashMap<Int, String>()
        for (l in text.lineSequence()) {
            val r = Regex("""package:(\S+)\s+uid:(\d+)""").find(l) ?: continue
            val uid = r.groupValues[2].toIntOrNull() ?: continue
            m.putIfAbsent(uid, r.groupValues[1])
        }
        return m
    }

    fun fmtMs(ms: Long): String {
        val s = ms / 1000
        return when {
            s >= 3600 -> "${s / 3600}h ${(s % 3600) / 60}m"
            s >= 60 -> "${s / 60}m ${s % 60}s"
            else -> "${s}s"
        }
    }

    const val STATS_SCRIPT = "echo @@STATS; dumpsys batterystats 2>/dev/null\necho @@POWER; dumpsys power 2>/dev/null | grep -E 'WAKE_LOCK'\necho @@UIDS; pm list packages -U 2>/dev/null\n"
}

// ============================================================================ private DNS
object PrivateDns {
    const val MODE_KEY = "private_dns_mode"
    const val HOST_KEY = "private_dns_specifier"
    const val OFF = "off"
    const val AUTO = "opportunistic"
    const val HOSTNAME = "hostname"

    data class Preset(val name: String, val host: String)
    data class State(val mode: String, val host: String?)

    val presets = listOf(
        Preset("Cloudflare", "one.one.one.one"),
        Preset("Google", "dns.google"),
        Preset("AdGuard", "dns.adguard-dns.com"),
        Preset("Quad9", "dns.quad9.net"),
    )

    private val LABEL = Regex("""^[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?$""")

    fun validHost(h: String): Boolean {
        val s = h.trim()
        if (s.length > 253 || !s.contains('.') || s.startsWith('.') || s.endsWith('.')) return false
        return s.split('.').all { LABEL.matches(it) }
    }

    fun normalize(mode: String?, host: String?): State = when (mode) {
        HOSTNAME -> State(HOSTNAME, host?.trim()?.takeIf { validHost(it) })
        OFF -> State(OFF, null)
        else -> State(AUTO, null)
    }

    fun label(s: State): String = when (s.mode) {
        HOSTNAME -> presets.firstOrNull { it.host == s.host }?.name ?: (s.host ?: "?")
        OFF -> tr("Off", "مطفي")
        else -> tr("Automatic", "تلقائي")
    }

    /** Tile cycle: Off / Automatic -> Cloudflare -> Google -> AdGuard -> Off. Quad9 and a custom host go back to Off. */
    fun next(s: State): State {
        if (s.mode == HOSTNAME) {
            val i = presets.indexOfFirst { it.host == s.host }
            return if (i in 0..1) State(HOSTNAME, presets[i + 1].host) else State(OFF, null)
        }
        return State(HOSTNAME, presets.first().host)
    }

    /** Fallback when the app cannot write secure settings itself. */
    fun commands(s: State): String = if (s.mode == HOSTNAME && s.host != null)
        "settings put global $HOST_KEY ${Shell.q(s.host)}; settings put global $MODE_KEY $HOSTNAME"
    else "settings put global $MODE_KEY ${if (s.mode == OFF) OFF else AUTO}"
}

// ============================================================================ per-app firewall (iptables)
object Firewall {
    const val CHAIN = "zile_fw"
    const val K_RULES = "fw_rules"
    const val BOOT_SCRIPT = "/data/adb/service.d/zile-firewall.sh"

    /** Block flags: [wifi] blocks Wi-Fi, [data] blocks everything that is not Wi-Fi. Both = no network at all. */
    data class Rule(val pkg: String, val uid: Int, val wifi: Boolean, val data: Boolean) {
        val active: Boolean get() = wifi || data
    }

    private val EXTRA_CRITICAL = setOf(
        "com.android.vending", "com.google.android.gms", "com.google.android.gsf", "com.android.networkstack",
        "com.android.networkstack.tethering", "com.android.captiveportallogin", "com.android.nfc", "com.android.bluetooth",
        "com.android.carrierconfig", "com.android.cellbroadcastreceiver", "com.android.stk", "com.android.ims",
        "com.android.server.telecom", "com.android.dialer", "com.samsung.android.dialer",
    )

    /** System ids (< 10000) and packages the phone needs for calls, updates, captive portals or this app itself. */
    fun isCritical(pkg: String, uid: Int): Boolean =
        uid in 0 until 10000 || FreezeGroups.isProtected(pkg) || pkg in EXTRA_CRITICAL

    /** Blocking a pre-installed app is allowed but gets a confirm. */
    fun needsWarning(pkg: String, isSystemApp: Boolean): Boolean = isSystemApp || pkg.startsWith("com.google.") || pkg.startsWith("com.samsung.")

    fun serialize(rules: List<Rule>): String = rules.filter { it.active }.joinToString("\n") { "${it.pkg}|${it.uid}|${if (it.wifi) 1 else 0}|${if (it.data) 1 else 0}" }

    fun parse(text: String?): List<Rule> = (text ?: "").lineSequence().mapNotNull { l ->
        val p = l.trim().split('|')
        if (p.size != 4) return@mapNotNull null
        if (FreezeGroups.cleanPkgs(listOf(p[0])).isEmpty()) return@mapNotNull null
        val uid = p[1].toIntOrNull() ?: return@mapNotNull null
        if (isCritical(p[0], uid)) return@mapNotNull null
        val r = Rule(p[0], uid, p[2] == "1", p[3] == "1")
        if (r.active) r else null
    }.toList()

    /** Lines for one rule. Loopback is never blocked, so the app can still talk to itself. */
    private fun lines(ipt: String, r: Rule): List<String> {
        val base = "$ipt -A $CHAIN -m owner --uid-owner ${r.uid}"
        return when {
            r.wifi && r.data -> listOf("$base ! -o lo -j REJECT")
            r.wifi -> listOf("$base -o wlan+ -j REJECT")
            r.data -> listOf("$base ! -o wlan+ ! -o lo -j REJECT")
            else -> emptyList()
        }
    }

    /** Builds the chain from scratch every time. Critical packages are dropped here too, whatever the caller passes. */
    fun script(rules: List<Rule>): String {
        val safe = rules.filter { it.active && !isCritical(it.pkg, it.uid) }
        val sb = StringBuilder()
        for (ipt in listOf("iptables", "ip6tables")) {
            sb.append("$ipt -N $CHAIN 2>/dev/null; $ipt -F $CHAIN\n")
            // oem_out is the chain Android keeps for OEM rules; OUTPUT is the fallback
            sb.append("P=OUTPUT; $ipt -S oem_out >/dev/null 2>&1 && P=oem_out\n")
            sb.append("while $ipt -D \"\$P\" -j $CHAIN 2>/dev/null; do :; done\n")
            if (safe.isNotEmpty()) sb.append("$ipt -I \"\$P\" 1 -j $CHAIN\n")
            for (r in safe) for (l in lines(ipt, r)) sb.append(l).append('\n')
        }
        sb.append("true\n")
        return sb.toString()
    }

    fun clearScript(): String = script(emptyList())

    /** Number of REJECT rules in `iptables -S zile_fw`. */
    fun countRejects(out: String): Int = out.lineSequence().count { it.contains("-j REJECT") }

    fun bootScript(rules: List<Rule>): String = sh(
        "#!/system/bin/sh\n# Zile firewall\n(\nwhile [ \"§(getprop sys.boot_completed)\" != \"1\" ]; do sleep 2; done\nsleep 15\n" +
            script(rules) + ") &\n",
    )

    fun upsert(list: List<Rule>, r: Rule): List<Rule> = list.filter { it.pkg != r.pkg } + (if (r.active) listOf(r) else emptyList())
}

// ============================================================================ hidden settings editor
object HiddenSettings {
    enum class Ns(val key: String) { GLOBAL("global"), SECURE("secure"), SYSTEM("system") }

    private val KEY = Regex("""^[A-Za-z0-9_.:-]{1,100}$""")
    const val MAX_VALUE = 2000
    const val K_ORIG = "hs_orig"

    /** Keys that can lock you out, break the lock screen or stop the phone from booting properly. */
    private val RISKY = Regex("""(?i)^(adb_enabled|development_settings_enabled|device_provisioned|user_setup_complete|airplane_mode_on|install_non_market_apps|lockscreen\..*|lock_screen_.*|zen_mode|private_dns_.*|enabled_accessibility_services|accessibility_enabled|default_input_method|enabled_notification_listeners|location_mode|package_verifier_enable|verifier_verify_adb_installs|boot_count)$""")

    fun validKey(k: String) = KEY.matches(k)
    fun validValue(v: String) = v.length <= MAX_VALUE && !v.contains('\u0000')
    fun isRisky(k: String) = RISKY.matches(k)

    fun listCommand(ns: Ns) = "settings list ${ns.key}"

    /** `settings list` prints key=value; a value with a newline continues on the next line. */
    fun parseList(out: String): List<Pair<String, String>> {
        val res = ArrayList<Pair<String, String>>()
        for (l in out.lineSequence()) {
            val i = l.indexOf('=')
            val key = if (i > 0) l.substring(0, i) else ""
            if (i > 0 && KEY.matches(key)) res.add(key to l.substring(i + 1))
            else if (res.isNotEmpty() && l.isNotEmpty()) { val (k, v) = res.removeAt(res.size - 1); res.add(k to v + "\n" + l) }
        }
        return res.sortedBy { it.first.lowercase() }
    }

    fun filter(list: List<Pair<String, String>>, q: String): List<Pair<String, String>> {
        val s = q.trim()
        return if (s.isEmpty()) list else list.filter { it.first.contains(s, true) || it.second.contains(s, true) }
    }

    fun putCommand(ns: Ns, key: String, value: String): String? =
        if (validKey(key) && validValue(value)) "settings put ${ns.key} ${Shell.q(key)} ${Shell.q(value)}" else null

    fun deleteCommand(ns: Ns, key: String): String? = if (validKey(key)) "settings delete ${ns.key} ${Shell.q(key)}" else null

    // originals: JSON {"global/key": "value" | null}; the first value seen before an edit is kept, later edits do not overwrite it
    fun origKey(ns: Ns, key: String) = "${ns.key}/$key"

    fun rememberOriginal(json: String?, ns: Ns, key: String, old: String?): String {
        val o = runCatching { JSONObject(json ?: "") }.getOrNull() ?: JSONObject()
        val k = origKey(ns, key)
        if (!o.has(k)) o.put(k, old ?: JSONObject.NULL)
        return o.toString()
    }

    /** null = no saved original; Optional-style pair: (hadValue, value). */
    fun original(json: String?, ns: Ns, key: String): Pair<Boolean, String?>? {
        val o = runCatching { JSONObject(json ?: "") }.getOrNull() ?: return null
        val k = origKey(ns, key)
        if (!o.has(k)) return null
        return if (o.isNull(k)) false to null else true to o.optString(k)
    }

    fun forget(json: String?, ns: Ns, key: String): String {
        val o = runCatching { JSONObject(json ?: "") }.getOrNull() ?: JSONObject()
        o.remove(origKey(ns, key))
        return o.toString()
    }
}

// ============================================================================ low-space alert
object LowSpace {
    const val K_ON = "low_space_on"
    const val K_MB = "low_space_mb"
    const val K_LAST = "low_space_last"
    const val DEFAULT_MB = 1024L
    const val COOLDOWN_MS = 6L * 3600_000L

    fun shouldNotify(freeBytes: Long, thresholdMb: Long, lastMs: Long, now: Long): Boolean =
        thresholdMb > 0 && freeBytes < thresholdMb * 1024L * 1024L && (lastMs <= 0 || now - lastMs >= COOLDOWN_MS || now < lastMs)
}

// ============================================================================ config migration (one file + QR)
object MigrationPack {
    const val TYPE = "zile-migration"
    const val PREFIX = "ZILE1:"
    const val FILE_NAME = "zile_migration.json"
    /** A QR code of the biggest version holds about 2900 bytes at the lowest error correction. */
    const val QR_MAX_CHARS = 2300

    data class Parsed(val config: ConfigShare.Parsed, val extras: Map<String, String>)

    /** [extras] keys: organize, perf, gamemode, netlimits, firewall, privdns. Values are plain text blobs. */
    fun build(configJson: String, extras: Map<String, String>): String {
        val o = JSONObject()
        o.put("type", TYPE).put("version", 1)
        o.put("config", runCatching { JSONObject(configJson) }.getOrDefault(JSONObject()))
        val e = JSONObject()
        for ((k, v) in extras) if (v.isNotEmpty()) e.put(k, v)
        o.put("extras", e)
        return o.toString()
    }

    private val EXTRA_KEYS = setOf("organize", "perf", "gamemode", "netlimits", "firewall", "privdns")

    fun parse(text: String): Parsed? {
        val t = text.trim()
        val json = if (t.startsWith(PREFIX)) decode(t) ?: return null else t
        if (json.length > 400_000) return null
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        // a plain Zile config (the old Share config file) is accepted too
        if (o.optString("type") == ConfigShare.TYPE) return ConfigShare.parse(json)?.let { Parsed(it, emptyMap()) }
        if (o.optString("type") != TYPE) return null
        val c = ConfigShare.parse(o.optJSONObject("config")?.toString() ?: return null) ?: return null
        val extras = LinkedHashMap<String, String>()
        val e = o.optJSONObject("extras")
        if (e != null) for (k in EXTRA_KEYS) e.optString(k).takeIf { it.isNotEmpty() && it.length <= 100_000 }?.let { extras[k] = it }
        return Parsed(c, extras)
    }

    fun fits(payload: String) = payload.length <= QR_MAX_CHARS

    /** "mode|host" for the Private DNS part of a pack. */
    fun dnsText(s: PrivateDns.State): String = "${s.mode}|${s.host ?: ""}"

    fun dnsFrom(text: String?): PrivateDns.State? {
        val p = (text ?: "").trim().split('|')
        if (p.size != 2 || p[0] !in listOf(PrivateDns.OFF, PrivateDns.AUTO, PrivateDns.HOSTNAME)) return null
        if (p[0] == PrivateDns.HOSTNAME && !PrivateDns.validHost(p[1])) return null
        return PrivateDns.normalize(p[0], p[1].ifEmpty { null })
    }

    /**
     * A pack comes from a file, the clipboard or a QR code, so it is untrusted: every part is parsed and written back
     * in its own canonical form. Whatever does not parse is dropped. Firewall rules for critical packages are dropped too.
     */
    fun cleanExtras(extras: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        extras["organize"]?.let { t ->
            val l = t.lines().filter { x -> Organize.parse(x)?.let { r -> Organize.valid(r) } == true }
            if (l.isNotEmpty()) out["organize"] = l.joinToString("\n")
        }
        extras["perf"]?.let { t ->
            val l = PerfProfile.parseProfiles(t)
            if (l.isNotEmpty()) out["perf"] = PerfProfile.serialize(l)
        }
        extras["gamemode"]?.let { t ->
            if (runCatching { JSONObject(t) }.isSuccess) out["gamemode"] = GameMode.cfgToJson(GameMode.cfgFromJson(t))
        }
        extras["netlimits"]?.let { t ->
            val m = NetUsage.parseLimits(t)
            if (m.isNotEmpty()) out["netlimits"] = NetUsage.serializeLimits(m)
        }
        extras["firewall"]?.let { t ->
            val r = Firewall.parse(t)
            if (r.isNotEmpty()) out["firewall"] = Firewall.serialize(r)
        }
        extras["privdns"]?.let { t -> dnsFrom(t)?.let { out["privdns"] = dnsText(it) } }
        return out
    }

    /** One line per part, for the confirm dialog: the user sees what an import will change before it does. */
    fun summary(extras: Map<String, String>): List<String> {
        val l = ArrayList<String>()
        extras["organize"]?.let { l.add(tr("${it.lines().count { x -> x.isNotBlank() }} organize rules", "${it.lines().count { x -> x.isNotBlank() }} قاعدة تنظيم")) }
        extras["perf"]?.let { l.add(tr("${PerfProfile.parseProfiles(it).size} performance profiles", "${PerfProfile.parseProfiles(it).size} ملف أداء")) }
        extras["gamemode"]?.let { l.add(tr("Game mode settings", "إعدادات وضع اللعب")) }
        extras["netlimits"]?.let { l.add(tr("${NetUsage.parseLimits(it).size} data limits", "${NetUsage.parseLimits(it).size} حد إنترنت")) }
        extras["firewall"]?.let { l.add(tr("${Firewall.parse(it).size} firewall rules (saved only, not turned on)", "${Firewall.parse(it).size} قاعدة جدار حماية (بتتحفظ بس ومابتتفعّلش)")) }
        extras["privdns"]?.let { t -> dnsFrom(t)?.let { l.add(tr("Private DNS: ${PrivateDns.label(it)}", "الـ DNS الخاص: ${PrivateDns.label(it)}")) } }
        return l
    }

    // ---- compact text form for a QR code: deflate + url-safe base64 (own encoder: java.util.Base64 needs API 26)
    private const val ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun b64(data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            sb.append(ALPHA[b0 shr 2]).append(ALPHA[((b0 and 3) shl 4) or (b1 shr 4)])
            if (i + 1 < data.size) sb.append(ALPHA[((b1 and 15) shl 2) or (b2 shr 6)])
            if (i + 2 < data.size) sb.append(ALPHA[b2 and 63])
            i += 3
        }
        return sb.toString()
    }

    fun unb64(s: String): ByteArray? {
        val out = ByteArrayOutputStream()
        var buf = 0
        var bits = 0
        for (c in s) {
            val v = ALPHA.indexOf(c)
            if (v < 0) return null
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) { bits -= 8; out.write((buf shr bits) and 0xFF) }
        }
        return out.toByteArray()
    }

    fun encode(json: String): String {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        d.setInput(json.toByteArray(Charsets.UTF_8)); d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return PREFIX + b64(out.toByteArray())
    }

    fun decode(payload: String): String? {
        val raw = unb64(payload.removePrefix(PREFIX).trim()) ?: return null
        val inf = Inflater(true)
        return try {
            inf.setInput(raw)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > 400_000) return null
            }
            String(out.toByteArray(), Charsets.UTF_8)
        } catch (e: Exception) { null } finally { inf.end() }
    }
}

// ============================================================================ USB OTG and SD cards
object ExtStorage {
    data class Vol(val id: String, val state: String, val uuid: String, val mount: String?, val fs: String?, val totalKb: Long, val usedKb: Long)

    private val ID = Regex("""^(public|private|emulated):[0-9,]+$""")

    fun validId(id: String) = ID.matches(id)

    /** `sm list-volumes all` lines: "public:179,65 mounted 1234-ABCD". Only public (removable) volumes are returned. */
    fun parseVolumes(out: String): List<Triple<String, String, String>> = out.lineSequence().mapNotNull { l ->
        val p = l.trim().split(Regex("\\s+"))
        if (p.size < 2 || !p[0].startsWith("public:") || !validId(p[0])) null
        else Triple(p[0], p[1], p.getOrElse(2) { "" })
    }.toList()

    /** `df -k` rows: "device 1K-blocks used avail use% mount". Returns mount -> (total, used). */
    fun parseDf(out: String): Map<String, Pair<Long, Long>> {
        val m = HashMap<String, Pair<Long, Long>>()
        for (l in out.lineSequence().drop(1)) {
            val p = l.trim().split(Regex("\\s+"))
            if (p.size < 6) continue
            val total = p[1].toLongOrNull() ?: continue
            val used = p[2].toLongOrNull() ?: continue
            m[p.drop(5).joinToString(" ")] = total to used
        }
        return m
    }

    /** From /proc/mounts: mount point -> fstype, for mount points under /mnt/media_rw or /storage. */
    fun parseMounts(out: String): Map<String, String> = out.lineSequence().mapNotNull { l ->
        val p = l.split(' ')
        if (p.size < 3) null else p[1] to p[2]
    }.filter { it.first.startsWith("/storage/") || it.first.startsWith("/mnt/media_rw/") }.toMap()

    fun mountFor(uuid: String, mounts: Map<String, String>): String? =
        if (uuid.isBlank()) null else mounts.keys.firstOrNull { it.endsWith("/$uuid") && it.startsWith("/storage/") }
            ?: mounts.keys.firstOrNull { it.endsWith("/$uuid") }

    /** Flush first, then unmount. The id is checked because it ends up in a shell command. */
    fun ejectCommand(id: String): String? = if (validId(id) && id.startsWith("public:")) "sync; sm unmount ${Shell.q(id)}" else null

    /** Mounts a public volume again (after "safely remove", or when the card was ejected by the system). */
    fun mountCommand(id: String): String? = if (validId(id) && id.startsWith("public:")) "sm mount ${Shell.q(id)}" else null

    const val PROBE = "echo @@VOL; sm list-volumes all 2>/dev/null\necho @@DF; df -k 2>/dev/null\necho @@MNT; cat /proc/mounts 2>/dev/null\n"

    fun build(probe: String): List<Vol> {
        val s = FloatMon.sections(probe)
        val df = parseDf(s["DF"].orEmpty())
        val mounts = parseMounts(s["MNT"].orEmpty())
        return parseVolumes(s["VOL"].orEmpty()).map { (id, state, uuid) ->
            val mp = mountFor(uuid, mounts)
            val d = mp?.let { df[it] }
            Vol(id, state, uuid, mp, mp?.let { mounts[it] }, d?.first ?: 0L, d?.second ?: 0L)
        }
    }
}

// ============================================================================ adaptive layout
object Adaptive {
    /** Width classes like Material's WindowSizeClass: compact < 600dp, medium < 840dp, expanded above. */
    enum class Width { COMPACT, MEDIUM, EXPANDED }

    fun widthClass(widthDp: Int): Width = when {
        widthDp < 600 -> Width.COMPACT
        widthDp < 840 -> Width.MEDIUM
        else -> Width.EXPANDED
    }

    /** Fixed column count for a grid whose cells want at least [minCellDp] and have [gapDp] between them. At least [min], at most [max]. */
    fun columns(widthDp: Int, minCellDp: Int, gapDp: Int = 8, min: Int = 1, max: Int = 12): Int {
        if (minCellDp <= 0) return min
        val n = (widthDp + gapDp) / (minCellDp + gapDp)
        return n.coerceIn(min, max)
    }

    /** The hub keeps its phone look (2 / 3 / 4 columns) on compact screens and adds columns when there is room. */
    fun hubColumns(widthDp: Int, phoneColumns: Int): Int =
        if (widthClass(widthDp) == Width.COMPACT) phoneColumns else maxOf(phoneColumns, columns(widthDp, 150, 8, 2, 8))
}
