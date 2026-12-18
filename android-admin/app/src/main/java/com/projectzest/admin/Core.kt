package com.projectzest.admin

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object Cfg {
    val API: String = BuildConfig.API_URL.trimEnd('/')
    val SITE: String = BuildConfig.SITE_URL.trimEnd('/')
}

/** Small key/value store (SharedPreferences). */
object Store {
    private lateinit var sp: SharedPreferences
    fun init(ctx: Context) { sp = ctx.applicationContext.getSharedPreferences("zadmin", Context.MODE_PRIVATE) }
    fun str(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun bool(k: String, d: Boolean = false): Boolean = sp.getBoolean(k, d)
    fun put(k: String, v: String) { sp.edit().putString(k, v).apply() }
    fun put(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }
    fun remove(k: String) { sp.edit().remove(k).apply() }
}

/** App look and language. Every property is Compose state and is written through to the store. */
object Prefs {
    /** "system" follows the phone's language; "ar" / "en" force one. */
    var langPref by mutableStateOf("ar")
    /** auto | dark | light | amoled (same choices as the ProjectZesT app). */
    var theme by mutableStateOf("dark")
    /** One of the ProjectZesT accent colours (see ACCENTS). */
    var accent by mutableStateOf("blue")
    /** Material You colours from the wallpaper (Android 12+). */
    var dynamic by mutableStateOf(false)
    var blur by mutableStateOf(true)
    var anim by mutableStateOf(true)
    var trans by mutableStateOf(true)
    var full by mutableStateOf(false)

    val ar: Boolean get() = if (langPref == "system") Locale.getDefault().language == "ar" else langPref == "ar"
    val amoled: Boolean get() = theme == "amoled"

    fun load() {
        langPref = Store.str("lang", "ar").let { if (it == "ar" || it == "en" || it == "system") it else "ar" }
        // older versions only had an AMOLED switch (dark was the only theme)
        theme = Store.str("theme", if (Store.bool("amoled", false)) "amoled" else "dark")
        accent = Store.str("accent", "blue")
        dynamic = Store.bool("dynamic", false)
        blur = Store.bool("blur", true)
        anim = Store.bool("anim", true)
        trans = Store.bool("trans", true)
        full = Store.bool("full", false)
    }
    fun setLang(arabic: Boolean) { chooseLang(if (arabic) "ar" else "en") }
    fun chooseLang(v: String) { langPref = v; Store.put("lang", v) }
    fun chooseTheme(v: String) { theme = v; Store.put("theme", v) }
    fun chooseAccent(v: String) { accent = v; Store.put("accent", v) }
    @JvmName("updateDynamic") fun setDynamic(v: Boolean) { dynamic = v; Store.put("dynamic", v) }
    @JvmName("updateBlur") fun setBlur(v: Boolean) { blur = v; Store.put("blur", v) }
    @JvmName("updateAnim") fun setAnim(v: Boolean) { anim = v; Store.put("anim", v) }
    @JvmName("updateTrans") fun setTrans(v: Boolean) { trans = v; Store.put("trans", v) }
    @JvmName("updateFull") fun setFull(v: Boolean) { full = v; Store.put("full", v) }
}

/** Arabic / English text picker (reads Compose state, so screens redraw when the language changes). */
fun tr(ar: String, en: String): String = if (Prefs.ar) ar else en

fun appLocale(): Locale = if (Prefs.ar) Locale("ar") else Locale.US

fun fmtTime(ms: Long): String =
    if (ms <= 0L) tr("غير متاح", "Unavailable")
    else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, appLocale()).format(Date(ms))

fun fmtDate(ms: Long): String =
    if (ms <= 0L) "—" else DateFormat.getDateInstance(DateFormat.MEDIUM, appLocale()).format(Date(ms))

fun fmtNum(n: Long): String = NumberFormat.getInstance(appLocale()).format(n)
fun fmtNum(n: Int): String = fmtNum(n.toLong())

fun sha256Hex(s: String): String = sha256Hex(s.toByteArray(Charsets.UTF_8))
fun sha256Hex(b: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(40, TimeUnit.SECONDS)
            .build()
    }
    val JSON = "application/json; charset=utf-8".toMediaType()
}

// ---------------------------------------------------------------- messages and dialogs

object Msg {
    var text by mutableStateOf("")
    var err by mutableStateOf(false)
    var stamp by mutableStateOf(0L)
}

fun say(t: String, err: Boolean = false) { Msg.text = t; Msg.err = err; Msg.stamp = System.currentTimeMillis() }
fun sayErr(e: Throwable) {
    if (e is ApiError && e.code == "cancelled") return
    say(errText(e), true)
}

