package com.projectzest.admin

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ---------------------------------------------------------------- JSON.stringify look-alike
// The backup checksum is made over the payload exactly as JavaScript's JSON.stringify writes it, so a backup made by the
// website can be checked here and the other way round. (org.json would escape "/" and could reorder keys.)

fun jsStringify(v: Any?): String { val sb = StringBuilder(); jsWrite(sb, v); return sb.toString() }

private fun jsWrite(sb: StringBuilder, v: Any?) {
    when {
        v == null || v === JSONObject.NULL -> sb.append("null")
        v is JSONObject -> {
            sb.append('{')
            var first = true
            val keys = v.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (!first) sb.append(',')
                first = false
                jsString(sb, k); sb.append(':'); jsWrite(sb, v.opt(k))
            }
            sb.append('}')
        }
        v is JSONArray -> {
            sb.append('[')
            for (i in 0 until v.length()) { if (i > 0) sb.append(','); jsWrite(sb, v.opt(i)) }
            sb.append(']')
        }
        v is String -> jsString(sb, v)
        v is Boolean -> sb.append(v.toString())
        v is Int || v is Long -> sb.append(v.toString())
        v is Double -> jsNum(sb, v)
        v is Number -> sb.append(v.toString())
        else -> jsString(sb, v.toString())
    }
}

private fun jsNum(sb: StringBuilder, d: Double) {
    if (d.isNaN() || d.isInfinite()) { sb.append("null"); return }
    if (d == Math.rint(d) && Math.abs(d) < 9.0e15) sb.append(d.toLong().toString()) else sb.append(d.toString())
}

private fun jsString(sb: StringBuilder, s: String) {
    sb.append('"')
    for (c in s) {
        when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\b' -> sb.append("\\b")
            '\u000C' -> sb.append("\\f")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
        }
    }
    sb.append('"')
}

// ---------------------------------------------------------------- CSV

fun csvCell(v: Any?): String {
    var s = v?.toString() ?: ""
    // a leading = + - @ would run as a formula in spreadsheet apps
    if (s.isNotEmpty() && (s[0] == '=' || s[0] == '+' || s[0] == '-' || s[0] == '@' || s[0] == '\t' || s[0] == '\r')) s = "'$s"
    return "\"" + s.replace("\"", "\"\"") + "\""
}

fun csvLine(vararg cells: Any?): String = cells.joinToString(",") { csvCell(it) }

fun isoNow(): String = isoOf(System.currentTimeMillis())
fun isoOf(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
fun dayStamp(): String = isoNow().take(10)

// ---------------------------------------------------------------- backups

class BackupInfo(val releases: Int, val suggestions: Int, val createdAt: String)
class BackupDiff(val added: Int, val removed: Int, val changed: Int, val unchanged: Int, val leftCount: Int, val rightCount: Int)

object Backup {
    const val FORMAT = "project-zest-admin-backup"

    fun validatePayload(p: JSONObject?): JSONObject {
        if (p == null) throw IllegalArgumentException("invalid_payload")
        val rel = p.optJSONArray("releases") ?: throw IllegalArgumentException("invalid_payload")
        if (rel.length() > 500) throw IllegalArgumentException("invalid_payload")
        if (p.has("suggestions") && !p.isNull("suggestions") && p.optJSONArray("suggestions") == null) throw IllegalArgumentException("invalid_payload")
        for (r in rel.objects()) {
            val name = r.opt("name"); val url = r.opt("url")
            if (name !is String || name.isBlank() || url !is String || !url.startsWith("https://", ignoreCase = true)) throw IllegalArgumentException("invalid_release")
        }
        if (rel.objects().size != rel.length()) throw IllegalArgumentException("invalid_release")
        return p
    }

    fun create(releases: JSONArray, suggestions: JSONArray): JSONObject {
        val payload = JSONObject().put("releases", releases).put("suggestions", suggestions)
        validatePayload(payload)
        val checksum = JSONObject().put("algorithm", "SHA-256").put("value", sha256Hex(jsStringify(payload)))
        return JSONObject().put("format", FORMAT).put("version", 1).put("createdAt", isoNow()).put("payload", payload).put("checksum", checksum)
    }

    fun verify(env: JSONObject): BackupInfo {
        val ck = env.optJSONObject("checksum")
        if (env.optString("format") != FORMAT || env.optInt("version") != 1 || ck == null || ck.optString("algorithm") != "SHA-256") throw IllegalArgumentException("unsupported_backup")
        val payload = validatePayload(env.optJSONObject("payload"))
        if (sha256Hex(jsStringify(payload)) != ck.optString("value")) throw IllegalArgumentException("checksum_mismatch")
        return BackupInfo(payload.getJSONArray("releases").length(), payload.optJSONArray("suggestions")?.length() ?: 0, env.optString("createdAt"))
    }

    fun compare(left: JSONObject, right: JSONObject): BackupDiff {
        fun index(env: JSONObject): Map<String, String> {
            val m = LinkedHashMap<String, String>()
            for (r in validatePayload(env.optJSONObject("payload")).getJSONArray("releases").objects()) {
                val id = r.optString("id")
                m[if (id.isNotEmpty()) id else r.optString("name") + "\u0000" + r.optString("url")] = jsStringify(r)
            }
            return m
        }
        val a = index(left); val b = index(right)
        var added = 0; var removed = 0; var changed = 0; var unchanged = 0
        for ((k, v) in b) { if (!a.containsKey(k)) added++ else if (a[k] != v) changed++ else unchanged++ }
        for (k in a.keys) if (!b.containsKey(k)) removed++
        return BackupDiff(added, removed, changed, unchanged, a.size, b.size)
    }

    fun backupError(e: Throwable): String = when (e.message) {
        "checksum_mismatch" -> tr("بصمة الملف مش مطابقة: الملف اتعدّل أو تالف", "The checksum does not match: the file was changed or is damaged")
        "unsupported_backup" -> tr("الملف مش نسخة احتياطية مدعومة", "This is not a supported backup file")
        "invalid_payload", "invalid_release" -> tr("محتوى النسخة مش صالح", "The backup content is not valid")
        else -> e.message ?: tr("ملف غير صالح", "Invalid file")
    }
}

// ---------------------------------------------------------------- audit log

class AuditEntry(val t: Long, val m: String, val p: String, val s: String, val cc: String)

fun parseAudit(a: JSONArray): List<AuditEntry> = a.objects().map {
    AuditEntry(it.optLong("t"), it.optString("m"), it.optString("p"), if (it.has("s")) it.opt("s").toString() else "", it.optString("cc"))
}

private fun dayStart(s: String): Long = try {
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).parse("$s 00:00:00.000")?.time ?: Long.MIN_VALUE
} catch (e: Exception) { Long.MIN_VALUE }

