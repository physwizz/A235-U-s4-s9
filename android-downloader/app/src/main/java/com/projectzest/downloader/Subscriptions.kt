package com.projectzest.downloader

import android.app.Application
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** اشتراك في قناة أو قايمة تشغيل: بنفحصها كل كام ساعة وننزّل الجديد بنفس النوع والجودة اللي اشتركت بيهم. */
data class Subscription(
    val id: String,
    val url: String,
    val title: String,
    val kind: Kind,
    val quality: String,
    val enabled: Boolean = true,
    val lastCheck: Long = 0L,
    /** مفاتيح (DuplicateLogic.key) للفيديوهات اللي اتشافت قبل كده، الأحدث الأول. */
    val seen: List<String> = emptyList(),
    /** لو مش فاضي: بننزّل بس الفيديوهات اللي عنوانها فيه الكلمة دي. */
    val keyword: String = "",
    /** إشعار بالجديد من غير ما ينزّله. */
    val notifyOnly: Boolean = false,
    /** يحتفظ بآخر كام تحميلة بس (0 = الكل). */
    val keepLast: Int = 0,
    /** بيتفحص كل كام ساعة (0 = الإعداد العام). */
    val hours: Int = 0,
)

/** منطق الاشتراكات (بدون أي اعتماد على أندرويد عشان يتختبر). */
object SubscriptionLogic {
    /** أقصى عدد فيديوهات جديدة بننزّلها في الفحص الواحد (الباقي بيتعلّم "اتشاف" عشان الطابور ما يتكدّسش). */
    const val MAX_PER_CHECK = 10
    const val MAX_SEEN = 400
    const val DEFAULT_HOURS = 12
    val HOURS = listOf(6, 12, 24)

    private const val YT_CHANNEL = """^(https?://(?:www\.|m\.)?youtube\.com/(?:@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+))(?:/(?:videos|featured|streams|shorts|playlists))?/?(?:[?#].*)?$"""
    private val YT_CHANNEL_RE = Regex(YT_CHANNEL, RegexOption.IGNORE_CASE)
    private val YT_PLAYLIST_RE = Regex("""^https?://(?:www\.|m\.|music\.)?youtube\.com/playlist\?(?:[^#]*&)?list=[A-Za-z0-9_-]+""", RegexOption.IGNORE_CASE)
    private val SC_USER_RE = Regex("""^https?://(?:www\.|m\.)?soundcloud\.com/([^/?#]+)/?(?:tracks)?/?(?:[?#].*)?$""", RegexOption.IGNORE_CASE)
    private val SC_SET_RE = Regex("""^https?://(?:www\.|m\.)?soundcloud\.com/[^/?#]+/sets/[^/?#]+""", RegexOption.IGNORE_CASE)
    private val SC_RESERVED = setOf("discover", "you", "search", "stream", "upload", "charts", "pages", "terms-of-use", "feed", "mobile", "settings", "messages", "notifications")

    fun isChannel(url: String?): Boolean {
        val u = url?.trim() ?: return false
        if (YT_CHANNEL_RE.matches(u)) return true
        val sc = SC_USER_RE.matchEntire(u) ?: return false
        return sc.groupValues[1].lowercase() !in SC_RESERVED
    }

    fun isPlaylist(url: String?): Boolean {
        val u = url?.trim() ?: return false
        return YT_PLAYLIST_RE.containsMatchIn(u) || SC_SET_RE.containsMatchIn(u)
    }

    fun isSubscribable(url: String?): Boolean = isChannel(url) || isPlaylist(url)

    /** اللينك اللي بنقراه فعلًا: قناة يوتيوب → تبويب "فيديوهات" (القناة نفسها بترجّع تبويبات مش فيديوهات). */
    fun feedUrl(url: String): String {
        val u = url.trim()
        val m = YT_CHANNEL_RE.matchEntire(u) ?: return u
        return m.groupValues[1] + "/videos"
    }

    /** مفتاح يميّز المصدر (عشان ما نشتركش في نفس القناة مرتين بصيغتين مختلفتين). */
    fun sourceKey(url: String): String = feedUrl(url).trim().trimEnd('/').lowercase()

    /** الجديد بس (مش في seen) بنفس ترتيب القايمة (الأحدث الأول)، وبحد أقصى MAX_PER_CHECK. */
    fun newEntries(entries: List<String>, seen: List<String>): List<String> {
        val s = seen.toHashSet()
        return entries.filter { DuplicateLogic.key(it) !in s }.distinctBy { DuplicateLogic.key(it) }.take(MAX_PER_CHECK)
    }

