package com.projectzest.downloader

import java.util.Locale

/** تطبيع نص للمقارنة: حروف صغيرة، من غير تشكيل عربي، ومسافات مضغوطة. */
object IdeaText {
    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s.lowercase(Locale.ROOT)) {
            val code = c.code
            if (code in 0x064B..0x0652 || code == 0x0670 || code == 0x0640) continue // تشكيل وتطويل
            sb.append(c)
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    /** اسم مجلد آمن: اسم واحد، من غير مسارات ولا رموز ممنوعة. null لو مبقاش فيه حاجة. */
    fun safeFolder(s: String?): String? {
        if (s == null) return null
        val t = s.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trim().trim('.').trim()
        return t.takeIf { it.isNotEmpty() && it != ".." }?.take(60)
    }
}

/**
 * قواعد تلقائية: "قناة كذا ← صوت في مجلد كذا" أو "موقع كذا ← 720p". قاعدة القناة بتغلب قاعدة الموقع، والحقول الفاضية بتتاخد من الأضعف.
 * بتتخزّن كسطور بـ tab (من غير JSON) فتتختبر على JVM.
 */
object AutoRulesLogic {
    enum class Kind { CHANNEL, SITE }

    /** audio: true صوت / false فيديو / null سيب الاختيار الحالي. quality: ارتفاع الفيديو أو null. folder: اسم مجلد أو null. */
    data class Rule(val kind: Kind, val pattern: String, val audio: Boolean? = null, val quality: Int? = null, val folder: String? = null)

    data class Resolved(val audio: Boolean? = null, val quality: Int? = null, val folder: String? = null) {
        val isEmpty get() = audio == null && quality == null && folder == null
    }

    const val MAX_RULES = 50
    val QUALITIES = listOf(360, 480, 720, 1080)

    fun hostOf(url: String): String? {
        val m = Regex("^https?://([^/:?#@]+@)?([^/:?#]+)", RegexOption.IGNORE_CASE).find(url.trim()) ?: return null
        return m.groupValues[2].lowercase(Locale.ROOT).removePrefix("www.").takeIf { it.isNotEmpty() }
    }

    private fun cleanPattern(kind: Kind, p: String): String {
        val t = p.replace(Regex("[\\t\\r\\n]"), " ").trim()
        return if (kind == Kind.SITE) (hostOf(t) ?: t.lowercase(Locale.ROOT).removePrefix("www.")) else t
    }

    fun make(kind: Kind, pattern: String, audio: Boolean?, quality: Int?, folder: String?): Rule? {
        val p = cleanPattern(kind, pattern)
        if (p.isEmpty()) return null
        val q = quality?.takeIf { it in QUALITIES }
        val f = IdeaText.safeFolder(folder)
        if (audio == null && q == null && f == null) return null // قاعدة من غير أثر
        return Rule(kind, p, audio, q, f)
    }

    fun matches(rule: Rule, channel: String?, host: String?): Boolean = when (rule.kind) {
        Kind.CHANNEL -> !channel.isNullOrBlank() && IdeaText.norm(channel) == IdeaText.norm(rule.pattern)
        Kind.SITE -> host != null && (host == rule.pattern || host.endsWith("." + rule.pattern))
    }

    fun resolve(rules: List<Rule>, channel: String?, url: String): Resolved {
        val host = hostOf(url)
        val site = rules.firstOrNull { it.kind == Kind.SITE && matches(it, channel, host) }
        val chan = rules.firstOrNull { it.kind == Kind.CHANNEL && matches(it, channel, host) }
        return Resolved(
            audio = chan?.audio ?: site?.audio,
            quality = chan?.quality ?: site?.quality,
            folder = chan?.folder ?: site?.folder,
        )
    }

    /** إضافة/استبدال قاعدة بنفس النوع والنمط. */
    fun upsert(rules: List<Rule>, rule: Rule): List<Rule> {
        val same = { r: Rule -> r.kind == rule.kind && IdeaText.norm(r.pattern) == IdeaText.norm(rule.pattern) }
        val out = rules.filterNot(same) + rule
        return out.takeLast(MAX_RULES)
    }

    fun serialize(rules: List<Rule>): String = rules.joinToString("\n") {
        listOf(it.kind.name, it.pattern, when (it.audio) { true -> "a"; false -> "v"; null -> "" }, it.quality?.toString() ?: "", it.folder ?: "").joinToString("\t")
    }

    fun parse(text: String?): List<Rule> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 5) return@mapNotNull null
            val kind = Kind.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
            make(kind, f[1], when (f[2]) { "a" -> true; "v" -> false; else -> null }, f[3].toIntOrNull(), f[4].ifEmpty { null })
        }.take(MAX_RULES)
    }
}
