@file:OptIn(ExperimentalLayoutApi::class)

package com.projectzest.admin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

// ---------------------------------------------------------------- Site settings (banner, background, blur, links, Telegram, 2FA)

/** Shrinks the picture (max 1600 px wide, about 1 MB as text) so it loads fast on phones. Returns a data: URL. */
suspend fun fitImage(uri: Uri): String = withContext(Dispatchers.IO) {
    val bytes = Io.readBytes(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0) throw IllegalArgumentException("bad image")
    val src: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IllegalArgumentException("bad image")
    var w = minOf(1600, src.width)
    var q = 82
    val webp = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
    for (i in 0 until 8) {
        val h = maxOf(1, Math.round(src.height.toDouble() * w / src.width).toInt())
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        val out = ByteArrayOutputStream()
        scaled.compress(webp, q, out)
        val data = "data:image/webp;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        if (scaled !== src) scaled.recycle()
        if (data.length <= 1_100_000) { src.recycle(); return@withContext data }
        q = maxOf(50, q - 8)
        w = Math.round(w * 0.85).toInt()
    }
    src.recycle()
    throw IllegalArgumentException("too big")
}

@Composable
fun SiteScreen() {
    val act = rememberRunner()
    var banner by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("") }
    var maint by remember { mutableStateOf(false) }
    var bgMode by remember { mutableStateOf("") }
    var bgVer by remember { mutableStateOf(1) }
    var bgUrl by remember { mutableStateOf("") }
    var bgData by remember { mutableStateOf<String?>(null) }
    var bgPrev by remember { mutableStateOf<Bitmap?>(null) }
    var navBlur by remember { mutableStateOf(6f) }
    var links by remember { mutableStateOf<List<Triple<String, Boolean, String>>>(emptyList()) }

    fun load() = act {
        val c = Admin.obj("admin/site")
        banner = c.optString("banner"); channel = c.optString("channel"); maint = c.optBoolean("maint")
        bgMode = c.optString("bg"); bgVer = c.optInt("bgv", 1)
        bgUrl = if (bgMode.isNotEmpty() && bgMode != "upload") bgMode else ""
        if (c.has("navBlur")) navBlur = c.optDouble("navBlur", 6.0).toFloat()
        bgData = null; bgPrev = null
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val remoteUrl = when {
        bgData != null -> null
        bgMode == "upload" -> Cfg.API + "/site/bg?v=" + bgVer
        bgMode.isNotEmpty() -> bgMode
        else -> Cfg.SITE + "/zest-wave-bg.webp"
    }
    val remote = rememberRemoteBitmap(remoteUrl)

    Page {
        Card2(tr("إعدادات الموقع", "Site settings")) {
            Field(tr("نص البانر (اختياري)", "Banner text (optional)"), banner, { banner = it }, maxLen = 300)
            ToggleRow(tr("وضع الصيانة", "Maintenance mode"), maint, { maint = it })
            Field(tr("قناة تليجرام (@channel)", "Telegram channel (@channel)"), channel, { channel = it }, ltr = true)
            Btn("💾 " + tr("حفظ", "Save"), {
                act { Admin.call("admin/site", "PUT", JSONObject().put("banner", banner).put("channel", channel).put("maint", maint)); say(tr("اتحفظ ✅", "Saved ✅")) }
            }, BK.Primary, enabled = !act.busy)
        }

        Card2(tr("خلفية الموقع", "Site background")) {
            PreviewBox(bgPrev ?: remote)
            Muted(
                when {
                    bgData != null -> tr("جاهزة. اضغط \"حفظ الخلفية\" عشان تتنشر", "Ready. Press \"Save background\" to publish it")
                    bgMode == "upload" -> tr("الخلفية الحالية: صورة مرفوعة", "Current background: uploaded image")
                    bgMode.isNotEmpty() -> tr("الخلفية الحالية: رابط خارجي", "Current background: external link")
                    else -> tr("الخلفية الحالية: الافتراضية", "Current background: default")
                },
            )
            Btn("🖼️ " + tr("ارفع صورة من جهازك", "Upload an image from your device"), {
                Io.pick(arrayOf("image/*")) { uri ->
                    if (uri != null) act {
                        try {
                            val d = fitImage(uri)
                            bgData = d
                            val raw = Base64.decode(d.substringAfter(','), Base64.DEFAULT)
                            bgPrev = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                            say(tr("تمام، دوس \"حفظ الخلفية\" عشان تتنشر", "Ready. Press \"Save background\" to publish it"))
                        } catch (e: IllegalArgumentException) {
                            bgData = null
                            say(tr("الصورة دي مش شغالة أو كبيرة قوي، جرّب صورة تانية", "This image cannot be used or is too large. Try another one"), true)
                        }
                    }
                }
            })
            Field(tr("أو حط رابط صورة (https)", "Or paste an image link (https)"), bgUrl, { bgUrl = it }, ltr = true, placeholder = "https://example.com/background.jpg")
            Buttons {
                Btn("💾 " + tr("حفظ الخلفية", "Save background"), {
                    act {
                        val d = bgData
                        val u = bgUrl.trim()
                        if (d != null) {
                            Admin.call("admin/site", "PUT", JSONObject().put("bg", "upload").put("bgData", d))
                            say(tr("اتحفظ ✅", "Saved ✅")); load()
                        } else if (u.isEmpty()) {
                            say(tr("اختار صورة أو حط رابط الأول", "Choose an image or paste a link first"), true)
                        } else if (!u.startsWith("https://", ignoreCase = true)) {
                            say(tr("الرابط لازم يبدأ بـ https://", "The link must start with https://"), true)
                        } else {
                            Admin.call("admin/site", "PUT", JSONObject().put("bg", u))
                            say(tr("اتحفظ ✅", "Saved ✅")); load()
                        }
                    }
                }, BK.Primary, enabled = !act.busy)
                Btn("↺ " + tr("رجوع للخلفية الافتراضية", "Back to default background"), {
                    act {
                        if (askConfirm(tr("ترجّع الخلفية الافتراضية؟", "Restore the default background?"))) {
                            Admin.call("admin/site", "PUT", JSONObject().put("bg", ""))
                            say(tr("اتحفظ ✅", "Saved ✅")); load()
                        }
                    }
                })
            }
        }

        Card2(tr("ضبابية الشريط العلوي", "Top bar blur")) {
            Muted(tr("قوة الـ blur (0 = بدون ضبابية)", "Blur strength (0 = none)"))
            Slider(navBlur, { navBlur = it }, valueRange = 0f..40f, steps = 39)
            Muted("${navBlur.toInt()}px")
            Btn("💾 " + tr("حفظ الضبابية", "Save blur"), {
                act { Admin.call("admin/site", "PUT", JSONObject().put("navBlur", navBlur.toInt())); say(tr("اتحفظ ✅", "Saved ✅")) }
            }, enabled = !act.busy)
        }

        Card2(tr("فحص روابط الموقع", "Check site links")) {
            Btn("🔗 " + tr("افحص الروابط", "Check links"), {
                act { links = Admin.arr("admin/links").objects().map { Triple(it.optString("name"), it.optBoolean("ok"), if (it.has("status") && !it.isNull("status")) it.opt("status").toString() else tr("بدون رد", "no response")) } }
            }, enabled = !act.busy)
            if (links.isEmpty()) Muted("—")
            links.forEach { (n, ok, st) -> StateRow(n, "HTTP $st", if (ok) "ok" else "warn") }
        }

        Card2(tr("بوت تليجرام", "Telegram bot")) {
            Muted(tr("حالة الربط: ", "Link status: ") + if (Shared.tg) tr("شغال ✅", "connected ✅") else tr("مش متوصل", "not connected"))
            Buttons {
                Btn("⚙️ " + tr("جهّز البوت", "Set up the bot"), {
                    act { val r = Admin.obj("admin/tg/setup", "POST"); say(tr("البوت جاهز: ${r.optString("bot")}", "Bot is ready: ${r.optString("bot")}")) }
                })
                Btn("📨 " + tr("رسالة تجربة", "Send a test message"), {
                    act {
                        val r = Admin.obj("admin/tg/test", "POST")
                        say(if (r.optBoolean("ok")) tr("اتبعتت رسالة التجربة ✅", "Test message sent ✅") else tr("الرسالة ماوصلتش", "The message was not delivered"), !r.optBoolean("ok"))
                        Shared.reload()
                    }
                })
            }
        }

        TwoFactorCard()
    }
}

