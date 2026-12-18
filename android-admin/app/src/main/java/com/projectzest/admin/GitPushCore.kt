package com.projectzest.admin

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

// GitPush core: zip reading + git planning, no UI and no network.
// Kotlin port of admin-gitpush-core.js (the web admin's GitPush tab). Tested in src/test/.../GitPushCoreTest.kt.
// java.util.zip.ZipInputStream cannot see unix modes (executable bit / symlink), so the central directory is read by hand.

/** Error with a stable [code]; the screen turns it into Arabic / English text. */
class GpError(val code: String, val arg: String = "") : Exception(if (arg.isEmpty()) code else "$code: $arg")

class ZipEntryInfo(
    val name: String, val dir: Boolean, val size: Long, val unixMode: Int,
    val encrypted: Boolean, val method: Int, val local: Long, val csize: Long,
)

private fun u16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
private fun u32(b: ByteArray, o: Int): Long = u16(b, o).toLong() or (u16(b, o + 2).toLong() shl 16)
private fun u64(b: ByteArray, o: Int): Long = u32(b, o) + (u32(b, o + 4) shl 32)

/** Lists the entries of a zip. Throws [GpError] for a damaged / unsupported archive. */
fun listZip(b: ByteArray): List<ZipEntryInfo> {
    try {
        return listZipUnsafe(b)
    } catch (e: IndexOutOfBoundsException) {
        throw GpError("bad_index")
    }
}

private fun listZipUnsafe(b: ByteArray): List<ZipEntryInfo> {
    var eocd = -1
    var i = b.size - 22
    val lo = maxOf(0, b.size - 65557)
    while (i >= lo) {
        if (u32(b, i) == 0x06054b50L) { eocd = i; break }
        i--
    }
    if (eocd < 0) throw GpError("bad_zip")
    var count = u16(b, eocd + 10).toLong()
    var cdOff = u32(b, eocd + 16)
    if (cdOff == 0xffffffffL || count == 0xffffL) {
        val loc = eocd - 20
        if (loc < 0 || u32(b, loc) != 0x07064b50L) throw GpError("bad_zip64")
        val z = u64(b, loc + 8)
        if (z > Int.MAX_VALUE - 64 || u32(b, z.toInt()) != 0x06064b50L) throw GpError("bad_zip64")
        count = u64(b, z.toInt() + 32)
        cdOff = u64(b, z.toInt() + 48)
    }
    if (cdOff > Int.MAX_VALUE - 64) throw GpError("bad_zip64")
    val out = ArrayList<ZipEntryInfo>()
    var p = cdOff.toInt()
    var n = 0L
    while (n < count) {
        if (u32(b, p) != 0x02014b50L) throw GpError("bad_index")
        val host = b[p + 5].toInt() and 0xff
        val flags = u16(b, p + 8)
        val method = u16(b, p + 10)
        var csize = u32(b, p + 20)
        var usize = u32(b, p + 24)
        val nl = u16(b, p + 28)
        val xl = u16(b, p + 30)
        val cl = u16(b, p + 32)
        val attr = u32(b, p + 38)
        var local = u32(b, p + 42)
        val name = String(b, p + 46, nl, Charsets.UTF_8)
        // ZIP64 extra field
        var x = p + 46 + nl
        val xEnd = x + xl
        while (x + 4 <= xEnd) {
            val id = u16(b, x)
            val sz = u16(b, x + 2)
            if (id == 0x0001) {
                var q = x + 4
                if (usize == 0xffffffffL) { usize = u64(b, q); q += 8 }
                if (csize == 0xffffffffL) { csize = u64(b, q); q += 8 }
                if (local == 0xffffffffL) { local = u64(b, q) }
            }
            x += 4 + sz
        }
        p = xEnd + cl
        val unixMode = if (host == 3) (attr shr 16).toInt() else 0
        val dir = name.endsWith("/") || (unixMode and 0xF000) == 0x4000
        out.add(ZipEntryInfo(name, dir, usize, unixMode, (flags and 1) != 0, method, local, csize))
        n++
    }
    return out
}

/** Unpacks one entry (stored or deflated). */
fun readEntry(b: ByteArray, e: ZipEntryInfo): ByteArray {
    if (e.encrypted) throw GpError("encrypted", e.name)
    if (e.local > Int.MAX_VALUE - 64 || e.csize > Int.MAX_VALUE - 64) throw GpError("bad_entry", e.name)
    try {
        val l = e.local.toInt()
        if (u32(b, l) != 0x04034b50L) throw GpError("bad_entry", e.name)
        val start = l + 30 + u16(b, l + 26) + u16(b, l + 28)
        val raw = b.copyOfRange(start, start + e.csize.toInt())
        if (e.method == 0) return raw
        if (e.method != 8) throw GpError("method", "${e.name} (${e.method})")
        val inf = Inflater(true)
        try {
            return InflaterInputStream(ByteArrayInputStream(raw), inf).use { it.readBytes() }
        } finally {
            inf.end()
        }
    } catch (ex: IndexOutOfBoundsException) {
        throw GpError("bad_entry", e.name)
    } catch (ex: IOException) {
        throw GpError("bad_entry", e.name)
    }
}

/** A file that will be committed. [sha] and [text] are filled in while the archive is processed. */
class GpFile(val path: String, val mode: String, val entry: ZipEntryInfo) {
    var sha: String = ""
    var text: String? = null
}

