package com.projectzest.files

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Root centre: everything here is pure logic (command builders + parsers) so it can be unit-tested on a plain JVM.
 * The screens are in RootCenterScreens.kt.
 *
 * Rules every builder follows:
 *  - anything that comes from outside (module id, package name, uid, SELinux token) is validated first and then quoted;
 *  - changes that can stop the phone from booting are reversible (flags instead of deletes, snapshots instead of edits).
 */

// ============================================================================ root status dashboard
object RootEnv {
    enum class Kind(val label: String) { MAGISK("Magisk"), KERNELSU("KernelSU"), APATCH("APatch"), UNKNOWN("?") }
    enum class Level { HIGH, WARN, INFO }

    data class Status(
        val kind: Kind,
        val version: String,
        val code: String,
        val suPath: String,
        val suVersion: String,
        val selinux: String,
        /** Magisk: the built-in Zygisk switch. KernelSU / APatch have none (a module provides it), so this is null there. */
        val zygisk: Boolean?,
        val denyEnforced: Boolean?,
        val uid: String,
    )

    data class Issue(val level: Level, val title: String, val fix: String)

    val SCRIPT: String = sh(
        """
echo "id=§(id)"
echo "magisk_v=§(magisk -v 2>/dev/null)"
echo "magisk_V=§(magisk -V 2>/dev/null)"
echo "ksud=§(ksud -V 2>/dev/null || /data/adb/ksud -V 2>/dev/null)"
echo "apd=§(apd -V 2>/dev/null || /data/adb/apd -V 2>/dev/null)"
echo "su=§(command -v su)"
echo "suv=§(su -v 2>/dev/null)"
echo "selinux=§(getenforce 2>/dev/null)"
echo "zygisk=§(magisk --sqlite "SELECT value FROM settings WHERE key='zygisk'" 2>/dev/null)"
echo "deny=§(magisk --denylist status >/dev/null 2>&1 && echo on || echo off)"
""",
    )

    fun parseKv(text: String): Map<String, String> {
        val m = HashMap<String, String>()
        for (raw in text.lineSequence()) {
            val i = raw.indexOf('=')
            if (i <= 0) continue
            m[raw.substring(0, i).trim()] = raw.substring(i + 1).trim()
        }
        return m
    }

    /** What the `su -v` text says wins over which binaries happen to exist (a leftover ksud does not make it KernelSU). */
    fun detect(kv: Map<String, String>): Kind {
        val s = (kv["suv"] ?: "").lowercase(Locale.ROOT)
        return when {
            s.contains("apatch") -> Kind.APATCH
            // "magisk" first: the text "MAGISKSU" contains "ksu"
            s.contains("magisk") -> Kind.MAGISK
            s.contains("kernelsu") || s.contains("ksu") -> Kind.KERNELSU
            !kv["apd"].isNullOrBlank() -> Kind.APATCH
            !kv["ksud"].isNullOrBlank() -> Kind.KERNELSU
            !kv["magisk_V"].isNullOrBlank() || !kv["magisk_v"].isNullOrBlank() -> Kind.MAGISK
            else -> Kind.UNKNOWN
        }
    }

    fun parseStatus(kv: Map<String, String>): Status {
        val kind = detect(kv)
        val (ver, code) = when (kind) {
            Kind.MAGISK -> (kv["magisk_v"] ?: "").substringBefore(':') to (kv["magisk_V"] ?: "")
            Kind.KERNELSU -> (kv["ksud"] ?: "") to (kv["ksud"] ?: "").filter { it.isDigit() }
            Kind.APATCH -> (kv["apd"] ?: "") to (kv["apd"] ?: "").filter { it.isDigit() }
            Kind.UNKNOWN -> "" to ""
        }
        val zy: Boolean? = if (kind == Kind.MAGISK) (kv["zygisk"] ?: "").contains("value=1") else null
        val deny: Boolean? = if (kind == Kind.MAGISK) kv["deny"] == "on" else null
        return Status(
            kind, ver, code, kv["su"] ?: "", kv["suv"] ?: "", kv["selinux"] ?: "", zy, deny,
            (kv["id"] ?: "").substringBefore(' '),
        )
    }

    fun collect(): Status = parseStatus(parseKv(Shell.run(SCRIPT, true).out))

    private val ZYGISK_PROVIDERS = listOf("zygisksu", "zygisk_next", "zygisk-next", "rezygisk", "neozygisk", "zygisknext")

    /** On KernelSU / APatch Zygisk comes from a module. */
    fun isZygiskProvider(m: ModMgr.Mod): Boolean {
        val id = m.id.lowercase(Locale.ROOT)
        val n = m.name.lowercase(Locale.ROOT)
        return ZYGISK_PROVIDERS.any { id.contains(it) } || n.contains("zygisk next") || n.contains("rezygisk")
    }

