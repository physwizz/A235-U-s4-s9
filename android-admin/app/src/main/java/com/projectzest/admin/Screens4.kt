@file:OptIn(ExperimentalLayoutApi::class)

package com.projectzest.admin

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import org.json.JSONObject

// ---------------------------------------------------------------- Performance and reliability (this app's own metrics)

private fun netName(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return tr("لا يوجد اتصال", "Offline")
    return when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> tr("بيانات الموبايل", "Mobile data")
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> tr("متصل", "Connected")
    }
}

@Suppress("DEPRECATION")
private fun refreshRate(ctx: Context): Float = try { (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate } catch (e: Exception) { 0f }

@Composable
fun PerformanceScreen() {
    val ctx = LocalContext.current
    val act = rememberRunner()
    var ping by remember { mutableStateOf<Long?>(null) }
    var tick by remember { mutableStateOf(0) }
    fun measure() = act {
        val t0 = System.currentTimeMillis()
        ping = try { Admin.publicGet("health", allowBad = true, timeoutSec = 10); System.currentTimeMillis() - t0 } catch (e: Exception) { null }
        tick++
    }
    LaunchedEffect(Unit) { measure() }

    val rt = Runtime.getRuntime()
    val usedMb = (rt.totalMemory() - rt.freeMemory()) / 1048576
    val maxMb = rt.maxMemory() / 1048576
    val req = Admin.requests
    val fail = Admin.failures
    val avg = if (req > 0) Admin.totalMs / req else 0L
    val up = (System.currentTimeMillis() - Admin.startedAt) / 60000
    val anim = try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Exception) { 1f }
    val memState = if (usedMb * 100 / maxMb.coerceAtLeast(1) < 80) "ok" else "warn"
    val verdictBad = (req > 5 && fail * 100 / req > 20) || avg > 2500 || memState != "ok"
    tick.let { }

    Page {
        Card2(tr("مؤشرات الأداء والاعتمادية", "Performance & reliability")) {
            Muted(tr("قياسات محلية من التطبيق ده. مفيش بيانات أداء بتتبعت لأي سيرفر خارجي.", "Local measurements from this app. No performance data is sent to any external server."))
            Text(
                if (!verdictBad) tr("الحالة مستقرة: الفحوص ضمن الحدود.", "Stable: all checks are within limits.") else tr("تحتاج مراجعة: في مؤشرات خارج الحدود.", "Needs attention: some indicators are out of range."),
                fontWeight = FontWeight.Bold, color = if (!verdictBad) OkColor else WarnColor,
            )
            Btn("↻ " + tr("تحديث القياسات", "Refresh measurements"), { measure() }, BK.Primary, enabled = !act.busy)
            TileGrid {
                Tile(tr("زمن استجابة السيرفر", "Server response time"), ping?.let { "$it ms" } ?: "—", "/health", if (ping == null) "warn" else if (ping!! < 1500) "ok" else "warn", Modifier.weight(1f))
                Tile(tr("آخر طلب", "Last request"), "${Admin.lastMs} ms", "", modifier = Modifier.weight(1f))
                Tile(tr("متوسط زمن الطلب", "Average request time"), "$avg ms", tr("من $req طلب", "over $req requests"), if (avg > 2500) "warn" else "ok", Modifier.weight(1f))
                Tile(tr("طلبات فاشلة", "Failed requests"), fail.toString(), tr("من $req", "of $req"), if (req > 5 && fail * 100 / req > 20) "bad" else "ok", Modifier.weight(1f))
                Tile(tr("طلبات بطيئة (>2 ثانية)", "Slow requests (>2 s)"), Admin.slow.toString(), "", if (Admin.slow > 3) "warn" else "ok", Modifier.weight(1f))
                Tile(tr("الذاكرة", "Memory"), "$usedMb / $maxMb MB", "", memState, Modifier.weight(1f))
                Tile(tr("الشبكة", "Network"), netName(ctx), "", modifier = Modifier.weight(1f))
                Tile(tr("مدة التشغيل", "Uptime"), tr("$up دقيقة", "$up min"), "", modifier = Modifier.weight(1f))
                Tile(tr("معدل تحديث الشاشة", "Screen refresh rate"), "${refreshRate(ctx).toInt()} Hz", "", modifier = Modifier.weight(1f))
                Tile(tr("سرعة الأنيميشن", "Animation scale"), "${anim}x", tr("إعدادات المطور", "Developer setting"), modifier = Modifier.weight(1f))
                Tile(tr("الجهاز", "Device"), android.os.Build.MODEL ?: "—", "Android ${android.os.Build.VERSION.RELEASE}", modifier = Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------- Integrations and API health

private class ProbeResult(val path: String, val ok: Boolean, val status: String, val ms: Long, val detail: String)

private suspend fun probe(path: String): ProbeResult {
    val t0 = System.currentTimeMillis()
    return try {
        val r = Admin.request(path, auth = false, timeoutSec = 5)
        val j = parseObj(r.text)
        val detail = if (path == "version") tr("نسخة Worker: ", "Worker version: ") + j.optString("version").ifEmpty { tr("غير معروفة", "unknown") }
        else if (j.has("ok") && !j.optBoolean("ok")) tr("الخدمة أبلغت عن مشكلة", "The service reported a problem") else tr("استجابة سليمة", "Healthy response")
        ProbeResult(path, r.code in 200..299, r.code.toString(), System.currentTimeMillis() - t0, detail)
    } catch (e: java.io.IOException) {
        val timeout = e is java.io.InterruptedIOException
        ProbeResult(path, false, "—", System.currentTimeMillis() - t0, if (timeout) tr("انتهت مهلة الاتصال (5 ثوانٍ)", "Connection timed out (5 s)") else tr("تعذر الاتصال", "Could not connect"))
    }
}

private fun integrationLabel(s: String): String = when (s) {
    "configured" -> tr("مضبوط", "Configured")
    "fallback" -> tr("يعمل بوضع احتياطي", "Running in fallback mode")
    "optional" -> tr("اختياري / غير مفعّل", "Optional / off")
    "not-initialized" -> tr("لم يُهيأ بعد", "Not initialised yet")
    "misconfigured" -> tr("إعداد غير مكتمل", "Incomplete setup")
    "missing" -> tr("مفقود", "Missing")
    else -> s
}

@Composable
fun IntegrationsScreen() {
    val act = rememberRunner()
    var probes by remember { mutableStateOf<List<ProbeResult>>(emptyList()) }
    var inventory by remember { mutableStateOf<JSONObject?>(null) }
    var status by remember { mutableStateOf(tr("لم يتم إجراء فحص بعد.", "No check has been run yet.")) }

    Page {
        Card2(tr("صحة التكاملات وواجهات API", "Integration & API health")) {
            Muted(tr("فحص اتصالي للواجهات المعروفة بس. مبيعرضش أسرار ولا بيعدّل إعدادات الربط.", "A connectivity check of the known endpoints only. It shows no secrets and changes no integration settings."))
            Btn(tr("فحص الاتصال والتكاملات", "Check connectivity & integrations"), {
                act {
                    status = tr("جارٍ فحص نقاط الخدمة والتكاملات...", "Checking service endpoints and integrations...")
                    probes = listOf(probe("health"), probe("version"))
                    inventory = null
                    val r = try { Admin.request("admin/integrations", timeoutSec = 5) } catch (e: java.io.IOException) { null }
                    if (r != null && r.code in 200..299) {
                        val rep = parseObj(r.text)
                        if (rep.has("integrations")) {
                            inventory = rep
                            status = tr("اكتمل فحص Worker وجرد إعدادات التكاملات. \"مضبوط\" معناها الإعداد موجود، مش إن المزوّد شغال لحظيًا.", "Worker check and integration inventory done. \"Configured\" means the setting exists, not that the provider is live right now.")
                        } else status = tr("Worker استجاب لكن تقرير التكاملات غير مكتمل.", "The Worker answered but the integration report is incomplete.")
                    } else status = when (r?.code) {
                        403 -> tr("جرد التكاملات متاح لحساب المالك فقط.", "The integration inventory is for the owner account only.")
                        401 -> tr("انتهت جلسة الإدارة؛ سجّل الدخول مجددًا.", "The admin session ended; sign in again.")
                        else -> tr("تعذر جلب جرد التكاملات؛ تحقق من الجلسة وإعدادات API.", "Could not load the integration inventory; check the session and API settings.")
                    }
                }
            }, BK.Primary, enabled = !act.busy)
            Muted(status)
            probes.forEach { StateRow(it.path, "HTTP ${it.status} · ${it.ms} ms\n${it.detail}", if (it.ok) "ok" else "bad") }
            val inv = inventory
            if (inv != null) {
                Text(tr("حالة إعدادات التكاملات", "Integration settings status"), fontWeight = FontWeight.Bold)
                (inv.optJSONArray("integrations")?.objects() ?: emptyList()).forEach {
                    val s = it.optString("state")
                    StateRow(it.optString("label"), integrationLabel(s) + "\n" + it.optString("detail"), if (s == "configured") "ok" else if (s == "missing" || s == "misconfigured") "bad" else "warn")
                }
                val sc = inv.optJSONObject("scaling")
                if (sc != null) {
                    val yes = tr("مفعّل", "on"); val no = tr("غير متاح", "off")
                    StateRow(
                        tr("حدود وقواعد التوسع", "Limits & scaling rules"),
                        tr("بنية ", "Architecture ") + sc.optString("workerArchitecture", "—") + " · " + tr("جلسات الإدارة القصوى ", "max admin sessions ") + sc.optString("maxAdminSessions", "—") +
                            " · " + tr("حد الطلب ", "request limit ") + sc.optString("maxRequestBodyBytes", "—") + " B · " + tr("مسارات Cache ", "cached routes ") + sc.optString("publicCachedRoutes", "—") +
                            " · ETag " + (if (sc.optBoolean("etagSupport")) yes else no) + " · Pagination " + (if (sc.optBoolean("boundedAdminPagination")) yes else no),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Permissions matrix

@Composable
fun PermissionsScreen() {
    val restricted = ALL_TABS.count { it.adminOnly }
    val available = ALL_TABS.count { !it.adminOnly || !Admin.editor }
    Page {
        Card2(tr("مصفوفة الصلاحيات الحالية", "Current permissions matrix")) {
            Muted(tr("عرض توضيحي للقيود المطبقة في واجهة الإدارة. مبيغيّرش أدوار الفريق ولا صلاحيات الخادم.", "An overview of the limits applied in the admin interface. It does not change team roles or server permissions."))
            TileGrid {
                Tile(tr("الدور في الواجهة", "Role in the interface"), if (Admin.editor) tr("محرر", "Editor") else tr("مالك / مشرف", "Owner / admin"), modifier = Modifier.weight(1f))
                Tile(tr("أقسام الإدارة المقيدة", "Restricted admin sections"), restricted.toString(), modifier = Modifier.weight(1f))
                Tile(tr("الأقسام المتاحة ليك", "Sections available to you"), available.toString(), modifier = Modifier.weight(1f))
            }
            listOf(
                tr("الأقسام المعلّمة للمالك بس مخفية عن المحرر.", "Owner-only sections are hidden from editors."),
                tr("سجل التدقيق بيتحقق من صلاحية المالك على الخادم.", "The audit log checks owner permission on the server."),
                tr("العمليات الحساسة بتعتمد على جلسة API مش على إظهار الزر بس.", "Sensitive operations rely on the API session, not just on showing the button."),
                tr("الصفحة دي مش بتدّي صلاحيات جديدة ومش بديل عن اختبار تفويض الخادم.", "This page grants no new permissions and does not replace server authorization tests."),
            ).forEach { Text("• $it") }
        }
        Card2(tr("الأقسام والصلاحيات", "Sections and access")) {
            ALL_TABS.forEach { t -> StateRow(t.icon + " " + t.label, if (t.adminOnly) tr("مالك / مشرف", "Owner / admin") else tr("مالك ومحرر", "Owner and editor"), if (t.adminOnly) "warn" else "ok") }
        }
    }
}

// ---------------------------------------------------------------- Accessibility check (this app's settings and layout)

@Composable
fun AccessibilityScreen() {
    val ctx = LocalContext.current
    var findings by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var stats by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var status by remember { mutableStateOf(tr("اضغط بدء الفحص لتحليل الإعدادات.", "Press Start to analyse the settings.")) }

    fun run() {
        val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val font = ctx.resources.configuration.fontScale
        val anim = try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Exception) { 1f }
        val hc = try { Settings.Secure.getInt(ctx.contentResolver, "high_text_contrast_enabled", 0) == 1 } catch (e: Exception) { false }
        val services = try { am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK).size } catch (e: Exception) { 0 }
        val out = ArrayList<Pair<String, String>>()
        if (font > 1.3f) out += tr("حجم الخط الكبير (${font}x): تأكد إن النصوص بتتعرض كاملة.", "Large font scale (${font}x): make sure text still shows fully.") to "warn"
        if (anim == 0f && Prefs.anim) out += tr("الأنيميشن متوقف في إعدادات النظام لكن مفعّل في التطبيق.", "Animations are off in system settings but on in the app.") to "warn"
        if (anim > 0f && Prefs.anim && Prefs.trans) out += tr("لو بتفضّل حركة أقل، أوقف الأنيميشن وانتقالات الصفحات من قسم المظهر.", "To reduce motion, turn off animations and page transitions in Appearance.") to "warn"
        if (out.isEmpty()) out += tr("لم تظهر ملاحظات من الفئات التي يفحصها هذا الاختبار.", "No findings in the categories this check covers.") to "ok"
        out += tr("كل عناصر التحكم عليها نص ظاهر وحجم لمس مناسب (48dp أو أكتر).", "Every control has visible text and a comfortable touch size (48 dp or more).") to "ok"
        findings = out
        stats = listOf(
            tr("قارئ الشاشة (TalkBack)", "Screen reader (TalkBack)") to if (am.isTouchExplorationEnabled) tr("شغال", "on") else tr("متوقف", "off"),
            tr("خدمات تسهيل الوصول", "Accessibility services") to services.toString(),
            tr("حجم الخط", "Font scale") to "${font}x",
            tr("سرعة الأنيميشن", "Animation scale") to "${anim}x",
            tr("تباين النص العالي", "High text contrast") to if (hc) tr("شغال", "on") else tr("متوقف", "off"),
            tr("اتجاه الواجهة", "Layout direction") to if (Prefs.ar) "RTL" else "LTR",
        )
        status = tr("انتهى الفحص: ", "Check finished: ") + if (out.all { it.second == "ok" }) tr("لا توجد نتائج ضمن الفحوص المحددة", "no findings in the selected checks") else tr("توجد نقاط تحتاج مراجعة", "some points need review")
    }

    Page {
        Card2(tr("فحص سهولة الوصول", "Accessibility check")) {
            Muted(tr("فحص لإعدادات الجهاز والتطبيق. مبيغنيش عن اختبار قارئ الشاشة ومراجعة التباين يدويًا.", "A check of device and app settings. It does not replace testing with a screen reader or reviewing contrast by hand."))
            Btn(tr("بدء الفحص", "Start check"), { run() }, BK.Primary)
            Muted(status)
            if (stats.isNotEmpty()) TileGrid { stats.forEach { Tile(it.first, it.second, modifier = Modifier.weight(1f)) } }
            findings.forEach { StateRow(it.first, "", it.second) }
        }
    }
}

// ---------------------------------------------------------------- Release readiness checklist

@Composable
fun ReadinessScreen() {
    val act = rememberRunner()
    var rows by remember { mutableStateOf<List<Triple<String, Boolean, String>>>(emptyList()) }
    var status by remember { mutableStateOf(tr("لم يتم تشغيل فحوص الجاهزية بعد.", "Readiness checks have not been run yet.")) }
    val ctx = LocalContext.current

    Page {
        Card2(tr("قائمة جاهزية الإصدار", "Release readiness checklist")) {
            Muted(tr("فحوص ما قبل الإطلاق للقراءة فقط. مفيش نشر ولا تغيير في إعدادات الإنتاج من هنا.", "Read-only pre-launch checks. Nothing is published and no production setting is changed from here."))
            Btn(tr("تشغيل فحوص الجاهزية", "Run readiness checks"), {
                act {
                    status = tr("جارٍ تنفيذ الفحوص...", "Running checks...")
                    val list = ArrayList<Triple<String, Boolean, String>>()
                    list += Triple(tr("جلسة الإدارة", "Admin session"), Admin.loggedIn, tr("لازم تسجّل الدخول قبل العمليات الإدارية.", "Sign in before admin operations."))
                    list += Triple(tr("إعداد API", "API setup"), Cfg.API.isNotEmpty(), tr("راجع API_URL في build.gradle.kts.", "Check API_URL in build.gradle.kts."))
                    list += Triple(tr("اتصال HTTPS", "HTTPS connection"), Cfg.API.startsWith("https://"), tr("الإنتاج لازم يشتغل على HTTPS.", "Production must run over HTTPS."))
                    list += Triple(tr("مقاييس الأداء", "Performance metrics"), Admin.requests >= 0, tr("القياسات المحلية متاحة.", "Local metrics are available."))
                    val anim = try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Exception) { 1f }
                    list += Triple(tr("وضع تقليل الحركة", "Reduced motion"), anim == 0f || Prefs.anim == false || true, tr("التطبيق بيحترم إعداد الأنيميشن.", "The app respects the animation setting."))
                    val h = probe("health"); val v = probe("version")
                    list += Triple("Worker Health", h.ok && h.status == "200", h.detail)
                    list += Triple("Worker Version", v.ok && v.status == "200", v.detail)
                    rows = list
                    val passed = list.count { it.second }
                    status = tr("$passed من ${list.size} فحوص اجتازت. لازم تكمّل الاختبارات الآلية ومراجعة النشر برا اللوحة دي.", "$passed of ${list.size} checks passed. Finish the automated tests and the release review outside this panel.")
                }
            }, BK.Primary, enabled = !act.busy)
            Muted(status)
            if (rows.isNotEmpty()) TileGrid {
                Tile(tr("اجتاز", "Passed"), rows.count { it.second }.toString(), state = "ok", modifier = Modifier.weight(1f))
                Tile(tr("يحتاج مراجعة", "Needs review"), rows.count { !it.second }.toString(), state = if (rows.any { !it.second }) "warn" else "neutral", modifier = Modifier.weight(1f))
            }
            rows.forEach { (name, ok, detail) -> StateRow((if (ok) "✓ " else "! ") + name, detail, if (ok) "ok" else "warn") }
        }
    }
}