    fun mergeSeen(seen: List<String>, entries: List<String>): List<String> =
        (entries.map { DuplicateLogic.key(it) } + seen).distinct().take(MAX_SEEN)

    fun clampHours(h: Int): Int = if (h in HOURS) h else DEFAULT_HOURS
    fun nextHours(cur: Int): Int = HOURS[(HOURS.indexOf(clampHours(cur)) + 1) % HOURS.size]

    fun cleanTitle(t: String?, url: String): String {
        val x = t?.removeSuffix(" - Videos")?.trim().orEmpty()
        return x.ifEmpty { url.trimEnd('/').substringAfterLast('/').ifEmpty { url } }
    }
}

object SubscriptionStore {
    private lateinit var file: File
    private val _items = MutableStateFlow<List<Subscription>>(emptyList())
    val items: StateFlow<List<Subscription>> = _items.asStateFlow()

    fun init(app: Application) {
        file = File(app.filesDir, "subs.json")
        _items.value = SafeFile.read(file) { fromJson(JSONArray(it)) } ?: emptyList()
    }

    fun hasUrl(url: String): Boolean {
        val k = SubscriptionLogic.sourceKey(url)
        return _items.value.any { SubscriptionLogic.sourceKey(it.url) == k }
    }

    fun add(s: Subscription) { _items.update { listOf(s) + it }; persist() }
    fun remove(id: String) { _items.update { l -> l.filterNot { it.id == id } }; persist() }
    fun setEnabled(id: String, on: Boolean) { _items.update { l -> l.map { if (it.id == id) it.copy(enabled = on) else it } }; persist() }
    fun setFormat(id: String, kind: Kind, quality: String) { _items.update { l -> l.map { if (it.id == id) it.copy(kind = kind, quality = quality) else it } }; persist() }
    fun setKeyword(id: String, word: String) { _items.update { l -> l.map { if (it.id == id) it.copy(keyword = word.trim()) else it } }; persist() }
    fun setNotifyOnly(id: String, on: Boolean) { _items.update { l -> l.map { if (it.id == id) it.copy(notifyOnly = on) else it } }; persist() }
    fun setKeepLast(id: String, n: Int) { _items.update { l -> l.map { if (it.id == id) it.copy(keepLast = n) else it } }; persist() }
    fun setHours(id: String, h: Int) { _items.update { l -> l.map { if (it.id == id) it.copy(hours = h) else it } }; persist() }
    fun markChecked(id: String, seen: List<String>, now: Long) {
        _items.update { l -> l.map { if (it.id == id) it.copy(seen = seen, lastCheck = now) else it } }
        persist()
    }

    fun exportJson(): JSONArray = JSONArray().also { a -> _items.value.forEach { a.put(it.toJson()) } }

    /** بيضيف اللي مش موجود (بالمصدر). بيرجّع عدد المضاف. */
    fun importJson(arr: JSONArray): Int {
        val incoming = runCatching { fromJson(arr) }.getOrDefault(emptyList())
        val have = _items.value.map { SubscriptionLogic.sourceKey(it.url) }.toHashSet()
        val add = incoming.filter { have.add(SubscriptionLogic.sourceKey(it.url)) }
        if (add.isNotEmpty()) { _items.update { it + add }; persist() }
        return add.size
    }

    @Synchronized
    private fun persist() {
        runCatching { SafeFile.write(file, exportJson().toString()) { runCatching { JSONArray(it) }.isSuccess } }
    }

    private fun Subscription.toJson() = JSONObject()
        .put("id", id).put("url", url).put("title", title).put("kind", kind.name).put("quality", quality)
        .put("enabled", enabled).put("lastCheck", lastCheck).put("seen", JSONArray(seen)).put("keyword", keyword).put("notifyOnly", notifyOnly).put("keepLast", keepLast).put("hours", hours)

    private fun fromJson(a: JSONArray): List<Subscription> = (0 until a.length()).map { n ->
        val o = a.getJSONObject(n)
        val seenArr = o.optJSONArray("seen") ?: JSONArray()
        Subscription(
            id = o.getString("id"), url = o.getString("url"), title = o.optString("title", o.getString("url")),
            kind = runCatching { Kind.valueOf(o.getString("kind")) }.getOrDefault(Kind.AUDIO),
            quality = o.optString("quality", "mp3"), enabled = o.optBoolean("enabled", true),
            keyword = o.optString("keyword", ""), notifyOnly = o.optBoolean("notifyOnly", false), keepLast = o.optInt("keepLast", 0), hours = o.optInt("hours", 0), lastCheck = o.optLong("lastCheck", 0L), seen = (0 until seenArr.length()).map { seenArr.getString(it) },
        )
    }
}

