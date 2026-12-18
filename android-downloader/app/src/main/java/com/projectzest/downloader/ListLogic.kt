package com.projectzest.downloader

/** عرض القوايم: ترتيب وفلترة وإحصاءات وإشعارات. */

/** مظهر التطبيق. الافتراضي داكن (الشكل القديم). */
/** شكل شاشة المتصفح: A زجاج عايم، B غامر (البارات تختفي مع السكرول)، C بارات بلون الصفحة، D بار واحد تحت. */
enum class BrowserLayout {
    GLASS, IMMERSIVE, THEMED, BOTTOM;
    fun next(): BrowserLayout = values()[(ordinal + 1) % values().size]
    companion object { fun fromPref(s: String?): BrowserLayout = values().firstOrNull { it.name == s } ?: GLASS }
}

enum class ThemeMode {
    // الترتيب هنا هو ترتيب القايمة في الإعدادات (PickRow بيلف بـ next() بنفس الترتيب)
    AURORA, GOLD, LIME, PEARL, EMERALD, DARK, LIGHT, SYSTEM, AMOLED, DYNAMIC;
    fun next(): ThemeMode = values()[(ordinal + 1) % values().size]
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        AURORA, GOLD, LIME, EMERALD, DARK, AMOLED -> true
        PEARL, LIGHT -> false
        SYSTEM, DYNAMIC -> systemDark
    }
    /** الثيمات الجديدة: خلفية متدرّجة وأزرار بتدرّج وزجاج. الباقي شكل Material العادي. */
    val fancy: Boolean get() = ordinal <= EMERALD.ordinal
    companion object { fun fromPref(s: String?): ThemeMode = values().firstOrNull { it.name == s } ?: AURORA }
}

/** إحصائيات من سجل التحميلات (آخر 200 عنصر). */
data class Stats(val done: Int, val failed: Int, val audio: Int, val video: Int, val totalBytes: Long)

object StatsLogic {
    fun of(items: List<DownloadItem>): Stats {
        val done = items.filter { it.status == Status.DONE }
        return Stats(
            done = done.size,
            failed = items.count { it.status == Status.FAILED },
            audio = done.count { it.kind == Kind.AUDIO },
            video = done.count { it.kind == Kind.VIDEO },
            totalBytes = done.sumOf { it.sizeBytes },
        )
    }
}

/** ملخّص نهاية الطابور: بنبعته بس لو خلص أكتر من تحميلة (الواحدة ليها إشعارها). */
object SummaryLogic {
    fun shouldNotify(done: Int, failed: Int): Boolean = done + failed >= 2
}

/** ترتيب قايمة التحميلات. */
enum class DlSort { NEWEST, OLDEST, TITLE, SIZE, LONGEST;
    fun next(): DlSort = values()[(ordinal + 1) % values().size]
}

object SortLogic {
    fun sort(items: List<DownloadItem>, s: DlSort): List<DownloadItem> = when (s) {
        DlSort.NEWEST -> items.sortedByDescending { it.createdAt }
        DlSort.OLDEST -> items.sortedBy { it.createdAt }
        DlSort.TITLE -> items.sortedBy { it.title.lowercase() }
        DlSort.SIZE -> items.sortedByDescending { it.sizeBytes }
        DlSort.LONGEST -> items.sortedByDescending { it.durationSec }
    }
}

/** قص مقطع من الفيديو/الأغنية. القيمة المتخزّنة "من-إلى" بالثواني، و"inf" = لحد الآخر. */
object ClipLogic {
    /** "90" أو "1:30" أو "1:02:03" (وبالأرقام العربي كمان) → ثواني. null = مش وقت صحيح. */
    fun parseTime(text: String): Int? {
        val western = text.trim().map { if (it.isDigit()) Character.digit(it, 10).toString() else it.toString() }.joinToString("")
        val parts = western.split(':')
        if (parts.size > 3 || parts.any { p -> p.isEmpty() || p.length > 5 || !p.all { it in '0'..'9' } }) return null
        val nums = parts.map { it.toInt() }
        if (nums.drop(1).any { it > 59 }) return null
        return nums.fold(0) { acc, n -> acc * 60 + n }
    }

    /** الخانتين فاضيين = من غير قص (""). null = كتابة غلط أو النهاية قبل البداية. */
    fun section(from: String, to: String, durationSec: Int = 0): String? {
        if (from.isBlank() && to.isBlank()) return ""
        val start = if (from.isBlank()) 0 else parseTime(from) ?: return null
        val end = if (to.isBlank()) null else parseTime(to) ?: return null
        if (end != null && end <= start) return null
        if (durationSec > 0 && start >= durationSec) return null
        return "$start-${end ?: "inf"}"
    }

    /** لاحقة لاسم الملف عشان المقطع ميتلخبطش مع النسخة الكاملة: " [1.00-2.30]". */
    fun label(section: String): String {
        fun t(s: String) = s.toIntOrNull()?.let { if (it == 0) "0.00" else FormatLogic.formatDuration(it).replace(':', '.') } ?: "end"
        return " [${t(section.substringBefore('-'))}-${t(section.substringAfter('-'))}]"
    }
}

/** فلتر تبويب التحميلات. FAILED بيشمل الملغي كمان. */
enum class DlFilter { ALL, ACTIVE, DONE, FAILED }

object FilterLogic {
    fun matches(status: Status, f: DlFilter): Boolean = when (f) {
        DlFilter.ALL -> true
        DlFilter.ACTIVE -> status.active || status == Status.PAUSED
        DlFilter.DONE -> status == Status.DONE
        DlFilter.FAILED -> status == Status.FAILED || status == Status.CANCELED
    }