    /** Looks for the usual reasons "it does not work" and says what to do about each one. */
    fun diagnose(
        s: Status, mods: List<ModMgr.Mod>, deny: List<DenyList.Entry>, zilePkg: String, companion: Boolean,
    ): List<Issue> {
        val out = ArrayList<Issue>()
        if (s.kind == Kind.UNKNOWN) {
            out.add(Issue(Level.HIGH,
                tr("Root works, but no root manager was recognised", "الروت شغّال بس مش عارف أتعرّف على مدير الروت"),
                tr("Open the Magisk / KernelSU / APatch app and check that it is installed and running.", "افتح تطبيق Magisk أو KernelSU أو APatch وتأكد إنه متثبّت وشغّال.")))
        }
        if (s.suPath.isBlank()) {
            out.add(Issue(Level.HIGH,
                tr("su was not found in PATH", "أمر su مش موجود في PATH"),
                tr("Some tools call plain su. Reinstall or repair the root manager.", "بعض الأدوات بتنده على su مباشرة. أعد تثبيت مدير الروت أو أصلحه.")))
        }
        val se = s.selinux.lowercase(Locale.ROOT)
        if (se == "permissive") {
            out.add(Issue(Level.WARN,
                tr("SELinux is Permissive", "SELinux على وضع Permissive"),
                tr("Apps are not confined. Switch back with: setenforce 1 (SELinux viewer has a button), unless a module needs it.", "التطبيقات مش متقيّدة. ارجع بـ setenforce 1 (في عارض SELinux زرار)، إلا لو موديول محتاجه.")))
        } else if (se.isNotEmpty() && se != "enforcing") {
            out.add(Issue(Level.WARN,
                tr("SELinux state is \"${s.selinux}\"", "حالة SELinux هي \"${s.selinux}\""),
                tr("Expected Enforcing. Check the kernel and the ROM.", "المفروض تكون Enforcing. افحص الكيرنل والروم.")))
        }

        val active = mods.filter { !it.disabled && !it.remove }
        val zyUsers = active.filter { it.zygisk }
        if (s.kind == Kind.MAGISK) {
            if (s.zygisk == false && zyUsers.isNotEmpty()) {
                out.add(Issue(Level.HIGH,
                    tr("${zyUsers.size} module(s) need Zygisk but it is off: ${zyUsers.joinToString { it.id }}", "${zyUsers.size} موديول محتاج Zygisk وهو مطفي: ${zyUsers.joinToString { it.id }}"),
                    tr("Magisk > Settings > Zygisk > on, then reboot.", "Magisk > Settings > Zygisk > شغّله وبعدين ريبوت.")))
            }
            if (s.denyEnforced == true && s.zygisk == false) {
                out.add(Issue(Level.HIGH,
                    tr("DenyList is on but Zygisk is off, so nothing is hidden", "الـ DenyList شغّال بس Zygisk مطفي، يعني مفيش حاجة بتتخفي"),
                    tr("Turn Zygisk on (and reboot) or turn DenyList off.", "شغّل Zygisk (وريبوت) أو اطفي الـ DenyList.")))
            }
            val c = s.code.toIntOrNull()
            if (c != null && c in 1..23999) {
                out.add(Issue(Level.WARN,
                    tr("Old Magisk (${s.version}). Module install and DenyList commands may be missing", "ماجيسك قديم (${s.version}). أوامر تثبيت الموديول والـ DenyList ممكن تكون ناقصة"),
                    tr("Update Magisk to 24 or newer.", "حدّث Magisk لـ 24 أو أحدث.")))
            }
            if (deny.any { it.pkg == zilePkg }) {
                out.add(Issue(Level.HIGH,
                    tr("Zile is in the DenyList, so root is hidden from Zile itself", "Zile نفسه في الـ DenyList، يعني الروت مخفي عنه"),
                    tr("Remove it in the DenyList screen.", "شيله من شاشة الـ DenyList.")))
            }
        } else if (s.kind == Kind.KERNELSU || s.kind == Kind.APATCH) {
            if (zyUsers.isNotEmpty() && active.none { isZygiskProvider(it) }) {
                out.add(Issue(Level.HIGH,
                    tr("${zyUsers.size} module(s) need Zygisk but no Zygisk provider module is active", "${zyUsers.size} موديول محتاج Zygisk ومفيش موديول بيوفّره شغّال"),
                    tr("Install and enable Zygisk Next or ReZygisk, then reboot.", "ثبّت وفعّل Zygisk Next أو ReZygisk وبعدين ريبوت.")))
            }
        }
        val removing = mods.count { it.remove }
        if (removing > 0) {
            out.add(Issue(Level.INFO,
                tr("$removing module(s) will be removed at the next reboot", "$removing موديول هيتشال في الريبوت الجاي"),
                tr("Undo it in Module manager before rebooting if that was a mistake.", "لو دي غلطة ألغيها من مدير الموديولات قبل الريبوت.")))
        }
        val off = mods.count { it.disabled }
        if (off > 0) {
            out.add(Issue(Level.INFO,
                tr("$off module(s) are disabled", "$off موديول معطّل"),
                tr("Fine if you did it on purpose. The Emergency button also does this.", "عادي لو أنت عملتها. زرار الطوارئ بيعمل كده كمان.")))
        }
        if (!companion) {
            out.add(Issue(Level.INFO,
                tr("Zile Companion module is not installed", "موديول Zile المرافق مش متثبّت"),
                tr("It gives Zile its extra permissions at every boot. Install it from Module manager.", "بيدّي Zile صلاحياته الإضافية مع كل إقلاع. ثبّته من مدير الموديولات.")))
        }
        return out
    }
}

