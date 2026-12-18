package com.projectzest.files

import kotlinx.coroutines.sync.withPermit
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Guards every extraction against archive bombs: a cap on the number of entries and on the bytes written
 * (never more than the free space of the destination minus a safety margin, and never more than [MAX_BYTES]).
 */
internal class ExtractBudget(dest: File, maxBytes: Long = -1L) {
    companion object {
        const val MAX_ENTRIES = 200_000
        const val MAX_BYTES = 32L * 1024 * 1024 * 1024
        private const val FREE_MARGIN = 64L * 1024 * 1024
    }

    private val limit: Long = if (maxBytes >= 0) maxBytes else {
        val free = try { dest.usableSpace } catch (e: Throwable) { 0L }
        if (free <= 0L) MAX_BYTES else minOf(MAX_BYTES, (free - FREE_MARGIN).coerceAtLeast(0L))
    }
    private var entries = 0
    private var bytes = 0L

    /** Call once per entry that will be written. */
    fun entry(name: String) {
        if (++entries > MAX_ENTRIES) throw SecurityException("Too many entries in the archive (limit $MAX_ENTRIES) at: $name")
    }

    /** Copies [src] to [out], stopping with an error when the total written passes the limit. */
    fun copy(src: InputStream, out: OutputStream, name: String) {
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = src.read(buf)
            if (n < 0) break
            bytes += n
            if (bytes > limit) throw SecurityException("Archive is too big to extract here (limit ${limit / (1024 * 1024)} MB) at: $name")
            out.write(buf, 0, n)
        }
    }
}

/** Tiny bilingual helper for the new screens: English, or Arabic when the phone language is Arabic. */
fun tr(en: String, ar: String): String {
    LangState.tick // read inside a composable: the text is redrawn when the phone language changes
    return if (Locale.getDefault().language == "ar") ar else en
}

/** Bumped by MainActivity when the language (or any configuration) changes, so text from [tr] updates without recreating the screen. */
object LangState {
    var tick by androidx.compose.runtime.mutableIntStateOf(0)
}

fun ShellResult.errText(): String? = if (ok) null else err.ifBlank { "exit $code" }.trim()

fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

data class Found(val path: String, val size: Long, val modified: Long, val isDir: Boolean)

// ---------------------------------------------------------------- audit log
/**
 * Plain text log in the app's private folder. Each line is chained to the one before it ([AuditChain]) so an edit, a deleted line
 * or a cut-off end shows up in [verify]. Tamper evident, not tamper proof: someone running code as this app could still rewrite it.
 */
object Audit {
    private fun file(ctx: Context) = File(ctx.filesDir, "audit.log")
    private fun headFile(ctx: Context) = File(ctx.filesDir, "audit.head")

    /** Head file text: "hmac:<tag>" or "sha:<tag>". */
    private fun readHead(ctx: Context): Pair<String, String>? = runCatching {
        val t = headFile(ctx).readText().trim()
        val i = t.indexOf(':')
        if (i <= 0) null else t.substring(0, i) to t.substring(i + 1)
    }.getOrNull()

    private fun macFor(scheme: String): AuditMac? = if (scheme == "hmac") AuditKey.mac() else AuditChain.sha256

    @Synchronized
    fun add(ctx: Context, root: Boolean, action: String, detail: String, result: String?) {
        runCatching {
            val f = file(ctx)
            var all = if (f.exists()) f.readLines() else emptyList()
            if (f.exists() && f.length() > 500_000) {
                all = AuditChain.trim(all, 2000)
                f.writeText(all.joinToString("\n") + "\n")
            }
            val t = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val d = detail.replace('\n', ' ')
            val line = "$t | ${if (root) "ROOT" else "USER"} | $action | $d | ${result ?: "OK"}"
            // keep the scheme of the existing chain; a new chain uses the Keystore key when there is one
            val head = readHead(ctx)
            val keyMac = AuditKey.mac()
            val (scheme, mac) = when {
                head != null && macFor(head.first) != null -> head.first to macFor(head.first)!!
                keyMac != null -> "hmac" to keyMac
                else -> "sha" to AuditChain.sha256
            }
            val sealed = AuditChain.seal(mac, AuditChain.lastTag(all), line)
            f.appendText(sealed + "\n")
            headFile(ctx).writeText("$scheme:${AuditChain.split(sealed)!!.second}")
        }
    }

    /** Lines for the screen, newest first, without the chain tags. */
    fun read(ctx: Context): List<String> =
        runCatching { file(ctx).readLines().mapNotNull { AuditChain.display(it) }.asReversed() }.getOrDefault(emptyList())

    /** Checks the chain of the log on disk. */
    fun verify(ctx: Context): AuditChain.Verdict = runCatching {
        val lines = file(ctx).takeIf { it.exists() }?.readLines() ?: return AuditChain.Verdict.Empty
        val head = readHead(ctx)
        val mac = (if (head != null) macFor(head.first) else AuditKey.mac() ?: AuditChain.sha256)
            ?: return AuditChain.Verdict.Broken(0)
        AuditChain.verify(lines, head?.second, mac)
    }.getOrDefault(AuditChain.Verdict.Broken(0))

    fun clear(ctx: Context) { runCatching { file(ctx).delete(); headFile(ctx).delete() } }

    /** Copies the raw file, tags included, so it can be checked elsewhere. */
    fun export(ctx: Context, dest: File): Boolean =
        runCatching { file(ctx).copyTo(dest, overwrite = true); true }.getOrDefault(false)
}

