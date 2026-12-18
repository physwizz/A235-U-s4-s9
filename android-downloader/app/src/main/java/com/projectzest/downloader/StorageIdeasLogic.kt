package com.projectzest.downloader

import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** منظّف ذكي: بيقترح الملفات اللي تتحذف لتوفير مساحة. مبيحذفش حاجة بنفسه؛ الواجهة بتطلب تأكيد. */
object CleanerLogic {
    data class Cand(val id: String, val sizeBytes: Long, val ageDays: Int, val played: Boolean)
    enum class Mode { OLD, BIG, PLAYED }

    const val DAY = 86_400_000L
    val OLD_DAYS = listOf(30, 90, 180)
    val BIG_MB = listOf(100, 500, 1000)

    /** param: OLD = أيام، BIG = ميجا، PLAYED = مش مستخدم. النتيجة من الأكبر للأصغر. */
    fun pick(items: List<Cand>, mode: Mode, param: Int = 0): List<Cand> = items.filter {
        when (mode) {
            Mode.OLD -> it.ageDays >= param
            Mode.BIG -> it.sizeBytes >= param * 1_048_576L
            Mode.PLAYED -> it.played
        }
    }.sortedByDescending { it.sizeBytes }

    fun freed(items: List<Cand>): Long = items.sumOf { it.sizeBytes.coerceAtLeast(0) }

    fun ageDays(addedMs: Long, nowMs: Long): Int = if (addedMs <= 0 || nowMs < addedMs) 0 else ((nowMs - addedMs) / DAY).toInt()
}

/** استهلاك الباقة شهريًا: كام نزل على النت المحدود مقابل الواي فاي. */
object MonthlyUsageLogic {
    data class Rec(val tsMs: Long, val bytes: Long, val metered: Boolean)
    data class Month(val key: String, val meteredBytes: Long, val wifiBytes: Long) { val total get() = meteredBytes + wifiBytes }

    const val KEEP_MONTHS = 12

    fun monthKey(tsMs: Long, zone: ZoneId = ZoneOffset.UTC): String {
        val d = Instant.ofEpochMilli(tsMs).atZone(zone)
        return "%04d-%02d".format(d.year, d.monthValue)
    }

    /** الأحدث أول، آخر [KEEP_MONTHS] شهر بس. */
    fun monthly(recs: List<Rec>, zone: ZoneId = ZoneOffset.UTC): List<Month> =
        recs.filter { it.bytes > 0 && it.tsMs > 0 }.groupBy { monthKey(it.tsMs, zone) }.map { (k, v) ->
            Month(k, v.filter { it.metered }.sumOf { it.bytes }, v.filterNot { it.metered }.sumOf { it.bytes })
        }.sortedByDescending { it.key }.take(KEEP_MONTHS)

    fun prune(recs: List<Rec>, nowMs: Long, keepDays: Int = 400): List<Rec> = recs.filter { nowMs - it.tsMs <= keepDays * CleanerLogic.DAY }

    fun serialize(recs: List<Rec>) = recs.joinToString("\n") { "${it.tsMs}\t${it.bytes}\t${if (it.metered) 1 else 0}" }

    fun parse(text: String?): List<Rec> = text.orEmpty().lines().mapNotNull {
        val f = it.split('\t')
        if (f.size < 3) null else {
            val ts = f[0].toLongOrNull(); val b = f[1].toLongOrNull()
            if (ts == null || b == null) null else Rec(ts, b, f[2] == "1")
        }
    }
}

/** مجلد مخفي: ids مخفية بتظهر بس لما التطبيق يتفتح بالـ PIN. */
object VaultLogic {
    fun toggle(hidden: Set<String>, id: String): Set<String> = if (id in hidden) hidden - id else hidden + id

    fun <T> visible(items: List<T>, idOf: (T) -> String, hidden: Set<String>, unlocked: Boolean): List<T> =
        if (unlocked) items else items.filter { idOf(it) !in hidden }

    fun serialize(hidden: Set<String>) = hidden.filter { it.isNotEmpty() && '\n' !in it }.joinToString("\n")
    fun parse(text: String?): Set<String> = text.orEmpty().lines().filter { it.isNotEmpty() }.toSet()
}

/** اختيار مجلد حفظ (SAF) أو كارت الذاكرة: فحص الـ tree URI من غير Android. */
object SafLogic {
    fun isTreeUri(s: String?): Boolean = s != null && s.startsWith("content://") && "/tree/" in s && !s.contains("..")

    private fun docId(s: String): String? =
        if (!isTreeUri(s)) null else runCatching { URLDecoder.decode(s.substringAfter("/tree/").substringBefore("/document/"), "UTF-8") }.getOrNull()

    /** "primary:Music/Zest" ← "Music/Zest". */
    fun label(s: String): String? = docId(s)?.substringAfter(':', "")?.ifEmpty { docId(s)!!.substringBefore(':') }

    /** أي volume غير primary = كارت ذاكرة أو USB. */
    fun isRemovable(s: String): Boolean = docId(s)?.substringBefore(':')?.let { it.isNotEmpty() && it != "primary" } ?: false
}