@Composable
fun TwoFactorCard() {
    val act = rememberRunner()
    var enabled by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("") }          // "", on, off, bc
    var secret by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var codes by remember { mutableStateOf("") }

    fun refresh() = act {
        enabled = try { Admin.obj("admin/2fa").optBoolean("enabled") } catch (e: ApiError) { if (e.code == "cancelled") throw e; false }
        last = try {
            val j = Admin.obj("admin/last-login")
            fun f(o: JSONObject?) = if (o == null) tr("أبدًا", "never") else fmtTime(o.optLong("t")) + " (" + o.optString("cc") + ")"
            tr("آخر دخول ناجح: ", "Last successful sign-in: ") + f(j.optJSONObject("ok")) + "\n" + tr("آخر محاولة فاشلة: ", "Last failed attempt: ") + f(j.optJSONObject("fail"))
        } catch (e: Exception) { "" }
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) refresh() }

    Card2(tr("التحقق بخطوتين (2FA)", "Two-step verification (2FA)")) {
        if (last.isNotEmpty()) Muted(last)
        Muted(tr("بيطلب رمز من تطبيق المصادقة مع كلمة المرور.", "Asks for a code from an authenticator app together with the password."))
        Text(if (enabled) tr("الحالة: مفعّل ✅", "Status: on ✅") else tr("الحالة: متوقف", "Status: off"))
        Buttons {
            if (!enabled) Btn("🔐 " + tr("ابدأ التفعيل", "Start setup"), {
                act { val r = Admin.obj("admin/2fa/setup", "POST"); secret = r.optString("secret"); mode = "on"; code = ""; codes = "" }
            })
            if (enabled) {
                Btn(tr("كوادر احتياطية جديدة", "New backup codes"), { mode = "bc"; secret = ""; code = "" })
                Btn(tr("إيقاف 2FA", "Turn off 2FA"), { mode = "off"; secret = ""; code = "" }, BK.Danger)
            }
        }
        if (mode.isNotEmpty()) {
            if (mode == "on" && secret.isNotEmpty()) {
                Muted(tr("أضف المفتاح ده في تطبيق المصادقة:", "Add this key to your authenticator app:"))
                Mono(secret)
            }
            Field(tr("رمز التحقق", "Verification code"), code, { code = it }, ltr = true, maxLen = 12)
            Btn(tr("تأكيد", "Confirm"), {
                act {
                    when (mode) {
                        "on" -> {
                            val r = Admin.obj("admin/2fa/enable", "POST", JSONObject().put("code", code))
                            codes = r.optJSONArray("backup_codes")?.let { a -> (0 until a.length()).joinToString("\n") { a.optString(it) } } ?: ""
                            enabled = true; say(tr("التحقق بخطوتين اشتغل ✅", "Two-step verification is on ✅"))
                        }
                        "bc" -> {
                            val r = Admin.obj("admin/2fa/backup-codes", "POST", JSONObject().put("code", code))
                            codes = r.optJSONArray("backup_codes")?.let { a -> (0 until a.length()).joinToString("\n") { a.optString(it) } } ?: ""
                        }
                        else -> { Admin.call("admin/2fa/disable", "POST", JSONObject().put("code", code)); enabled = false; codes = ""; say(tr("اتوقف التحقق بخطوتين", "Two-step verification is off")) }
                    }
                    mode = ""; secret = ""; code = ""
                }
            }, BK.Primary, enabled = !act.busy && code.isNotBlank())
        }
        if (codes.isNotEmpty()) {
            Muted(tr("احفظ الكودات دي في مكان آمن (كل كود يُستخدم مرة واحدة):", "Keep these codes somewhere safe (each works once):"))
            Mono(codes)
        }
    }
}

