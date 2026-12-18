package com.projectzest.downloader

import java.io.InputStream

/** معاينة سريعة لأي موقع من وسوم og:* في أول الصفحة (قبل ما yt-dlp يخلّص التحليل). */
object OgPreviewLogic {
    const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
    private const val MAX_BYTES = 131_072

    // مواقع بتعرض صفحة تسجيل دخول عامة لأي لينك: العنوان والصورة هناك مضلّلين
    private val WALLED = setOf("instagram.com", "facebook.com", "fb.watch", "twitter.com", "x.com", "threads.net")

    private val HOST = Regex("""^https://([^/:?#]+)""", RegexOption.IGNORE_CASE)
    private val META = Regex("""<meta\s[^>]*>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([a-zA-Z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val TITLE = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val NUMERIC = Regex("""&#(x?)([0-9a-fA-F]+);""")

    /** https بس، ومن غير مواقع تسجيل الدخول. */
    fun eligible(url: String): Boolean {
        val host = HOST.find(url)?.groupValues?.get(1)?.lowercase() ?: return false
        val bare = host.removePrefix("www.").removePrefix("m.")
        return WALLED.none { bare == it || bare.endsWith(".$it") }
    }

    /** بيقرا لحد </head> (أو 128KB) بس، مش الصفحة كلها. */
    fun readHead(input: InputStream): String {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (buf.size() < MAX_BYTES) {
            val n = input.read(chunk)
            if (n < 0) break
            buf.write(chunk, 0, n)
            if (String(buf.toByteArray(), Charsets.ISO_8859_1).contains("</head>", ignoreCase = true)) break
        }
        return buf.toString("UTF-8")
    }

    fun parse(html: String): MediaInfo? {
        val meta = HashMap<String, String>()
        for (m in META.findAll(html)) {
            val attrs = ATTR.findAll(m.value).associate { g -> g.groupValues[1].lowercase() to g.groupValues[2].ifEmpty { g.groupValues[3] } }
            val key = (attrs["property"] ?: attrs["name"])?.lowercase() ?: continue
            val v = attrs["content"] ?: continue
            if (key !in meta && v.isNotBlank()) meta[key] = v
        }
        val rawTitle = meta["og:title"] ?: meta["twitter:title"] ?: TITLE.find(html)?.groupValues?.get(1) ?: ""
        val title = decode(rawTitle).replace(Regex("""\s+"""), " ").trim()
        if (title.isEmpty()) return null
        val image = (meta["og:image"] ?: meta["og:image:url"] ?: meta["twitter:image"])
            ?.let { decode(it).trim() }
            ?.let { if (it.startsWith("//")) "https:$it" else it }
            ?.takeIf { it.startsWith("https://") }
        val by = (meta["author"] ?: meta["article:author"] ?: meta["og:site_name"])
            ?.let { decode(it).trim() }
            ?.takeIf { it.isNotEmpty() && !it.startsWith("http") }
        val duration = (meta["video:duration"] ?: meta["og:video:duration"])?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return MediaInfo(title.take(300), image, by, duration)
    }

    private fun decode(s: String): String {
        val named = s.replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        val numeric = NUMERIC.replace(named) { m ->
            val code = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return numeric.replace("&amp;", "&")
    }
}
