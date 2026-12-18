package com.projectzest.downloader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.TimeZone

/** تنضيف السجل: شيل بارامترات التتبّع، وتجاهل الصفحات الإعلانية وعناوين "Processing…". */
object HistoryClean {
    private val TRACK = Regex("^(utm_.*|fbclid|gclid|dclid|msclkid|yclid|mc_cid|mc_eid|igshid|ref_src|_ga|spm)$", RegexOption.IGNORE_CASE)
    private val JUNK_TITLE = Regex("^\\s*(processing|redirecting|loading|please wait|just a moment|checking your browser)[\\s.\u2026]*$", RegexOption.IGNORE_CASE)

    fun stripTracking(url: String): String {
        val hash = url.indexOf('#')
        val frag = if (hash >= 0) url.substring(hash) else ""
        val base = if (hash >= 0) url.substring(0, hash) else url
        val q = base.indexOf('?')
        if (q < 0) return url
        val kept = base.substring(q + 1).split('&').filter { it.isNotEmpty() && !TRACK.matches(it.substringBefore('=')) }
        return base.substring(0, q) + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + frag
    }

    fun isJunkTitle(title: String?): Boolean = !title.isNullOrBlank() && JUNK_TITLE.matches(title)

    fun shouldRecord(url: String?): Boolean = BrowserLogic.isWeb(url) && !AdBlockLogic.isAdUrl(url)

    private fun canonical(url: String): String = stripTracking(url).trimEnd('/').lowercase()

    /** بينضّف قايمة قديمة: يشيل الإعلانات والعناوين الفاضية ويدمج المتكرر (الأحدث الأول). */
    fun tidy(list: List<WebEntry>): List<WebEntry> =
        list.filter { shouldRecord(it.url) && !isJunkTitle(it.title) }.distinctBy { canonical(it.url) }
}

/** مسح السجل تلقائيًا بعد N يوم. 0 = مقفول. المدخلات القديمة من غير تاريخ بتفضل. */
object HistoryAutoClear {
    val STEPS = listOf(0, 1, 7, 30)
    fun next(cur: Int): Int = STEPS[(STEPS.indexOf(cur) + 1) % STEPS.size]

    fun prune(list: List<WebEntry>, days: Int, now: Long): List<WebEntry> {
        if (days <= 0) return list
        val cutoff = now - days * 86_400_000L
        return list.filter { it.at == 0L || it.at >= cutoff }
    }
}

/** تجميع السجل بالتاريخ: 0 = النهارده، 1 = أمس، 2 = أقدم (وأي مدخل من غير تاريخ). */
object HistoryGroups {
    fun bucket(at: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): Int {
        if (at <= 0L) return 2
        val c = Calendar.getInstance(zone)
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        val today = c.timeInMillis
        c.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = c.timeInMillis
        return when {
            at >= today -> 0
            at >= yesterday -> 1
            else -> 2
        }
    }

    fun group(list: List<WebEntry>, now: Long, zone: TimeZone = TimeZone.getDefault()): List<Pair<Int, List<WebEntry>>> =
        list.groupBy { bucket(it.at, now, zone) }.toSortedMap().map { it.key to it.value }
}

/** كشف ملفات الفيديو/الصوت اللي الصفحة بتحمّلها (أي موقع، مش بس المعروفين). */
object MediaDetectLogic {
    private val EXT = setOf("mp4", "m3u8", "mpd", "webm", "mkv", "mov", "mp3", "m4a", "aac", "flv")
    private val SKIP = listOf("preview", "thumb", "teaser", "sprite", "poster")

    fun isMediaUrl(url: String?): Boolean {
        if (!BrowserLogic.isWeb(url) || AdBlockLogic.isAdUrl(url)) return false
        val u = url!!.lowercase()
        if (SKIP.any { it in u }) return false
        val path = u.substringBefore('#').substringBefore('?')
        return path.substringAfterLast('.', "") in EXT
    }
}

/** حساب التبويب النشط بعد قفل تبويب. sizeBefore = عدد التبويبات قبل القفل (2 أو أكتر). */
object TabLogic {
    const val MAX_TABS = 20

