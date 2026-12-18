package com.projectzest.files

import java.io.File

/**
 * Sixth batch of roadmap ideas: 28 deep cleaner, 10 auto snapshot and undo, 72 pre / post flash wizard,
 * 9 bootloop protection, 27 quick settings tiles (the TileService classes are in QuickTiles.kt).
 * Parsers and builders take plain text, so they are covered by plain JVM tests (DeepCleanToolsTest).
 */

// ============================================================================ 28: deep cleaner
object DeepClean {
    enum class Kind { CACHE, TMP, THUMBS, CRASH }
    data class Item(val path: String, val kb: Long, val kind: Kind)

    /** Prints "kilobytes TAB path" for every candidate that exists. Root sees all app caches, without root only the shared-storage ones. */
    val SCRIPT = sh(
        """
        for d in /data/data/*/cache /data/data/*/code_cache /data/user_de/0/*/cache /data/user_de/0/*/code_cache /sdcard/Android/data/*/cache /sdcard/DCIM/.thumbnails /sdcard/Pictures/.thumbnails /data/local/tmp/* /data/anr/* /data/tombstones/*; do
          [ -e "§d" ] || continue
          k=§(du -sk "§d" 2>/dev/null | cut -f1)
          printf '%s\t%s\n' "§k" "§d"
        done
        """.trimIndent(),
    )

    /** Only these shapes may ever be deleted, so a bad line in the scan can never reach anything else. */
    private val SAFE = listOf(
        Regex("""^/data/(data|user_de/0)/[A-Za-z][A-Za-z0-9_.]*/(cache|code_cache)$"""),
        Regex("""^/sdcard/Android/data/[A-Za-z][A-Za-z0-9_.]*/cache$"""),
        Regex("""^/sdcard/(DCIM|Pictures)/\.thumbnails$"""),
        Regex("""^/data/local/tmp/[A-Za-z0-9_.+-]+$"""),
        Regex("""^/data/(anr|tombstones)/[A-Za-z0-9_.+-]+$"""),
    )

    fun isSafe(path: String) = !path.contains("..") && SAFE.any { it.matches(path) }

    fun kindOf(path: String): Kind = when {
        path.contains("/.thumbnails") -> Kind.THUMBS
        path.startsWith("/data/local/tmp/") -> Kind.TMP
        path.startsWith("/data/anr/") || path.startsWith("/data/tombstones/") -> Kind.CRASH
        else -> Kind.CACHE
    }

    /** Folders whose contents are removed but which stay; everything else is removed whole. */
    private fun keepsFolder(k: Kind) = k == Kind.CACHE || k == Kind.THUMBS

    fun parse(text: String): List<Item> =
        text.lineSequence().mapNotNull { l ->
            val p = l.split('\t', limit = 2)
            val kb = p.getOrNull(0)?.trim()?.toLongOrNull()
            val path = p.getOrNull(1)?.trim()
            if (kb == null || kb <= 0 || path == null || !isSafe(path)) null else Item(path, kb, kindOf(path))
        }.sortedByDescending { it.kb }.toList()

    /** What the exclusion list stores for an item: the package for a cache folder, the full path for the rest. */
    fun keepKey(path: String): String =
        if (kindOf(path) == Kind.CACHE) path.split('/').firstOrNull { it.contains('.') && it.any { c -> c.isLetter() } && !it.startsWith('.') } ?: path else path

    fun excluded(path: String, keep: Collection<String>) = keep.any { it == path || path.split('/').contains(it) }

    fun total(items: Collection<Item>) = items.sumOf { it.kb }

    fun command(items: List<Item>, trim: Boolean): String? {
        val safe = items.filter { isSafe(it.path) }
        if (safe.isEmpty()) return null
        val rm = safe.joinToString(" ; ") {
            val q = Shell.q(it.path)
            if (keepsFolder(it.kind)) "rm -rf $q/* $q/.[!.]*" else "rm -rf $q"
        }
        return rm + (if (trim) " ; fstrim -v /data" else "") + " ; true"
    }

    fun scan(root: Boolean): List<Item> = parse(Shell.run(SCRIPT, root).out)

    /** Best effort: individual rm failures (files in use) are ignored, the rest still goes. */
    fun clean(items: List<Item>, trim: Boolean): String? {
        val c = command(items, trim) ?: return tr("Nothing to clean", "مفيش حاجة تتنضف")
        Shell.run(c, true)
        return null
    }
}