object SubscriptionChecker {
    /** بيفحص اشتراك واحد وبيحط الجديد في طابور التحميل. بيرجّع عدد اللي اتضاف. */
    suspend fun check(app: Context, s: Subscription): Int {
        val flat = Engine.flat(SubscriptionLogic.feedUrl(s.url), end = 15)
        val urls = flat.items.map { it.url }
        // الفلتر قبل حد الـ 10، واللي مش مطابق بيتعلّم "اتشاف" برضه
        val wanted = if (s.keyword.isBlank()) urls
        else flat.items.filter { KeywordLogic.matches(it.info.title, null, s.keyword) }.map { it.url }
        // اشتراك مستورد لسه متفحصش: الموجود دلوقتي مش "جديد"
        val fresh = if (s.lastCheck == 0L && s.seen.isEmpty()) emptyList() else SubscriptionLogic.newEntries(wanted, s.seen)
        var queued = 0
        if (s.notifyOnly && fresh.isNotEmpty()) flat.items.firstOrNull { it.url == fresh.first() }?.let {
            Notifier.newVideos(app, s, it.info.title, it.url, fresh.size)
        }
        // الأقدم الأول عشان الترتيب في الجهاز يطلع زي ترتيب الرفع
        for (u in if (s.notifyOnly) emptyList() else fresh.reversed()) {
            val r = flat.items.firstOrNull { it.url == u } ?: continue
            if (Downloads.findSame(u, s.kind, s.quality, "") != null) continue
            Downloads.enqueue(u, r.info, s.kind, s.quality, subId = s.id)
            queued++
        }
        SubscriptionStore.markChecked(s.id, SubscriptionLogic.mergeSeen(s.seen, urls), System.currentTimeMillis())
        return queued
    }
}

class SubscriptionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val subs = SubscriptionStore.items.value.filter { it.enabled }
        if (subs.isEmpty()) return Result.success()
        try { Engine.awaitReady() } catch (e: CancellationException) { throw e } catch (_: Exception) { return Result.retry() }
        var queued = 0
        val global = SubscriptionLogic.clampHours(applicationContext.getSharedPreferences("app", 0).getInt("subHours", SubscriptionLogic.DEFAULT_HOURS))
        for (s in subs.filter { SubDueLogic.due(it.lastCheck, System.currentTimeMillis(), SubDueLogic.hours(it.hours, global)) }) {
            try {
                queued += SubscriptionChecker.check(applicationContext, s)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // قناة واحدة فشلت (نت/حظر مؤقت): الباقي يكمّل وبنجرّب تاني في الدورة الجاية
            }
        }
        if (queued > 0) {
            // نكمّل كـ foreground عشان العملية ما تتقتلش والتحميلات شغّالة
            Notifier.ensureChannels(applicationContext)
            runCatching {
                setForeground(
                    ForegroundInfo(
                        Notifier.ID_PROGRESS, Notifier.progress(applicationContext, queued, 0, true),
                        if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
                    ),
                )
            }
            val end = SystemClock.elapsedRealtime() + 8 * 60_000L
            while (SystemClock.elapsedRealtime() < end && Downloads.items.value.any { it.status.active }) delay(2000)
        }
        return Result.success()
    }
}

object SubscriptionScheduler {
    private const val NAME = "zest-subscriptions"

    /** بيشغّل الفحص الدوري لو فيه اشتراك مفعّل، وبيلغيه لو مفيش. آمن إنه يتنادى كذا مرة. */
    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences("app", 0)
        val wm = WorkManager.getInstance(app)
        val enabled = SubscriptionStore.items.value.filter { it.enabled }
        if (enabled.isEmpty()) { wm.cancelUniqueWork(NAME); return }
        val global = SubscriptionLogic.clampHours(prefs.getInt("subHours", SubscriptionLogic.DEFAULT_HOURS))
        // الشغل الدوري بيمشي على أقصر ميعاد، وكل اشتراك بيتفحص لما ميعاده ييجي
        val hours = enabled.minOf { SubDueLogic.hours(it.hours, global) }
        val net = if (prefs.getBoolean("wifi", false)) NetworkType.UNMETERED else NetworkType.CONNECTED
        val req = PeriodicWorkRequestBuilder<SubscriptionWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(net).build())
            .build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}
