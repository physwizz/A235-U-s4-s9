package com.projectzest.admin

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Alerts (health + audit digest). Also driven by a 5-minute timer while the app is open. */
object Mon {
    var alerts by mutableStateOf<List<Alert>>(emptyList())
    var digest by mutableStateOf<List<AuditEntry>>(emptyList())
    var digestErr by mutableStateOf("")
    var checkedAt by mutableStateOf(0L)
    var auto by mutableStateOf(Store.bool("n_auto", true))
    var device by mutableStateOf(Store.bool("n_dev", false))

    @JvmName("updateAuto") fun setAuto(v: Boolean) { auto = v; Store.put("n_auto", v) }
    @JvmName("updateDevice") fun setDevice(v: Boolean) { device = v; Store.put("n_dev", v) }

    suspend fun refresh(ctx: Context?) {
        var health: JSONObject? = null
        var herr: String? = null
        try { health = Admin.publicGet("health", allowBad = true, timeoutSec = 12) } catch (e: Exception) { herr = e.message }
        val list = buildAlerts(health, herr)
        alerts = list
        try { digest = parseAudit(Admin.arr("admin/audit")).take(12); digestErr = "" } catch (e: ApiError) {
            if (e.code == "cancelled") throw e
            digest = emptyList(); digestErr = errText(e)
        } catch (e: Exception) { digest = emptyList(); digestErr = errText(e) }
        checkedAt = System.currentTimeMillis()
        val fp = list.filter { it.state == "bad" || it.state == "warn" }.map { it.key }.sorted().joinToString("|")
        val prev = Store.str("n_fp")
        if (device && ctx != null && fp.isNotEmpty() && prev.isNotEmpty() && fp != prev) {
            Notify.show(ctx, "Project Zest Admin", tr("تم رصد تنبيه جديد في حالة النظام.", "A new system health alert was detected."))
        }
        Store.put("n_fp", fp)
    }

    fun csv(): String = (listOf("type,title,detail,state") + alerts.map { csvLine("health", it.title, it.detail, it.state) }).joinToString("\r\n")
}

/** Smart operations: rules, scan history (kept on this device) and the 15-minute auto scan. */
object Auto {
    var rules by mutableStateOf(RULE_KEYS.associateWith { true })
    var auto by mutableStateOf(false)
    var runs by mutableStateOf<List<JSONObject>>(emptyList())
    var latest by mutableStateOf<List<Finding>>(emptyList())
    var status by mutableStateOf("")
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        try {
            val o = JSONObject(Store.str("auto_v1", "{}"))
            val r = o.optJSONObject("rules")
            if (r != null) rules = RULE_KEYS.associateWith { r.optBoolean(it, true) }
            auto = o.optBoolean("auto", false)
            val a = o.optJSONArray("runs") ?: JSONArray()
            runs = a.objects().take(30)
        } catch (e: Exception) { /* start clean */ }
    }

    fun save() {
        val r = JSONObject(); rules.forEach { (k, v) -> r.put(k, v) }
        val a = JSONArray(); runs.forEach { a.put(it) }
        Store.put("auto_v1", JSONObject().put("rules", r).put("auto", auto).put("runs", a).toString())
    }

    fun setRule(k: String, v: Boolean) { rules = rules + (k to v); save() }
    @JvmName("updateAuto") fun setAuto(v: Boolean) { auto = v; save() }

    suspend fun execute() {
        if (!Admin.loggedIn) { status = tr("سجّل دخول المالك أولاً.", "Sign in as the owner first."); return }
        status = tr("جارٍ فحص المؤشرات...", "Checking indicators...")
        val health = try { Admin.publicGet("health", allowBad = true, timeoutSec = 12) } catch (e: Exception) { null }
        val audit = parseAudit(Admin.arr("admin/audit"))
        val items = evaluateOperations(health, audit, rules)
        latest = items
        val rec = JSONObject().put("at", System.currentTimeMillis())
        val fa = JSONArray(); items.forEach { fa.put(it.toJson()) }
        rec.put("findings", fa)
        runs = (listOf(rec) + runs).take(30)
        save()
        status = tr("اكتمل الفحص في ${fmtTime(System.currentTimeMillis())}.", "Scan finished at ${fmtTime(System.currentTimeMillis())}.")
    }

    fun report(): String {
        val cutoff = System.currentTimeMillis() - 7L * 86_400_000L
        val a = JSONArray(); runs.filter { it.optLong("at") >= cutoff }.forEach { a.put(it) }
        return JSONObject().put("schema", "project-zest-operations-report").put("version", 1).put("generated_at", isoNow()).put("period", "week").put("runs", a).toString(2)
    }
}