// ---------------------------------------------------------------- trash (undo for delete)
data class TrashEntry(val stored: String, val original: String)

object Trash {
    fun dir(base: String) = "$base/.ZestTrash"
    private fun idx(base: String) = "${dir(base)}/.index"

    fun isInside(base: String, path: String) = path == dir(base) || path.startsWith(dir(base) + "/")

    fun move(paths: List<String>, base: String, root: Boolean): String? {
        val d = dir(base)
        var first: String? = null
        paths.forEachIndexed { i, p ->
            val stored = "${System.currentTimeMillis()}${i}_${File(p).name}"
            val line = "$stored\t$p"
            val cmd = "mkdir -p ${Shell.q(d)} && mv ${Shell.q(p)} ${Shell.q("$d/$stored")} && " +
                "echo ${Shell.q(line)} >> ${Shell.q(idx(base))}"
            val e = Shell.run(cmd, root).errText()
            if (e != null && first == null) first = e
        }
        return first
    }

    fun list(base: String, root: Boolean): List<TrashEntry> {
        val r = Shell.run("cat ${Shell.q(idx(base))}", root)
        if (!r.ok) return emptyList()
        return r.out.lineSequence().mapNotNull { l ->
            val i = l.indexOf('\t')
            if (i <= 0) null else TrashEntry(l.substring(0, i), l.substring(i + 1))
        }.filter { Fs.exists("${dir(base)}/${it.stored}", root) }.toList().asReversed()
    }

    private fun dropIndex(e: TrashEntry, base: String, root: Boolean) {
        val line = "${e.stored}\t${e.original}"
        val i = Shell.q(idx(base))
        val t = Shell.q(idx(base) + ".tmp")
        Shell.run("grep -v -x -F ${Shell.q(line)} $i > $t; mv $t $i", root)
    }

    fun restore(e: TrashEntry, base: String, root: Boolean): String? {
        val parent = Fs.parent(e.original) ?: "/"
        val name = Fs.uniqueName(parent, File(e.original).name, root)
        val target = Fs.join(parent, name)
        val err = Shell.run("mkdir -p ${Shell.q(parent)} && mv ${Shell.q("${dir(base)}/${e.stored}")} ${Shell.q(target)}", root).errText()
        if (err == null) dropIndex(e, base, root)
        return err
    }

    fun purge(e: TrashEntry, base: String, root: Boolean): String? {
        val err = Shell.run("rm -rf ${Shell.q("${dir(base)}/${e.stored}")}", root).errText()
        if (err == null) dropIndex(e, base, root)
        return err
    }

    fun empty(base: String, root: Boolean): String? = Shell.run("rm -rf ${Shell.q(dir(base))}", root).errText()
}

// ---------------------------------------------------------------- archives
object Archive {
    fun isZip(name: String) = name.lowercase().endsWith(".zip")
    fun isTar(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz")
    }

    fun zip(paths: List<String>, dest: File): String? = try {
        ZipOutputStream(dest.outputStream().buffered()).use { z ->
            for (p in paths) {
                val f = File(p)
                add(z, f, f.parentFile ?: f)
            }
        }
        null
    } catch (t: Exception) {
        t.message ?: "zip error"
    }

