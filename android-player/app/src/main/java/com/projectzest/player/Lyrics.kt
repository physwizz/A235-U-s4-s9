package com.projectzest.player

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset

/** [timeMs] = [UNSYNCED] لو الكلمات من غير توقيت (بتتعرض ثابتة من غير تلوين). */
data class LyricLine(val timeMs: Long, val text: String)

const val UNSYNCED = -1L

/** أقصى حجم بنقراه للكلمات (ملف أو tag) عشان ملف غلط ما يملاش الذاكرة. */
private const val MAX_LYRICS_BYTES = 1_000_000

/**
 * يحاول يلاقي ملف .lrc جنب المسار، أو بنفس اسم الملف.
 * على أندرويد 11+ القراءة المباشرة دي بتفشل غالبًا (Scoped Storage)، فبنكمّل بالمجلد المختار والـ tags المدمجة.
 */
fun findLrcFile(path: String): File? {
    if (path.isBlank()) return null
    val f = File(path)
    val parent = f.parentFile ?: return null
    val base = f.nameWithoutExtension
    val candidates = listOf(
        File(parent, "$base.lrc"),
        File(parent, "$base.LRC"),
        File(parent, "${f.name}.lrc"),
    )
    return candidates.firstOrNull { it.isFile && it.canRead() }
}

/**
 * ترتيب البحث: ملف .lrc جنب الأغنية، ثم المجلد اللي المستخدم اختاره (SAF)، ثم الكلمات المدمجة في الملف (ID3 USLT / FLAC).
 * أول مصدر فيه توقيت بيكسب، ولو كلهم من غير توقيت بنرجّع أول واحد.
 */
/** ملف الكلمات اللي المستخدم استورده يدويًا للأغنية دي (بيتخزن جوه التطبيق، من غير ما نلمس ملفاته). */
fun importedLyricsFile(ctx: Context, track: Track): File = File(File(ctx.filesDir, "lyrics"), "${track.id}.lrc")

/** بيقرا ملف كلمات من [uri] ويحفظه للأغنية. بيرجع true لو فيه سطور صالحة. */
fun importLyricsFile(ctx: Context, track: Track, uri: Uri): Boolean = try {
    val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readLimited() } ?: return false
    val text = decodeLyricBytes(raw)
    if (parseLyricsText(text).isEmpty()) false
    else {
        val f = importedLyricsFile(ctx, track)
        f.parentFile?.mkdirs()
        f.writeText(text)
        true
    }
} catch (_: Exception) { false }

fun loadLyrics(ctx: Context, track: Track, treeUri: String? = null): List<LyricLine>? {
    var plain: List<LyricLine>? = null
    fun consider(text: String?): List<LyricLine>? {
        val lines = text?.let { parseLyricsText(it) }?.takeIf { it.isNotEmpty() } ?: return null
        if (lines.first().timeMs >= 0) return lines
        if (plain == null) plain = lines
        return null
    }

    importedLyricsFile(ctx, track).takeIf { it.isFile }?.let { f ->
        consider(try { decodeLyricBytes(f.inputStream().use { it.readLimited() }) } catch (_: Exception) { null })?.let { return it }
    }
    findLrcFile(track.path)?.let { f ->
        consider(try { decodeLyricBytes(f.inputStream().use { it.readLimited() }) } catch (_: Exception) { null })?.let { return it }
    }
    if (!treeUri.isNullOrBlank()) {
        consider(readLrcFromTree(ctx, Uri.parse(treeUri), lrcBaseName(track.path)))?.let { return it }
    }
    consider(readEmbeddedLyrics(ctx, track.uri))?.let { return it }
    return plain
}

private fun lrcBaseName(path: String): String = File(path).nameWithoutExtension

