package com.projectzest.downloader

/** أسماء الملفات والمجلدات. */

/** شكل اسم الملف. */
enum class NameStyle {
    TITLE, UPLOADER_TITLE, TITLE_UPLOADER;
    fun next(): NameStyle = values()[(ordinal + 1) % values().size]
    companion object { fun fromPref(s: String?): NameStyle = values().firstOrNull { it.name == s } ?: TITLE }
}

object FileNameLogic {
    /** لو مفيش اسم قناة، أو العنوان فيه اسم القناة أصلًا، بنسيب العنوان زي ما هو (من غير تكرار). */
    fun apply(style: NameStyle, title: String, uploader: String?): String {
        val u = uploader?.trim().orEmpty()
        if (style == NameStyle.TITLE || u.isEmpty() || title.contains(u, ignoreCase = true)) return title
        return if (style == NameStyle.UPLOADER_TITLE) "$u - $title" else "$title - $u"
    }
}

/** مجلد فرعي باسم القناة (اختياري) جوّا ZestDownloads. null = من غير مجلد فرعي. */
object FolderLogic {
    /** اسم مجلد آمن من أي نص. null = فاضي أو مفيهوش حروف تنفع. */
    fun forName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return FormatLogic.safeFileName(raw, 60).takeIf { it != "download" }
    }

    fun forUploader(uploader: String?, enabled: Boolean): String? = if (enabled) forName(uploader) else null

    fun forPlaylist(playlist: String?, enabled: Boolean): String? = if (enabled) forName(playlist) else null

    /** مجلد باسم الشهر (2026-12) جوّا المجلد المختار (أو لوحده). whenMs = وقت إضافة التحميل. */
    fun withMonth(folder: String?, enabled: Boolean, whenMs: Long): String? {
        if (!enabled || whenMs <= 0L) return folder
        val month = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(whenMs))
        return if (folder == null) month else "$folder/$month"
    }

    /** مجلد القايمة له الأولوية، وبعده مجلد القناة. */
    fun choose(playlist: String?, playlistFolder: Boolean, uploader: String?, byChannel: Boolean): String? =
        forPlaylist(playlist, playlistFolder) ?: forUploader(uploader, byChannel)
}

/** تاريخ قبل اسم الملف: "2026-12-17 - العنوان" عشان الترتيب الأبجدي يبقى بالتاريخ. */
object DatePrefixLogic {
    fun apply(name: String, enabled: Boolean, millis: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
        if (!enabled || millis <= 0) return name
        val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        f.timeZone = zone
        return f.format(java.util.Date(millis)) + " - " + name
    }
}

// ====================== إضافات v12 ======================

/** اسم المجلد الأساسي جوّا Music/Movies. الافتراضي ZestDownloads، والمستخدم يقدر يغيّره (اسم واحد من غير مسارات). */
object RootFolderLogic {
    const val DEFAULT = "ZestDownloads"
    fun resolve(raw: String?): String = FolderLogic.forName(raw) ?: DEFAULT
}

/** تنضيف "Official Video" وأخواتها من اسم الملف. */
object TitleCleanLogic {
    private const val NOISE = "(?:official|lyrics?\\b|music\\s+video|video\\s*clip|visuali[sz]er|رسمي|كليب|حصري)"
    private const val ALONE = "(?:audio|video|hd|hq|4k|mv|m/v)"
    private val BRACKETED = Regex("""\s*[\(\[【](?:[^\(\)\[\]【】]*$NOISE[^\(\)\[\]【】]*|\s*$ALONE\s*)[\)\]】]""", RegexOption.IGNORE_CASE)
    private val TAIL = Regex("""\s*[|\-–—]\s*(?:the\s+)?official(?:\s+(?:music|lyrics?))?(?:\s+(?:video|audio|clip))?\s*$""", RegexOption.IGNORE_CASE)

    /** لو التنضيف هيسيب اسم فاضي بنرجّع العنوان الأصلي. */
    fun clean(title: String): String {
        val out = title.replace(BRACKETED, "").replace(TAIL, "").replace(Regex("\\s+"), " ").trim().trimEnd('-', '|', '–', '—').trim()
        return out.ifEmpty { title }
    }
}

/** إعادة تسمية: الاسم الجديد بيتنضّف والامتداد القديم بيفضل. null = كتابة فاضية. */
object RenameLogic {
    fun newName(oldDisplayName: String, input: String): String? {
        val ext = oldDisplayName.substringAfterLast('.', "")
        var base = input.trim()
        if (ext.isNotEmpty() && base.endsWith(".$ext", ignoreCase = true)) base = base.dropLast(ext.length + 1)
        if (base.isBlank()) return null
        val safe = FormatLogic.safeFileName(base)
        return if (ext.isEmpty()) safe else "$safe.$ext"
    }
}

