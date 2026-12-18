package com.projectzest.files

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager

/**
 * Second batch of roadmap ideas: 69 auto-organize rules, 71 privacy audit, 11 SELinux viewer,
 * 19 battery health and charge limit, 12 batch app backup.
 * Parsers and builders take plain text, so they are covered by plain JVM tests (OrganizeToolsTest).
 */

// ============================================================================ 69: auto-organize rules
object Organize {
    data class Rule(val src: String, val exts: List<String>, val dest: String)

    fun normalize(p: String) = p.trim().trimEnd('/').ifEmpty { "/" }

    fun parseExts(s: String): List<String> =
        s.split(',', ' ', ';').map { it.trim().trimStart('.').lowercase() }
            .filter { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() } }.distinct()

    fun valid(r: Rule) = r.src.startsWith("/") && r.dest.startsWith("/") && r.exts.isNotEmpty() &&
        normalize(r.src) != normalize(r.dest) && !r.src.contains("..") && !r.dest.contains("..")

    fun toLine(r: Rule) = "${r.src}\t${r.exts.joinToString(",")}\t${r.dest}"

    fun parse(line: String): Rule? {
        val p = line.split('\t')
        if (p.size != 3) return null
        val r = Rule(normalize(p[0]), parseExts(p[1]), normalize(p[2]))
        return if (valid(r)) r else null
    }

    fun matches(r: Rule, name: String): Boolean {
        val dot = name.lastIndexOf('.')
        return dot > 0 && name.substring(dot + 1).lowercase() in r.exts
    }

    /** The files a rule would move: plain files directly inside the source folder. */
    fun plan(r: Rule, items: List<FileItem>): List<FileItem> =
        if (!valid(r)) emptyList() else items.filter { !it.isDir && matches(r, it.name) }

    fun preview(r: Rule, root: Boolean): List<FileItem> = plan(r, Fs.list(r.src, root).getOrNull() ?: emptyList())

    /** Moves the matching files. Returns the number moved and the error texts. */
    fun run(r: Rule, root: Boolean): Pair<Int, List<String>> {
        val files = preview(r, root)
        if (files.isEmpty()) return 0 to emptyList()
        Fs.mkdir(r.dest, root)?.let { return 0 to listOf(it) }
        var moved = 0
        val errors = ArrayList<String>()
        for (f in files) {
            val name = Fs.uniqueName(r.dest, f.name, root)
            val e = Fs.rename(f.path, Fs.join(r.dest, name), root)
            if (e == null) moved++ else errors.add("${f.name}: $e")
        }
        return moved to errors
    }
}

// ============================================================================ 71: privacy audit
object Privacy {
    private const val P = "android.permission."
    private val WEIGHTS = mapOf(
        "${P}ACCESS_BACKGROUND_LOCATION" to 3, "${P}READ_SMS" to 3, "${P}SEND_SMS" to 3, "${P}RECEIVE_SMS" to 3,
        "${P}RECORD_AUDIO" to 2, "${P}CAMERA" to 2, "${P}READ_CALL_LOG" to 2,
        "${P}ACCESS_FINE_LOCATION" to 1, "${P}ACCESS_COARSE_LOCATION" to 1, "${P}READ_CONTACTS" to 1,
    )

    data class AppRisk(val pkg: String, val label: String, val system: Boolean, val perms: List<String>) {
        val score: Int get() = score(perms)
    }

    fun risky(granted: List<String>): List<String> = granted.filter { it in WEIGHTS }.distinct().sortedByDescending { WEIGHTS[it] }
    fun score(granted: List<String>): Int = risky(granted).sumOf { WEIGHTS[it] ?: 0 }

    fun label(perm: String): String = when (perm.removePrefix(P)) {
        "ACCESS_BACKGROUND_LOCATION" -> tr("Location in the background", "الموقع في الخلفية")
        "ACCESS_FINE_LOCATION" -> tr("Precise location", "الموقع الدقيق")
        "ACCESS_COARSE_LOCATION" -> tr("Approximate location", "الموقع التقريبي")
        "RECORD_AUDIO" -> tr("Microphone", "الميكروفون")
        "CAMERA" -> tr("Camera", "الكاميرا")
        "READ_SMS" -> tr("Read messages", "قراءة الرسائل")
        "SEND_SMS" -> tr("Send messages", "إرسال رسائل")
        "RECEIVE_SMS" -> tr("Receive messages", "استقبال الرسائل")
        "READ_CALL_LOG" -> tr("Call log", "سجل المكالمات")
        "READ_CONTACTS" -> tr("Contacts", "جهات الاتصال")
        else -> perm
    }

    private val PERM = Regex("""^[A-Za-z0-9_.]+$""")