// ============================================================================ module manager
object ModMgr {
    const val DIR = "/data/adb/modules"
    const val COMPANION_ID = "zile-companion"
    const val COMPANION_ASSET = "zile-companion.zip"

    data class Mod(
        val id: String,
        val name: String,
        val version: String,
        val author: String,
        val desc: String,
        val disabled: Boolean,
        val remove: Boolean,
        val zygisk: Boolean,
        val hasAction: Boolean,
    )

    data class ZipInfo(val id: String, val name: String, val version: String, val error: String?)

    private val ID_RE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")

    /** Module ids go into paths and shell text, so only plain characters are accepted (no slash, no dots-only, no spaces). */
    fun validId(id: String): Boolean = ID_RE.matches(id) && id != "." && id != ".."

    /** A path inside a module folder: relative, no `..`. */
    fun validRel(rel: String): Boolean =
        rel.isNotEmpty() && !rel.startsWith("/") && !rel.split('/').any { it == ".." } && !rel.contains('\n')

    val LIST_SCRIPT: String = sh(
        """
for d in $DIR/*/; do
  d=§{d%/}
  [ -d "§d" ] || continue
  echo "@@§{d##*/}"
  [ -e "§d/disable" ] && echo "#disable=1"
  [ -e "§d/remove" ] && echo "#remove=1"
  [ -d "§d/zygisk" ] && echo "#zygisk=1"
  [ -f "§d/action.sh" ] && echo "#action=1"
  cat "§d/module.prop" 2>/dev/null
  echo
done
true
""",
    )