// ============================================================================ 10: automatic snapshot before a risky change, and undo
object AutoSnap {
    const val MAX_KB = 200L * 1024
    const val KEEP = 20

    fun needs(path: String) = Fs.isProtected(path)

    fun fileName(src: String, stamp: String): String =
        "auto_${stamp}_" + src.trim('/').replace(Regex("[^A-Za-z0-9._-]"), "_").take(80) + ".tar.gz"

    fun isAuto(file: String) = File(file).name.startsWith("auto_") && file.endsWith(".tar.gz")

    /** Files to delete so that only the newest [keep] automatic snapshots stay (names start with the time stamp). */
    fun prune(files: List<String>, keep: Int = KEEP): List<String> =
        files.filter { isAuto(it) }.sortedBy { File(it).name }.dropLast(keep)

    /** Newest automatic snapshot first, as (file, original path). */
    fun autos(all: List<Pair<String, String>>): List<Pair<String, String>> =
        all.filter { isAuto(it.first) && it.second.isNotBlank() }.sortedByDescending { File(it.first).name }

    /** Takes a snapshot of [path] if it is in a protected area. Returns null when done or not needed, or why it was skipped. */
    fun before(base: String, path: String): String? {
        if (!needs(path)) return null
        val parent = Fs.parent(path) ?: return tr("Invalid path", "مسار غير صالح")
        val leaf = File(path).name
        if (leaf.isEmpty()) return null
        val kb = Shell.run("du -sk ${Shell.q(path)} 2>/dev/null | cut -f1", true).out.trim().toLongOrNull() ?: 0L
        if (kb > MAX_KB) return tr("Too big for an automatic snapshot (${kb / 1024} MB)", "كبير على لقطة تلقائية (${kb / 1024} ميجا)")
        val d = Sys.snapshotDir(base)
        val file = "$d/" + fileName(path, stamp())
        val cmd = "mkdir -p ${Shell.q(d)} && tar -czf ${Shell.q(file)} -C ${Shell.q(parent)} ${Shell.q(leaf)} && echo ${Shell.q(path)} > ${Shell.q("$file.src")}"
        val e = Shell.run(cmd, true).errText()
        if (e == null) {
            val old = prune(Sys.snapshots(base).map { it.first })
            if (old.isNotEmpty()) Shell.run("rm -f " + old.joinToString(" ") { Shell.q(it) + " " + Shell.q("$it.src") }, true)
        }
        return e
    }

    fun latest(base: String): Pair<String, String>? = autos(Sys.snapshots(base)).firstOrNull()

    /** Puts back the newest automatic snapshot. Returns an error text, or null. */
    fun undoLast(base: String): String? {
        val (file, src) = latest(base) ?: return tr("No automatic snapshot yet", "مفيش لقطة تلقائية لسه")
        return Sys.restoreSnapshot(file, src)
    }
}

// ============================================================================ 72: pre / post flash wizard
object FlashWizard {
    enum class Phase { PRE, POST }
    data class Step(val id: String, val phase: Phase, val en: String, val ar: String, val tool: Sub? = null, val action: Boolean = false)