class PromptReq(val title: String, val hint: String, val password: Boolean, val initial: String, val result: CompletableDeferred<String?>)
class ConfirmReq(val text: String, val result: CompletableDeferred<Boolean>)
class InfoReq(val title: String, val text: String)

object Dlg {
    var prompt by mutableStateOf<PromptReq?>(null)
    var confirm by mutableStateOf<ConfirmReq?>(null)
    var info by mutableStateOf<InfoReq?>(null)
}

suspend fun askPrompt(title: String, hint: String = "", password: Boolean = false, initial: String = ""): String? {
    val d = CompletableDeferred<String?>()
    Dlg.prompt = PromptReq(title, hint, password, initial, d)
    return d.await()
}

suspend fun askConfirm(text: String): Boolean {
    val d = CompletableDeferred<Boolean>()
    Dlg.confirm = ConfirmReq(text, d)
    return d.await()
}

fun showInfo(title: String, text: String) { Dlg.info = InfoReq(title, text) }

/** Sensitive actions ask for the password again (sent as X-Reauth, never stored). */
suspend fun askReauth(): String {
    val p = askPrompt(tr("اكتب كلمة المرور تاني للتأكيد", "Enter your password again to confirm"), password = true)
    if (p.isNullOrEmpty()) throw ApiError("cancelled")
    return p
}

// ---------------------------------------------------------------- API client

class ApiError(val code: String, val status: Int = 0, message: String = code) : Exception(message)

fun errText(e: Throwable): String {
    if (e is ApiError) {
        if (e.status == 403) return tr("الصلاحية دي للمالك بس", "This needs owner access")
        return when (e.code) {
            "bad_pw" -> tr("كلمة المرور غلط أو الجلسة خلصت", "Wrong password or the session expired")
            "too_many" -> tr("محاولات كتير، استنى شوية وجرّب تاني", "Too many attempts, wait a moment and try again")
            "reauth_bad" -> tr("كلمة المرور اللي كتبتها غلط", "That password is not correct")
            "no_admin_pw" -> tr("ADMIN_PASSWORD مش مضبوط على السيرفر", "ADMIN_PASSWORD is not set on the server")
            "bad_otp" -> tr("رمز التحقق غلط", "Wrong verification code")
            "otp_needed" -> tr("اكتب رمز التحقق (2FA)", "Enter the verification code (2FA)")
            "name_required" -> tr("اكتب اسم الإصدار", "Release name is required")
            "need_https" -> tr("الرابط لازم يبدأ بـ https://", "The link must start with https://")
            "bad_sha" -> tr("SHA-256 لازم يكون 64 حرف hex", "SHA-256 must be 64 hex characters")
            "login_first" -> tr("سجّل الدخول الأول", "Sign in first")
            "retry" -> tr("حصل خطأ، جرّب تاني", "Something went wrong, try again")
            "server" -> e.message ?: tr("حصل خطأ", "Something went wrong")
            else -> e.message ?: tr("حصل خطأ", "Something went wrong")
        }
    }
    if (e is IOException) return tr("تعذر الاتصال بالسيرفر. اتأكد من النت.", "Could not reach the server. Check your connection.")
    return e.message ?: tr("حصل خطأ", "Something went wrong")
}

class Resp(val code: Int, val text: String, val ms: Long)

object Admin {
    var token by mutableStateOf("")
    var editor by mutableStateOf(false)
    val loggedIn: Boolean get() = token.isNotEmpty()
    var onUnauthorized: (() -> Unit)? = null

    // simple counters for the Performance screen
    @Volatile var requests = 0
    @Volatile var failures = 0
    @Volatile var slow = 0
    @Volatile var totalMs = 0L
    @Volatile var lastMs = 0L
    val startedAt = System.currentTimeMillis()