    /** بحث في العنوان واسم القناة، من غير حساسية لحالة الحروف. نص فاضي = الكل. */
    fun matchesQuery(title: String, uploader: String?, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return title.contains(q, ignoreCase = true) || uploader?.contains(q, ignoreCase = true) == true
    }
}

/** إشعارات الانتهاء: لكل تحميلة / ملخّص الطابور بس / مقفولة. إشعار التقدّم (الخدمة) مش بيتأثّر. */
enum class NotifyMode {
    ALL, SUMMARY, OFF;
    fun next(): NotifyMode = values()[(ordinal + 1) % values().size]
    companion object { fun fromPref(s: String?): NotifyMode = values().firstOrNull { it.name == s } ?: ALL }
}

object NotifyLogic {
    fun perItem(mode: NotifyMode): Boolean = mode == NotifyMode.ALL
    fun summary(mode: NotifyMode, done: Int, failed: Int): Boolean = mode != NotifyMode.OFF && SummaryLogic.shouldNotify(done, failed)
}

/** السحب الرأسي في المشغّل: سحبة بطول الشاشة كلها = من صفر لـ 100%. */
object SwipeLogic {
    fun level(start: Float, draggedUp: Float, height: Int): Float =
        if (height <= 0) start else (start + draggedUp / height).coerceIn(0f, 1f)
}

// ====================== إضافات v19 ======================

/** ملخّص استهلاك المساحة من السجل (الخلصان اللي حجمه معروف). */
data class StorageSummary(val audioBytes: Long, val videoBytes: Long, val files: Int, val channels: List<Pair<String, Long>>)

object StorageLogic {
    fun summarize(items: List<DownloadItem>, topN: Int = 5): StorageSummary {
        val done = items.filter { it.status == Status.DONE && it.sizeBytes > 0 }
        val channels = done
            .filter { !it.uploader.isNullOrBlank() }
            .groupBy { it.uploader!!.trim() }
            .map { (name, list) -> name to list.sumOf { it.sizeBytes } }
            .sortedByDescending { it.second }
            .take(topN)
        return StorageSummary(
            audioBytes = done.filter { it.kind == Kind.AUDIO }.sumOf { it.sizeBytes },
            videoBytes = done.filter { it.kind == Kind.VIDEO }.sumOf { it.sizeBytes },
            files = done.size,
            channels = channels,
        )
    }

    /** أكبر الملفات الخلصانة (اللي لسه ليها ملف محفوظ). */
    fun biggest(items: List<DownloadItem>, n: Int = 5): List<DownloadItem> =
        items.filter { it.status == Status.DONE && it.savedUri != null && it.sizeBytes > 0 }
            .sortedByDescending { it.sizeBytes }.take(n)

    fun fraction(part: Long, total: Long): Float = if (total <= 0L) 0f else (part.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}


// ====================== إضافات v22 ======================

/** فلتر النوع في تبويب التحميلات: 0 الكل، 1 صوت، 2 فيديو. */
object KindFilterLogic {
    fun next(idx: Int): Int = (idx + 1) % 3
    fun matches(kind: Kind, idx: Int): Boolean = when (idx) {
        1 -> kind == Kind.AUDIO
        2 -> kind == Kind.VIDEO
        else -> true
    }
}

/** عدّاد استهلاك الداتا: الواي فاي مقابل باقة الموبايل (النت المحدود). بيتحسب بحجم الملف النهائي كتقدير. */
object UsageLogic {
    fun add(wifi: Long, mobile: Long, bytes: Long, metered: Boolean): Pair<Long, Long> =
        if (bytes <= 0L) wifi to mobile
        else if (metered) wifi to (mobile + bytes)
        else (wifi + bytes) to mobile
}

/** اختيار أول N عنصر من قايمة التشغيل. */
object PickFirstLogic {
    fun first(urls: List<String>, n: Int): Set<String> = urls.take(n.coerceAtLeast(0)).toSet()
}

/** أدوات اختيار شاشة قايمة التشغيل: مدى أرقام (من..إلى، بيبدأ من 1) وعكس الاختيار. */
object PickRangeLogic {
    /** العناصر من رقم [from] لرقم [to] (شاملين). الأرقام بتتقصّ على حدود القايمة، ولو اتعكسوا بيتبدلوا. */
    fun range(urls: List<String>, from: Int, to: Int): Set<String> {
        if (urls.isEmpty()) return emptySet()
        val a = minOf(from, to).coerceIn(1, urls.size)
        val b = maxOf(from, to).coerceIn(1, urls.size)
        return urls.subList(a - 1, b).toSet()
    }

    fun invert(urls: List<String>, picked: Set<String>): Set<String> = urls.filterNot { it in picked }.toSet()
}


// ====================== إضافات v24 ======================

/** تحذير لو تقدير حجم اللي اخترته من القايمة (صوت) أكبر من المساحة الفاضلة. 0 = مفيش تقدير فمفيش تحذير. */
object PickSizeLogic {
    fun warn(estimateBytes: Long, freeBytes: Long): Boolean = estimateBytes > 0L && freeBytes > 0L && estimateBytes > freeBytes
}

/** شاشة البداية: 0 تحميل، 1 متصفح، 2 التحميلات. */
object StartTabLogic {
    val TABS = listOf(0, 1, 2)
    fun clamp(t: Int): Int = if (t in TABS) t else 0
    fun next(t: Int): Int = TABS[(TABS.indexOf(clamp(t)) + 1) % TABS.size]
}

// ====================== إضافات v25 ======================
