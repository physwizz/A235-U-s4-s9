package com.projectzest.files

import android.media.MediaDrm
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * The four "easy" tools from the roadmap (ideas 39, 49, 58 and 74):
 * app freeze groups, device integrity (Widevine), filesystem check and shareable config.
 * Parsers and builders take plain text, so they are covered by plain JVM tests (FreezeToolsTest).
 */

// ============================================================================ 39: app freeze groups
object FreezeGroups {
    /** Freezing any of these would break the phone or lock the user out of this app. */
    private val NEVER = setOf(
        "android", "com.projectzest.files", "com.android.systemui", "com.android.settings",
        "com.android.phone", "com.android.shell", "com.android.permissioncontroller",
        "com.android.packageinstaller", "com.android.server.telecom",
    )
    private val PKG = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$""")

    fun isProtected(pkg: String) = pkg in NEVER || pkg.startsWith("com.android.providers.")

    fun validName(n: String) = n.trim().isNotEmpty() && n.trim().length <= 40 && !n.contains('\n')

    fun cleanPkgs(list: List<String>): List<String> = list.map { it.trim() }.filter { PKG.matches(it) }.distinct()

    fun parse(text: String): Map<String, List<String>> {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            if (!validName(name)) continue
            val a = o.optJSONArray(name) ?: continue
            val pkgs = cleanPkgs((0 until a.length()).map { a.optString(it) })
            out[name.trim()] = pkgs
        }
        return out.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    fun toJson(groups: Map<String, List<String>>): String {
        val o = JSONObject()
        for ((k, v) in groups) o.put(k, JSONArray(v))
        return o.toString()
    }

    /** Result of one "OK pkg" / "FAIL pkg" line per package. */
    fun parseBatch(out: String): Pair<Int, List<String>> {
        var ok = 0
        val failed = ArrayList<String>()
        for (line in out.lineSequence()) {
            val l = line.trim()
            when {
                l.startsWith("OK ") -> ok++
                l.startsWith("FAIL ") -> failed.add(l.removePrefix("FAIL ").trim())
            }
        }
        return ok to failed
    }

    fun batchScript(pkgs: List<String>, freeze: Boolean): String {
        val safe = cleanPkgs(pkgs).filter { !isProtected(it) }
        if (safe.isEmpty()) return "true"
        val cmd = if (freeze) "pm disable-user --user 0" else "pm enable"
        return "for p in ${safe.joinToString(" ") { Shell.q(it) }}; do $cmd \"\$p\" >/dev/null 2>&1 && echo \"OK \$p\" || echo \"FAIL \$p\"; done"
    }

    /** Returns null when everything worked, otherwise a short error text. */
    fun apply(pkgs: List<String>, freeze: Boolean): String? {
        val r = Shell.run(batchScript(pkgs, freeze), true)
        val (_, failed) = parseBatch(r.out)
        return if (failed.isNotEmpty()) tr("Failed for: ${failed.joinToString(", ")}", "فشل مع: ${failed.joinToString("، ")}")
        else r.errText()
    }
}

// ============================================================================ 58: filesystem check and repair
object FsCheck {
    /** name = partition name, dev = real block device, mounted = in use right now (mount or device-mapper). */
    data class Part(val name: String, val dev: String, val fs: String, val mounted: Boolean, val opts: String)

    enum class Mode { CHECK, REPAIR }

    private val EXT = setOf("ext2", "ext3", "ext4")
    private val FAT = setOf("vfat", "fat", "fat32", "msdos")
    val SUPPORTED = EXT + FAT + setOf("f2fs", "erofs")

    /** One line per partition: "name|device|fstype|mountflag|mountoptions". Flag 0 = free, anything else = in use. */
    const val LIST_SCRIPT =
        "for d in /dev/block/by-name/*; do [ -e \"\$d\" ] || continue; r=\$(readlink -f \"\$d\"); n=\$(basename \"\$d\"); " +
            "t=\$(blkid -s TYPE -o value \"\$r\" 2>/dev/null); " +
            "l=\$(grep -m1 -E \"^(\$r|\$d) \" /proc/mounts); o=\$(echo \"\$l\" | cut -d' ' -f4); m=0; " +
            "[ -n \"\$l\" ] && m=1; [ -z \"\$t\" ] && t=\$(echo \"\$l\" | cut -d' ' -f3); " +
            "for s in /sys/block/dm-*/slaves/\$(basename \"\$r\"); do [ -e \"\$s\" ] && m=2; done; " +
            "echo \"\$n|\$r|\$t|\$m|\$o\"; done"

    fun parseParts(text: String): List<Part> =
        text.lineSequence().mapNotNull { line ->
            val p = line.trim().split('|', limit = 5)
            if (p.size < 5 || p[0].isBlank() || !p[1].startsWith("/dev/")) return@mapNotNull null
            Part(p[0], p[1], p[2].trim().lowercase(), p[3].trim() != "0", p[4].trim())
        }.distinctBy { it.dev }.sortedBy { it.name }.toList()

    fun isSupported(fs: String) = fs.lowercase() in SUPPORTED

    /** Repair is refused for read-only filesystems. */
    fun canRepair(fs: String) = fs.lowercase() in SUPPORTED && fs.lowercase() != "erofs"

    private val DEV = Regex("""^/dev/[A-Za-z0-9_/.\-]+$""")

    /** Builds the shell command, or null for an unsupported filesystem / unsafe device path. */
    fun command(fs: String, dev: String, mode: Mode): String? {
        if (!DEV.matches(dev) || dev.contains("..")) return null
        val f = fs.lowercase()
        val d = Shell.q(dev)
        return when {
            f in EXT -> {
                val flags = if (mode == Mode.CHECK) "-f -n" else "-f -y"
                "if command -v e2fsck >/dev/null; then e2fsck $flags $d; else fsck.ext4 $flags $d; fi 2>&1"
            }
            f == "f2fs" -> "fsck.f2fs ${if (mode == Mode.CHECK) "--dry-run" else "-f -a"} $d 2>&1"
            f in FAT -> {
                val a = if (mode == Mode.CHECK) "-n" else "-a"
                val b = if (mode == Mode.CHECK) "-n" else "-y"
                "if command -v fsck.fat >/dev/null; then fsck.fat $a $d; else fsck_msdos $b $d; fi 2>&1"
            }
            f == "erofs" -> if (mode == Mode.CHECK) "fsck.erofs $d 2>&1" else null
            else -> null
        }
    }

    fun list(): List<Part> = parseParts(Shell.run(LIST_SCRIPT, true).out)

    /** Looks the partition up again right before a repair, so a stale screen can never repair a mounted one. */
    fun freshMounted(name: String): Boolean? = list().firstOrNull { it.name == name }?.mounted

    fun exitMeaning(fs: String, code: Int): String = when {
        fs.lowercase() in EXT -> when (code) {
            0 -> tr("Clean, no errors", "سليم، مفيش أخطاء")
            1 -> tr("Errors were fixed", "الأخطاء اتصلّحت")
            2 -> tr("Fixed, a reboot is needed", "اتصلّح، محتاج ريستارت")
            4 -> tr("Errors left uncorrected", "فيه أخطاء لسه موجودة")
            8 -> tr("Operational error", "خطأ في التشغيل")
            else -> tr("Exit code $code", "كود الخروج $code")
        }
        code == 0 -> tr("Clean, no errors", "سليم، مفيش أخطاء")
        else -> tr("Exit code $code (see the output)", "كود الخروج $code (شوف المخرجات)")
    }
}

// ============================================================================ 49: device integrity (Widevine)
object Integrity {
    private val WIDEVINE = UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")
    private val KEYS = listOf("securityLevel", "version", "maxHdcpLevel", "hdcpLevel", "vendor")

    /** Reads the Widevine DRM properties. Empty when the device has no Widevine. */
    @Suppress("DEPRECATION")
    fun widevineProps(): Map<String, String> = try {
        val drm = MediaDrm(WIDEVINE)
        try {
            KEYS.mapNotNull { k -> runCatching { drm.getPropertyString(k) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { k to it } }.toMap()
        } finally {
            if (Build.VERSION.SDK_INT >= 28) drm.close() else drm.release()
        }
    } catch (e: Throwable) {
        emptyMap()
    }

    fun widevineRows(p: Map<String, String>): List<QuickSys.SecRow> {
        val rows = ArrayList<QuickSys.SecRow>()
        when (p["securityLevel"]?.uppercase()) {
            "L1" -> rows.add(QuickSys.SecRow("Widevine", tr("L1 (hardware protected)", "L1 (حماية بالهاردوير)"), QuickSys.Level.OK))
            "L3" -> rows.add(QuickSys.SecRow("Widevine", tr("L3 (software only, streaming apps limit you to SD)", "L3 (سوفتوير بس، تطبيقات المشاهدة بتحدّك بجودة SD)"), QuickSys.Level.WARN))
            "L2" -> rows.add(QuickSys.SecRow("Widevine", "L2", QuickSys.Level.INFO))
            null -> rows.add(QuickSys.SecRow("Widevine", tr("Not available on this device", "مش متاح على الجهاز ده"), QuickSys.Level.WARN))
            else -> rows.add(QuickSys.SecRow("Widevine", p["securityLevel"] ?: "?", QuickSys.Level.INFO))
        }
        p["version"]?.let { rows.add(QuickSys.SecRow(tr("Widevine version", "إصدار Widevine"), it, QuickSys.Level.INFO)) }
        p["maxHdcpLevel"]?.let { rows.add(QuickSys.SecRow(tr("Max HDCP level", "أعلى مستوى HDCP"), it, QuickSys.Level.INFO)) }
        return rows
    }

    /** The DRM query (MediaDrm, can take a moment) and the shell reads are independent, so they run at the same time. */
    fun rows(): List<QuickSys.SecRow> {
        val (widevine, system) = Shell.both({ widevineRows(widevineProps()) }, { QuickSys.security() })
        return widevine + system
    }
}

// ============================================================================ 74: shareable Zest config
object ConfigShare {
    const val TYPE = "zest-files-config"
    const val FILE_NAME = "zest_files_config.json"
    private const val MAX_CHARS = 200_000
    private const val MAX_ITEMS = 500
    private const val MAX_LINE = 2000

    data class Parsed(val aliases: List<String>, val snippets: List<String>, val groups: Map<String, List<String>>) {
        val count: Int get() = aliases.size + snippets.size + groups.size
    }

    fun build(aliases: List<String>, snippets: List<String>, groups: Map<String, List<String>>): String {
        val o = JSONObject()
        o.put("type", TYPE).put("version", 1)
        o.put("aliases", JSONArray(aliases)).put("snippets", JSONArray(snippets))
        val g = JSONObject()
        for ((k, v) in groups) g.put(k, JSONArray(v))
        o.put("freezeGroups", g)
        return o.toString(2)
    }

    private fun strings(o: JSONObject, key: String, ok: (String) -> Boolean): List<String> {
        val a = o.optJSONArray(key) ?: return emptyList()
        return (0 until minOf(a.length(), MAX_ITEMS)).map { a.optString(it) }
            .filter { it.isNotBlank() && it.length <= MAX_LINE && ok(it) }
    }

    /** Returns null when the text is not a Zile config. */
    fun parse(text: String): Parsed? {
        if (text.length > MAX_CHARS) return null
        val o = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return null
        if (o.optString("type") != TYPE) return null
        val aliases = strings(o, "aliases") { it.contains('=') && !it.contains('\n') }
        val snippets = strings(o, "snippets") { it.contains('\t') && !it.contains('\n') }
        val groups = FreezeGroups.parse(o.optJSONObject("freezeGroups")?.toString() ?: "")
        return Parsed(aliases, snippets, groups)
    }

    /** Incoming lines replace old lines that have the same key; everything else is kept. */
    fun mergeLines(old: List<String>, incoming: List<String>, key: (String) -> String): List<String> {
        val keys = incoming.map(key).toSet()
        return old.filter { key(it) !in keys } + incoming
    }

    fun aliasKey(line: String) = line.substringBefore('=')
    fun snippetKey(line: String) = line.substringBefore('\t')

    fun mergeGroups(old: Map<String, List<String>>, incoming: Map<String, List<String>>): Map<String, List<String>> =
        (old + incoming).toSortedMap(String.CASE_INSENSITIVE_ORDER)
}
