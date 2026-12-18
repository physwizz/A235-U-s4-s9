package com.projectzest.downloader

import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** متابعة RSS / Atom (بودكاست): بيقرا الحلقات ويطلع الجديد بس. */
object FeedLogic {
    data class Episode(val id: String, val title: String, val url: String)

    const val MAX_BYTES = 2_000_000
    const val MAX_ITEMS = 200

    private fun httpOnly(u: String?): String? = u?.trim()?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }

    private fun Element.kids(name: String): List<Element> {
        val out = ArrayList<Element>()
        val n = childNodes
        for (i in 0 until n.length) {
            val e = n.item(i) as? Element ?: continue
            if ((e.localName ?: e.tagName.substringAfter(':')) == name) out.add(e)
        }
        return out
    }

    private fun Element.text(name: String) = kids(name).firstOrNull()?.textContent?.trim().orEmpty()

    /** بيرجّع null لو الملف مش XML سليم أو فيه DOCTYPE/ENTITY (حماية XXE) أو أكبر من الحد. */
    fun parse(xml: String): List<Episode>? {
        if (xml.length > MAX_BYTES) return null
        if (Regex("<!(DOCTYPE|ENTITY)", RegexOption.IGNORE_CASE).containsMatchIn(xml)) return null
        val doc = runCatching {
            val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            f.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        }.getOrNull() ?: return null
        val root = doc.documentElement ?: return null
        val out = ArrayList<Episode>()
        val rootName = root.localName ?: root.tagName
        if (rootName == "rss" || rootName == "RDF") {
            val channel = root.kids("channel").firstOrNull() ?: root
            for (item in channel.kids("item")) {
                val enc = item.kids("enclosure").firstOrNull()?.getAttribute("url")
                val url = httpOnly(enc) ?: httpOnly(item.text("link")) ?: continue
                val id = item.text("guid").ifEmpty { url }
                out.add(Episode(id, item.text("title").ifEmpty { url }, url))
            }
        } else if (rootName == "feed") {
            for (e in root.kids("entry")) {
                val links = e.kids("link")
                val enc = links.firstOrNull { it.getAttribute("rel") == "enclosure" }?.getAttribute("href")
                val alt = links.firstOrNull { it.getAttribute("rel").let { r -> r.isEmpty() || r == "alternate" } }?.getAttribute("href")
                val url = httpOnly(enc) ?: httpOnly(alt) ?: continue
                out.add(Episode(e.text("id").ifEmpty { url }, e.text("title").ifEmpty { url }, url))
            }
        } else return null
        return out.distinctBy { it.id }.take(MAX_ITEMS)
    }

    /**
     * الحلقات اللي لسه متشافتش. أول مرة (seen فاضي) بنعلّم الكل كمشاف وننزّل آخر [firstRunTake] بس،
     * عشان متابعة بودكاست فيه 500 حلقة متنزّلش كلها.
     */
    fun fresh(episodes: List<Episode>, seen: Set<String>, firstRunTake: Int = 1): List<Episode> =
        if (seen.isEmpty()) episodes.take(firstRunTake.coerceAtLeast(0)) else episodes.filter { it.id !in seen }

    /** الـ ids الجديدة اللي تتضاف لقايمة المشاف، محدودة بآخر [cap] عشان التخزين ميكبرش. */
    fun updateSeen(seen: Set<String>, episodes: List<Episode>, cap: Int = 1000): Set<String> =
        (seen + episodes.map { it.id }).toList().takeLast(cap).toSet()
}

/** سلة "شاهد/نزّل بعدين": لينك محفوظ من غير تحميل، بيتنزّل لما الشرط يتحقق. */
object ReadLaterLogic {
    enum class Cond { ANY, WIFI, WIFI_CHARGING }
    data class Item(val url: String, val addedMs: Long, val cond: Cond)

    const val MAX = 300

    fun key(url: String): String = url.trim().substringBefore('#').trimEnd('/').lowercase()

    fun add(list: List<Item>, url: String, nowMs: Long, cond: Cond): List<Item> {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) return list
        if (list.any { key(it.url) == key(u) }) return list
        return (list + Item(u, nowMs, cond)).takeLast(MAX)
    }

    fun remove(list: List<Item>, url: String): List<Item> = list.filterNot { key(it.url) == key(url) }

    fun ready(list: List<Item>, onWifi: Boolean, charging: Boolean): List<Item> = list.filter {
        when (it.cond) {
            Cond.ANY -> true
            Cond.WIFI -> onWifi
            Cond.WIFI_CHARGING -> onWifi && charging
        }
    }

    fun serialize(list: List<Item>): String = list.joinToString("\n") { "${it.addedMs}\t${it.cond.name}\t${it.url.replace(Regex("[\\t\\r\\n]"), "")}" }

    fun parse(text: String?): List<Item> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lines().mapNotNull { l ->
            val f = l.split('\t', limit = 3)
            if (f.size < 3) return@mapNotNull null
            val ms = f[0].toLongOrNull() ?: return@mapNotNull null
            val c = Cond.entries.firstOrNull { it.name == f[1] } ?: return@mapNotNull null
            if (!(f[2].startsWith("http://", true) || f[2].startsWith("https://", true))) return@mapNotNull null
            Item(f[2], ms, c)
        }.take(MAX)
    }
}