    fun parseProps(text: String): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        for (raw in text.lineSequence()) {
            val l = raw.trimEnd('\r')
            if (l.startsWith("#") || !l.contains('=')) continue
            m[l.substringBefore('=').trim()] = l.substringAfter('=').trim()
        }
        return m
    }

    fun parseList(text: String): List<Mod> {
        val out = ArrayList<Mod>()
        var id: String? = null
        var disabled = false
        var remove = false
        var zy = false
        var action = false
        val props = StringBuilder()
        fun flush() {
            val i = id ?: return
            val p = parseProps(props.toString())
            out.add(Mod(i, p["name"]?.ifBlank { null } ?: i, p["version"] ?: "", p["author"] ?: "", p["description"] ?: "", disabled, remove, zy, action))
        }
        for (raw in text.lineSequence()) {
            val l = raw.trimEnd('\r')
            when {
                l.startsWith("@@") -> {
                    flush()
                    id = l.substring(2).trim()
                    disabled = false; remove = false; zy = false; action = false
                    props.setLength(0)
                }
                id != null && l == "#disable=1" -> disabled = true
                id != null && l == "#remove=1" -> remove = true
                id != null && l == "#zygisk=1" -> zy = true
                id != null && l == "#action=1" -> action = true
                id != null -> props.append(l).append('\n')
            }
        }
        flush()
        return out.filter { validId(it.id) }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun list(): List<Mod> = parseList(Shell.run(LIST_SCRIPT, true).out)

    fun setDisabled(id: String, disabled: Boolean): String? {
        if (!validId(id)) return "bad module id"
        val f = Shell.q("$DIR/$id/disable")
        return Shell.run(if (disabled) "touch $f" else "rm -f $f", true).errText()
    }

    /**
     * "Delete" = the `remove` flag. The root manager runs the module's uninstall.sh and deletes the folder at the next boot.
     * rm -rf would skip uninstall.sh and cannot be undone, so it is not used.
     */
    fun markRemove(id: String, on: Boolean): String? {
        if (!validId(id)) return "bad module id"
        val f = Shell.q("$DIR/$id/remove")
        return Shell.run(if (on) "touch $f" else "rm -f $f", true).errText()
    }

    data class FileRow(val rel: String, val isDir: Boolean)

    fun filesCommand(id: String): String? {
        if (!validId(id)) return null
        return "cd ${Shell.q("$DIR/$id")} && { find . -mindepth 1 -maxdepth 4 -type d | sed 's/^/d /'; " +
            "find . -mindepth 1 -maxdepth 4 ! -type d | sed 's/^/f /'; } 2>/dev/null | head -n 800"
    }

    fun parseFiles(text: String): List<FileRow> =
        text.lineSequence().mapNotNull { l ->
            if (l.length < 4 || l[1] != ' ') return@mapNotNull null
            val rel = l.substring(2).removePrefix("./")
            if (!validRel(rel)) null else FileRow(rel, l[0] == 'd')
        }.sortedBy { it.rel }.toList()

    fun files(id: String): List<FileRow> {
        val c = filesCommand(id) ?: return emptyList()
        return parseFiles(Shell.run(c, true).out)
    }

    fun filePath(id: String, rel: String): String? = if (validId(id) && validRel(rel)) "$DIR/$id/$rel" else null

    fun logCommand(id: String): String? {
        if (!validId(id)) return null
        val d = Shell.q("$DIR/$id")
        return sh(
            "cd $d 2>/dev/null || exit 1\n" +
                "echo '== module.prop'; cat module.prop 2>/dev/null\n" +
                "for f in §(find . -maxdepth 3 -name '*.log' 2>/dev/null | head -n 5); do echo; echo \"== §f\"; tail -n 80 \"§f\"; done\n" +
                "echo; echo '== logcat'; logcat -d 2>/dev/null | grep -i -F -- ${Shell.q(id)} | tail -n 80\n" +
                "true\n",
        )
    }

    fun log(id: String): String = logCommand(id)?.let { Shell.run(it, true).out } ?: "bad module id"

    fun actionCommand(id: String): String? =
        if (validId(id)) "cd ${Shell.q("$DIR/$id")} && sh ./action.sh 2>&1" else null

    // ---- install from a zip
    fun readZip(file: File): ZipInfo {
        return try {
            ZipFile(file).use { z ->
                val names = z.entries().asSequence().map { it.name }.toList()
                val bad = names.firstOrNull { it.startsWith("/") || it.split('/').contains("..") }
                val entry = z.getEntry("module.prop")
                when {
                    bad != null -> ZipInfo("", "", "", tr("Unsafe path inside the zip: $bad", "مسار مش آمن جوه الـ zip: $bad"))
                    entry == null -> ZipInfo("", "", "", tr("No module.prop at the root of the zip: this is not a module", "مفيش module.prop في جذر الـ zip: ده مش موديول"))
                    else -> {
                        val p = parseProps(z.getInputStream(entry).bufferedReader().readText())
                        val id = p["id"] ?: ""
                        if (!validId(id)) ZipInfo("", "", "", tr("module.prop has no valid id", "الـ module.prop مفيهوش id صالح"))
                        else ZipInfo(id, p["name"] ?: id, p["version"] ?: "", null)
                    }
                }
            }
        } catch (e: Exception) {
            ZipInfo("", "", "", e.message ?: "not a zip")
        }
    }

    /** The command that installs [zip] (already readable by root) with the manager's own installer, so customize.sh runs normally. */
    fun installCommand(kind: RootEnv.Kind, zip: String): String? {
        val z = Shell.q(zip)
        return when (kind) {
            RootEnv.Kind.MAGISK -> "magisk --install-module $z"
            RootEnv.Kind.KERNELSU -> sh("K=§(command -v ksud || echo /data/adb/ksud); \"§K\" module install $z")
            RootEnv.Kind.APATCH -> sh("K=§(command -v apd || echo /data/adb/apd); \"§K\" module install $z")
            RootEnv.Kind.UNKNOWN -> null
        }
    }

    fun install(kind: RootEnv.Kind, zip: File): ShellResult {
        val tmp = "/data/local/tmp/zile-install-${System.currentTimeMillis()}.zip"
        val cmd = installCommand(kind, tmp) ?: return ShellResult(-1, "", tr("No root manager recognised", "مدير الروت مش متعرّف عليه"))
        val q = Shell.q(tmp)
        return Shell.run(
            sh("cp ${Shell.q(zip.absolutePath)} $q && chmod 644 $q && ($cmd) 2>&1; r=§?; rm -f $q; exit §r"),
            true,
        )
    }

    fun saveLog(base: String, title: String, text: String): String? = runCatching {
        val dir = File(File(base, "ZestFiles"), "modlogs").also { it.mkdirs() }
        val safe = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
        val f = File(dir, "${stamp()}-$safe.log")
        f.writeText(text)
        f.absolutePath
    }.getOrNull()

    fun companionInstalled(mods: List<Mod>): Boolean = mods.any { it.id == COMPANION_ID }
}