    suspend fun request(
        path: String, method: String = "GET", body: JSONObject? = null, reauth: String? = null,
        extra: Map<String, String> = emptyMap(), bearer: String? = null, auth: Boolean = true, timeoutSec: Long = 0,
    ): Resp = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(Cfg.API + "/" + path.trimStart('/'))
        b.header("Accept", "application/json")
        if (auth) b.header("Authorization", "Bearer " + (bearer ?: token))
        if (reauth != null) b.header("X-Reauth", reauth)
        for ((k, v) in extra) b.header(k, v)
        val rb = if (method == "GET" || method == "HEAD") null else (body?.toString() ?: "").toRequestBody(Http.JSON)
        b.method(method, rb)
        val client = if (timeoutSec > 0) Http.client.newBuilder().callTimeout(timeoutSec, TimeUnit.SECONDS).build() else Http.client
        val t0 = System.currentTimeMillis()
        try {
            client.newCall(b.build()).execute().use { r ->
                val text = r.body?.string() ?: ""
                val fresh = r.header("X-Zest-Token")
                // every API answer carries a fresh token: keep the newest one so the session slides while you work
                if (!fresh.isNullOrEmpty() && bearer == null && auth && token.isNotEmpty()) token = fresh
                val ms = System.currentTimeMillis() - t0
                requests++; totalMs += ms; lastMs = ms; if (ms > 2000) slow++
                if (r.code >= 400) failures++
                Resp(r.code, text, ms)
            }
        } catch (e: IOException) {
            requests++; failures++
            throw e
        }
    }

    private fun errOf(r: Resp): String = try { JSONObject(r.text).optString("error") } catch (e: Exception) { "" }

    // The Worker's messages carry details, e.g. "name required (max 80 characters)", so match by prefix.
    // Anything else keeps the server's own text ("server") instead of the generic "try again".
    private fun mapServer(e: String): String = when {
        e.startsWith("name required") -> "name_required"
        e.startsWith("url must be") || e == "bad url" -> "need_https"
        e == "bad sha256" -> "bad_sha"
        e.isNotEmpty() -> "server"
        else -> "retry"
    }

    suspend fun call(
        path: String, method: String = "GET", body: JSONObject? = null, reauth: String? = null,
        extra: Map<String, String> = emptyMap(),
    ): Resp {
        if (!loggedIn) throw ApiError("login_first")
        val r = request(path, method, body, reauth, extra)
        if (r.code == 428) throw ApiError("reauth_bad", 428)
        if (r.code == 401) {
            if (errOf(r) == "bad_otp") throw ApiError("bad_otp", 401)
            onUnauthorized?.invoke()
            throw ApiError("bad_pw", 401)
        }
        if (r.code == 500 && errOf(r) == "ADMIN_PASSWORD missing") throw ApiError("no_admin_pw", 500)
        if (r.code == 429) throw ApiError("too_many", 429)
        if (r.code !in 200..299) throw ApiError(mapServer(errOf(r)), r.code, errOf(r).ifEmpty { "HTTP ${r.code}" })
        return r
    }

    suspend fun obj(path: String, method: String = "GET", body: JSONObject? = null, reauth: String? = null, extra: Map<String, String> = emptyMap()): JSONObject =
        parseObj(call(path, method, body, reauth, extra).text)

    suspend fun arr(path: String, method: String = "GET", body: JSONObject? = null, reauth: String? = null): JSONArray =
        parseArr(call(path, method, body, reauth).text)

    /** HTTP status of an authenticated GET without throwing (used to detect the editor role). */
    suspend fun status(path: String): Int = try { request(path).code } catch (e: IOException) { 0 }

    /** Public endpoints (/health, /version): no token. Non-2xx answers still return their JSON when [allowBad]. */
    suspend fun publicGet(path: String, allowBad: Boolean = false, timeoutSec: Long = 0): JSONObject {
        val r = request(path, auth = false, timeoutSec = timeoutSec)
        if (r.code !in 200..299 && !allowBad) throw ApiError("retry", r.code, errOf(r).ifEmpty { "HTTP ${r.code}" })
        return parseObj(r.text)
    }

    sealed class Login {
        object Ok : Login()
        class NeedOtp(val bad: Boolean) : Login()
    }

    /** Exchanges the password (or a team code zm_...) for a short-lived session token. */
    suspend fun login(credIn: String, otp: String): Login {
        var cred = credIn.trim()
        if (cred.isEmpty()) throw ApiError("bad_pw")
        if (cred.startsWith("zm_", ignoreCase = true)) cred = cred.lowercase()
        val body = JSONObject()
        if (otp.isNotBlank()) body.put("otp", otp.trim())
        val r = request("admin/session", "POST", body, bearer = cred)
        val e = errOf(r)
        if (r.code == 429) throw ApiError("too_many", 429)
        if (r.code == 401 && (e == "otp_required" || e == "bad_otp")) return Login.NeedOtp(e == "bad_otp")
        if (r.code == 500 && e == "ADMIN_PASSWORD missing") throw ApiError("no_admin_pw", 500)
        val t = parseObj(r.text).optString("token")
        if (r.code !in 200..299 || t.isEmpty()) throw ApiError("bad_pw", r.code)
        token = t
        return Login.Ok
    }

    suspend fun detectRole() {
        editor = status("admin/site") == 403
    }

    suspend fun logout(serverToo: Boolean = true) {
        val t = token
        token = ""; editor = false
        if (serverToo && t.isNotEmpty()) {
            try { request("admin/session", "DELETE", bearer = t) } catch (e: Exception) { /* offline: the token expires by itself */ }
        }
    }
}