    fun granted(pm: PackageManager, pkg: String): List<String> = try {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        val req = info.requestedPermissions
        val flags = info.requestedPermissionsFlags
        if (req == null || flags == null) emptyList()
        else req.indices.filter { (flags[it] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0 }.map { req[it] }
    } catch (e: Exception) {
        emptyList()
    }

    fun scan(ctx: Context, apps: List<AppRow>): List<AppRisk> {
        val pm = ctx.packageManager
        return apps.mapNotNull { a ->
            val r = risky(granted(pm, a.pkg))
            if (r.isEmpty()) null else AppRisk(a.pkg, a.label, a.system, r)
        }.sortedWith(compareByDescending<AppRisk> { it.score }.thenBy { it.label.lowercase() })
    }

    fun revoke(pkg: String, perm: String): String? =
        if (!PERM.matches(perm) || perm !in WEIGHTS) tr("Not a permission this tool manages", "مش صلاحية الأداة دي بتديرها")
        else Shell.run("pm revoke ${Shell.q(pkg)} ${Shell.q(perm)}", true).errText()
}

// ============================================================================ 11: SELinux viewer
object Selinux {
    data class Group(
        val source: String, val target: String, val cls: String, val perms: List<String>,
        val comm: String, val permissive: Boolean, val count: Int,
    )

    private val PERMS = Regex("""avc:\s+denied\s+\{\s*([^}]*?)\s*\}""")
    private val SRC = Regex("""scontext=u:r:([^:\s]+):""")
    private val TGT = Regex("""tcontext=u:(?:object_)?r:([^:\s]+):""")
    private val CLS = Regex("""tclass=(\S+)""")
    private val COMM = Regex("""comm="([^"]*)"""")
    private val PERMISSIVE = Regex("""permissive=(\d)""")

    fun parse(text: String): List<Group> {
        class Acc(val g: Group) { var n = 0 }
        val map = LinkedHashMap<String, Acc>()
        for (line in text.lineSequence()) {
            val perms = PERMS.find(line)?.groupValues?.get(1)?.split(Regex("\\s+"))?.filter { it.isNotEmpty() } ?: continue
            val s = SRC.find(line)?.groupValues?.get(1) ?: continue
            val t = TGT.find(line)?.groupValues?.get(1) ?: continue
            val c = CLS.find(line)?.groupValues?.get(1) ?: continue
            val comm = COMM.find(line)?.groupValues?.get(1) ?: ""
            val permissive = PERMISSIVE.find(line)?.groupValues?.get(1) == "1"
            val key = "$s|$t|$c|${perms.sorted().joinToString(" ")}"
            map.getOrPut(key) { Acc(Group(s, t, c, perms.sorted(), comm, permissive, 0)) }.n++
        }
        return map.values.map { it.g.copy(count = it.n) }.sortedByDescending { it.count }
    }

    /** The policy line that would allow this access (what audit2allow prints). */
    fun rule(g: Group) = "allow ${g.source} ${g.target}:${g.cls} { ${g.perms.joinToString(" ")} };"

    fun explain(g: Group): String =
        tr(
            "${g.comm.ifEmpty { g.source }} (${g.source}) was ${if (g.permissive) "logged" else "blocked"} doing ${g.perms.joinToString("/")} on a ${g.cls} labelled ${g.target}",
            "${g.comm.ifEmpty { g.source }} (${g.source}) ${if (g.permissive) "اتسجّل" else "اتمنع"} من ${g.perms.joinToString("/")} على ${g.cls} نوعه ${g.target}",
        )

    fun mode(): String = Shell.run("getenforce", false).out.trim()
    fun denials(): String = Shell.run("(logcat -d -b all 2>/dev/null; dmesg 2>/dev/null) | grep 'avc:' | tail -n 3000", true).out
    fun setMode(enforcing: Boolean): String? = Shell.run("setenforce ${if (enforcing) 1 else 0}", true).errText()
}

// ============================================================================ 19: battery health and charge limit
object BatteryInfo {
    private const val DIR = "/sys/class/power_supply/battery"
    private val FILES = listOf(
        "capacity", "status", "health", "cycle_count", "batt_cycle", "voltage_now", "current_now", "temp",
        "charge_full", "charge_full_design", "technology", "charge_control_end_threshold", "batt_full_capacity",
    )
    /** Nodes that hold a "stop charging at N percent" value. Which one exists depends on the kernel. */
    val LIMIT_NODES = listOf("charge_control_end_threshold", "batt_full_capacity")

    val READ_SCRIPT = "for f in ${FILES.joinToString(" ")}; do v=\$(cat $DIR/\$f 2>/dev/null); [ -n \"\$v\" ] && echo \"\$f=\$v\"; done; true"

    fun read(root: Boolean): Map<String, String> = parse(Shell.run(READ_SCRIPT, root).out)

    fun parse(text: String): Map<String, String> =
        text.lineSequence().mapNotNull { l ->
            val i = l.indexOf('=')
            if (i <= 0) null else l.substring(0, i).trim() to l.substring(i + 1).trim()
        }.toMap()

    fun fmtVoltage(raw: String): String? {
        val v = raw.toLongOrNull() ?: return null
        val volts = if (v >= 100_000) v / 1_000_000.0 else v / 1000.0
        return "%.2f V".format(java.util.Locale.US, volts)
    }