// ---------------------------------------------------------------- Team

@Composable
fun TeamScreen() {
    val act = rememberRunner()
    var members by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("editor") }
    fun roleName(r: String) = if (r == "viewer") tr("مشاهد", "Viewer") else tr("محرر", "Editor")
    fun load() = act { members = Admin.arr("admin/team").objects() }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val editors = members.count { it.optString("role", "editor") == "editor" }
    val viewers = members.count { it.optString("role") == "viewer" }
    Page {
        Card2(tr("أعضاء الفريق", "Team members")) {
            Muted(tr("المحرر بيقدر ينشر ويدير الإصدارات. المشاهد بيقرا بس.", "Editors can publish and manage releases. Viewers can only read."))
            Muted(tr("إجمالي الأعضاء: ${members.size} · محررون: $editors · مشاهدون: $viewers", "Total members: ${members.size} · Editors: $editors · Viewers: $viewers"))
            if (members.isEmpty()) Empty(tr("لسه مفيش أعضاء.", "No members yet."))
            members.forEach { m ->
                StateRow(m.optString("name"), roleName(m.optString("role", "editor"))) {
                    Btn("❌ " + tr("إزالة", "Remove"), {
                        act {
                            if (askConfirm(tr("تحذف \"${m.optString("name")}\"؟", "Delete \"${m.optString("name")}\"?"))) {
                                Admin.call("admin/team/${m.optString("id")}", "DELETE"); load()
                            }
                        }
                    }, BK.Danger)
                }
            }
        }
        Card2(tr("إضافة عضو", "Add a member")) {
            Field(tr("اسم العضو", "Member name"), name, { name = it }, maxLen = 40)
            Dropdown(listOf("editor" to tr("محرر", "Editor"), "viewer" to tr("مشاهد", "Viewer")), role, { role = it }, tr("الدور", "Role"))
            Btn("➕ " + tr("إضافة", "Add"), {
                act {
                    if (name.isBlank()) say(tr("اكتب اسم العضو", "Enter the member name"), true)
                    else {
                        val r = Admin.obj("admin/team", "POST", JSONObject().put("name", name).put("role", role))
                        name = ""
                        showInfo(tr("انسخ كلمة مرور العضو (بتظهر مرة واحدة)", "Copy the member password (shown once)"), r.optString("token"))
                        load()
                    }
                }
            }, BK.Primary, enabled = !act.busy)
        }
    }
}