fun parseObj(text: String): JSONObject = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
fun parseArr(text: String): JSONArray = try { JSONArray(text) } catch (e: Exception) { JSONArray() }

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

// ---------------------------------------------------------------- shared data

/** The raw JSON is kept because backups must contain exactly what the Worker returned. */
/** Same defaults as the Worker (zestest/parts/bot/telegram.js DEF_POST). One link per line: "Label | https://...". */
object PostDefaults {
    const val OWNER = "[ZesT](https://t.me/velytz)"
    const val NOTES = "Use recommended recovery and ADB sideload to flash ProjectZesT or on TWRP"
    const val BUGS = "none"
    const val DOWNLOADS = "ROM Download | {link}"
    const val CREDIT = "[BODA](https://t.me/A_BODA_0): For tester"
    const val SUPPORT = "ProjectZesT Updates | https://t.me/solstice081\nProjectZest Discussion | https://t.me/solsticedscusn\nProjectZest Website | https://projectzest.velytz.workers.dev"
}

class Release(val raw: JSONObject) {
    val id: String = raw.optString("id")
    val name: String = raw.optString("name")
    val info: String = raw.optString("info")
    val url: String = raw.optString("url")
    val changelog: String = raw.optString("changelog")
    val sha256: String = raw.optString("sha256")
    val size: Long = raw.optLong("size")
    // Telegram post blocks: a release saved before these existed has none, so the defaults apply
    val owner: String = if (raw.has("owner")) raw.optString("owner") else PostDefaults.OWNER
    val notes: String = if (raw.has("notes")) raw.optString("notes") else PostDefaults.NOTES
    val bugs: String = if (raw.has("bugs")) raw.optString("bugs") else PostDefaults.BUGS
    val downloads: String = if (raw.has("downloads")) raw.optString("downloads") else PostDefaults.DOWNLOADS
    val credit: String = if (raw.has("credit")) raw.optString("credit") else PostDefaults.CREDIT
    val support: String = if (raw.has("support")) raw.optString("support") else PostDefaults.SUPPORT
    val dl: Int = raw.optInt("dl")
    val date: Long = jsDate(raw.opt("date"))
}

fun jsDate(v: Any?): Long = when (v) {
    is Number -> v.toLong()
    is String -> v.toLongOrNull() ?: try {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .parse(v.take(19))?.time ?: 0L
    } catch (e: Exception) { 0L }
    else -> 0L
}

object Shared {
    var releases by mutableStateOf<List<Release>>(emptyList())
    var rawReleases by mutableStateOf(JSONArray())
    var subs by mutableStateOf(0)
    var tg by mutableStateOf(false)
    var loaded by mutableStateOf(false)

    suspend fun reload() {
        val d = Admin.obj("admin/releases")
        val a = d.optJSONArray("releases") ?: JSONArray()
        rawReleases = a
        releases = a.objects().map { Release(it) }
        subs = d.optInt("subs")
        tg = d.optBoolean("tg")
        loaded = true
    }

    fun clear() { releases = emptyList(); rawReleases = JSONArray(); subs = 0; tg = false; loaded = false }
}

/** Sends the "new release" / "news" push to every subscriber, page by page. */
suspend fun pushAll(release: String? = null, topic: String? = null) {
    var cursor: String? = null
    var sent = 0
    var gone = 0
    do {
        val body = JSONObject()
        if (cursor != null) body.put("cursor", cursor)
        if (release != null) body.put("release", release)
        if (topic != null) body.put("topic", topic)
        val r = Admin.obj("admin/notify", "POST", body)
        sent += r.optInt("sent"); gone += r.optInt("gone")
        cursor = if (r.has("cursor") && !r.isNull("cursor")) r.optString("cursor").ifEmpty { null } else null
        val n = sent
        say(tr("جارٍ الإرسال… $n", "Sending… $n"))
    } while (cursor != null)
    say(
        if (gone > 0) tr("اتبعت لـ $sent ($gone اشتراكات منتهية اتشالت)", "Sent to $sent ($gone expired subscriptions removed)")
        else tr("اتبعت لـ $sent مشترك", "Sent to $sent subscribers")
    )
}