private fun dayEnd(s: String): Long = try {
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).parse("$s 23:59:59.999")?.time ?: Long.MAX_VALUE
} catch (e: Exception) { Long.MAX_VALUE }

fun filterAudit(entries: List<AuditEntry>, query: String = "", method: String = "all", country: String = "all", from: String = "", to: String = ""): List<AuditEntry> {
    val q = query.trim().lowercase()
    val m = method.uppercase()
    val c = country.uppercase()
    val f = if (from.isBlank()) Long.MIN_VALUE else dayStart(from)
    val tt = if (to.isBlank()) Long.MAX_VALUE else dayEnd(to)
    return entries.filter { e ->
        if (m != "ALL" && e.m.uppercase() != m) return@filter false
        if (c != "ALL" && e.cc.uppercase() != c) return@filter false
        if (e.t < f || e.t > tt) return@filter false
        if (q.isNotEmpty() && listOf(e.m, e.p, e.s, e.cc).none { it.lowercase().contains(q) }) return@filter false
        true
    }
}

class AuditSummary(val total: Int, val creates: Int, val updates: Int, val deletes: Int, val countries: Int)

fun summarizeAudit(rows: List<AuditEntry>) = AuditSummary(
    rows.size, rows.count { it.m == "POST" }, rows.count { it.m == "PUT" || it.m == "PATCH" },
    rows.count { it.m == "DELETE" }, rows.map { it.cc }.filter { it.isNotEmpty() }.toSet().size,
)

fun auditCsv(rows: List<AuditEntry>): String {
    fun q(v: Any?) = "\"" + (v?.toString() ?: "").replace("\"", "\"\"") + "\""
    return (listOf("timestamp,method,path,status,country") + rows.map { listOf(isoOf(it.t), it.m, it.p, it.s, it.cc).joinToString(",") { v -> q(v) } }).joinToString("\n")
}

// ---------------------------------------------------------------- operations (smart automation) rules

val RULE_KEYS = listOf("health", "storage", "cron", "backup", "audit")

fun ruleLabel(k: String): String = when (k) {
    "health" -> tr("سلامة الخدمة", "Service health")
    "storage" -> tr("اتصال KV", "KV connectivity")
    "cron" -> tr("المهام الدورية", "Scheduled jobs")
    "backup" -> tr("النسخ الاحتياطي", "Backups")
    else -> tr("نشاط الحذف الإداري", "Admin delete activity")
}