// ============================================================================ superuser manager (Magisk database)
object SuMgr {
    const val DENY = 1
    const val ALLOW = 2

    data class Policy(val uid: Int, val policy: Int, val until: Long, val logging: Boolean, val notification: Boolean) {
        val allowed: Boolean get() = policy == ALLOW
    }

    data class AppRow(val uid: Int, val pkgs: List<String>)

    fun sql(q: String): String = "magisk --sqlite ${Shell.q(q)}"

    val LIST_SQL = "SELECT uid,policy,until,logging,notification FROM policies"

    fun parsePolicies(text: String): List<Policy> {
        val out = ArrayList<Policy>()
        for (l in text.lineSequence()) {
            if (!l.contains("uid=")) continue
            val m = HashMap<String, String>()
            l.split('|').forEach { part ->
                val i = part.indexOf('=')
                if (i > 0) m[part.substring(0, i).trim()] = part.substring(i + 1).trim()
            }
            val uid = m["uid"]?.toIntOrNull() ?: continue
            out.add(Policy(uid, m["policy"]?.toIntOrNull() ?: DENY, m["until"]?.toLongOrNull() ?: 0L, m["logging"] == "1", m["notification"] == "1"))
        }
        return out.sortedWith(compareByDescending<Policy> { it.allowed }.thenBy { it.uid })
    }

    /** `pm list packages -U` lines: "package:com.x uid:10123". */
    fun parsePkgUids(text: String): List<Pair<String, Int>> =
        text.lineSequence().mapNotNull { l ->
            val m = Regex("^package:(\\S+)\\s+uid:(\\d+)").find(l.trim()) ?: return@mapNotNull null
            m.groupValues[1] to m.groupValues[2].toInt()
        }.toList()

    fun grantSql(uid: Int, allow: Boolean): String =
        "INSERT OR REPLACE INTO policies (uid,policy,until,logging,notification) VALUES($uid,${if (allow) ALLOW else DENY},0,1,1)"

    fun forgetSql(uid: Int): String = "DELETE FROM policies WHERE uid=$uid"

    /** Zile must not take root away from itself: there would be no way back inside the app. */
    fun canChange(uid: Int, ownUid: Int): Boolean = uid != ownUid && uid > 0

    fun list(): List<Policy> = parsePolicies(Shell.run(sql(LIST_SQL), true).out)

    fun packages(): List<Pair<String, Int>> = parsePkgUids(Shell.run("pm list packages -U", false).out)

    fun set(uid: Int, allow: Boolean): String? = Shell.run(sql(grantSql(uid, allow)), true).errText()

    fun forget(uid: Int): String? = Shell.run(sql(forgetSql(uid)), true).errText()
}

// ============================================================================ DenyList
object DenyList {
    data class Entry(val pkg: String, val proc: String)

    private val NAME_RE = Regex("^[A-Za-z0-9._:-]{1,255}$")
    fun validName(s: String): Boolean = NAME_RE.matches(s)

    const val LIST_CMD = "magisk --denylist ls 2>&1 || magiskhide ls 2>&1"

    fun parse(text: String): List<Entry> =
        text.lineSequence().mapNotNull { l ->
            val t = l.trim()
            if (t.isEmpty() || t.contains(' ')) return@mapNotNull null
            val pkg = t.substringBefore('|')
            val proc = if (t.contains('|')) t.substringAfter('|') else pkg
            if (validName(pkg) && validName(proc)) Entry(pkg, proc) else null
        }.distinct().toList()

    fun addCommand(pkg: String): String? = if (validName(pkg)) "magisk --denylist add ${Shell.q(pkg)} 2>&1" else null
    fun removeCommand(e: Entry): String? =
        if (validName(e.pkg) && validName(e.proc)) "magisk --denylist rm ${Shell.q(e.pkg)} ${Shell.q(e.proc)} 2>&1" else null

    fun enforceCommand(on: Boolean) = "magisk --denylist ${if (on) "enable" else "disable"} 2>&1"

    fun list(): List<Entry> = parse(Shell.run(LIST_CMD, true).out)

    fun run(cmd: String?): String? {
        if (cmd == null) return "bad name"
        val r = Shell.run(cmd, true)
        return if (r.ok) null else (r.out.ifBlank { r.err }.ifBlank { "exit ${r.code}" }).trim().lines().first()
    }

    /** Package names with how many processes are hidden. */
    fun group(list: List<Entry>): List<Pair<String, Int>> =
        list.groupBy { it.pkg }.map { it.key to it.value.size }.sortedBy { it.first }
}