// ---------------------------------------------------------------- Appearance

@Composable
fun ThemeScreen() {
    Page {
        SectionTitle(tr("المظهر", "Appearance"))
        Card2 {
            Text(tr("الثيم", "Theme"), fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "auto" to tr("تلقائي", "Auto"), "dark" to tr("داكن", "Dark"),
                    "light" to tr("فاتح", "Light"), "amoled" to tr("أسود AMOLED", "AMOLED black"),
                ).forEach { (k, l) -> ZChip(Prefs.theme == k, { Prefs.chooseTheme(k) }, label = { Text(l) }) }
            }
            Text(tr("لون الموقع", "Site color"), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENTS.forEach { (k, c) ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(c).clickable { Prefs.chooseAccent(k) },
                        contentAlignment = Alignment.Center,
                    ) { if (Prefs.accent == k) Icon(Icons.Filled.Check, k, tint = Color.White) }
                }
            }
            ToggleRow(tr("ملء الشاشة", "Full screen"), Prefs.full, { Prefs.setFull(it) })
            Muted(tr("إخفاء شريط الحالة والتنقل. اسحب من حافة الشاشة لإظهارهم.", "Hide the status and navigation bars. Swipe from the screen edge to show them."))
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                ToggleRow(tr("الألوان الديناميكية", "Dynamic color"), Prefs.dynamic, { Prefs.setDynamic(it) })
                Muted(tr("استخدم ألوان خلفية الشاشة (أندرويد 12+) بدل لون الموقع.", "Use colors from your wallpaper (Android 12+) instead of the accent."))
            }
            Text(tr("اللغة", "Language"), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to tr("النظام", "System"), "ar" to "العربية", "en" to "English").forEach { (k, l) ->
                    ZChip(Prefs.langPref == k, { Prefs.chooseLang(k) }, label = { Text(l) })
                }
            }
        }
        SectionTitle(tr("الحركة والتأثيرات", "Motion & effects"))
        Card2 {
            ToggleRow(tr("تأثير الضبابية", "Blur effect"), Prefs.blur, { Prefs.setBlur(it) })
            ToggleRow(tr("الأنيميشن", "Animations"), Prefs.anim, { Prefs.setAnim(it) })
            ToggleRow(tr("انتقالات الصفحات", "Page transitions"), Prefs.trans, { Prefs.setTrans(it) })
        }
    }
}

