package com.projectzest.site

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Cfg {
    val SITE: String = BuildConfig.SITE_URL.trimEnd('/')
    val API: String = BuildConfig.API_URL.trimEnd('/')
    const val TG_MAIN = "https://t.me/solstice081"
    const val TG_GROUP = "https://t.me/solsticedscusn"
}

/** User settings. Every property is Compose state and is written through to SharedPreferences. */
class Settings(private val sp: SharedPreferences) {
    var theme by mutableStateOf(sp.getString("theme", "dark") ?: "dark")        // auto | dark | light | amoled
        private set
    var accent by mutableStateOf(sp.getString("accent", "blue") ?: "blue")
        private set
    var lang by mutableStateOf(sp.getString("lang", "system") ?: "system")      // system | ar | en
        private set
    var device by mutableStateOf(sp.getString("device", null) ?: detectDevice())
        private set
    var alerts by mutableStateOf(sp.getBoolean("alerts", false))
        private set
    var chatSound by mutableStateOf(sp.getBoolean("chatSound", true))
        private set
    var chatMentions by mutableStateOf(sp.getBoolean("chatMentions", true))
        private set
    var fullscreen by mutableStateOf(sp.getBoolean("fullscreen", true))   // hide the status / navigation bars (swipe from the edge to show them)
        private set
    var dynamic by mutableStateOf(sp.getBoolean("dynamic", false))      // Material You colors (Android 12+)
        private set

    init {
        // first run: remember the phone's own model so the Download list and the background check start on the right device
        if (!sp.contains("device")) sp.edit().putString("device", device).apply()
    }

    fun updateTheme(v: String) { theme = v; sp.edit().putString("theme", v).apply() }
    fun updateAccent(v: String) { accent = v; sp.edit().putString("accent", v).apply() }
    fun updateLang(v: String) { lang = v; sp.edit().putString("lang", v).apply() }
    fun updateDevice(v: String) { device = normDevice(v); sp.edit().putString("device", device).apply() }
    fun updateAlerts(v: Boolean) { alerts = v; sp.edit().putBoolean("alerts", v).apply() }
    fun updateChatSound(v: Boolean) { chatSound = v; sp.edit().putBoolean("chatSound", v).apply() }
    fun updateChatMentions(v: Boolean) { chatMentions = v; sp.edit().putBoolean("chatMentions", v).apply() }
    fun updateFullscreen(v: Boolean) { fullscreen = v; sp.edit().putBoolean("fullscreen", v).apply() }
    fun updateDynamic(v: Boolean) { dynamic = v; sp.edit().putBoolean("dynamic", v).apply() }

    companion object {
        fun get(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences("zest", Context.MODE_PRIVATE)
    }
}

/** The phone's own model (SM-A235F -> A235F); "" (all devices) when it is not a Samsung-style model name. */
private fun detectDevice(): String = normDevice(android.os.Build.MODEL ?: "")

private val DEVICE_RE = Regex("""^(?!V)[A-Z]\d{3}[A-Z]?$""")
private val MODEL_RE = Regex("""\b(?:SM-)?((?!V)[A-Z]\d{3}[A-Z]?)\b""")
private val BETA_RE = Regex("""\b(alpha|beta|rc\d*|test(ing)?|canary)\b""", RegexOption.IGNORE_CASE)

/** "sm-a235f" -> "A235F"; anything that is not a model -> "" (same rule as the Worker). */
fun normDevice(v: String): String {
    val s = v.uppercase().trim().removePrefix("SM-")
    return if (DEVICE_RE.matches(s)) s else ""
}

data class Rom(
    val id: String, val name: String, val info: String, val changelog: String, val date: Long,
    val dl: Int, val sha256: String, val size: Long, val file: String, val url: String,
) {
    val models: List<String> by lazy {
        MODEL_RE.findAll("$name $info".uppercase()).map { it.groupValues[1] }.distinct().toList()
    }
    val isBeta: Boolean get() = BETA_RE.containsMatchIn(name)
    fun fits(dev: String) = dev.isEmpty() || models.isEmpty() || models.contains(dev)
    val sizeText: String
        get() = when {
            size <= 0 -> ""
            size >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.2f GB", size / 1e9)
            else -> "${size / 1_000_000L} MB"
        }
    /** The Worker's counted redirect; ref=other keeps these downloads apart from the website's own ("site"). */
    val downloadUrl: String get() = if (url.contains("/dl/")) "$url${if (url.contains('?')) '&' else '?'}ref=app" else url
}

data class SiteInfo(val banner: String, val maint: Boolean)

sealed class Res<out T> {
    data class Ok<T>(val value: T) : Res<T>()
    data class Err(val code: Int, val message: String) : Res<Nothing>()
}

object Http {
    /** Set by [ZestApplication] before the first request: where OkHttp keeps its 10 MB response cache (ETag revalidation). */
    @Volatile var cacheDir: java.io.File? = null