// ============================================================================ root logs
object RootLogs {
    data class SuLog(val uid: String, val pkg: String, val cmd: String, val action: Int, val time: Long)

    const val SU_SQL = "SELECT from_uid,package_name,command,action,time FROM logs ORDER BY time DESC LIMIT 200"

    private val SPLIT = Regex("\\|(?=(?:from_uid|package_name|command|action|time)=)")

    fun parseSuLogs(text: String): List<SuLog> {
        val rows = ArrayList<String>()
        for (l in text.lineSequence()) {
            if (l.startsWith("from_uid=")) rows.add(l)
            else if (rows.isNotEmpty() && l.isNotEmpty()) rows[rows.size - 1] = rows.last() + "\n" + l   // a command that contains a line break
        }
        return rows.map { row ->
            val m = HashMap<String, String>()
            row.split(SPLIT).forEach { p ->
                val i = p.indexOf('=')
                if (i > 0) m[p.substring(0, i)] = p.substring(i + 1)
            }
            SuLog(m["from_uid"] ?: "", m["package_name"] ?: "", (m["command"] ?: "").trim(), m["action"]?.toIntOrNull() ?: 0, m["time"]?.toLongOrNull() ?: 0L)
        }
    }

    /** Magisk stores seconds or milliseconds depending on the version. */
    fun fmtTime(t: Long): String {
        if (t <= 0) return "-"
        val ms = if (t > 100_000_000_000L) t else t * 1000
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))
    }

    fun actionText(a: Int): String = when (a) {
        SuMgr.ALLOW -> tr("allowed", "مسموح")
        SuMgr.DENY -> tr("denied", "مرفوض")
        else -> "?"
    }

    fun suLogs(): List<SuLog> = parseSuLogs(Shell.run(SuMgr.sql(SU_SQL), true).out)

    fun managerLogCommand(kind: RootEnv.Kind): String = when (kind) {
        RootEnv.Kind.MAGISK -> "{ logcat -d -s Magisk:V 2>/dev/null; [ -f /cache/magisk.log ] && cat /cache/magisk.log; } | tail -n 400"
        RootEnv.Kind.KERNELSU -> "dmesg 2>/dev/null | grep -i -E 'kernelsu|ksu' | tail -n 300"
        RootEnv.Kind.APATCH -> "dmesg 2>/dev/null | grep -i -E 'apatch|kpatch|kernelpatch' | tail -n 300"
        RootEnv.Kind.UNKNOWN -> "logcat -d -s Magisk:V su:V 2>/dev/null | tail -n 300"
    }

    fun managerLog(kind: RootEnv.Kind): String = Shell.run(managerLogCommand(kind), true).out.ifBlank { tr("(empty)", "(فاضي)") }
}

// ============================================================================ emergency button
object Panic {
    const val STATE = "/data/adb/zile-panic-state.txt"
    const val ROOT_COPY = "/data/adb/zile-rescue.sh"
    const val FILE_NAME = "zile-rescue.sh"

    data class Counts(val modules: Int, val scripts: Int)

    /**
     * Turns off every module (the `disable` flag) and, optionally, every boot script (chmod 644).
     * What was on is written to STATE first, so [restoreScript] can turn back exactly that and nothing else.
     * A second press never overwrites the list with an empty one: new entries are merged in.
     */
    fun disableAllScript(includeScripts: Boolean): String = sh(
        """
mkdir -p /data/adb
T=/data/adb/zile-panic.tmp
: > §T
NM=0; NS=0
for d in ${ModMgr.DIR}/*/; do
  d=§{d%/}
  [ -d "§d" ] || continue
  [ -e "§d/disable" ] && continue
  echo "m:§{d##*/}" >> §T
  touch "§d/disable"
  NM=§((NM+1))
done
""" + (if (includeScripts) """
for f in /data/adb/service.d/* /data/adb/post-fs-data.d/*; do
  [ -f "§f" ] && [ -x "§f" ] || continue
  echo "s:§f" >> §T
  chmod 644 "§f"
  NS=§((NS+1))
done
""" else "") + """
if [ -s §T ]; then
  cat §T >> $STATE
  sort -u $STATE > $STATE.new && mv $STATE.new $STATE
fi
rm -f §T
echo "modules=§NM"
echo "scripts=§NS"
""",
    )

    fun restoreScript(): String = sh(
        """
[ -f $STATE ] || { echo "no saved state" >&2; exit 1; }
NM=0; NS=0
while IFS= read -r l; do
  case "§l" in
    m:*) rm -f "${ModMgr.DIR}/§{l#m:}/disable"; NM=§((NM+1));;
    s:*) [ -f "§{l#s:}" ] && { chmod 755 "§{l#s:}"; NS=§((NS+1)); };;
  esac
done < $STATE
rm -f $STATE
echo "modules=§NM"
echo "scripts=§NS"
""",
    )