    fun activeAfterClose(active: Int, closed: Int, sizeBefore: Int): Int = when {
        closed < active -> active - 1
        closed > active -> active
        else -> minOf(closed, sizeBefore - 2).coerceAtLeast(0)
    }
}

data class BrowserTabInfo(val id: Int, val url: String?, val title: String, val start: Boolean, val state: Bundle?)

/** تبويبات المتصفّح (بتعيش في الـ ViewModel عشان تفضل لما نبدّل التبويبات الرئيسية). */
class BrowserTabsModel {
    val tabs = mutableStateListOf<BrowserTabInfo>()
    var active by mutableIntStateOf(0)
    var isPrivate by mutableStateOf(false)
    var historyUnlocked by mutableStateOf(false)
    /** صفحات التحميل التلقائي اللي اتبعتت خلاص (عشان متتحمّلش مرتين). */
    val autoSent = mutableSetOf<String>()
    private var nextId = 1

    fun blank(startPage: Boolean) = BrowserTabInfo(nextId++, null, "", startPage, null)

    fun ensure(startPage: Boolean) {
        if (tabs.isEmpty()) { tabs.add(blank(startPage)); active = 0 }
    }

    fun update(index: Int, f: (BrowserTabInfo) -> BrowserTabInfo) {
        if (index in tabs.indices) tabs[index] = f(tabs[index])
    }
}

/** أيقونات المواقع: بتتحفظ مرة واحدة لكل دومين في ملفات التطبيق. */
object Favicons {
    fun hostKey(url: String?): String? =
        AdBlockLogic.hostOf(url)?.removePrefix("www.")?.removePrefix("m.")?.replace(Regex("[^a-z0-9.-]"), "_")

    private fun file(ctx: Context, host: String) = File(File(ctx.filesDir, "favicons"), "$host.png")

    fun save(ctx: Context, url: String?, icon: Bitmap) {
        val host = hostKey(url) ?: return
        try {
            val f = file(ctx, host)
            if (f.exists()) return
            f.parentFile?.mkdirs()
            FileOutputStream(f).use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) { }
    }

    fun load(ctx: Context, url: String?): Bitmap? {
        val host = hostKey(url) ?: return null
        return try {
            file(ctx, host).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
        } catch (_: Exception) { null }
    }
}

/**
 * هيدرز (Referer / User-Agent / Cookie) من المتصفّح لكل رابط اتبعت للتحميل، عشان المواقع اللي بترفض
 * الطلب من غيرها. في الذاكرة بس (الكوكيز حسّاسة)، وبتنتهي بعد نص ساعة.
 */
object WebHeaders {
    private const val MAX = 50
    private const val TTL_MS = 30 * 60 * 1000L
    private class Entry(val headers: List<Pair<String, String>>, val at: Long)
    private val map = LinkedHashMap<String, Entry>()

    fun key(url: String): String = url.substringBefore('#')

    private fun hostKey(url: String): String? = AdBlockLogic.hostOf(url)?.removePrefix("www.")

    private fun clean(v: String) = v.replace('\r', ' ').replace('\n', ' ').trim()

    @Synchronized
    fun register(url: String, headers: Map<String, String>, now: Long = System.currentTimeMillis()) {
        val list = headers.map { clean(it.key) to clean(it.value) }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
        if (list.isEmpty()) return
        val k = key(url)
        map.remove(k)
        map[k] = Entry(list, now)
        while (map.size > MAX) map.remove(map.keys.first())
    }

    /** الهيدرز للرابط ده: نفس الرابط بالظبط، وإلا آخر هيدرز اتسجّلت لنفس الدومين. */
    @Synchronized
    fun forUrl(url: String, now: Long = System.currentTimeMillis()): List<Pair<String, String>> {
        val fresh = map.filterValues { now - it.at <= TTL_MS }
        fresh[key(url)]?.let { return it.headers }
        val host = hostKey(url) ?: return emptyList()
        return fresh.entries.lastOrNull { hostKey(it.key) == host }?.value?.headers ?: emptyList()
    }

    @Synchronized
    fun clear() = map.clear()
}