    fun fmtCurrent(raw: String): String? {
        val v = raw.toLongOrNull() ?: return null
        val ma = if (kotlin.math.abs(v) >= 10_000) v / 1000 else v
        return "$ma mA"
    }

    fun fmtTemp(raw: String): String? = raw.toLongOrNull()?.let { "%.1f °C".format(java.util.Locale.US, it / 10.0) }

    /** Full-charge capacity against the design capacity, when the kernel reports both. */
    fun healthPercent(m: Map<String, String>): Int? {
        val full = m["charge_full"]?.toLongOrNull() ?: return null
        val design = m["charge_full_design"]?.toLongOrNull() ?: return null
        if (full <= 0 || design <= 0) return null
        return (full * 100 / design).toInt().coerceIn(0, 150)
    }

    fun rows(m: Map<String, String>): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        m["capacity"]?.let { out.add(tr("Level", "النسبة") to "$it %") }
        m["status"]?.let { out.add(tr("Status", "الحالة") to it) }
        m["health"]?.let { out.add(tr("Health (system)", "الصحة (من النظام)") to it) }
        healthPercent(m)?.let { out.add(tr("Capacity vs design", "السعة مقارنة بالأصلية") to "$it %") }
        (m["cycle_count"] ?: m["batt_cycle"])?.let { out.add(tr("Charge cycles", "عدد دورات الشحن") to it) }
        m["voltage_now"]?.let { v -> fmtVoltage(v)?.let { out.add(tr("Voltage", "الفولت") to it) } }
        m["current_now"]?.let { v -> fmtCurrent(v)?.let { out.add(tr("Current", "التيار") to it) } }
        m["temp"]?.let { v -> fmtTemp(v)?.let { out.add(tr("Temperature", "الحرارة") to it) } }
        m["technology"]?.let { out.add(tr("Technology", "النوع") to it) }
        return out
    }

    fun limitNode(m: Map<String, String>): String? = LIMIT_NODES.firstOrNull { it in m }

    /** Writes the limit and reads it back, because some kernels accept the write and ignore it. */
    fun setLimit(node: String, percent: Int): String? {
        if (node !in LIMIT_NODES) return "?"
        if (percent !in 50..100) return tr("Use a value between 50 and 100", "اكتب قيمة بين 50 و100")
        val r = Shell.run("echo $percent > $DIR/$node", true)
        r.errText()?.let { return it }
        val now = Shell.run("cat $DIR/$node", true).out.trim()
        return if (now == percent.toString()) null
        else tr("The kernel did not keep the value (now: $now)", "الكيرنل ما حفظش القيمة (دلوقتي: $now)")
    }
}

// ============================================================================ 12: batch app backup
object BatchBackup {
    fun rootDir(base: String) = "$base/Download/ZestBackups"

    fun parseSets(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { Regex("""^\d{8}_\d{6}$""").matches(it) }.sortedDescending().toList()

    fun sets(base: String): List<String> = parseSets(Shell.run("ls -1 ${Shell.q(rootDir(base))} 2>/dev/null", true).out)

    fun packagesIn(text: String): List<String> =
        FreezeGroups.cleanPkgs(text.lineSequence().map { it.trim() }.filter { it.endsWith(".tar.gz") }.map { it.removeSuffix(".tar.gz") }.toList())

    /** Backs up data (and a copy of the base APK) for each app into one new folder. Returns the folder and the failures. */
    fun backup(base: String, apps: List<AppRow>, onProgress: (Int, String) -> Unit): Pair<String, List<String>> {
        val dir = "${rootDir(base)}/${stamp()}"
        val failed = ArrayList<String>()
        Fs.mkdir(dir, true)?.let { return dir to listOf(it) }
        apps.forEachIndexed { i, a ->
            onProgress(i + 1, a.label)
            val e = Sys.backupAppData(a.pkg, "$dir/${a.pkg}.tar.gz")
            if (e != null) failed.add("${a.pkg}: $e")
            else if (a.apk.isNotBlank()) Shell.run("cp ${Shell.q(a.apk)} ${Shell.q("$dir/${a.pkg}.apk")}", true)
        }
        return dir to failed
    }

    /** Restores the data of every app in the set that is still installed. APKs are kept in the folder for manual install. */
    fun restore(base: String, set: String, installed: Set<String>, onProgress: (Int, String) -> Unit): Pair<Int, List<String>> {
        val dir = "${rootDir(base)}/$set"
        val pkgs = packagesIn(Shell.run("ls -1 ${Shell.q(dir)} 2>/dev/null", true).out).filter { it in installed && !FreezeGroups.isProtected(it) }
        val failed = ArrayList<String>()
        var ok = 0
        pkgs.forEachIndexed { i, p ->
            onProgress(i + 1, p)
            val e = Sys.restoreAppData(p, "$dir/$p.tar.gz")
            if (e == null) ok++ else failed.add("$p: $e")
        }
        return ok to failed
    }
}