    fun parseCounts(out: String): Counts {
        val kv = RootEnv.parseKv(out)
        return Counts(kv["modules"]?.toIntOrNull() ?: 0, kv["scripts"]?.toIntOrNull() ?: 0)
    }

    /** (modules, scripts) waiting in the saved state. */
    fun parseState(text: String): Counts =
        Counts(text.lineSequence().count { it.startsWith("m:") }, text.lineSequence().count { it.startsWith("s:") })

    fun readState(): Counts = parseState(Shell.run("cat $STATE 2>/dev/null", true).out)

    /**
     * Standalone script for the case where the phone does not boot: run it from the recovery terminal or `adb shell`.
     * Default: modules + boot scripts off. With the argument `hard` it also creates Magisk's own "disable everything" file
     * (this file is Magisk-specific; other managers ignore it).
     */
    fun rescueScript(): String = sh(
        """#!/system/bin/sh
# Zile rescue script. Ends a bootloop caused by a Magisk / KernelSU / APatch module or a boot script.
#
# How to run it (pick one):
#   adb shell sh /data/adb/zile-rescue.sh          (phone in recovery with /data mounted, or booted)
#   TWRP > Advanced > Terminal:  sh /sdcard/ZestFiles/zile-rescue.sh   (only if /data is decrypted)
# Last resort: add the word  hard  after the script name. That also asks Magisk to start without root at all.
# To undo "hard": delete /cache/.disable_magisk and /data/cache/.disable_magisk.
#
# Nothing is deleted. A module is only turned off by an empty file called "disable" inside its folder:
# remove that file (or use Zile > Emergency > Restore) to turn the module on again.

D=/data/adb
if [ ! -d §D/modules ]; then
  echo "§D/modules not found. Mount /data first (in TWRP: Mount > Data, and enter your PIN if asked)."
  exit 1
fi
n=0
for m in §D/modules/*/; do
  [ -d "§m" ] || continue
  touch "§{m}disable" && n=§((n+1))
done
echo "modules turned off: §n"
s=0
for f in §D/service.d/* §D/post-fs-data.d/*; do
  [ -f "§f" ] || continue
  chmod 644 "§f" && s=§((s+1))
done
echo "boot scripts turned off: §s"
if [ "§1" = "hard" ]; then
  touch /cache/.disable_magisk 2>/dev/null
  touch /data/cache/.disable_magisk 2>/dev/null
  echo "hard mode: Magisk will start without root and without modules"
fi
echo "Done. Reboot now."
""",
    )

    fun rebootCommand() = "svc power reboot || reboot"
}

// ============================================================================ SELinux live editor (dangerous: confirm + automatic rollback)
object SePolicy {
    const val BAK = "/data/local/tmp/zile-policy.bak"
    const val PID = "/data/local/tmp/zile-policy.pid"
    const val MIN_SECONDS = 15
    const val MAX_SECONDS = 300
    val TIMEOUTS = listOf(30, 60, 120)

    private val VERBS = setOf("allow", "auditallow", "dontaudit", "permissive")
    private val TOKEN = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private const val MAX_PERMS = 12

    /** Permissions that give a lot of power. The confirm dialog names them. */
    val SCARY_PERMS = setOf(
        "load_policy", "setenforce", "setcheckreqprot", "setbool", "sys_admin", "sys_module", "sys_rawio",
        "mac_admin", "mac_override", "dac_override", "dac_read_search", "sys_ptrace", "module_load",
    )

    data class Parsed(val rules: List<String>, val error: String?)

    /**
     * Accepts `allow src tgt cls perm`, the audit2allow style `allow src tgt:cls { p1 p2 };` and `permissive type`.
     * No wildcards, no braces other than that one permission set, one line, so a typo cannot open everything.
     * Several permissions become several rules.
     */
    fun parse(input: String): Parsed {
        val t = input.trim()
        if (t.isEmpty()) return Parsed(emptyList(), tr("Type or paste a rule", "اكتب أو الصق قاعدة"))
        if (t.contains('\n') || t.contains('\r')) return Parsed(emptyList(), tr("One rule at a time", "قاعدة واحدة في المرة"))
        val tokens = t.replace(";", " ").replace(":", " ").replace("{", " ").replace("}", " ").trim().split(Regex("\\s+"))
        val verb = tokens[0].lowercase(Locale.ROOT)
        if (verb !in VERBS) return Parsed(emptyList(), tr("Only allow, auditallow, dontaudit and permissive are accepted", "المقبول بس allow وauditallow وdontaudit وpermissive"))
        if (tokens.any { !TOKEN.matches(it) }) {
            return Parsed(emptyList(), tr("Only letters, digits and _ are allowed (no * and no other symbols)", "مسموح بس حروف وأرقام و _ (من غير * ولا رموز تانية)"))
        }
        if (verb == "permissive") {
            return if (tokens.size == 2) Parsed(listOf("permissive ${tokens[1]}"), null)
            else Parsed(emptyList(), tr("Use: permissive <type>", "الصيغة: permissive <type>"))
        }
        if (tokens.size < 5) return Parsed(emptyList(), tr("Use: $verb <source> <target> <class> <permission>", "الصيغة: $verb <source> <target> <class> <permission>"))
        val perms = tokens.drop(4)
        if (perms.size > MAX_PERMS) return Parsed(emptyList(), tr("At most $MAX_PERMS permissions per rule", "أقصى حد $MAX_PERMS صلاحية في القاعدة"))
        return Parsed(perms.map { "$verb ${tokens[1]} ${tokens[2]} ${tokens[3]} $it" }, null)
    }