    val STEPS = listOf(
        Step("pre-apps", Phase.PRE, "Back up app data", "انسخ بيانات التطبيقات", Sub.BATCH),
        Step("pre-games", Phase.PRE, "Save games", "احفظ الألعاب", Sub.GAMESAVES),
        Step("pre-disabled", Phase.PRE, "Remember which apps are disabled", "احفظ قائمة التطبيقات المعطّلة", null, true),
        Step("pre-snap", Phase.PRE, "Snapshot important folders", "لقطة للمجلدات المهمة", Sub.SNAPSHOTS),
        Step("pre-parts", Phase.PRE, "Dump boot / vendor_boot partitions", "انسخ بارتيشن boot وvendor_boot", Sub.SNAPSHOTS),
        Step("pre-config", Phase.PRE, "Export Zile settings", "صدّر إعدادات Zile", Sub.SETTINGS),
        Step("pre-copy", Phase.PRE, "Copy ZestBackups and ZestFiles to a PC or cloud", "انسخ ZestBackups وZestFiles للكمبيوتر أو السحابة"),
        Step("post-root", Phase.POST, "Check root works and open Zile in root mode", "اتأكد إن الروت شغال وافتح Zile بوضع الروت"),
        Step("post-modules", Phase.POST, "Reinstall Magisk modules", "ثبّت وحدات Magisk تاني", Sub.MODULES),
        Step("post-apps", Phase.POST, "Reinstall apps, then restore their data", "ثبّت التطبيقات وبعدين استرجع بياناتها", Sub.BATCH),
        Step("post-games", Phase.POST, "Restore game saves", "استرجع حفظات الألعاب", Sub.GAMESAVES),
        Step("post-disabled", Phase.POST, "Disable the same apps again", "عطّل نفس التطبيقات تاني", null, true),
        Step("post-hosts", Phase.POST, "Apply hosts and bind mounts again", "طبّق hosts وbind mounts تاني", Sub.HOSTS),
        Step("post-selinux", Phase.POST, "Check SELinux is enforcing", "اتأكد إن SELinux في وضع enforcing", Sub.SELINUX),
        Step("post-integrity", Phase.POST, "Compare system files with the saved baseline", "قارن ملفات النظام بالمحفوظ", Sub.HASHCHECK),
    )

    fun steps(p: Phase) = STEPS.filter { it.phase == p }

    fun phaseOf(s: String?) = if (s == "POST") Phase.POST else Phase.PRE

    fun toggle(done: List<String>, id: String): List<String> =
        if (STEPS.none { it.id == id }) done else if (id in done) done - id else done + id

    /** (finished, total) for one phase; unknown ids in [done] are ignored. */
    fun progress(done: Collection<String>, p: Phase): Pair<Int, Int> {
        val all = steps(p)
        return all.count { it.id in done } to all.size
    }

    fun nextStep(done: Collection<String>, p: Phase) = steps(p).firstOrNull { it.id !in done }

    /** Output of `pm list packages -d` ("package:com.x") or a saved list (one name per line) -> package names. */
    fun parsePackages(text: String): List<String> =
        FreezeGroups.cleanPkgs(text.lineSequence().map { it.trim().removePrefix("package:") }.toList())

    fun savedFile(base: String) = "$base/ZestFiles/flash/disabled-apps.txt"

    fun listDisabled(): List<String> = parsePackages(Shell.run("pm list packages -d", true).out)

    /** Writes the list of disabled apps. Returns how many were saved. */
    fun saveDisabled(base: String): Pair<Int, String?> {
        val l = listDisabled()
        return runCatching {
            val f = File(savedFile(base))
            f.parentFile?.mkdirs()
            f.writeText(l.joinToString("\n") + "\n")
            l.size to null
        }.getOrElse { 0 to (it.message ?: "error") }
    }

    fun savedDisabled(base: String): List<String> =
        runCatching { parsePackages(File(savedFile(base)).readText()) }.getOrDefault(emptyList())

    /** Disables again every saved app that is installed and not protected. Returns the count and an error. */
    fun reapplyDisabled(base: String): Pair<Int, String?> {
        val pkgs = savedDisabled(base).filter { !FreezeGroups.isProtected(it) }
        if (pkgs.isEmpty()) return 0 to tr("No saved list of disabled apps", "مفيش قائمة محفوظة بالتطبيقات المعطّلة")
        return pkgs.size to FreezeGroups.apply(pkgs, true)
    }
}

// ============================================================================ 9: bootloop protection
object BootGuard {
    const val DIR = "/data/adb/zest/bootguard"
    const val COUNT = "$DIR/count"
    const val LOG = "$DIR/log"
    const val POST_FS = "/data/adb/post-fs-data.d/zest-bootguard.sh"
    const val OK = "/data/adb/service.d/zest-bootguard-ok.sh"
    val LIMITS = listOf(2, 3, 4, 5)

    fun validLimit(n: Int) = n in LIMITS