class Finding(val key: String, val severity: String, val title: String, val detail: String, val action: String, val at: Long) {
    fun toJson(): JSONObject = JSONObject().put("key", key).put("severity", severity).put("title", title).put("detail", detail).put("action", action).put("at", at)
    companion object {
        fun from(o: JSONObject) = Finding(o.optString("key"), o.optString("severity"), o.optString("title"), o.optString("detail"), o.optString("action"), o.optLong("at"))
    }
}

private fun JSONObject.numOrNull(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

fun evaluateOperations(health: JSONObject?, audit: List<AuditEntry>, rules: Map<String, Boolean>, now: Long = System.currentTimeMillis()): List<Finding> {
    val out = ArrayList<Finding>()
    fun add(key: String, sev: String, title: String, detail: String, action: String) { out += Finding(key, sev, title, detail, action, now) }
    fun on(k: String) = rules[k] != false
    if (on("health") && (health == null || !(health.has("ok") && health.optBoolean("ok", false))))
        add("health", "critical", tr("صحة الخدمة تحتاج مراجعة", "Service health needs attention"), tr("فحص /health لم يؤكد سلامة الخدمة.", "The /health check did not confirm the service is healthy."), tr("افتح سجلات Cloudflare Worker وافحص آخر أخطاء التشغيل.", "Open the Cloudflare Worker logs and look at the latest runtime errors."))
    if (on("storage") && health != null && health.has("kv") && !health.optBoolean("kv", true))
        add("storage", "critical", tr("تخزين KV غير متاح", "KV storage unavailable"), tr("فشل تأكيد اتصال مساحة التخزين.", "Storage connectivity could not be confirmed."), tr("راجع ربط KV وصلاحياته من إعدادات Worker.", "Check the KV binding and its permissions in the Worker settings."))
    if (on("cron")) {
        val age = health?.numOrNull("cron_age_min")
        if (age == null || age > 180)
            add("cron", "warning", tr("المهمة الدورية متأخرة", "Scheduled job is late"), if (age != null) tr("آخر تشغيل منذ ${age.toLong()} دقيقة.", "Last run was ${age.toLong()} minutes ago.") else tr("لا يوجد وقت تشغيل مسجل.", "No run time is recorded."), tr("راجع Cron Trigger وسجل آخر تنفيذ مجدول.", "Check the Cron Trigger and the last scheduled run log."))
    }
    if (on("backup") && health != null) {
        val b = health.optJSONObject("backup")
        if (b == null) add("backup", "warning", tr("حالة النسخ الاحتياطي غير معروفة", "Backup status unknown"), tr("لم تصل بيانات حالة النسخ الاحتياطي.", "No backup status data arrived."), tr("تحقق من إعداد BACKUP وبيانات النسخ الاحتياطي في Worker.", "Check the BACKUP setup and backup data in the Worker."))
        else if (b.has("ok") && !b.optBoolean("ok", true)) add("backup", "critical", tr("آخر نسخة احتياطية بها مشكلة", "The latest backup has a problem"), tr("فحص النسخ الاحتياطي أبلغ عن فشل.", "The backup check reported a failure."), tr("راجع سجل النسخ الاحتياطي قبل محاولة الاستعادة.", "Review the backup log before trying a restore."))
    }
    if (on("audit")) {
        val deletes = audit.count { it.t >= now - 3_600_000L && it.m.uppercase() == "DELETE" }
        if (deletes >= 5) add("audit", "warning", tr("ارتفاع عمليات الحذف", "Spike in delete operations"), tr("تم رصد $deletes عمليات حذف خلال آخر ساعة.", "$deletes delete operations were seen in the last hour."), tr("راجع سجل الأمان وتأكد من أن العمليات متوقعة.", "Review the security log and make sure these were expected."))
    }
    if (out.isEmpty()) add("healthy", "ok", tr("لا توجد إجراءات مطلوبة", "No action needed"), tr("المؤشرات التي تم فحصها تبدو سليمة.", "The indicators that were checked look healthy."), tr("استمر في المتابعة الدورية.", "Keep monitoring regularly."))
    return out
}

class RunSummary(val total: Int, val critical: Int, val warning: Int, val ok: Int)
fun summarizeRun(f: List<Finding>) = RunSummary(f.size, f.count { it.severity == "critical" }, f.count { it.severity == "warning" }, f.count { it.severity == "ok" })

// ---------------------------------------------------------------- notification alerts (read-only health monitoring)

class Alert(val key: String, val title: String, val detail: String, val state: String)

fun buildAlerts(health: JSONObject?, error: String?): List<Alert> {
    val out = ArrayList<Alert>()
    if (health == null) {
        out += Alert("health-unreachable", tr("تعذر الوصول إلى فحص الصحة", "Health endpoint unreachable"), error ?: "Network error", "bad")
        return out
    }
    val ok = health.has("ok") && health.optBoolean("ok", false)
    val kv = health.has("kv") && health.optBoolean("kv", false)
    val cron = health.numOrNull("cron_age_min")
    val b = health.optJSONObject("backup")
    if (!ok) out += Alert("health", tr("فحص صحة النظام فشل", "System health check failed"), tr("تحقق من التخزين والمهمة الدورية.", "Review storage and scheduled-job status."), "bad")
    if (!kv) out += Alert("kv", tr("خدمة التخزين KV غير متاحة", "KV storage unavailable"), tr("تعذر تأكيد اتصال التخزين.", "Storage connectivity could not be confirmed."), "bad")
    if (cron == null || cron > 180) out += Alert("cron", tr("المهمة الدورية متأخرة أو غير مسجلة", "Scheduled job overdue or unrecorded"), if (cron == null) tr("لا يوجد وقت تشغيل مسجل.", "No run time is recorded.") else tr("آخر تشغيل منذ ${cron.toLong()} دقيقة", "Last run was ${cron.toLong()} minutes ago"), if (cron == null) "warn" else "bad")
    if (b == null) out += Alert("backup-missing", tr("بيانات النسخ الاحتياطي غير متاحة", "Backup telemetry unavailable"), tr("تحقق من إعداد النسخ الاحتياطي.", "Review backup configuration."), "warn")
    else if (b.has("ok") && !b.optBoolean("ok", true)) out += Alert("backup-failed", tr("آخر نسخة احتياطية فشلت", "Latest backup failed"), tr("راجع سجل النسخ الاحتياطي.", "Review the backup log."), "bad")
    if (out.isEmpty()) out += Alert("healthy", tr("كل المؤشرات ضمن النطاق", "All indicators look healthy"), tr("لم يُرصد تحذير في آخر فحص.", "No warning was detected in the latest check."), "ok")
    return out
}

// ---------------------------------------------------------------- release readiness (form checks)

class Check(val label: String, val pass: Boolean)

private val SHA_RE = Regex("^[a-fA-F0-9]{64}$")

fun releaseChecks(name: String, info: String, url: String, log: String, sha: String, waived: Boolean): List<Check> {
    val https = url.trim().startsWith("https://", ignoreCase = true) && url.trim().length > 8 && !url.trim().contains(' ')
    return listOf(
        Check(tr("اسم الإصدار موجود", "Release name provided"), name.trim().isNotEmpty()),
        Check(tr("الوصف موجود", "Release summary provided"), info.trim().isNotEmpty()),
        Check(tr("رابط HTTPS صالح", "Valid HTTPS download URL"), https),
        Check(tr("سجل التغييرات موجود", "Changelog provided"), log.trim().isNotEmpty()),
        Check(tr("SHA-256 صالح أو تم تأجيله صراحةً", "SHA-256 valid or explicitly deferred"), if (sha.trim().isNotEmpty()) SHA_RE.matches(sha.trim()) else waived),
    )
}

/** One saved place to publish: a channel or group, plus an optional topic (forum thread) id. */
data class PostDest(val name: String, val chat: String, val thread: Long = 0)

/** Builds the Telegram post from the fields typed on the Publish screen. Empty fields are left out. */
fun buildChannelPost(
    owner: String, device: String, version: String, base: String,
    changelog: String, notes: String, bugs: String, downloads: String, credit: String, support: String,
): String {
    fun lines(s: String) = s.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    fun strip(l: String) = l.replace(Regex("^[-•*]\\s*"), "")
    fun quote(ls: List<String>) = ls.joinToString("\n") { "> $it" }
    val url = Regex("^https?://\\S+$")
    val out = mutableListOf("🧢 **ProjectZesT !**")
    fun head(icon: String, label: String, v: String) { if (v.isNotBlank()) out += "$icon **$label:-** ${v.trim()}" }
    head("👤", "Owner", owner); head("📱", "Device Support", device); head("🎩", "Version", version); head("⚙️", "Base", base)
    fun block(icon: String, label: String, ls: List<String>) {
        if (ls.isEmpty()) return
        out += ""
        out += if (icon.isEmpty()) "**$label:**" else "$icon **$label:**"
        out += quote(ls)
    }
    block("💣", "Changelog", lines(changelog).map { "• " + strip(it) })
    block("📃", "Notes", lines(notes).map { "- " + strip(it) })
    block("🐞", "Bugs", lines(bugs).map { "- " + strip(it) })
    block("🐳", "Downloads", lines(downloads).map { if (url.matches(it)) "[ROM Download]($it)" else it })
    block("", "Credit", lines(credit))
    val sup = lines(support)
    if (sup.isNotEmpty()) { out += ""; out += "**Don't forget to support us:**"; out += sup }
    return out.joinToString("\n")
}