private fun InputStream.readLimited(): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < MAX_LYRICS_BYTES) {
        val n = read(buf, 0, minOf(buf.size, MAX_LYRICS_BYTES - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/** UTF-8 أولًا (مع شيل BOM)، ولو فيه حروف باظت نجرّب windows-1256 (ملفات عربي قديمة). */
fun decodeLyricBytes(bytes: ByteArray): String {
    val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
    val utf8 = String(bytes, start, bytes.size - start, Charsets.UTF_8)
    if ('\uFFFD' !in utf8) return utf8
    return try { String(bytes, start, bytes.size - start, Charset.forName("windows-1256")) } catch (_: Exception) { utf8 }
}

// ───────── مجلد SAF اللي المستخدم يختاره ─────────

/** بيدوّر على `<base>.lrc` في المجلد المختار (ومجلداته الفرعية من مستوى واحد). */
private fun readLrcFromTree(ctx: Context, tree: Uri, base: String): String? = try {
    val cr = ctx.contentResolver
    val rootId = DocumentsContract.getTreeDocumentId(tree)
    val wanted = "$base.lrc"
    fun children(docId: String): List<Triple<String, String, Boolean>> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val out = ArrayList<Triple<String, String, Boolean>>()
        cr.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += Triple(c.getString(0), c.getString(1).orEmpty(), c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return out
    }
    val top = children(rootId)
    val hit = top.firstOrNull { !it.third && it.second.equals(wanted, ignoreCase = true) }
        ?: top.filter { it.third }.take(50).firstNotNullOfOrNull { dir ->
            children(dir.first).firstOrNull { !it.third && it.second.equals(wanted, ignoreCase = true) }
        }
    hit?.let { h ->
        cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, h.first))?.use { decodeLyricBytes(it.readLimited()) }
    }
} catch (_: Exception) {
    null
}

/** اسم المجلد المختار للعرض في الإعدادات (آخر جزء من الـ document id). */
fun lyricsTreeLabel(uri: String): String = try {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfterLast(':').substringAfterLast('/').ifBlank { uri }
} catch (_: Exception) {
    uri
}

// ───────── كلمات مدمجة في الملف ─────────

private fun readEmbeddedLyrics(ctx: Context, uri: Uri): String? = try {
    ctx.contentResolver.openInputStream(uri)?.use { readEmbeddedLyrics(it) }
} catch (_: Exception) {
    null
}

/** بيقرا كلمات من tag مدمج: ID3v2 (USLT) لملفات MP3، أو Vorbis comment (LYRICS) لملفات FLAC. null لو مفيش. */
fun readEmbeddedLyrics(input: InputStream): String? {
    val head = ByteArray(4)
    if (input.readFully(head) < 4) return null
    return when {
        head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() -> readId3Lyrics(input, head)
        head[0] == 'f'.code.toByte() && head[1] == 'L'.code.toByte() && head[2] == 'a'.code.toByte() && head[3] == 'C'.code.toByte() -> readFlacLyrics(input)
        else -> null
    }
}

private fun InputStream.readFully(buf: ByteArray): Int {
    var n = 0
    while (n < buf.size) {
        val r = read(buf, n, buf.size - n)
        if (r < 0) break
        n += r
    }
    return n
}

private fun InputStream.skipFully(count: Long) {
    var left = count
    val sink = ByteArray(4096)
    while (left > 0) {
        val s = skip(left)
        if (s > 0) { left -= s; continue }
        val r = read(sink, 0, minOf(sink.size.toLong(), left).toInt())
        if (r < 0) return
        left -= r
    }
}

private fun syncsafe(b: ByteArray, off: Int): Int =
    ((b[off].toInt() and 0x7F) shl 21) or ((b[off + 1].toInt() and 0x7F) shl 14) or ((b[off + 2].toInt() and 0x7F) shl 7) or (b[off + 3].toInt() and 0x7F)

private fun be32(b: ByteArray, off: Int): Int =
    ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

private fun readId3Lyrics(input: InputStream, firstFour: ByteArray): String? {
    // firstFour = "ID3" + major version؛ باقي الهيدر 6 bytes
    val rest = ByteArray(6)
    if (input.readFully(rest) < 6) return null
    val major = firstFour[3].toInt()
    if (major !in 2..4) return null
    val flags = rest[1].toInt()
    val tagSize = syncsafe(rest, 2)
    if (tagSize <= 0 || tagSize > MAX_LYRICS_BYTES * 8) return null
    val tag = ByteArray(tagSize)
    val got = input.readFully(tag)
    if (got < 8) return null
    var pos = 0
    if (major >= 3 && flags and 0x40 != 0 && got >= 4) {   // extended header
        pos = if (major == 4) syncsafe(tag, 0) else be32(tag, 0) + 4
    }
    val idLen = if (major == 2) 3 else 4
    val hdrLen = if (major == 2) 6 else 10
    while (pos + hdrLen <= got) {
        if (tag[pos].toInt() == 0) break   // padding
        val id = String(tag, pos, idLen, Charsets.ISO_8859_1)
        val size = when (major) {
            2 -> ((tag[pos + 3].toInt() and 0xFF) shl 16) or ((tag[pos + 4].toInt() and 0xFF) shl 8) or (tag[pos + 5].toInt() and 0xFF)
            4 -> syncsafe(tag, pos + 4)
            else -> be32(tag, pos + 4)
        }
        val body = pos + hdrLen
        if (size < 0 || body + size > got) break
        if (id == "USLT" || id == "ULT") return decodeUslt(tag, body, size)
        pos = body + size
    }
    return null
}

/** USLT = [encoding][lang×3][descriptor + terminator][text]. */
private fun decodeUslt(b: ByteArray, off: Int, size: Int): String? {
    if (size < 5) return null
    val enc = b[off].toInt()
    var p = off + 4
    val end = off + size
    val wide = enc == 1 || enc == 2
    // نفوّت الـ content descriptor لحد الـ terminator (byte واحد أو 2 للـ UTF-16)
    while (p < end) {
        if (wide) { if (p + 1 < end && b[p].toInt() == 0 && b[p + 1].toInt() == 0) { p += 2; break }; p += 2 }
        else { if (b[p].toInt() == 0) { p += 1; break }; p += 1 }
    }
    if (p >= end) return null
    val cs = when (enc) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }
    val text = String(b, p, end - p, cs).trim('\u0000', '\uFEFF', ' ', '\n', '\r')
    return text.takeIf { it.isNotBlank() }
}