// ---------------------------------------------------------------- Backup, logs and sessions

private val LOG_PREFIXES = listOf(
    "تعديل إعدادات الموقع" to "Site settings edited", "إشعار مخصص: " to "Custom notification: ", "نشر في القناة: " to "Channel post: ",
    "عضو جديد: " to "New member: ", "حذف عضو" to "Member deleted",
)

private fun logAction(a: String): String {
    if (Prefs.ar) return a
    val m = LOG_PREFIXES.firstOrNull { a.startsWith(it.first) } ?: return a
    return m.second + a.substring(m.first.length)
}

/** The vault of local backup copies lives in the app's private folder. */
object Vault {
    private fun dir(): File = File(Io.app.filesDir, "backups").apply { mkdirs() }
    class Item(val id: String, val file: File, val createdAt: String, val bytes: Long, val env: JSONObject?)

    fun list(): List<Item> = (dir().listFiles()?.toList() ?: emptyList()).filter { it.name.endsWith(".json") }.map { f ->
        val env = try { JSONObject(f.readText()) } catch (e: Exception) { null }
        Item(f.nameWithoutExtension, f, env?.optString("createdAt") ?: "", f.length(), env)
    }.sortedByDescending { it.createdAt }

    fun add(env: JSONObject): String {
        val text = env.toString(2)
        File(dir(), "${System.currentTimeMillis()}.json").writeText(text)
        return text
    }

    fun prune(keep: Int) { list().drop(keep).forEach { it.file.delete() } }

    /** [list] off the main thread: it reads and parses every saved copy (up to 30 JSON files). */
    suspend fun load(): List<Item> = withContext(Dispatchers.IO) { list() }

    /** Deletes the oldest copies over [keep] and returns what is left, off the main thread. */
    suspend fun pruneAndLoad(keep: Int): List<Item> = withContext(Dispatchers.IO) { list().drop(keep).forEach { it.file.delete() }; list() }
    fun retention(): Int = Store.str("zadm-backup-retention", "14").toIntOrNull() ?: 14
}

suspend fun makeBackupEnvelope(): JSONObject {
    val r = Admin.obj("admin/releases")
    val s = Admin.arr("admin/suggestions")
    return Backup.create(r.optJSONArray("releases") ?: org.json.JSONArray(), s)
}

