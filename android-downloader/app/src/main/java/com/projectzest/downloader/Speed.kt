package com.projectzest.downloader

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** تسخين الـ DNS لسيرفرات يوتيوب أول ما اللينك يوصل (قبل ما yt-dlp يبدأ). مفيد على أول طلب بس، وبيتكرر مرة كل دقيقة بالكتير. */
object NetWarm {
    private val YT_HOSTS = listOf("www.youtube.com", "youtubei.googleapis.com", "i.ytimg.com")
    private val last = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** السيرفرات اللي تستاهل تسخين DNS للينك ده: سيرفرات يوتيوب، أو اسم موقع اللينك نفسه. IP وlocalhost ومحلي = مفيش. */
    fun hosts(url: String?): List<String> {
        val u = url?.trim() ?: return emptyList()
        if (!u.startsWith("http", ignoreCase = true)) return emptyList()
        if (RaceLogic.isYoutube(u)) return YT_HOSTS
        val h = runCatching { java.net.URI(u).host }.getOrNull()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        if (h == "localhost" || ':' in h || h.all { it.isDigit() || it == '.' }) return emptyList()
        return listOf(h)
    }

    /** الـ DNS كاش على مستوى النظام، فتسخينه هنا بيفيد عملية yt-dlp وهي لسه بتفتح (بايثون بياخد ثواني على الجهاز الضعيف). */
    fun dns(url: String?) {
        val now = System.currentTimeMillis()
        val fresh = hosts(url).filter { now - (last[it] ?: 0L) >= 60_000 }
        if (fresh.isEmpty()) return
        fresh.forEach { last[it] = now }
        Thread({ for (h in fresh) runCatching { InetAddress.getAllByName(h) } }, "dns-warm").apply { isDaemon = true }.start()
    }
}

/** معاينة (عنوان + صورة + مدة) محفوظة لـ 7 أيام: نفس الفيديو يظهر فورًا حتى لو النت بطيء. */
object PreviewCache {
    const val TTL_MS = 7 * 24 * 60 * 60_000L

    fun fresh(savedAt: Long, now: Long): Boolean = savedAt > 0 && now - savedAt in 0 until TTL_MS

    fun toJson(i: MediaInfo): String = JSONObject()
        .put("title", i.title).put("thumbnail", i.thumbnail ?: JSONObject.NULL)
        .put("uploader", i.uploader ?: JSONObject.NULL).put("duration", i.durationSec).toString()

    fun fromJson(json: String): MediaInfo? = runCatching {
        val o = JSONObject(json)
        val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
        MediaInfo(title, if (o.isNull("thumbnail")) null else o.optString("thumbnail").takeIf { it.isNotBlank() },
            if (o.isNull("uploader")) null else o.optString("uploader").takeIf { it.isNotBlank() }, o.optInt("duration", 0))
    }.getOrNull()

    private fun dir(ctx: Context) = File(ctx.cacheDir, "preview")
    private fun file(ctx: Context, key: String) = File(dir(ctx), InfoCacheLogic.name(key, emptyList()))

    fun load(ctx: Context, key: String): MediaInfo? {
        val f = file(ctx, key)
        if (!f.isFile || !fresh(f.lastModified(), System.currentTimeMillis())) return null
        return fromJson(runCatching { f.readText() }.getOrNull() ?: return null)
    }

    fun save(ctx: Context, key: String, info: MediaInfo) {
        runCatching {
            val d = dir(ctx)
            d.mkdirs()
            val now = System.currentTimeMillis()
            d.listFiles()?.filterNot { fresh(it.lastModified(), now) }?.forEach { it.delete() }
            val f = file(ctx, key)
            val tmp = File(d, f.name + ".tmp")
            tmp.writeText(toJson(info))
            tmp.renameTo(f)
        }
    }
}

/** سطر واحد في تقرير السرعة. previewMs = -1 يعني مفيش معاينة سريعة. */
data class PerfEntry(
    val ts: Long, val host: String, val previewMs: Long, val analysisMs: Long,
    val source: String, val cold: Boolean, val ok: Boolean, val note: String = "",
    /** تفصيل المراحل: "engine 0.0s · extract 2.1s · sort 0.04s" (أو "first byte 1.2s" لسطر تحميل). */
    val stages: String = "",
)

object PerfLogic {
    const val MAX = 20

    fun push(list: List<PerfEntry>, e: PerfEntry): List<PerfEntry> = (list + e).takeLast(MAX)

