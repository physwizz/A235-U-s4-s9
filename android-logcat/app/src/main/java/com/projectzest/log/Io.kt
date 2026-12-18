package com.projectzest.log

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

const val MAX_CHARS = 5_000_000
const val MAX_BYTES = 64 * 1024 * 1024

/** truncated = الملف أكبر من الحد (أو الـ gzip بتاعه مقطوع)، فالنص اللي اتقرا مش الملف كله. */
class ReadResult(val text: String, val truncated: Boolean, val gzip: Boolean, val zip: Boolean = false)

/** قراءة الملفات: بتقرا لحد آخر الملف (القديم كان بيعمل read() واحدة بس)، وبتفك gzip تلقائياً. */
object Io {
    class Opened(val stream: InputStream, val gzip: Boolean, val zip: Boolean = false)

    /** بيكتشف gzip من أول بايتين (1f 8b) مش من الامتداد، فـ .gz و .log.gz و ملف gzip بلا امتداد كلهم شغالين. */
    fun open(raw: InputStream): Opened {
        val p = PushbackInputStream(raw, 4)
        val h = ByteArray(4)
        var n = 0
        while (n < 4) {
            val r = p.read(h, n, 4 - n)
            if (r < 0) break
            n += r
        }
        if (n > 0) p.unread(h, 0, n)
        val gz = n >= 2 && h[0] == 0x1f.toByte() && h[1] == 0x8b.toByte()
        val zip = n == 4 && h[0] == 'P'.code.toByte() && h[1] == 'K'.code.toByte() && h[2] == 3.toByte() && h[3] == 4.toByte()
        return when {
            gz -> Opened(GZIPInputStream(p, 16 * 1024), true)
            zip -> Opened(ZipTextStream(ZipInputStream(p)), false, true)
            else -> Opened(p, false)
        }
    }

    /** ملفات النص جوه zip (مثلاً bugreport.zip): بنوصّل كل الـ .txt/.log ورا بعض، ونتخطى الباقي (proto, صور, zip جوه zip). */
    private class ZipTextStream(private val z: ZipInputStream) : InputStream() {
        private var inEntry = false
        private var sep = 0

        private fun wanted(n: String): Boolean {
            val l = n.lowercase()
            return !l.endsWith("/") && (l.endsWith(".txt") || l.endsWith(".log"))
        }

        override fun read(): Int {
            val b = ByteArray(1)
            val n = read(b, 0, 1)
            return if (n <= 0) -1 else b[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (true) {
                if (sep > 0) { b[off] = '\n'.code.toByte(); sep--; return 1 }
                if (!inEntry) {
                    var e = z.nextEntry
                    while (e != null && !wanted(e.name)) e = z.nextEntry
                    if (e == null) return -1
                    inEntry = true
                }
                val n = z.read(b, off, len)
                if (n >= 0) return n
                inEntry = false
                sep = 1
            }
        }

        override fun close() = z.close()
    }

    /** قراءة سطر بسطر من غير ما نبني String كبير (لـ mapping.txt). gzip/zip بيتفكوا تلقائياً. */
    fun <T> useLines(raw: InputStream, block: (Sequence<String>) -> T): T =
        open(raw).stream.bufferedReader(Charsets.UTF_8).use { block(it.lineSequence()) }

    /**
     * keepTail = true (لوج): لو الملف أكبر من max بنحتفظ بآخره (الكراش غالباً في الآخر).
     * keepTail = false (mapping.txt): بنحتفظ بأوله.
     */
    fun readText(raw: InputStream, max: Int = MAX_CHARS, keepTail: Boolean = true): ReadResult {
        val o = open(raw)
        val sb = StringBuilder()
        var truncated = false
        try {
            o.stream.use { s ->
                val r = InputStreamReader(s, Charsets.UTF_8)
                val buf = CharArray(16 * 1024)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.length > max) {
                        truncated = true
                        if (!keepTail) { sb.setLength(max); break }
                        if (sb.length > max * 2) sb.delete(0, sb.length - max)
                    }
                }
            }
        } catch (e: IOException) {
            truncated = true   // gzip مقطوع: بنحلل اللي اتقرا
        }
        if (sb.length > max) {
            if (keepTail) sb.delete(0, sb.length - max) else sb.setLength(max)
        }
        if (truncated && keepTail) {
            val nl = sb.indexOf("\n")
            if (nl in 0..2000) sb.delete(0, nl + 1)   // شيل أول سطر مقطوع
        }
        return ReadResult(sb.toString(), truncated, o.gzip, o.zip)
    }

    /** null لو الملف أكبر من max. */
    fun readBytes(raw: InputStream, max: Int = MAX_BYTES): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        raw.use { s ->
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                if (out.size() + n > max) return null
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    fun readUri(ctx: Context, uri: Uri, max: Int = MAX_CHARS, keepTail: Boolean = true): ReadResult? =
        try {
            ctx.contentResolver.openInputStream(uri)?.let { readText(it, max, keepTail) }
        } catch (e: Exception) { null }

    fun readUriBytes(ctx: Context, uri: Uri): ByteArray? =
        try {
            ctx.contentResolver.openInputStream(uri)?.let { readBytes(it) }
        } catch (e: Exception) { null }

    fun displayName(ctx: Context, uri: Uri): String {
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) return n
                }
            }
        } catch (e: Exception) { }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }
}