suspend fun restoreFromText(text: String) {
    val parsed = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("invalid_payload") }
    val payload: JSONObject = if (parsed.optString("format") == Backup.FORMAT) { Backup.verify(parsed); parsed.getJSONObject("payload") } else parsed
    val list = Backup.validatePayload(payload).getJSONArray("releases").objects()
    val now = Admin.obj("admin/releases").optJSONArray("releases")?.objects() ?: emptyList()
    class Job(val path: String, val method: String, val body: JSONObject)
    val jobs = ArrayList<Job>()
    for (r in list) {
        val id = r.optString("id")
        val old = now.firstOrNull { id.isNotEmpty() && it.optString("id") == id } ?: now.firstOrNull { it.optString("name") == r.optString("name") && it.optString("url") == r.optString("url") }
        val body = JSONObject().put("name", r.optString("name").trim()).put("info", r.optString("info")).put("url", r.optString("url")).put("changelog", r.optString("changelog"))
        if (old != null && listOf("name", "info", "url", "changelog").all { old.optString(it) == body.optString(it) }) continue
        jobs += if (old != null) Job("admin/releases/" + java.net.URLEncoder.encode(old.optString("id"), "UTF-8"), "PUT", body) else Job("admin/releases", "POST", body)
    }
    val adds = jobs.count { it.method == "POST" }
    val updates = jobs.size - adds
    val unchanged = list.size - jobs.size
    val sugs = payload.optJSONArray("suggestions")?.length() ?: 0
    val preview = tr(
        "معاينة النسخة\nإجمالي: ${list.size}\nإصدارات جديدة: $adds\nتحديثات: $updates\nبدون تغيير: $unchanged\nاقتراحات: $sugs (للتصدير فقط، مش بتتسترجع)\n\nتكمل؟",
        "Backup preview\nTotal entries: ${list.size}\nNew releases: $adds\nUpdates: $updates\nUnchanged: $unchanged\nSuggestions: $sugs (exported only; not restored)\n\nContinue?",
    )
    if (!askConfirm(preview)) return
    if (jobs.isEmpty()) { say(tr("مفيش حاجة تتسترجع", "Nothing to restore")); return }
    // a safety copy of the current state goes to the local vault first
    Vault.add(makeBackupEnvelope())
    var done = 0
    try {
        for (j in jobs) {
            Admin.call(j.path, j.method, j.body)
            done++
            val n = done
            say(tr("جارٍ الاسترجاع $n / ${jobs.size}", "Restoring $n / ${jobs.size}"))
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        throw ApiError("restore", 0, tr("الاسترجاع وقف عند $done من ${jobs.size}: ", "Restore stopped at $done of ${jobs.size}: ") + errText(e))
    }
    Shared.reload()
    say(tr("تم الاسترجاع ✅", "Restore finished ✅"))
}

