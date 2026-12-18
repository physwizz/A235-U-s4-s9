@file:OptIn(ExperimentalLayoutApi::class)

package com.projectzest.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// ---------------------------------------------------------------- Security center

@Composable
fun SecurityScreen() {
    val act = rememberRunner()
    var sessions by remember { mutableStateOf<List<JSONObject>?>(null) }
    var last by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<AuditEntry>?>(null) }
    var auditErr by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("all") }
    var country by remember { mutableStateOf("all") }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }

    fun load() = act {
        sessions = try { Admin.arr("admin/sessions").objects() } catch (e: ApiError) { if (e.code == "cancelled") throw e; null }
        last = try {
            val v = Admin.obj("admin/last-login")
            val parts = ArrayList<String>()
            v.optJSONObject("ok")?.let { parts += tr("ناجح: ", "Success: ") + fmtTime(it.optLong("t")) + (it.optString("cc").let { c -> if (c.isNotEmpty()) " · $c" else "" }) }
            v.optJSONObject("fail")?.let { parts += tr("فاشل: ", "Failed: ") + fmtTime(it.optLong("t")) + (it.optString("cc").let { c -> if (c.isNotEmpty()) " · $c" else "" }) }
            if (parts.isEmpty()) tr("لا توجد محاولات مسجلة.", "No sign-in attempts recorded.") else parts.joinToString("\n")
        } catch (e: Exception) { tr("تعذر تحميل سجل الدخول.", "Could not load sign-in activity.") }
        try { entries = parseAudit(Admin.arr("admin/audit")); auditErr = "" } catch (e: ApiError) {
            if (e.code == "cancelled") throw e
            entries = null; auditErr = if (e.status == 401 || e.status == 403) tr("سجل النشاط متاح لحساب المالك فقط.", "The activity log is for the owner account only.") else errText(e)
        } catch (e: Exception) { entries = null; auditErr = errText(e) }
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val all = entries ?: emptyList()
    val countries = all.map { it.cc.uppercase().ifEmpty { "??" } }.toSet().sorted()
    val rows = filterAudit(all, query, method, country, from, to)
    val sum = summarizeAudit(rows)

    Page {
        Card2(tr("الجلسات النشطة", "Active sessions")) {
            Muted(tr("البيانات دي مش بتعرض كلمات مرور ولا رموز جلسات ولا عناوين IP.", "This data excludes passwords, session tokens and IP addresses."))
            Btn("↻ " + tr("تحديث مركز الأمان", "Refresh Security Center"), { load() }, enabled = !act.busy)
            val s = sessions
            if (s == null) Empty(tr("تعذر تحميل الجلسات. تحقق من صلاحية المالك.", "Could not load sessions. Check owner permissions."))
            else if (s.isEmpty()) Empty(tr("لا توجد جلسات نشطة.", "No active sessions."))
            s?.forEach { x ->
                val cur = x.optBoolean("current")
                StateRow(
                    (if (cur) tr("هذا الجهاز", "This device") else tr("جهاز آخر", "Other device")) + x.optString("country").let { if (it.isNotEmpty()) " · $it" else "" },
                    x.optString("device").ifEmpty { tr("جهاز غير معروف", "Unknown device") } + "\n" + tr("آخر نشاط: ", "Last active: ") + fmtTime(x.optLong("lastSeen")),
                    if (cur) "ok" else "neutral",
                ) {
                    if (!cur) Btn(tr("إلغاء", "Revoke"), {
                        act { if (askConfirm(tr("إلغاء الجلسة على هذا الجهاز؟", "Revoke this device session?"))) { Admin.call("admin/sessions/" + java.net.URLEncoder.encode(x.optString("id"), "UTF-8"), "DELETE"); load() } }
                    }, BK.Danger)
                }
            }
        }
        Card2(tr("آخر محاولات الدخول", "Recent sign-in activity")) { Text(last.ifEmpty { tr("جارٍ التحميل…", "Loading…") }) }

        Card2(tr("سجل تغييرات الإدارة (آخر 10)", "Admin change audit (latest 10)")) {
            if (entries == null) Empty(auditErr.ifEmpty { tr("تعذر تحميل سجل التغييرات.", "Could not load the audit log.") })
            else if (all.isEmpty()) Empty(tr("لا توجد تغييرات إدارية مسجلة بعد.", "No admin changes recorded yet."))
            all.take(10).forEach { StateRow(it.m + " " + it.p, fmtTime(it.t) + " · " + it.cc.ifEmpty { "??" } + " · HTTP " + it.s) }
        }

        Card2(tr("مركز الأمان وسجل نشاط الإدارة", "Security center & admin audit")) {
            Muted(tr("آخر 200 تغيير ناجح. القراءة للمالك بس، ومفيهاش كلمات مرور أو محتوى طلبات أو IP.", "The last 200 successful changes. Owner only; no passwords, request bodies or IPs."))
            TileGrid {
                Tile(tr("الإجمالي", "Total"), sum.total.toString(), modifier = Modifier.weight(1f))
                Tile(tr("عمليات إنشاء", "Creates"), sum.creates.toString(), modifier = Modifier.weight(1f))
                Tile(tr("تحديثات", "Updates"), sum.updates.toString(), modifier = Modifier.weight(1f))
                Tile(tr("حذف", "Deletes"), sum.deletes.toString(), modifier = Modifier.weight(1f))
                Tile(tr("دول", "Countries"), sum.countries.toString(), modifier = Modifier.weight(1f))
            }
            Field(tr("ابحث في المسار أو الدولة أو العملية", "Search path, country or method"), query, { query = it })
            Dropdown(
                listOf("all" to tr("كل العمليات", "All methods"), "POST" to tr("إنشاء / تنفيذ", "Create / run"), "PUT" to tr("تحديث", "Update"), "PATCH" to tr("تعديل جزئي", "Patch"), "DELETE" to tr("حذف", "Delete")),
                method, { method = it },
            )
            Dropdown(listOf("all" to tr("كل الدول", "All countries")) + countries.map { it to it }, country, { country = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(tr("من (YYYY-MM-DD)", "From (YYYY-MM-DD)"), from, { from = it }, Modifier.weight(1f), ltr = true, maxLen = 10)
                Field(tr("إلى (YYYY-MM-DD)", "To (YYYY-MM-DD)"), to, { to = it }, Modifier.weight(1f), ltr = true, maxLen = 10)
            }
            Muted(tr("عرض ${rows.size} من ${all.size} سجل.", "Showing ${rows.size} of ${all.size} records."))
            Btn("⬇ " + tr("تصدير CSV", "Export CSV"), { Io.save("project-zest-admin-audit-${dayStamp()}.csv", "\uFEFF" + auditCsv(rows)) })
            if (rows.isEmpty() && all.isNotEmpty()) Empty(tr("لا توجد نتائج مطابقة للفلاتر.", "No results match the filters."))
            rows.take(100).forEach { StateRow(it.m.ifEmpty { "—" } + "  " + it.p, fmtTime(it.t) + "\nHTTP ${it.s.ifEmpty { "—" }} · ${it.cc.ifEmpty { "??" }}") }
            if (rows.size > 100) Muted(tr("بيعرض أول 100 نتيجة. صدّر CSV للكل.", "Showing the first 100. Export CSV for all."))
        }
    }
}

// ---------------------------------------------------------------- System intelligence

private fun ageLabel(min: Double?): String = when {
    min == null -> tr("لم تُسجل بعد", "Not recorded yet")
    min < 60 -> tr("منذ ${min.toLong()} دقيقة", "${min.toLong()} minutes ago")
    else -> tr("منذ ${Math.round(min / 60)} ساعة", "${Math.round(min / 60)} hours ago")
}

@Composable
fun SystemScreen() {
    val act = rememberRunner()
    var health by remember { mutableStateOf<JSONObject?>(null) }
    var healthErr by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableStateOf<JSONObject?>(null) }
    var versionErr by remember { mutableStateOf<String?>(null) }
    var audit by remember { mutableStateOf<List<AuditEntry>?>(null) }
    var status by remember { mutableStateOf(tr("جارٍ انتظار البيانات…", "Waiting for data…")) }

    fun load() = act {
        status = tr("جارٍ تحديث المؤشرات…", "Refreshing indicators…")
        try { health = Admin.publicGet("health", allowBad = true, timeoutSec = 12); healthErr = null } catch (e: Exception) { health = null; healthErr = e.message ?: "error" }
        try { version = Admin.publicGet("version", timeoutSec = 12); versionErr = null } catch (e: Exception) { version = null; versionErr = e.message ?: "error" }
        audit = try { parseAudit(Admin.arr("admin/audit")).take(8) } catch (e: ApiError) { if (e.code == "cancelled") throw e; null } catch (e: Exception) { null }
        status = tr("تم تحديث المؤشرات: ", "Indicators updated: ") + fmtTime(System.currentTimeMillis())
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val h = health
    val cron = h?.let { if (it.has("cron_age_min") && !it.isNull("cron_age_min")) it.optDouble("cron_age_min") else null }
    val backup = h?.optJSONObject("backup")
    Page {
        Card2(tr("مركز ذكاء النظام", "System Intelligence Center")) {
            Muted(status)
            Btn("↻ " + tr("تحديث المؤشرات", "Refresh indicators"), { load() }, enabled = !act.busy)
            TileGrid {
                if (h != null) {
                    val ok = h.optBoolean("ok")
                    Tile(tr("الحالة العامة", "Overall status"), if (ok) tr("سليم", "Healthy") else tr("يحتاج مراجعة", "Needs attention"), tr("فحص نقطة الصحة العامة", "Public health endpoint"), if (ok) "ok" else "bad", Modifier.weight(1f))
                    val kv = h.optBoolean("kv")
                    Tile("KV", if (kv) tr("متصل", "Available") else tr("غير متاح", "Unavailable"), tr("فحص اتصال التخزين", "Storage connectivity"), if (kv) "ok" else "bad", Modifier.weight(1f))
                    Tile(tr("المهمة الدورية", "Scheduled job"), ageLabel(cron), tr("آخر تشغيل مسجل", "Last recorded run"), if (cron != null && cron <= 180) "ok" else "warn", Modifier.weight(1f))
                    Tile(
                        tr("النسخ الاحتياطي", "Backup"),
                        if (backup != null) (if (backup.optBoolean("ok")) tr("آخر نسخة ناجحة", "Last run successful") else tr("آخر نسخة فاشلة", "Last run failed")) else tr("لا توجد بيانات", "No data"),
                        if (backup != null) tr("العمر: ${backup.optInt("age_h")} ساعة", "Age: ${backup.optInt("age_h")} hours") else tr("لم يُسجل تشغيل نسخة احتياطية", "No backup run recorded"),
                        if (backup != null) (if (backup.optBoolean("ok")) "ok" else "bad") else "warn", Modifier.weight(1f),
                    )
                } else Tile(tr("الحالة العامة", "Overall status"), tr("غير متاح", "Unavailable"), healthErr ?: "", "bad", Modifier.weight(1f))
                val v = version
                if (v != null) Tile(tr("إصدار الخادم", "Worker version"), v.optString("version").ifEmpty { tr("غير معروف", "Unknown") }, v.optString("worker").ifEmpty { "Worker" }, modifier = Modifier.weight(1f))
                else Tile(tr("إصدار الخادم", "Worker version"), tr("غير متاح", "Unavailable"), versionErr ?: "", "warn", Modifier.weight(1f))
            }
        }
        Card2(tr("ملخص الحالة والتنبيهات", "Health summary & alerts")) {
            val items = ArrayList<Triple<String, String, String>>()
            if (h == null) items += Triple(tr("تعذر الوصول إلى نقطة /health.", "Could not reach the /health endpoint."), "", "bad")
            else {
                if (!h.optBoolean("ok")) items += Triple(tr("فحص الصحة العام لم ينجح. راجع KV وحالة المهمة الدورية.", "Public health check failed. Review KV and scheduled-job status."), "", "bad")
                if (cron == null) items += Triple(tr("لا يوجد وقت تشغيل دوري مسجل حتى الآن.", "No scheduled-job run has been recorded yet."), "", "warn")
                else if (cron > 180) items += Triple(tr("المهمة الدورية أقدم من الحد المتوقع (3 ساعات).", "The scheduled job is older than the expected 3-hour window."), "", "bad")
                if (backup != null && !backup.optBoolean("ok")) items += Triple(tr("آخر عملية نسخ احتياطي مسجلة فشلت.", "The last recorded backup operation failed."), "", "bad")
                if (backup == null) items += Triple(tr("لا تتوفر بيانات نسخ احتياطي؛ تحقق من إعدادات R2 وBACKUP.", "No backup telemetry is available; check R2 and BACKUP configuration."), "", "warn")
                if (items.isEmpty()) items += Triple(tr("لا توجد مؤشرات تحذير في آخر فحص.", "No warning indicators in the latest check."), "", "ok")
            }
            items.forEach { StateRow(it.first, it.second, it.third) }
        }
        Card2(tr("آخر تغييرات الإدارة", "Recent admin activity")) {
            val a = audit
            if (a == null) Empty(tr("تعذر تحميل سجل الإدارة؛ قد لا تتوفر صلاحية المالك.", "Could not load admin audit; owner permission may be required."))
            else if (a.isEmpty()) Empty(tr("لا توجد تغييرات إدارية مسجلة.", "No admin changes recorded."))
            a?.forEach { StateRow("${it.m} ${it.p}".trim(), fmtTime(it.t) + " · " + it.cc.ifEmpty { "—" } + " · HTTP " + it.s.ifEmpty { "—" }) }
        }
    }
}

// ---------------------------------------------------------------- Alerts

@Composable
fun NotificationsScreen() {
    val act = rememberRunner()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { if (Admin.loggedIn && Mon.checkedAt == 0L) act { Mon.refresh(ctx) } }
    Page {
        Card2(tr("مركز التنبيهات", "Notification Center")) {
            Muted(if (Mon.checkedAt > 0) tr("آخر فحص: ", "Last checked: ") + fmtTime(Mon.checkedAt) else tr("جارٍ فحص النظام…", "Checking system…"))
            ToggleRow(tr("تحديث تلقائي كل 5 دقائق والتطبيق مفتوح", "Auto-refresh every 5 minutes while the app is open"), Mon.auto, { Mon.setAuto(it) })
            ToggleRow(tr("إشعارات على الجهاز لما يظهر تنبيه جديد", "Device notifications when a new alert appears"), Mon.device, {
                if (it) {
                    if (Notify.granted(ctx)) Mon.setDevice(true) else { Notify.requestPermission?.invoke(); Mon.setDevice(true) }
                } else Mon.setDevice(false)
            })
            Buttons {
                Btn("↻ " + tr("تحديث الآن", "Refresh now"), { act { Mon.refresh(ctx) } }, enabled = !act.busy)
                Btn("⬇ " + tr("تصدير تقرير CSV", "Export CSV report"), { Io.save("project-zest-admin-alerts-${dayStamp()}.csv", "\uFEFF" + Mon.csv()) })
            }
            Mon.alerts.forEach { StateRow(it.title, it.detail, it.state) }
        }
        Card2(tr("ملخص نشاط الإدارة", "Admin activity digest")) {
            if (Mon.digestErr.isNotEmpty()) StateRow(tr("تعذر تحميل سجل الإدارة", "Could not load admin audit"), Mon.digestErr, "warn")
            else if (Mon.digest.isEmpty() && Mon.checkedAt > 0) Empty(tr("لا توجد أحداث إدارية مسجلة", "No admin events recorded"))
            Mon.digest.forEach { StateRow("${it.m} ${it.p}".trim(), fmtTime(it.t) + " · " + it.cc.ifEmpty { "—" } + " · HTTP " + it.s.ifEmpty { "—" }) }
        }
    }
}

// ---------------------------------------------------------------- Smart operations

@Composable
fun AutomationScreen() {
    val act = rememberRunner()
    LaunchedEffect(Unit) { Auto.load() }
    val s = summarizeRun(Auto.latest)
    Page {
        Card2(tr("التشغيل الذكي وأتمتة العمليات", "Smart operations & automation")) {
            Muted(tr("قواعد مراقبة قابلة للتخصيص وتوصيات وسجل فحوصات على الجهاز ده. المركز مبيغيّرش حاجة على السيرفر لوحده.", "Customisable monitoring rules, recommendations and a scan history kept on this device. It never changes anything on the server by itself."))
            ToggleRow(tr("فحص تلقائي كل 15 دقيقة والتطبيق مفتوح", "Auto scan every 15 minutes while the app is open"), Auto.auto, { Auto.setAuto(it) })
            RULE_KEYS.forEach { k -> CheckRow(ruleLabel(k), Auto.rules[k] != false) { Auto.setRule(k, it) } }
            Buttons {
                Btn("▶ " + tr("تشغيل الفحص الآن", "Run scan now"), { act { Auto.execute() } }, BK.Primary, enabled = !act.busy)
                Btn("⬇ " + tr("تقرير آخر 7 أيام JSON", "Last 7 days report JSON"), { Io.save("project-zest-operations-${dayStamp()}.json", Auto.report()) })
            }
            if (Auto.status.isNotEmpty()) Muted(Auto.status)
            if (Auto.latest.isNotEmpty()) TileGrid {
                Tile(tr("إجمالي النتائج", "Findings"), s.total.toString(), modifier = Modifier.weight(1f))
                Tile(tr("حرجة", "Critical"), s.critical.toString(), state = if (s.critical > 0) "bad" else "neutral", modifier = Modifier.weight(1f))
                Tile(tr("تحذيرات", "Warnings"), s.warning.toString(), state = if (s.warning > 0) "warn" else "neutral", modifier = Modifier.weight(1f))
                Tile(tr("سليمة", "Healthy"), s.ok.toString(), state = if (s.ok > 0) "ok" else "neutral", modifier = Modifier.weight(1f))
            }
            Auto.latest.forEach { StateRow(it.title, it.detail + "\n" + tr("الإجراء المقترح: ", "Suggested action: ") + it.action, it.severity) }
        }
        Card2(tr("سجل الفحوصات على الجهاز ده", "Scan history on this device")) {
            if (Auto.runs.isEmpty()) Empty(tr("لا توجد فحوصات محفوظة حتى الآن.", "No saved scans yet."))
            Auto.runs.take(10).forEach { r ->
                val f = r.optJSONArray("findings")?.objects()?.map { Finding.from(it) } ?: emptyList()
                val x = summarizeRun(f)
                StateRow(fmtTime(r.optLong("at")), tr("إجمالي ${x.total} · حرجة ${x.critical} · تحذيرات ${x.warning} · سليمة ${x.ok}", "Total ${x.total} · critical ${x.critical} · warnings ${x.warning} · healthy ${x.ok}"))
            }
        }
    }
}

// ---------------------------------------------------------------- Analytics & reports

class Traffic(val months: List<String>, val counts: JSONObject, val totals: List<Pair<String, Int>>)

private fun monthLabel(m: String): String = try {
    val d = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(m)
    SimpleDateFormat("MMM yy", appLocale()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(d!!)
} catch (e: Exception) { m }

@Composable
fun AnalyticsScreen() {
    val act = rememberRunner()
    var period by remember { mutableStateOf("6") }
    var traffic by remember { mutableStateOf<Traffic?>(null) }
    var status by remember { mutableStateOf("") }

    fun load() = act {
        status = tr("جارٍ تحميل التقارير…", "Loading reports…")
        try {
            val r = Admin.obj("admin/dl-refs?months=$period")
            Shared.reload()
            val ma = r.optJSONArray("months")
            val months = if (ma == null) emptyList() else (0 until ma.length()).map { ma.optString(it) }
            val tj = r.optJSONObject("totals")
            val totals = ArrayList<Pair<String, Int>>()
            if (tj != null) { val ks = tj.keys(); while (ks.hasNext()) { val k = ks.next(); totals += k to tj.optInt(k) } }
            traffic = Traffic(months, r.optJSONObject("counts") ?: JSONObject(), totals.sortedByDescending { it.second })
            status = tr("تم التحديث: ", "Updated: ") + fmtTime(System.currentTimeMillis())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            status = tr("تعذر تحميل التقارير: ", "Could not load reports: ") + errText(e)
        }
    }
    LaunchedEffect(Unit) { if (Admin.loggedIn) load() }

    val t = traffic
    val rels = Shared.releases
    val lifetime = rels.sumOf { it.dl.toLong() }
    fun monthTotal(m: String): Long {
        val tt = t ?: return 0L
        val c = tt.counts.optJSONObject(m) ?: return 0L
        return tt.totals.sumOf { c.optLong(it.first) }
    }
    val monthly = t?.months?.sumOf { monthTotal(it) } ?: 0L

    Page {
        Card2(tr("التحليلات والتقارير", "Analytics & Reports")) {
            Muted(status.ifEmpty { tr("بيانات التحميل المسجلة والإصدارات المتاحة.", "Recorded download counters and available releases.") })
            Dropdown(listOf("3" to tr("آخر 3 أشهر", "Last 3 months"), "6" to tr("آخر 6 أشهر", "Last 6 months"), "12" to tr("آخر 12 شهرًا", "Last 12 months")), period, { period = it; load() })
            Buttons {
                Btn("↻ " + tr("تحديث", "Refresh"), { load() }, enabled = !act.busy)
                Btn("⬇ " + tr("تصدير CSV", "Export CSV"), {
                    if (t == null) say(tr("حمّل البيانات الأول.", "Load the data first."))
                    else {
                        val rows = ArrayList<String>()
                        rows += csvLine("section", "period_or_name", "source_or_downloads")
                        for (m in t.months) { val c = t.counts.optJSONObject(m); if (c != null) { val ks = c.keys(); while (ks.hasNext()) { val k = ks.next(); rows += csvLine("monthly", m, "$k: ${c.optInt(k)}") } } }
                        t.totals.forEach { rows += csvLine("source_total", it.first, it.second) }
                        rels.forEach { rows += csvLine("release", it.name, it.dl) }
                        rows += csvLine("summary", "lifetime_downloads", lifetime)
                        rows += csvLine("summary", "selected_period_downloads", monthly)
                        Io.save("project-zest-analytics-${dayStamp()}.csv", "\uFEFF" + rows.joinToString("\r\n"))
                    }
                })
            }
            TileGrid {
                Tile(tr("إجمالي التحميلات المسجلة", "Recorded lifetime downloads"), fmtNum(lifetime), tr("من عدادات الإصدارات الحالية", "From current release counters"), modifier = Modifier.weight(1f))
                Tile(tr("تحميلات الفترة", "Downloads in period"), fmtNum(monthly), tr("مجموع المصادر في الفترة", "Sum of sources in the period"), modifier = Modifier.weight(1f))
                Tile(tr("عدد الإصدارات", "Releases"), fmtNum(rels.size), tr("الإصدارات الحالية", "Current releases"), modifier = Modifier.weight(1f))
            }
        }
        Card2(tr("التحميلات حسب المصدر شهريًا", "Monthly downloads by source")) {
            val months = t?.months?.reversed() ?: emptyList()
            if (months.isEmpty()) Empty(tr("لا توجد بيانات شهرية.", "No monthly data."))
            else {
                val totals = months.map { monthTotal(it) }
                val max = (totals.maxOrNull() ?: 1L).coerceAtLeast(1L)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    months.forEachIndexed { i, m ->
                        Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(fmtNum(totals[i]), style = MaterialTheme.typography.labelSmall)
                            Box(Modifier.padding(vertical = 4.dp).width(26.dp).height(maxOf(3L, totals[i] * 100L / max).toInt().dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)))
                            Text(monthLabel(m), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        Card2(tr("مصادر التحميل", "Download sources")) {
            if (t == null || t.totals.isEmpty()) Empty(tr("لا توجد بيانات بعد.", "No data yet."))
            t?.totals?.forEach { StateRow(it.first, "", "neutral") { Text(fmtNum(it.second), fontWeight = FontWeight.Bold) } }
        }
        Card2(tr("أكثر الإصدارات تحميلًا", "Most downloaded releases")) {
            if (rels.isEmpty()) Empty(tr("لا توجد إصدارات مسجلة.", "No releases recorded."))
            rels.sortedByDescending { it.dl }.take(8).forEachIndexed { i, r -> StateRow("${i + 1}. ${r.name.ifEmpty { tr("إصدار بدون اسم", "Unnamed release") }}", "") { Text(fmtNum(r.dl), fontWeight = FontWeight.Bold) } }
        }
    }
}