    val client: OkHttpClient by lazy {
        val b = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
        cacheDir?.let { b.cache(okhttp3.Cache(it, 10L * 1024 * 1024)) }
        b.build()
    }
    val JSON = "application/json; charset=utf-8".toMediaType()
}

object Api {
    internal fun parseRoms(text: String): List<Rom> {
        val a = JSONArray(text)
        val out = ArrayList<Rom>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val url = o.optString("url")
            if (!url.startsWith("https://")) continue
            out += Rom(
                id = o.optString("id"), name = o.optString("name"), info = o.optString("info"),
                changelog = o.optString("changelog"), date = o.optLong("date"), dl = o.optInt("dl"),
                sha256 = o.optString("sha256"), size = o.optLong("size"), file = o.optString("file"), url = url,
            )
        }
        return out
    }

    fun cachedRoms(ctx: Context): List<Rom> = try {
        Settings.get(ctx).getString("romsCache", null)?.let { parseRoms(it) } ?: emptyList()
    } catch (_: Exception) { emptyList() }

    /** When the saved ROM list was last refreshed from the Worker (0 = never). */
    fun romsTime(ctx: Context): Long = Settings.get(ctx).getLong("romsTime", 0L)

    /** The banner / maintenance flag from the last successful /site call, so Home can show it offline. */
    fun cachedSite(ctx: Context): SiteInfo? = try {
        Settings.get(ctx).getString("siteCache", null)?.let { val o = JSONObject(it); SiteInfo(o.optString("banner"), o.optBoolean("maint")) }
    } catch (_: Exception) { null }

    suspend fun roms(ctx: Context): Res<List<Rom>> = withContext(Dispatchers.IO) {
        try {
            Http.client.newCall(Request.Builder().url("${Cfg.API}/roms").header("Cache-Control", "no-cache").build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) return@withContext Res.Err(r.code, body)
                val list = parseRoms(body)
                if (body.length < 400_000) Settings.get(ctx).edit().putString("romsCache", body).putLong("romsTime", System.currentTimeMillis()).apply()
                LatestWidget.refresh(ctx)
                Res.Ok(list)
            }
        } catch (e: Exception) { Res.Err(0, e.message ?: "network") }
    }

    suspend fun site(ctx: Context? = null): Res<SiteInfo> = withContext(Dispatchers.IO) {
        try {
            Http.client.newCall(Request.Builder().url("${Cfg.API}/site").build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) return@withContext Res.Err(r.code, body)
                val o = JSONObject(body)
                if (ctx != null && body.length < 50_000) Settings.get(ctx).edit().putString("siteCache", body).apply()
                Res.Ok(SiteInfo(o.optString("banner"), o.optBoolean("maint")))
            }
        } catch (e: Exception) { Res.Err(0, e.message ?: "network") }
    }

    /** POST / : the suggestion form. 429 means a rate limit. */
    suspend fun suggest(name: String, text: String): Res<Unit> = withContext(Dispatchers.IO) {
        try {
            val b = JSONObject().put("name", name).put("text", text).put("website", "").toString()
            Http.client.newCall(Request.Builder().url("${Cfg.API}/").post(b.toRequestBody(Http.JSON)).build()).execute().use { r ->
                if (r.isSuccessful) Res.Ok(Unit) else Res.Err(r.code, r.body?.string().orEmpty())
            }
        } catch (e: Exception) { Res.Err(0, e.message ?: "network") }
    }

    /** The newest build for [device] ("" = any), or an announcement text. Used by the background check. */
    suspend fun latest(device: String): Res<Pair<String, String>?> = withContext(Dispatchers.IO) {
        try {
            val q = if (device.isNotEmpty()) "?device=$device" else ""
            Http.client.newCall(Request.Builder().url("${Cfg.API}/latest$q").build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) return@withContext Res.Err(r.code, body)
                val o = JSONObject(body)
                val name = o.optString("name")
                if (name.isEmpty()) Res.Ok(null) else Res.Ok(name to o.optString("info"))
            }
        } catch (e: Exception) { Res.Err(0, e.message ?: "network") }
    }
}