    fun scary(rules: List<String>): List<String> =
        rules.mapNotNull { it.split(' ').getOrNull(4) }.filter { it in SCARY_PERMS }.distinct()

    fun clampSeconds(s: Int): Int = s.coerceIn(MIN_SECONDS, MAX_SECONDS)

    private val FIND_MP = """
MP=§(command -v magiskpolicy)
if [ -z "§MP" ]; then
  for c in /data/adb/ksu/bin/magiskpolicy /data/adb/ap/bin/magiskpolicy; do
    [ -x "§c" ] && MP=§c && break
  done
fi
[ -n "§MP" ] || { echo "magiskpolicy not found" >&2; exit 2; }
"""

    /**
     * 1. snapshot the live kernel policy  2. apply the rules  3. start a detached timer that loads the snapshot back.
     * The timer lives in root's shell, not in Zile, so it still fires if Zile is closed or the phone freezes.
     * Exit codes: 2 no magiskpolicy, 3 no snapshot, 4 the rules were rejected (the snapshot is loaded back at once).
     */
    fun applyScript(rules: List<String>, seconds: Int): String {
        val args = rules.joinToString(" ") { Shell.q(it) }
        val sec = clampSeconds(seconds)
        return sh(
            FIND_MP + """
mkdir -p /data/local/tmp
cat /sys/fs/selinux/policy > $BAK 2>/dev/null
[ -s $BAK ] || { echo "cannot snapshot the live policy" >&2; exit 3; }
OUT=§("§MP" --live $args 2>&1)
RC=§?
if [ "§RC" != "0" ] || echo "§OUT" | grep -qiE 'not exist|error|fail|invalid|unknown'; then
  "§MP" --load $BAK --live >/dev/null 2>&1
  echo "§OUT" >&2
  exit 4
fi
rm -f $PID
nohup sh -c 'sleep "§1"; "§2" --load "§3" --live; rm -f "§4"' sh $sec "§MP" $BAK $PID >/dev/null 2>&1 &
echo "§! §(( §(date +%s) + $sec ))" > $PID
echo applied
""",
        )
    }

    /** Keep the change: stop the timer, drop the snapshot. */
    fun keepScript(): String = sh("[ -f $PID ] && kill §(cut -d' ' -f1 $PID) 2>/dev/null; rm -f $PID $BAK; echo kept")

    /** Revert right now from the snapshot. */
    fun revertScript(): String = sh(
        FIND_MP + """
[ -s $BAK ] || { echo "no snapshot to go back to" >&2; exit 3; }
[ -f $PID ] && kill §(cut -d' ' -f1 $PID) 2>/dev/null
"§MP" --load $BAK --live || exit 4
rm -f $PID $BAK
echo reverted
""",
    )

    /** "pending <pid> <deadline> <now>" while a rollback timer is alive, nothing otherwise. */
    val STATUS_SCRIPT: String = sh(
        "if [ -f $PID ]; then read p d < $PID; if kill -0 §p 2>/dev/null; then echo \"pending §p §d §(date +%s)\"; else rm -f $PID; fi; fi; true",
    )

    /** Seconds left, or null when nothing is pending. */
    fun parsePending(out: String): Int? {
        val l = out.lineSequence().firstOrNull { it.startsWith("pending ") } ?: return null
        val p = l.trim().split(' ')
        if (p.size < 4) return null
        val deadline = p[2].toLongOrNull() ?: return null
        val now = p[3].toLongOrNull() ?: return null
        return (deadline - now).toInt().coerceAtLeast(0)
    }

    fun pending(): Int? = parsePending(Shell.run(STATUS_SCRIPT, true).out)

    fun run(script: String): String? {
        val r = Shell.run(script, true)
        return if (r.ok) null else (r.err.ifBlank { r.out }.ifBlank { "exit ${r.code}" }).trim().lines().first()
    }
}