    /** Runs early at every boot: counts it, and after [limit] boots in a row that never finished disables the newest module and the Zest boot scripts. */
    fun postFsScript(limit: Int): String = sh(
        """
        #!/system/bin/sh
        # Zest Files boot guard: after $limit unfinished boots in a row, disable the newest module
        D=$DIR
        mkdir -p §D
        N=§(cat §D/count 2>/dev/null)
        case "§N" in ''|*[!0-9]*) N=0;; esac
        N=§((N+1))
        echo §N > §D/count
        if [ "§N" -ge $limit ]; then
          echo 0 > §D/count
          for M in §(ls -1td /data/adb/modules/*/ 2>/dev/null); do
            [ -f "§{M}disable" ] && continue
            touch "§{M}disable"
            echo "§(date '+%Y-%m-%d %H:%M:%S') disabled §M" >> §D/log
            break
          done
          chmod 644 /data/adb/service.d/zest-hosts.sh /data/adb/service.d/zest-bind.sh 2>/dev/null
        fi
        """.trimIndent(),
    ) + "\n"

    /** Runs late: once the system really finished booting (and ran for a while) the counter goes back to 0. */
    fun okScript(): String = sh(
        """
        #!/system/bin/sh
        # Zest Files boot guard: this boot worked
        while [ "§(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
        sleep 30
        echo 0 > $COUNT
        """.trimIndent(),
    ) + "\n"

    /** Last lines of the log, newest last. */
    fun parseLog(text: String, n: Int = 10): List<String> = text.lineSequence().filter { it.isNotBlank() }.toList().takeLast(n)

    data class Status(val installed: Boolean, val count: Int, val log: List<String>)

    fun status(): Status {
        val r = Shell.run("[ -f $POST_FS ] && echo yes; echo ---; cat $COUNT 2>/dev/null; echo ---; tail -n 10 $LOG 2>/dev/null", true).out
        val parts = r.split("---")
        return Status(
            installed = parts.getOrNull(0)?.trim() == "yes",
            count = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0,
            log = parseLog(parts.getOrNull(2) ?: ""),
        )
    }

    fun install(limit: Int, cacheDir: File): String? {
        if (!validLimit(limit)) return tr("Bad limit", "عدد غلط")
        val a = File.createTempFile("bgpost", ".sh", cacheDir)
        val b = File.createTempFile("bgok", ".sh", cacheDir)
        return try {
            a.writeText(postFsScript(limit)); b.writeText(okScript())
            Shell.run(
                "mkdir -p $DIR /data/adb/post-fs-data.d /data/adb/service.d && echo 0 > $COUNT && " +
                    "cp -f ${Shell.q(a.path)} $POST_FS && chmod 755 $POST_FS && cp -f ${Shell.q(b.path)} $OK && chmod 755 $OK",
                true,
            ).errText()
        } catch (e: Exception) {
            e.message ?: "error"
        } finally {
            a.delete(); b.delete()
        }
    }

    fun remove(): String? = Shell.run("rm -f $POST_FS $OK $COUNT", true).errText()

    fun resetCounter(): String? = Shell.run("echo 0 > $COUNT", true).errText()
}

// ============================================================================ 27: quick settings tiles
object QuickTiles {
    const val SLOTS = 3
    const val MAX_CMD = 500

    data class Tile(val label: String, val command: String)

    fun key(i: Int) = "tile$i"

    fun serialize(t: Tile) = "${t.label.replace(Regex("[\t\n]"), " ")}\t${t.command.replace('\n', ' ')}"

    fun parse(s: String?): Tile? {
        val p = (s ?: return null).split('\t', limit = 2)
        if (p.size != 2 || p[0].isBlank() || p[1].isBlank()) return null
        return Tile(p[0].trim(), p[1].trim())
    }

    fun validLabel(l: String) = l.trim().length in 1..20 && !l.contains('\t') && !l.contains('\n')

    /** Text problems that stop a tile from being saved, or null. */
    fun problem(t: Tile): String? = when {
        !validLabel(t.label) -> tr("Name: 1 to 20 characters", "الاسم: من 1 لـ 20 حرف")
        t.command.isBlank() -> tr("Write a command", "اكتب أمر")
        t.command.length > MAX_CMD -> tr("Command is too long", "الأمر طويل أوي")
        else -> null
    }

    sealed class Decision {
        object Run : Decision()
        data class Confirm(val risk: CommandGuard.Risk) : Decision()
    }

    /** A harmless command runs on tap; a risky one asks first (the tile shows a dialog). */
    fun decide(t: Tile): Decision = CommandGuard.assess(t.command)?.let { Decision.Confirm(it) } ?: Decision.Run
}