    private fun add(z: ZipOutputStream, f: File, rootDir: File) {
        val rel = f.relativeTo(rootDir).path.replace(File.separatorChar, '/')
        if (f.isDirectory) {
            z.putNextEntry(ZipEntry("$rel/"))
            z.closeEntry()
            f.listFiles()?.forEach { add(z, it, rootDir) }
        } else {
            z.putNextEntry(ZipEntry(rel))
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
    }

    /** [maxBytes] < 0: the default limit (free space of [destDir], at most 32 GB); a number is for tests. */
    fun unzip(src: File, destDir: File, maxBytes: Long = -1L): String? = try {
        destDir.mkdirs()
        val canon = destDir.canonicalPath
        val budget = ExtractBudget(destDir, maxBytes)
        ZipInputStream(src.inputStream().buffered()).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                val out = File(destDir, entry.name)
                val oc = out.canonicalPath
                // zip-slip protection: never write outside the destination folder
                if (oc != canon && !oc.startsWith(canon + File.separator)) {
                    throw SecurityException("Blocked unsafe path: ${entry.name}")
                }
                budget.entry(entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { budget.copy(zin, it, entry.name) }
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
        null
    } catch (t: Exception) {
        t.message ?: "unzip error"
    }

    fun listZip(src: File): String = try {
        ZipFile(src).use { z ->
            z.entries().toList().joinToString("\n") { "${it.name}   (${it.size} B)" }
        }
    } catch (t: Exception) {
        t.message ?: "error"
    }

    fun targz(paths: List<String>, dest: String, root: Boolean): String? {
        val parent = Fs.parent(paths.first()) ?: "/"
        val names = paths.joinToString(" ") { Shell.q(File(it).name) }
        return Shell.run("tar -czf ${Shell.q(dest)} -C ${Shell.q(parent)} $names", root).errText()
    }

    fun untar(src: String, destDir: String, root: Boolean): String? {
        val z = if (src.lowercase().let { it.endsWith(".gz") || it.endsWith(".tgz") }) "z" else ""
        return Shell.run("mkdir -p ${Shell.q(destDir)} && tar -x${z}f ${Shell.q(src)} -C ${Shell.q(destDir)}", root).errText()
    }

    fun listTar(src: String, root: Boolean): String {
        val z = if (src.lowercase().let { it.endsWith(".gz") || it.endsWith(".tgz") }) "z" else ""
        val r = Shell.run("tar -t${z}f ${Shell.q(src)}", root)
        return if (r.ok) r.out else r.err
    }

    /** Extracts a zip; in root mode the zip is first copied somewhere the app can read, then copied back as root. */
    fun extractZip(ctx: Context, src: String, destDir: String, root: Boolean): String? {
        if (!root) return unzip(File(src), File(destDir))
        val cache = File(ctx.cacheDir, "unzip").apply { deleteRecursively(); mkdirs() }
        val tmpZip = File(cache, "in.zip")
        val out = File(cache, "out")
        val e1 = Shell.run("cp ${Shell.q(src)} ${Shell.q(tmpZip.path)} && chmod 666 ${Shell.q(tmpZip.path)}", true).errText()
        if (e1 != null) return e1
        val e2 = unzip(tmpZip, out)
        if (e2 != null) return e2
        val e3 = Shell.run("mkdir -p ${Shell.q(destDir)} && cp -a ${Shell.q(out.path)}/. ${Shell.q(destDir)}/", true).errText()
        cache.deleteRecursively()
        return e3
    }
}

// ---------------------------------------------------------------- storage analysis
object Analyze {
    private fun parse(out: String): List<Found> = out.lineSequence().mapNotNull { l ->
        val p = l.split("|", limit = 3)
        if (p.size < 3 || p[2].isEmpty()) null
        else Found(p[2], p[0].toLongOrNull() ?: 0L, (p[1].toLongOrNull() ?: 0L) * 1000L, false)
    }.toList()

    private const val STAT = "stat -c '%s|%Y|%n'"

    /**
     * Scans [dir] a few children at a time instead of in one huge command: after every batch
     * [emit] gets the best results found so far, so the screen can fill in while the scan goes on.
     * [cmd] receives the quoted paths of one batch, [finish] merges and trims everything found so far.
     */
    private fun chunked(
        dir: String, root: Boolean, batch: Int = 6,
        cmd: (String) -> String, parseOut: (String) -> List<Found>,
        finish: (List<Found>) -> List<Found>, emit: (List<Found>) -> Unit,
    ): List<Found> {
        val names = Shell.run("ls -A ${Shell.q(dir)} 2>/dev/null", root).out.lineSequence().filter { it.isNotEmpty() }.toList()
        val base = dir.trimEnd('/')
        val acc = ArrayList<Found>()
        if (names.isEmpty()) return finish(acc)
        for (group in names.chunked(batch)) {
            val paths = group.joinToString(" ") { Shell.q("$base/$it") }
            acc.addAll(parseOut(Shell.run(cmd(paths), root).out))
            emit(finish(acc))
        }
        return finish(acc)
    }

    fun largest(dir: String, root: Boolean, n: Int = 50, emit: (List<Found>) -> Unit = {}): List<Found> =
        chunked(dir, root,
            cmd = { "find $it -type f -exec $STAT {} + 2>/dev/null | sort -t'|' -k1,1 -nr | head -$n" },
            parseOut = ::parse, finish = { l -> l.sortedByDescending { it.size }.take(n) }, emit = emit)

    fun old(dir: String, root: Boolean, days: Int = 180, emit: (List<Found>) -> Unit = {}): List<Found> =
        chunked(dir, root,
            cmd = { "find $it -type f -mtime +$days -exec $STAT {} + 2>/dev/null | sort -t'|' -k2,2 -n | head -200" },
            parseOut = ::parse, finish = { l -> l.sortedBy { it.modified }.take(200) }, emit = emit)

    fun emptyDirs(dir: String, root: Boolean, emit: (List<Found>) -> Unit = {}): List<Found> =
        chunked(dir, root,
            cmd = { "find $it -type d -empty 2>/dev/null | head -500" },
            parseOut = { out -> out.lineSequence().filter { it.isNotBlank() }.map { Found(it, 0L, 0L, true) }.toList() },
            finish = { l -> l.take(500) }, emit = emit)

    /** Biggest direct children of [dir] (folders and files) by disk usage. */
    fun folders(dir: String, root: Boolean, emit: (List<Found>) -> Unit = {}): List<Found> =
        chunked(dir, root, batch = 4,
            cmd = { "du -sk $it 2>/dev/null | sort -nr | head -30" },
            parseOut = { out ->
                out.lineSequence().mapNotNull { l ->
                    val i = l.indexOf('\t')
                    if (i <= 0) null else Found(l.substring(i + 1).trim(), (l.substring(0, i).trim().toLongOrNull() ?: 0L) * 1024L, 0L, false)
                }.toList()
            },
            finish = { l -> l.sortedByDescending { it.size }.take(30) }, emit = emit)

    /** Groups of files with identical content (compared by SHA-256, not by name). */
    fun duplicates(dir: String, root: Boolean): List<List<Found>> {
        // without root: size -> first 64 KB -> full hash, in plain Kotlin (see Dupes); the shell version below is for root paths
        if (!root) return Dupes.scan(File(dir)).map { g -> g.paths.map { Found(it, g.size, File(it).lastModified(), false) } }.take(100)
        val files = parse(Shell.run("find ${Shell.q(dir)} -type f -size +0 -exec $STAT {} + 2>/dev/null", root).out)
        val groups = ArrayList<List<Found>>()
        for ((_, same) in files.groupBy { it.size }.filter { it.value.size > 1 }) {
            val list = same.take(100)
            val r = Shell.run("sha256sum " + list.joinToString(" ") { Shell.q(it.path) }, root)
            val byPath = list.associateBy { it.path }
            val hashed = r.out.lineSequence().mapNotNull { l ->
                if (l.length > 66) l.substring(0, 64) to l.substring(66) else null
            }.toList()
            hashed.groupBy({ it.first }, { it.second }).values.filter { it.size > 1 }.forEach { paths ->
                groups.add(paths.mapNotNull { byPath[it] })
            }
        }
        return groups.filter { it.size > 1 }.sortedByDescending { it[0].size * (it.size - 1) }.take(100)
    }

    /** Files whose content contains [text] (plain text, case-insensitive). */
    fun grep(dir: String, text: String, root: Boolean): List<String> =
        Shell.run("grep -rIliF -- ${Shell.q(text)} ${Shell.q(dir)} 2>/dev/null | head -200", root).out
            .lineSequence().filter { it.isNotBlank() }.toList()

    /** Added / removed / changed files between two folders. */
    fun compareDirs(a: String, b: String, root: Boolean): String {
        fun scan(d: String): Map<String, String> {
            val r = Shell.run("cd ${Shell.q(d)} && find . -type f -exec stat -c '%n|%s|%Y' {} + 2>/dev/null", root)
            val m = HashMap<String, String>()
            r.out.lineSequence().forEach { l ->
                val p = l.split("|")
                if (p.size >= 3) m[p.dropLast(2).joinToString("|")] = p[p.size - 2] + "|" + p[p.size - 1]
            }
            return m
        }
        val ma = scan(a)
        val mb = scan(b)
        val added = mb.keys.filter { it !in ma }.sorted()
        val removed = ma.keys.filter { it !in mb }.sorted()
        val changed = ma.keys.filter { it in mb && ma[it] != mb[it] }.sorted()
        return buildString {
            append("A: $a\nB: $b\n\n")
            append("+ ${tr("only in B", "موجود في B بس")} (${added.size})\n")
            added.take(300).forEach { append("  + $it\n") }
            append("\n- ${tr("only in A", "موجود في A بس")} (${removed.size})\n")
            removed.take(300).forEach { append("  - $it\n") }
            append("\n~ ${tr("different size/date", "مختلف في الحجم/التاريخ")} (${changed.size})\n")
            changed.take(300).forEach { append("  ~ $it\n") }
        }
    }
}

// ---------------------------------------------------------------- line diff
data class DiffLine(val kind: Char, val text: String)

object Diff {
    /** Changed lines with 2 lines of context. kind is ' ', '+' or '-'. */
    fun lines(a: List<String>, b: List<String>): List<DiffLine> {
        var s = 0
        while (s < a.size && s < b.size && a[s] == b[s]) s++
        var ea = a.size
        var eb = b.size
        while (ea > s && eb > s && a[ea - 1] == b[eb - 1]) { ea--; eb-- }
        val ma = a.subList(s, ea)
        val mb = b.subList(s, eb)
        val mid = ArrayList<DiffLine>()
        if (ma.size.toLong() * mb.size > 4_000_000L) {
            ma.forEach { mid.add(DiffLine('-', it)) }
            mb.forEach { mid.add(DiffLine('+', it)) }
        } else {
            val n = ma.size
            val m = mb.size
            val dp = Array(n + 1) { IntArray(m + 1) }
            for (i in n - 1 downTo 0) {
                for (j in m - 1 downTo 0) {
                    dp[i][j] = if (ma[i] == mb[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
            var i = 0
            var j = 0
            while (i < n && j < m) {
                if (ma[i] == mb[j]) { mid.add(DiffLine(' ', ma[i])); i++; j++ }
                else if (dp[i + 1][j] >= dp[i][j + 1]) { mid.add(DiffLine('-', ma[i])); i++ }
                else { mid.add(DiffLine('+', mb[j])); j++ }
            }
            while (i < n) { mid.add(DiffLine('-', ma[i])); i++ }
            while (j < m) { mid.add(DiffLine('+', mb[j])); j++ }
        }
        val all = ArrayList<DiffLine>()
        for (k in maxOf(0, s - 2) until s) all.add(DiffLine(' ', a[k]))
        all.addAll(mid)
        for (k in ea until minOf(a.size, ea + 2)) all.add(DiffLine(' ', a[k]))
        val keep = BooleanArray(all.size)
        all.forEachIndexed { idx, d ->
            if (d.kind != ' ') {
                for (k in maxOf(0, idx - 2)..minOf(all.size - 1, idx + 2)) keep[k] = true
            }
        }
        return all.filterIndexed { i, _ -> keep[i] }
    }

    fun changeCount(d: List<DiffLine>) = d.count { it.kind != ' ' }
}

// ---------------------------------------------------------------- viewers (hex / strings / apk / exif / xml / json)
object Viewers {
    fun readBytes(ctx: Context, path: String, root: Boolean, max: Int): ByteArray? {
        var src = path
        if (root) {
            val tmp = File(ctx.cacheDir, "view.bin")
            val e = Shell.run("head -c $max ${Shell.q(path)} > ${Shell.q(tmp.path)} && chmod 666 ${Shell.q(tmp.path)}", true).errText()
            if (e != null) return null
            src = tmp.path
        }
        return try {
            File(src).inputStream().use { ins ->
                val buf = ByteArray(max)
                var n = 0
                while (n < max) {
                    val r = ins.read(buf, n, max - n)
                    if (r < 0) break
                    n += r
                }
                buf.copyOf(n)
            }
        } catch (t: Exception) {
            null
        }
    }

    fun hex(b: ByteArray): String {
        val sb = StringBuilder()
        var off = 0
        while (off < b.size) {
            sb.append(String.format(Locale.US, "%08x  ", off))
            val end = minOf(off + 16, b.size)
            for (i in off until off + 16) {
                if (i < end) sb.append(String.format(Locale.US, "%02x ", b[i].toInt() and 0xff)) else sb.append("   ")
                if (i == off + 7) sb.append(' ')
            }
            sb.append(" |")
            for (i in off until end) {
                val c = b[i].toInt() and 0xff
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.append("|\n")
            off += 16
        }
        return sb.toString()
    }

    fun strings(b: ByteArray, min: Int = 4): String {
        val sb = StringBuilder()
        val cur = StringBuilder()
        for (x in b) {
            val c = x.toInt() and 0xff
            if (c in 32..126) {
                cur.append(c.toChar())
            } else {
                if (cur.length >= min) sb.append(cur).append('\n')
                cur.setLength(0)
            }
        }
        if (cur.length >= min) sb.append(cur).append('\n')
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    fun apkInfo(ctx: Context, path: String): String? {
        val pm = ctx.packageManager
        val pi = pm.getPackageArchiveInfo(path, PackageManager.GET_PERMISSIONS) ?: return null
        val ai = pi.applicationInfo
        val label = if (ai != null) {
            ai.sourceDir = path
            ai.publicSourceDir = path
            pm.getApplicationLabel(ai).toString()
        } else "?"
        val perms = pi.requestedPermissions?.joinToString("\n") { "  $it" } ?: "  -"
        return "$label\n${pi.packageName}\n\nversion: ${pi.versionName} (${pi.versionCode})\n\npermissions:\n$perms"
    }

    @Suppress("DEPRECATION")
    fun exif(path: String): String? = try {
        val e = android.media.ExifInterface(path)
        val parts = ArrayList<String>()
        e.getAttribute(android.media.ExifInterface.TAG_DATETIME)?.let { parts.add("${tr("Taken", "تاريخ التصوير")}: $it") }
        val cam = listOfNotNull(
            e.getAttribute(android.media.ExifInterface.TAG_MAKE),
            e.getAttribute(android.media.ExifInterface.TAG_MODEL),
        ).joinToString(" ")
        if (cam.isNotBlank()) parts.add("${tr("Camera", "الكاميرا")}: $cam")
        val w = e.getAttribute(android.media.ExifInterface.TAG_IMAGE_WIDTH)
        val h = e.getAttribute(android.media.ExifInterface.TAG_IMAGE_LENGTH)
        if (w != null && h != null) parts.add("${tr("Size", "الأبعاد")}: $w x $h")
        val ll = FloatArray(2)
        if (e.getLatLong(ll)) parts.add("GPS: ${ll[0]}, ${ll[1]}")
        if (parts.isEmpty()) null else parts.joinToString("\n")
    } catch (t: Throwable) {
        null
    }

    fun prettyJson(t: String): String? = try {
        val s = t.trim()
        if (s.startsWith("[")) JSONArray(s).toString(2) else JSONObject(s).toString(2)
    } catch (e: Exception) {
        null
    }

    /**
     * Re-indents JSON with 2 spaces without touching the values: numbers (1.0 stays 1.0), escapes (\/ stays \/)
     * and key order stay exactly as written. Returns null when the text is not valid JSON.
     */
    fun formatJson(t: String): String? {
        val s = t.trim()
        if (s.isEmpty() || prettyJson(s) == null) return null
        val sb = StringBuilder(s.length + s.length / 2)
        var indent = 0
        var quote = 0.toChar()
        var esc = false
        fun nl() { sb.append('\n'); repeat(indent) { sb.append("  ") } }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (quote != 0.toChar()) {
                sb.append(c)
                if (esc) esc = false else if (c == '\\') esc = true else if (c == quote) quote = 0.toChar()
            } else when (c) {
                '"', '\'' -> { quote = c; sb.append(c) }
                '{', '[' -> {
                    var j = i + 1
                    while (j < s.length && s[j].isWhitespace()) j++
                    val close = if (c == '{') '}' else ']'
                    if (j < s.length && s[j] == close) { sb.append(c).append(close); i = j }
                    else { sb.append(c); indent++; nl() }
                }
                '}', ']' -> { indent = (indent - 1).coerceAtLeast(0); nl(); sb.append(c) }
                ',' -> { sb.append(c); nl() }
                ':' -> sb.append(": ")
                else -> if (!c.isWhitespace()) sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    /** Problems found in an XML file; for floating_feature files also duplicate / empty / odd keys. */
    fun checkXml(text: String): List<String> {
        val issues = ArrayList<String>()
        try {
            val f = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            val doc = f.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(text)))
            val root = doc.documentElement
            if (root.nodeName.contains("FloatingFeature", ignoreCase = true)) {
                val seen = HashMap<String, Int>()
                val kids = root.childNodes
                for (i in 0 until kids.length) {
                    val n = kids.item(i)
                    if (n.nodeType == org.w3c.dom.Node.ELEMENT_NODE) {
                        seen[n.nodeName] = (seen[n.nodeName] ?: 0) + 1
                        if (n.textContent.isNullOrBlank()) issues.add("${tr("Empty value", "قيمة فاضية")}: ${n.nodeName}")
                        if (!n.nodeName.startsWith("SEC_FLOATING_FEATURE_")) issues.add("${tr("Unusual key name", "اسم مفتاح غريب")}: ${n.nodeName}")
                    }
                }
                seen.filter { it.value > 1 }.forEach { (k, v) -> issues.add("${tr("Duplicate line", "سطر مكرر")}: $k (x$v)") }
            }
        } catch (e: org.xml.sax.SAXParseException) {
            issues.add("${tr("Line", "سطر")} ${e.lineNumber}: ${e.message}")
        } catch (e: Exception) {
            issues.add(e.message ?: "XML error")
        }
        return issues
    }
}

// ---------------------------------------------------------------- thumbnails
object Thumbs {
    // sized in bytes (an eighth of the app's heap, at most 48 MB), not by count: 120 big bitmaps could be far more than that
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(48L * 1024 * 1024).toInt().coerceAtLeast(4 * 1024 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** At most 3-6 thumbnails are decoded at the same time (the others wait, and are cancelled when their cell scrolls away). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism((Runtime.getRuntime().availableProcessors() / 2).coerceIn(3, 6))

    /** True while the list is being flung (set by [TrackFastScroll]): thumbnails not decoded yet wait until it slows down. */
    @Volatile var fast = false
    private var diskDir: File? = null

    /** Gives the thumbnail code a folder for the saved video thumbnails (cacheDir/thumbs). Called once from the ViewModel. */
    fun attach(cacheDir: File) {
        if (diskDir != null) return
        val d = File(cacheDir, "thumbs").apply { mkdirs() }
        diskDir = d
        kotlin.concurrent.thread {
            // keep the folder small (small JPEGs, roughly 10-30 KB each): over 1500 files, delete the oldest down to 1000
            val files = d.listFiles() ?: return@thread
            if (files.size > 1500) files.sortedBy { it.lastModified() }.take(files.size - 1000).forEach { it.delete() }
        }
    }

    /** What is already in memory, or null. Used as the first value of a cell so a scrolled-back thumbnail does not flash an icon. */
    fun peek(path: String, size: Int): Bitmap? = cache.get("$path#$size")

    /** Memory cache first (no thread switch), then a limited number of decodes on the IO threads. */
    suspend fun load(path: String, name: String, size: Int): Bitmap? {
        peek(path, size)?.let { return it }
        while (fast) kotlinx.coroutines.delay(80) // cancelled with the cell when it scrolls away
        return kotlinx.coroutines.withContext(decodeDispatcher) { get(path, name, size) }
    }
    private val IMG = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val VID = setOf("mp4", "mkv", "3gp", "webm", "mov", "avi")
    private fun ext(name: String) = name.substringAfterLast('.', "").lowercase()
    fun isImage(name: String) = ext(name) in IMG
    fun isVideo(name: String) = ext(name) in VID

    /** Same as [decode] but RGB_565 (half the memory): for small thumbnails only. */
    private fun decodeSmall(path: String, max: Int): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s; inPreferredConfig = Bitmap.Config.RGB_565 })
    } catch (t: Throwable) {
        null
    }

    fun decode(path: String, max: Int): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (t: Throwable) {
        null
    }

    /** Video thumbnails are slow, so the result is saved as a small JPEG; the name includes size and time, so an edited file gets a new one. */
    private fun video(path: String, size: Int): Bitmap? {
        val cacheFile = thumbFile("v", path, size)
        if (cacheFile != null && cacheFile.isFile) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
        }
        val bmp = videoFrame(path, size)
        if (bmp != null && cacheFile != null) saveThumb(cacheFile, bmp)
        return bmp
    }

    /** Saved thumbnail of a file: the name includes size, time and wanted size, so an edited file gets a new one. */
    private fun thumbFile(tag: String, path: String, size: Int): File? {
        val f = File(path)
        return diskDir?.let { File(it, "$tag${(path + "|" + f.length() + "|" + f.lastModified() + "|" + size).hashCode().toUInt()}.jpg") }
    }

    private fun saveThumb(file: File, bmp: Bitmap) {
        runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
    }

    /** Photos are often 4-12 MB: the system decodes straight to the small size (and the result is saved), instead of opening the original every time. */
    private fun image(path: String, size: Int): Bitmap? {
        val small = size <= 512 // the big preview sizes are not worth saving
        val cacheFile = if (small) thumbFile("i", path, size) else null
        if (cacheFile != null && cacheFile.isFile) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
        }
        var bmp: Bitmap? = null
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            bmp = try { android.media.ThumbnailUtils.createImageThumbnail(File(path), android.util.Size(size, size), null) } catch (e: Throwable) { null }
        }
        if (bmp == null) bmp = decodeSmall(path, size)
        if (bmp != null && cacheFile != null && !bmp.hasAlpha()) saveThumb(cacheFile, bmp) // JPEG would turn transparency black
        return bmp
    }

    private fun videoFrame(path: String, size: Int): Bitmap? {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            // the system scales while decoding: much cheaper than getFrameAtTime + a full-size copy
            val t = try { android.media.ThumbnailUtils.createVideoThumbnail(File(path), android.util.Size(size, size), null) } catch (e: Throwable) { null }
            if (t != null) return t
        }
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(path)
            val f = m.getFrameAtTime(0)
            if (f == null) null
            else Bitmap.createScaledBitmap(f, size, (size * f.height / f.width.coerceAtLeast(1)).coerceAtLeast(1), true)
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { m.release() }
        }
    }

    fun get(path: String, name: String, size: Int): Bitmap? {
        val key = "$path#$size"
        cache.get(key)?.let { return it }
        val bmp = Perf.time("thumb ${name.substringAfterLast('.', "")} $size") {
            when {
                isImage(name) -> image(path, size)
                isVideo(name) -> video(path, size)
                else -> null
            }
        }?.let { toGpu(it) }
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }

    /**
     * Android 8+: keep the finished thumbnail in GPU memory only (HARDWARE bitmap). It no longer counts against the app's
     * Java heap and is not uploaded again each time its row scrolls back into view. Done after the disk copy was saved
     * (a HARDWARE bitmap cannot be compressed), and only shown with Image(), which is all the thumbnails are used for.
     */
    private fun toGpu(b: Bitmap): Bitmap {
        if (android.os.Build.VERSION.SDK_INT < 26 || b.config == Bitmap.Config.HARDWARE) return b
        return runCatching { b.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: b
    }
}

// ---------------------------------------------------------------- system helpers (root tools)
data class MountInfo(val dev: String, val point: String, val type: String, val rw: Boolean)
data class AppRow(val pkg: String, val label: String, val system: Boolean, val enabled: Boolean, val apk: String, val uid: Int)

object Sys {
    private fun q(s: String) = Shell.q(s)

    fun symlink(target: String, link: String, root: Boolean) = Shell.run("ln -s ${q(target)} ${q(link)}", root).errText()

    fun chmod(path: String, mode: String, recursive: Boolean, root: Boolean) =
        Shell.run("chmod ${if (recursive) "-R " else ""}$mode ${q(path)}", root).errText()

    fun chown(path: String, owner: String, recursive: Boolean, root: Boolean): String? {
        if (!Regex("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+)?$").matches(owner)) return "owner"
        return Shell.run("chown ${if (recursive) "-R " else ""}$owner ${q(path)}", root).errText()
    }

    fun selinux(path: String, root: Boolean): String? {
        val r = Shell.run("ls -dZ ${q(path)}", root)
        if (!r.ok) return null
        return r.out.trim().split(Regex("\\s+")).firstOrNull { tok -> tok.count { it == ':' } >= 3 }
    }

    fun chcon(path: String, ctx: String, recursive: Boolean) =
        Shell.run("chcon ${if (recursive) "-R " else ""}${q(ctx)} ${q(path)}", true).errText()

    fun restorecon(path: String) = Shell.run("restorecon -R ${q(path)}", true).errText()

    fun md5(path: String, root: Boolean): String? {
        val r = Shell.run("md5sum ${q(path)}", root)
        return if (r.ok) r.out.trim().substringBefore(' ').ifBlank { null } else null
    }

    fun times(path: String, root: Boolean): String? {
        val r = Shell.run("stat -c '%i|%x|%y|%z' ${q(path)}", root)
        if (!r.ok) return null
        val p = r.out.trim().split("|")
        if (p.size < 4) return null
        return "inode: ${p[0]}\naccess: ${p[1].substringBefore('.')}\nmodify: ${p[2].substringBefore('.')}\nchange: ${p[3].substringBefore('.')}"
    }

    // ---- mounts
    private val PSEUDO = setOf(
        "proc", "sysfs", "tmpfs", "devpts", "cgroup", "cgroup2", "selinuxfs", "debugfs", "tracefs",
        "pstore", "configfs", "bpf", "functionfs", "fusectl", "binder", "overlay", "mqueue", "securityfs",
    )

    fun mounts(): List<MountInfo> {
        val r = Shell.run("cat /proc/mounts", true)
        return r.out.lineSequence().mapNotNull { l ->
            val p = l.split(' ')
            if (p.size < 4 || p[2] in PSEUDO) null
            else MountInfo(p[0], p[1], p[2], p[3].split(',').contains("rw"))
        }.distinctBy { it.point }.toList()
    }

    fun remount(point: String, rw: Boolean): String? =
        Shell.run("mount -o remount,${if (rw) "rw" else "ro"} ${q(point)}", true).errText()

    fun df(): String = Shell.run("df -h 2>/dev/null", true).out

    // ---- device info
    fun deviceInfo(): List<Pair<String, String>> {
        val keys = listOf(
            "ro.product.manufacturer", "ro.product.model", "ro.product.device", "ro.build.display.id",
            "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.security_patch",
            "ro.build.flavor", "ro.build.fingerprint", "ro.bootloader",
        )
        // all properties come from one cached getprop; selinux and kernel are read at the same time
        val (props, extra) = Shell.both(
            { PropCache.map() },
            { Shell.run("echo selinux=\$(getenforce 2>/dev/null); echo kernel=\$(uname -r)", false).out },
        )
        val rows = ArrayList<Pair<String, String>>()
        for (k in keys) rows.add(k to (props[k] ?: ""))
        for (l in extra.lineSequence()) {
            val i = l.indexOf('=')
            if (i > 0) rows.add(l.substring(0, i) to l.substring(i + 1))
        }
        return rows
    }

    // ---- apps
    fun apps(ctx: Context): List<AppRow> {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        val list = pm.getInstalledApplications(0)
        return list.map {
            AppRow(
                pkg = it.packageName,
                label = pm.getApplicationLabel(it).toString(),
                system = (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                enabled = it.enabled,
                apk = it.sourceDir ?: "",
                uid = it.uid,
            )
        }.sortedBy { it.label.lowercase() }
    }

    fun appDataSize(pkg: String): String {
        val r = Shell.run("du -sk ${q("/data/data/$pkg")} 2>/dev/null", true)
        val kb = r.out.trim().substringBefore('\t').toLongOrNull() ?: return "?"
        return "$kb KB"
    }

    fun setAppEnabled(pkg: String, enable: Boolean): String? =
        Shell.run(if (enable) "pm enable ${q(pkg)}" else "pm disable-user --user 0 ${q(pkg)}", true).errText()

    fun uninstallForUser(pkg: String): String? = Shell.run("pm uninstall --user 0 ${q(pkg)}", true).errText()

    fun backupAppData(pkg: String, dest: String): String? =
        Shell.run("tar -czf ${q(dest)} -C /data/data ${q(pkg)}", true).errText()

    fun restoreAppData(pkg: String, src: String): String? =
        Shell.run(
            "am force-stop ${q(pkg)}; tar -xzf ${q(src)} -C /data/data && restorecon -R ${q("/data/data/$pkg")}",
            true,
        ).errText()

    // ---- Magisk modules / boot scripts
    data class ModuleRow(val id: String, val disabled: Boolean, val name: String)
    data class ScriptRow(val dir: String, val name: String, val executable: Boolean)

    fun modules(): List<ModuleRow> {
        val script = "for d in /data/adb/modules/*; do [ -d \"\$d\" ] || continue; " +
            "n=\$(grep -m1 '^name=' \"\$d/module.prop\" 2>/dev/null | cut -d= -f2-); x=0; [ -e \"\$d/disable\" ] && x=1; " +
            "echo \"\$(basename \"\$d\")|\$x|\$n\"; done"
        return Shell.run(script, true).out.lineSequence().mapNotNull { l ->
            val p = l.split("|", limit = 3)
            if (p.size < 3) null else ModuleRow(p[0], p[1] == "1", p[2].ifBlank { p[0] })
        }.toList()
    }

    fun setModuleDisabled(id: String, disabled: Boolean): String? {
        val f = q("/data/adb/modules/$id/disable")
        return Shell.run(if (disabled) "touch $f" else "rm -f $f", true).errText()
    }

    fun scripts(): List<ScriptRow> {
        val out = ArrayList<ScriptRow>()
        for (d in listOf("/data/adb/service.d", "/data/adb/post-fs-data.d")) {
            val r = Shell.run("for f in $d/*; do [ -f \"\$f\" ] || continue; x=0; [ -x \"\$f\" ] && x=1; echo \"\$x|\$(basename \"\$f\")\"; done", true)
            r.out.lineSequence().forEach { l ->
                val p = l.split("|", limit = 2)
                if (p.size == 2) out.add(ScriptRow(d, p[1], p[0] == "1"))
            }
        }
        return out
    }

    fun setScriptEnabled(row: ScriptRow, enable: Boolean): String? =
        Shell.run("chmod ${if (enable) "755" else "644"} ${q("${row.dir}/${row.name}")}", true).errText()

    // ---- snapshots of a folder (tar.gz) and partition images
    fun snapshotDir(base: String) = "$base/.ZestSnapshots"

    fun snapshot(src: String, base: String): String? {
        val d = snapshotDir(base)
        val parent = Fs.parent(src) ?: return tr("Invalid path", "مسار غير صالح")
        val leaf = File(src).name
        if (leaf.isEmpty()) return tr("Invalid path", "مسار غير صالح")
        val file = "$d/${src.trim('/').replace('/', '_')}_${stamp()}.tar.gz"
        val cmd = "mkdir -p ${q(d)} && tar -czf ${q(file)} -C ${q(parent)} ${q(leaf)} && echo ${q(src)} > ${q("$file.src")}"
        return Shell.run(cmd, true).errText()
    }

    fun snapshots(base: String): List<Pair<String, String>> {
        val d = snapshotDir(base)
        val r = Shell.run("for f in ${q(d)}/*.tar.gz; do [ -f \"\$f\" ] || continue; echo \"\$f|\$(cat \"\$f.src\" 2>/dev/null)\"; done", true)
        return r.out.lineSequence().mapNotNull { l ->
            val p = l.split("|", limit = 2)
            if (p.size < 2) null else p[0] to p[1]
        }.toList().asReversed()
    }

    fun restoreSnapshot(file: String, src: String): String? {
        val parent = Fs.parent(src) ?: return tr("Invalid path", "مسار غير صالح")
        return Shell.run("tar -xzf ${q(file)} -C ${q(parent)}", true).errText()
    }

    fun partitions(): List<String> {
        val names = listOf("boot", "init_boot", "vendor_boot", "recovery", "dtbo")
        return names.filter { Shell.run("[ -e /dev/block/by-name/$it ]", true).ok }
    }

    fun dumpPartition(name: String, dest: String): String? =
        Shell.run("dd if=/dev/block/by-name/$name of=${q(dest)} bs=1048576", true).errText()

    // ---- logcat
    fun logcat(root: Boolean): String = Shell.run("logcat -d -v time -t 1000 2>&1", root).out
}