    fun toJson(list: List<PerfEntry>): String = JSONArray().also { a ->
        list.forEach { e ->
            a.put(JSONObject().put("ts", e.ts).put("host", e.host).put("pm", e.previewMs).put("am", e.analysisMs)
                .put("src", e.source).put("cold", e.cold).put("ok", e.ok).put("note", e.note).put("stg", e.stages))
        }
    }.toString()

    fun fromJson(json: String?): List<PerfEntry> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            PerfEntry(o.optLong("ts"), o.optString("host"), o.optLong("pm", -1), o.optLong("am"),
                o.optString("src"), o.optBoolean("cold"), o.optBoolean("ok", true), o.optString("note"), o.optString("stg"))
        }
    }.getOrDefault(emptyList())

    private fun sec(ms: Long) = "%.1fs".format(Locale.US, ms / 1000.0)

    /** تقرير نصي (الأحدث فوق) جاهز للنسخ. */
    fun format(list: List<PerfEntry>, env: String = ""): String {
        if (list.isEmpty()) return env
        val real = list.filter { it.ok && it.source != "cache" && it.analysisMs > 0 }
        val head = buildString {
            append("n=${list.size}")
            if (real.isNotEmpty()) append(" · avg analysis ${sec(real.sumOf { it.analysisMs } / real.size)} (${real.size} real)")
            val ex = real.filter { it.stages.contains("extract ") }
            if (ex.isNotEmpty()) append(" · extract is ${(100 * ex.sumOf { extractMs(it.stages) } / ex.sumOf { it.analysisMs }.coerceAtLeast(1)).toInt()}% of analysis")
            append(" · cache hits ${list.count { it.source == "cache" }}")
        }
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)
        val rows = list.asReversed().joinToString("\n") { e ->
            buildString {
                append(fmt.format(Date(e.ts))).append(' ').append(e.host)
                append(" · preview ").append(if (e.previewMs >= 0) sec(e.previewMs) else "-")
                append(" · analysis ").append(sec(e.analysisMs))
                append(" · ").append(e.source.ifEmpty { "?" })
                if (e.cold) append(" · cold")
                if (e.stages.isNotEmpty()) append(" · [").append(e.stages).append("]")
                if (!e.ok) append(" · FAILED ").append(e.note)
            }
        }
        return (if (env.isNotEmpty()) env + "\n" else "") + head + "\n" + rows
    }

    private val EXTRACT = Regex("""extract (\d+(?:\.\d+)?)s""")

    /** زمن مرحلة الاستخراج (ms) من نص المراحل، 0 لو مش موجودة. */
    fun extractMs(stages: String): Long = EXTRACT.find(stages)?.groupValues?.get(1)?.toDouble()?.times(1000)?.toLong() ?: 0L
}

/** آخر 20 تحليل (من غير الروابط نفسها، الدومين بس). في ملف تفضيلات منفصل عشان ميدخلش في النسخ الاحتياطي. */
object PerfLog {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("perf", 0)

    @Synchronized fun add(ctx: Context, e: PerfEntry) {
        val p = prefs(ctx)
        p.edit().putString("log", PerfLogic.toJson(PerfLogic.push(PerfLogic.fromJson(p.getString("log", null)), e))).apply()
    }

    fun load(ctx: Context): List<PerfEntry> = PerfLogic.fromJson(prefs(ctx).getString("log", null))
    fun clear(ctx: Context) { prefs(ctx).edit().remove("log").apply() }
}

/** تحديث yt-dlp تلقائي مرة في اليوم (واي فاي + البطارية مش واطية). بيستنى لو فيه تحميل شغّال. */
class EngineUpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("app", 0)
        if (!prefs.getBoolean("autoUpdateEngine", true)) return Result.success()
        try { Engine.awaitReady() } catch (e: CancellationException) { throw e } catch (_: Exception) { return retryOrGiveUp() }
        if (Downloads.items.value.any { it.status.active }) return retryOrGiveUp()
        return try {
            Engine.update(applicationContext)
            prefs.edit().putLong("engineAutoUpdatedAt", System.currentTimeMillis()).apply()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            retryOrGiveUp()
        }
    }

    private fun retryOrGiveUp(): Result = if (runAttemptCount < 4) Result.retry() else Result.success()
}

object EngineUpdateScheduler {
    private const val NAME = "zest-engine-update"

    /** آمن إنه يتنادى كذا مرة. */
    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        val wm = WorkManager.getInstance(app)
        if (!app.getSharedPreferences("app", 0).getBoolean("autoUpdateEngine", true)) { wm.cancelUniqueWork(NAME); return }
        val req = PeriodicWorkRequestBuilder<EngineUpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