private fun readFlacLyrics(input: InputStream): String? {
    while (true) {
        val h = ByteArray(4)
        if (input.readFully(h) < 4) return null
        val last = h[0].toInt() and 0x80 != 0
        val type = h[0].toInt() and 0x7F
        val len = ((h[1].toInt() and 0xFF) shl 16) or ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
        if (type == 4) {
            if (len > MAX_LYRICS_BYTES * 4) return null
            val b = ByteArray(len)
            if (input.readFully(b) < len) return null
            return parseVorbisLyrics(b)
        }
        input.skipFully(len.toLong())
        if (last) return null
    }
}

private fun le32(b: ByteArray, off: Int): Int =
    (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or ((b[off + 2].toInt() and 0xFF) shl 16) or ((b[off + 3].toInt() and 0xFF) shl 24)

private fun parseVorbisLyrics(b: ByteArray): String? {
    if (b.size < 8) return null
    var p = 4 + le32(b, 0)
    if (p < 0 || p + 4 > b.size) return null
    val count = le32(b, p)
    p += 4
    repeat(count.coerceAtMost(10_000)) {
        if (p + 4 > b.size) return null
        val l = le32(b, p)
        p += 4
        if (l < 0 || p + l > b.size) return null
        val entry = String(b, p, l, Charsets.UTF_8)
        p += l
        val eq = entry.indexOf('=')
        if (eq > 0) {
            val key = entry.substring(0, eq)
            if (key.equals("LYRICS", true) || key.equals("UNSYNCEDLYRICS", true) || key.equals("SYNCEDLYRICS", true)) {
                return entry.substring(eq + 1).takeIf { it.isNotBlank() }
            }
        }
    }
    return null
}

// ───────── الـ parser ─────────

private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
private val OFFSET_TAG = Regex("""^\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
private val WORD_TAG = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")

/**
 * Parser لـ LRC:
 *  - `[mm:ss.xx]` أو `[mm:ss]`، وأكتر من timestamp في نفس السطر: `[00:12.00][00:45.00]text`
 *  - `[offset:+500]` بالمللي ثانية (موجب = الكلمات تظهر أبكر)
 *  - tags الميتا (`[ar:]`, `[ti:]`...) بتتتجاهل، وtags الكلمة `<00:12.00>` بتتشال
 */
fun parseLrc(raw: String): List<LyricLine> {
    var offset = 0L
    val out = ArrayList<LyricLine>()
    for (rawLine in raw.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        val offsetTag = OFFSET_TAG.find(line)
        if (offsetTag != null) {
            offset = offsetTag.groupValues[1].toLongOrNull() ?: 0L
            continue
        }
        var idx = 0
        val times = ArrayList<Long>()
        while (true) {
            val m = TIME_TAG.matchAt(line, idx) ?: break
            val min = m.groupValues[1].toLongOrNull() ?: break
            val sec = m.groupValues[2].toLongOrNull() ?: break
            val frac = m.groupValues[3]
            val ms = when (frac.length) {
                0 -> 0L
                1 -> frac.toLong() * 100
                2 -> frac.toLong() * 10
                else -> frac.take(3).toLong()
            }
            times += min * 60_000 + sec * 1000 + ms
            idx = m.range.last + 1
        }
        if (times.isEmpty()) continue
        val body = WORD_TAG.replace(line.substring(idx), "").trim()
        if (body.isEmpty()) continue
        for (t in times) out.add(LyricLine((t - offset).coerceAtLeast(0), body))
    }
    return out.sortedBy { it.timeMs }
}

/** LRC لو فيه توقيت، وإلا كل سطر غير فاضي كسطر من غير توقيت. */
fun parseLyricsText(raw: String): List<LyricLine> {
    val synced = parseLrc(raw)
    if (synced.isNotEmpty()) return synced
    return raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(UNSYNCED, it) }.toList()
}

fun currentLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty() || lines[0].timeMs < 0) return -1
    var i = 0
    while (i + 1 < lines.size && lines[i + 1].timeMs <= positionMs) i++
    return if (lines[i].timeMs <= positionMs) i else -1
}