@Composable
fun ToolsScreen() {
    val act = rememberRunner()
    var logs by remember { mutableStateOf<List<JSONObject>?>(null) }
    var sessions by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var vault by remember { mutableStateOf<List<Vault.Item>>(emptyList()) }
    var vaultLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vault = Vault.load(); vaultLoaded = true }
    var retention by remember { mutableStateOf(Vault.retention().toString()) }
    var left by remember { mutableStateOf("") }
    var right by remember { mutableStateOf("") }
    var cmp by remember { mutableStateOf("") }
    var vstatus by remember { mutableStateOf("") }

    fun loadSessions() = act { sessions = Admin.arr("admin/sessions").objects() }
    LaunchedEffect(Unit) { if (Admin.loggedIn) loadSessions() }

    Page {
        Card2(tr("سجل التغييرات", "Change log")) {
            Btn("📜 " + tr("اعرض السجل", "Show log"), { act { logs = Admin.arr("admin/log").objects().filter { it.length() > 0 } } }, enabled = !act.busy)
            val l = logs
            if (l != null && l.isEmpty()) Empty(tr("مفيش بيانات.", "No data."))
            if (l != null) Capped(l, 50) { StateRow(logAction(it.optString("action")), fmtTime(it.optLong("t"))) }
        }

        Card2(tr("الجلسات والأجهزة", "Sessions & devices")) {
            Buttons {
                Btn("↻ " + tr("تحديث القائمة", "Refresh list"), { loadSessions() })
                Btn("🔁 " + tr("تدوير جلستي الحالية", "Rotate this session"), {
                    act { val r = Admin.obj("admin/session/rotate", "POST"); Admin.token = r.optString("token"); say(tr("تم تدوير الجلسة وإبطال الرمز القديم", "Session rotated; old token revoked")); loadSessions() }
                })
            }
            if (sessions.isEmpty()) Empty(tr("لا توجد جلسات نشطة", "No active sessions"))
            sessions.forEach { x ->
                val cur = x.optBoolean("current")
                StateRow(
                    (if (cur) tr("هذا الجهاز", "This device") else tr("جهاز آخر", "Other device")) + (x.optString("country").let { if (it.isNotEmpty()) " · $it" else "" }),
                    x.optString("device").ifEmpty { "Unknown device" } + "\n" + tr("آخر نشاط: ", "Last seen: ") + fmtTime(x.optLong("lastSeen")),
                    if (cur) "ok" else "neutral",
                ) {
                    if (!cur) Btn("⛔ " + tr("إلغاء", "Revoke"), {
                        act { if (askConfirm(tr("إلغاء الجلسة على هذا الجهاز؟", "Revoke this device session?"))) { Admin.call("admin/sessions/" + java.net.URLEncoder.encode(x.optString("id"), "UTF-8"), "DELETE"); loadSessions() } }
                    }, BK.Danger)
                }
            }
        }

        Card2(tr("نسخة احتياطية واسترجاع", "Backup & restore")) {
            Muted(tr("نسخة JSON فيها الإصدارات والاقتراحات ببصمة SHA-256. الاسترجاع بيرجّع الإصدارات بس.", "A JSON copy of releases and suggestions with a SHA-256 checksum. Restore brings back releases only."))
            Buttons {
                Btn("💾 " + tr("نزّل نسخة احتياطية", "Download a backup"), {
                    act { val env = makeBackupEnvelope(); Io.save("zest-admin-backup-${dayStamp()}.json", env.toString(2)) }
                })
                Btn("♻️ " + tr("استرجاع من ملف", "Restore from a file"), {
                    Io.pick(arrayOf("application/json", "text/plain", "*/*")) { uri ->
                        if (uri != null) act {
                            if (Io.size(uri) > 5L * 1024 * 1024) throw IllegalArgumentException(tr("الملف كبير (أكتر من 5MB)", "The file is too big (over 5 MB)"))
                            try { restoreFromText(String(Io.readBytes(uri), Charsets.UTF_8)) }
                            catch (e: IllegalArgumentException) { say(Backup.backupError(e), true) }
                        }
                    }
                })
            }
        }

        Card2(tr("مركز النسخ الاحتياطي المتقدم", "Advanced backup center")) {
            Muted(tr("خزنة محلية على الجهاز ده بس، مش سجل النسخ السحابي على R2. صدّر نسخة للاحتفاظ بيها برا الجهاز.", "A local vault on this device only, not the cloud backup log on R2. Export a copy to keep it off the device."))
            Dropdown(listOf("7", "14", "30").map { it to tr("$it نسخة", "$it copies") }, retention, { retention = it; Store.put("zadm-backup-retention", it); act { vault = Vault.pruneAndLoad(it.toInt()) } }, tr("الاحتفاظ", "Keep"))
            Buttons {
                Btn(tr("إنشاء نسخة محلية + تنزيل", "Create local copy + download"), {
                    act {
                        val env = makeBackupEnvelope()
                        val text = withContext(Dispatchers.IO) { Vault.add(env) }
                        vault = Vault.pruneAndLoad(retention.toInt())
                        vstatus = tr("تم إنشاء نسخة والتحقق من بصمتها. ${env.getJSONObject("payload").getJSONArray("releases").length()} إصدار.", "Backup created and its checksum verified. ${env.getJSONObject("payload").getJSONArray("releases").length()} releases.")
                        Io.save("zest-admin-backup-${dayStamp()}.json", text)
                    }
                })
                Btn(tr("فحص جميع النسخ", "Verify all copies"), {
                    act {
                        vstatus = tr("جاري الفحص…", "Checking…")
                        val all = vault
                        // JSON + SHA-256 of every copy: off the main thread, the screen stays responsive
                        val ok = withContext(Dispatchers.Default) {
                            all.count { v -> runCatching { Backup.verify(v.env ?: throw IllegalArgumentException("x")) }.isSuccess }
                        }
                        val bad = all.size - ok
                        vstatus = tr("نتيجة الفحص: $ok سليمة، $bad غير سليمة من ${all.size}.", "Check result: $ok valid, $bad invalid out of ${all.size}.")
                    }
                }, enabled = !act.busy)
                Btn(tr("تحديث", "Refresh"), { act { vault = Vault.load() } })
            }
            if (vstatus.isNotEmpty()) Muted(vstatus)
            if (vaultLoaded && vault.isEmpty()) Empty(tr("لا توجد نسخ محلية محفوظة بعد.", "No local copies saved yet."))
            vault.forEach { v ->
                StateRow(if (v.createdAt.isNotEmpty()) fmtTime(jsDate(v.createdAt)) else v.id, "${"%.1f".format(v.bytes / 1024.0)} KB") {
                    androidx.compose.foundation.layout.Column {
                        Btn(tr("فحص", "Verify"), {
                            act {
                                try { val i = withContext(Dispatchers.Default) { Backup.verify(v.env ?: throw IllegalArgumentException("x")) }; say(tr("النسخة سليمة: ${i.releases} إصدار، ${i.suggestions} اقتراح.", "The copy is valid: ${i.releases} releases, ${i.suggestions} suggestions.")) }
                                catch (e: Exception) { say(Backup.backupError(e), true) }
                            }
                        })
                        Btn(tr("تنزيل", "Download"), { act { Io.save("zest-admin-backup-${v.createdAt.take(10)}.json", withContext(Dispatchers.IO) { v.file.readText() }) } })
                        Btn(tr("حذف", "Delete"), { act { if (askConfirm(tr("حذف النسخة المحلية؟", "Delete this local copy?"))) { withContext(Dispatchers.IO) { v.file.delete() }; vault = Vault.load() } } }, BK.Danger)
                    }
                }
            }
            if (vault.size > 1) {
                val opts = vault.map { it.id to (if (it.createdAt.isNotEmpty()) fmtTime(jsDate(it.createdAt)) else it.id) }
                Dropdown(opts, left.ifEmpty { opts[0].first }, { left = it }, tr("النسخة الأولى", "First copy"))
                Dropdown(opts, right.ifEmpty { opts[1].first }, { right = it }, tr("النسخة الثانية", "Second copy"))
                Btn(tr("قارن النسختين", "Compare"), {
                    val a = vault.firstOrNull { it.id == left.ifEmpty { opts[0].first } }
                    val b = vault.firstOrNull { it.id == right.ifEmpty { opts[1].first } }
                    if (a == null || b == null || a.id == b.id || a.env == null || b.env == null) say(tr("اختار نسختين مختلفتين", "Pick two different copies"), true)
                    else try {
                        Backup.verify(a.env); Backup.verify(b.env)
                        val d = Backup.compare(a.env, b.env)
                        cmp = tr("من: ${a.createdAt}\nإلى: ${b.createdAt}\nإضافات: ${d.added}\nحذف: ${d.removed}\nتعديلات: ${d.changed}\nبلا تغيير: ${d.unchanged}\nالإجمالي: ${d.leftCount} ← ${d.rightCount}",
                            "From: ${a.createdAt}\nTo: ${b.createdAt}\nAdded: ${d.added}\nRemoved: ${d.removed}\nChanged: ${d.changed}\nUnchanged: ${d.unchanged}\nTotal: ${d.leftCount} → ${d.rightCount}")
                    } catch (e: Exception) { say(Backup.backupError(e), true) }
                })
                if (cmp.isNotEmpty()) Mono(cmp, Modifier.fillMaxWidth())
            }
        }
    }
}