/**
 * شيل الإيموجي والرموز التزيينية من اسم الملف (🔥 🎵 ⭐ ♪ ...). الحروف العربية والإنجليزية والأرقام والترقيم مبتتمسّش
 * (ZWNJ بتفضل لأنها بتأثّر على الكتابة الفارسية). لو الاسم كله رموز بنرجّع الأصلي.
 */
object EmojiNameLogic {
    private val SYMBOLS = Regex("""[\x{1F000}-\x{1FAFF}\u2190-\u21FF\u2300-\u23FF\u2460-\u24FF\u25A0-\u27BF\u2900-\u297F\u2B00-\u2BFF\u200D\u20E3\uFE0E\uFE0F\u00A9\u00AE\u2122\u203C\u2049\u3030\u303D\u3297\u3299]""")
    private val SPACES = Regex("\\s+")

    fun strip(title: String): String {
        val out = title.replace(SYMBOLS, " ").replace(SPACES, " ").trim().trimEnd('-', '|', '–', '—').trimStart('-', '|', '–', '—').trim()
        return out.ifEmpty { title }
    }
}

/** أسماء الملفات على أندرويد حدّها 255 **بايت** مش حرف: العربي بايتين والإيموجي/الصيني 3-4، فالقص بالحروف لوحده مش كفاية. */
object NameBytesLogic {
    /** سايبين مساحة للامتداد (.flac) ولاحقة MediaStore لو الاسم متكرر (" (1)"). */
    const val MAX_BYTES = 200

    private fun bytes(cp: Int): Int = when {
        cp < 0x80 -> 1
        cp < 0x800 -> 2
        cp < 0x10000 -> 3
        else -> 4
    }

    /** بيقص عند حدّ الحروف الكاملة (مبيقطعش زوج surrogate نص نص). */
    fun cut(s: String, maxBytes: Int = MAX_BYTES): String {
        var end = 0
        var used = 0
        while (end < s.length) {
            val cp = s.codePointAt(end)
            val b = bytes(cp)
            if (used + b > maxBytes) return s.substring(0, end).trim()
            used += b
            end += Character.charCount(cp)
        }
        return s
    }
}

/** لمسات أخيرة على اسم الملف: هاشتاجات، وسم الجودة، حد الطول، ومسافات ← شرطة سفلية. */
object NameTweakLogic {
    val MAX_STEPS = listOf(0, 50, 80)
    // # قبلها مش حرف/رقم (C# مبتتمسّش) وبعدها كلمة مش رقم لوحده (#1 Hit مبتتمسّش)
    private val HASHTAG = Regex("""(?<![\p{L}\p{N}])#(?!\d+(?:\s|$))[\p{L}\p{N}_]+""")
    private val SPACES = Regex("\\s+")

    fun maxLen(v: Int): Int = if (v in MAX_STEPS) v else 0
    fun nextMax(v: Int): Int = MAX_STEPS[(MAX_STEPS.indexOf(maxLen(v)) + 1) % MAX_STEPS.size]

    fun stripHashtags(title: String): String {
        val out = title.replace(HASHTAG, " ").replace(SPACES, " ").trim().trimEnd('-', '|', '–', '—').trimStart('-', '|', '–', '—').trim()
        return out.ifEmpty { title }
    }

    /** بيقص بعدد الحروف الحقيقية (code points) من غير ما يقطع إيموجي. 0 = من غير حد. */
    fun cutChars(s: String, max: Int): String {
        val m = maxLen(max)
        if (m == 0 || s.codePointCount(0, s.length) <= m) return s
        return s.substring(0, s.offsetByCodePoints(0, m)).trim()
    }

    /** "MP3 320" / "M4A" / "720p" / "MP4" (للأعلى). */
    fun qualityTag(kind: Kind, quality: String, bitrate: Int): String = when {
        kind == Kind.AUDIO && quality.equals("mp3", true) && bitrate > 0 -> "MP3 $bitrate"
        kind == Kind.AUDIO -> quality.uppercase()
        quality == "0" -> "MP4"
        else -> "${quality}p"
    }

    fun finish(name: String, maxChars: Int, tag: String?, underscores: Boolean): String {
        val cut = cutChars(name, maxChars)
        val tagged = if (tag.isNullOrBlank()) cut else "$cut [$tag]"
        return if (underscores) tagged.replace(SPACES, "_") else tagged
    }
}