private val JUNK = listOf(
    Regex("^__MACOSX/"), Regex("(^|/)\\.DS_Store$"), Regex("(^|/)Thumbs\\.db$", RegexOption.IGNORE_CASE), Regex("(^|/)\\.git/"),
)

/** Files to commit: drops folders/junk, optionally strips a single top-level folder, adds a prefix. */
fun selectFiles(entries: List<ZipEntryInfo>, strip: Boolean = true, folder: String = ""): List<GpFile> {
    var items = entries.filter { !it.dir }
        .map { it to it.name.replace('\\', '/').trimStart('/') }
        .filter { (_, p) -> p.isNotEmpty() && JUNK.none { r -> r.containsMatchIn(p) } && !p.split('/').contains("..") }
    if (items.isEmpty()) throw GpError("empty")
    if (strip) {
        val first = items[0].second.substringBefore('/')
        if (items.all { it.second.contains('/') && it.second.substringBefore('/') == first }) {
            items = items.map { it.first to it.second.substring(first.length + 1) }.filter { it.second.isNotEmpty() }
            if (items.isEmpty()) throw GpError("empty")
        }
    }
    val prefix = folder.trim().trim('/')
    return items.map { (e, p) ->
        val mode = when {
            (e.unixMode and 0xF000) == 0xA000 -> "120000"
            (e.unixMode and 0x49) != 0 -> "100755"
            else -> "100644"
        }
        GpFile((if (prefix.isNotEmpty()) "$prefix/" else "") + p, mode, e)
    }
}

/** Git blob id of some bytes (same as `git hash-object`). */
fun gitSha(bytes: ByteArray): String {
    val md = MessageDigest.getInstance("SHA-1")
    md.update("blob ${bytes.size}\u0000".toByteArray(Charsets.US_ASCII))
    md.update(bytes)
    return md.digest().joinToString("") { "%02x".format(it) }
}

/** UTF-8 text that can ride inline in a tree request, or null for binary / large files. */
fun asText(bytes: ByteArray, max: Int = 1 shl 20): String? {
    if (bytes.size > max || bytes.any { it.toInt() == 0 }) return null
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) { null }
}

class RepoRef(val owner: String, val name: String)

private val REPO_URL = Regex("github\\.com[/:]([^/\\s]+)/([^/\\s]+)")

/** "user/repo", "https://github.com/user/repo(.git)" or just "repo" (+ default owner). */
fun parseRepo(input: String, owner: String = ""): RepoRef {
    val s = input.trim().trimEnd('/').removeSuffix(".git").trimEnd('/')
    val m = REPO_URL.find(s)
    if (m != null) return RepoRef(m.groupValues[1], m.groupValues[2])
    if (s.contains('/')) {
        val parts = s.split('/')
        return RepoRef(parts[0], parts[1])
    }
    return RepoRef(owner.trim(), s)
}

/** Percent-encodes each path segment but keeps the slashes (branch names like feature/x). */
fun gpEnc(p: String): String = p.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

class ExistingBlob(val sha: String, val mode: String)

/** One entry of a git tree request: either a known blob [sha] or inline [content]. */
class TreeEntry(val path: String, val mode: String, val sha: String? = null, val content: String? = null) {
    fun toJson(): JSONObject {
        val o = JSONObject().put("path", path).put("mode", mode).put("type", "blob")
        if (content != null) o.put("content", content) else o.put("sha", sha ?: "")
        return o
    }
}

class Plan(val tree: MutableList<TreeEntry>, val upload: List<GpFile>, val unchanged: Int, val removed: Int)

/**
 * Decides how each file reaches GitHub (mirror mode: the branch becomes exactly the zip).
 * existing: path -> blob in the branch now. known: blob shas already in the repo.
 * tree = entries ready for the tree request, upload = files that need a blob request, removed = files only in the repo.
 */
fun planMirror(files: List<GpFile>, existing: Map<String, ExistingBlob> = emptyMap(), known: Set<String> = emptySet()): Plan {
    val tree = ArrayList<TreeEntry>()
    val upload = ArrayList<GpFile>()
    var unchanged = 0
    for (f in files) {
        val old = existing[f.path]
        val text = f.text
        if (old != null && old.sha == f.sha && old.mode == f.mode) { unchanged++; tree.add(TreeEntry(f.path, f.mode, sha = f.sha)) }
        else if (f.sha in known) tree.add(TreeEntry(f.path, f.mode, sha = f.sha))
        else if (text != null) tree.add(TreeEntry(f.path, f.mode, content = text))
        else upload.add(f)
    }
    val inZip = files.map { it.path }.toHashSet()
    val removed = existing.keys.count { it !in inZip }
    return Plan(tree, upload, unchanged, removed)
}

/** Splits tree entries into requests by count and inline-text size. */
fun chunkTree(entries: List<TreeEntry>, maxEntries: Int = 500, maxBytes: Int = 4 shl 20): List<List<TreeEntry>> {
    val out = ArrayList<List<TreeEntry>>()
    var cur = ArrayList<TreeEntry>()
    var size = 0
    for (e in entries) {
        val s = e.content?.length ?: 0
        if (cur.isNotEmpty() && (cur.size >= maxEntries || size + s > maxBytes)) { out.add(cur); cur = ArrayList(); size = 0 }
        cur.add(e); size += s
    }
    if (cur.isNotEmpty()) out.add(cur)
    return out
}
