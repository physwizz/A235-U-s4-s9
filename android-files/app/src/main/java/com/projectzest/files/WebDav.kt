package com.projectzest.files

import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * WebDAV without a library (HttpURLConnection + the XML parser that ships with the platform): list a folder, download, upload,
 * new folder, delete. Only https:// is accepted unless [allowCleartext] is set on purpose.
 *
 * NOT reachable yet: Zile does not declare the INTERNET permission, so Android blocks every connection from this class.
 * Adding the permission also changes the "Zile has no internet access" claim of the privacy page, so it is left to you (docs/NETWORK_STORAGE.md).
 * The response parser is pure and is covered by WebDavTest.
 */
object DavParse {
    data class Entry(val name: String, val path: String, val isDir: Boolean, val size: Long, val modified: Long)

    private const val NS = "DAV:"

    /** Parses a PROPFIND multistatus. [self] is the folder that was asked for: its own entry is left out. A DOCTYPE is refused (no entity tricks). */
    fun parse(xml: String, self: String): List<Entry> {
        if (xml.contains("<!DOCTYPE", ignoreCase = true) || xml.contains("<!ENTITY", ignoreCase = true)) return emptyList()
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
                .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        }.getOrNull() ?: return emptyList()
        val selfNorm = decodePath(self).trimEnd('/')
        val out = ArrayList<Entry>()
        val responses = doc.getElementsByTagNameNS(NS, "response")
        for (i in 0 until responses.length) {
            val r = responses.item(i) as? Element ?: continue
            val href = r.firstText("href") ?: continue
            val path = decodePath(href)
            if (path.trimEnd('/') == selfNorm) continue
            val isDir = r.getElementsByTagNameNS(NS, "collection").length > 0
            val size = r.firstText("getcontentlength")?.trim()?.toLongOrNull() ?: 0L
            val mod = r.firstText("getlastmodified")?.let { parseDate(it) } ?: 0L
            val name = path.trimEnd('/').substringAfterLast('/')
            if (name.isEmpty() || name == "." || name == "..") continue
            out.add(Entry(name, path, isDir, size, mod))
        }
        return out.sortedWith(compareByDescending<Entry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    private fun Element.firstText(local: String): String? =
        getElementsByTagNameNS(NS, local).item(0)?.textContent

    /** The server may answer with a full URL or just a path, with %20 escapes. A path with ".." in it is never returned. */
    fun decodePath(href: String): String {
        val raw = href.trim().let { if (it.contains("://")) runCatching { URI(it).rawPath }.getOrNull() ?: it else it }
        val p = runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)
        return if (p.split('/').any { it == ".." }) "/" else p
    }

    fun parseDate(s: String): Long? = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT") }.parse(s.trim())?.time
    }.getOrNull()

    const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
}

class WebDavClient(
    private val base: String,
    private val user: String,
    private val password: String,
    private val allowCleartext: Boolean = false,
    private val timeoutMs: Int = 15_000,
) {
    init { require(base.startsWith("https://") || (allowCleartext && base.startsWith("http://"))) { "https only" } }

    private fun url(path: String): URL = URL(base.trimEnd('/') + "/" + path.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") })

    private fun open(path: String, method: String): HttpURLConnection = (url(path).openConnection() as HttpURLConnection).apply {
        requestMethod = method; connectTimeout = timeoutMs; readTimeout = timeoutMs; instanceFollowRedirects = false
        if (user.isNotEmpty()) setRequestProperty("Authorization", "Basic " + android.util.Base64.encodeToString("$user:$password".toByteArray(), android.util.Base64.NO_WRAP))
    }

    private fun HttpURLConnection.check(vararg ok: Int) {
        if (responseCode !in ok) throw java.io.IOException("HTTP $responseCode")
    }

    fun list(path: String): List<DavParse.Entry> {
        val c = open(path, "PROPFIND").apply { setRequestProperty("Depth", "1"); setRequestProperty("Content-Type", "application/xml"); doOutput = true }
        try {
            c.outputStream.use { it.write(DavParse.PROPFIND_BODY.toByteArray()) }
            c.check(207)
            return DavParse.parse(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }, url(path).path)
        } finally { c.disconnect() }
    }

    fun download(path: String, dest: File) {
        val c = open(path, "GET")
        try { c.check(200); c.inputStream.use { i -> dest.outputStream().use { o -> i.copyTo(o) } } } finally { c.disconnect() }
    }

    fun upload(path: String, src: File) {
        val c = open(path, "PUT").apply { doOutput = true; setFixedLengthStreamingMode(src.length()) }
        try { src.inputStream().use { i -> c.outputStream.use { o -> i.copyTo(o) } }; c.check(200, 201, 204) } finally { c.disconnect() }
    }

    fun mkdir(path: String) { val c = open(path, "MKCOL"); try { c.check(201) } finally { c.disconnect() } }
    fun delete(path: String) { val c = open(path, "DELETE"); try { c.check(200, 204) } finally { c.disconnect() } }
}
