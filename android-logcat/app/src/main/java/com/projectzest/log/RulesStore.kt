package com.projectzest.log

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * قواعد التشخيص المخصصة: الافتراضية من assets/rules.json + اللي المستخدم استوردها (محفوظة في filesDir).
 * الصيغة: مصفوفة JSON (أو {"rules":[...]}) عناصرها: pattern, why, fix, scope ("exception"|"line"), title, kind.
 */
object RulesStore {
    private const val USER_FILE = "user_rules.json"

    class Parsed(val rules: List<RuleDef>, val skipped: Int)

    @Volatile private var loaded = false
    @Volatile var defaultCount = 0; private set
    @Volatile var userCount = 0; private set
    @Volatile var activeCount = 0; private set

    /** null = مش JSON قواعد أصلاً. القواعد اللي regex بتاعها غلط أو ناقصة بتتعدّ في skipped. */
    fun parse(json: String): Parsed? {
        val t = json.trim().removePrefix("\uFEFF")
        var arr: JSONArray? = null
        try {
            arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("rules")
        } catch (e: JSONException) {
            arr = null
        }
        if (arr == null) return null
        val out = ArrayList<RuleDef>()
        var skipped = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            val pattern = o?.optString("pattern", "").orEmpty()
            if (o == null || pattern.isBlank() || !validRegex(pattern)) { skipped++; continue }
            val scope = if (o.optString("scope", "exception").equals("line", true)) "line" else "exception"
            out += RuleDef(
                pattern = pattern,
                why = o.optString("why", ""),
                fix = o.optString("fix", ""),
                scope = scope,
                title = o.optString("title", ""),
                kind = o.optString("kind", ""),
                whyEn = o.optString("why_en", ""),
                fixEn = o.optString("fix_en", ""),
                titleEn = o.optString("title_en", ""),
                kindEn = o.optString("kind_en", ""),
            )
        }
        return Parsed(out, skipped)
    }

    private fun validRegex(p: String) = try { Regex(p, RegexOption.IGNORE_CASE); true } catch (e: Exception) { false }

    fun toJson(rules: List<RuleDef>): String {
        val a = JSONArray()
        for (r in rules) {
            a.put(JSONObject().put("pattern", r.pattern).put("why", r.why).put("fix", r.fix)
                .put("scope", r.scope).put("title", r.title).put("kind", r.kind)
                .put("why_en", r.whyEn).put("fix_en", r.fixEn).put("title_en", r.titleEn).put("kind_en", r.kindEn))
        }
        return a.toString(2)
    }

    /** نفس (scope + pattern) بيتحسب قاعدة واحدة، والأحدث بيكسب. */
    fun merge(old: List<RuleDef>, added: List<RuleDef>): List<RuleDef> {
        val m = LinkedHashMap<String, RuleDef>()
        for (r in old + added) m["${r.scope}|${r.pattern}"] = r
        return m.values.toList()
    }

    private fun readDefaults(ctx: Context): List<RuleDef> = try {
        ctx.assets.open("rules.json").use { parse(Io.readText(it).text)?.rules.orEmpty() }
    } catch (e: Exception) { emptyList() }

    private fun userFile(ctx: Context) = File(ctx.filesDir, USER_FILE)

    private fun readUser(ctx: Context): List<RuleDef> = try {
        val f = userFile(ctx)
        if (f.exists()) parse(f.readText())?.rules.orEmpty() else emptyList()
    } catch (e: Exception) { emptyList() }

    /** بيفعّل الافتراضية + بتاعة المستخدم في Analyzer. بيرجّع عدد اللي اتفعّلت. */
    @Synchronized
    fun reload(ctx: Context): Int {
        val d = readDefaults(ctx)
        val u = readUser(ctx)
        defaultCount = d.size
        userCount = u.size
        activeCount = Analyzer.setExtraRules(merge(d, u))
        loaded = true
        return activeCount
    }

    /** آمن تناديه من أي مكان (الشاشة أو الخدمة): بيحمّل مرة واحدة بس. */
    fun ensureLoaded(ctx: Context) { if (!loaded) reload(ctx.applicationContext) }

    /** استيراد نص JSON. بيرجّع رسالة للمستخدم. */
    @Synchronized
    fun import(ctx: Context, text: String): String {
        val p = parse(text) ?: return tr("الملف ده مش JSON قواعد صالح (المتوقع مصفوفة فيها pattern وwhy وfix).", "This file isn't a valid rules JSON (expected an array with pattern, why and fix).")
        if (p.rules.isEmpty()) return tr("مفيش قواعد صالحة في الملف", "No valid rules in the file") + if (p.skipped > 0) tr(" (اتجاهلت ${p.skipped} قاعدة regex غلط أو ناقصة).", " (ignored ${p.skipped} rules with a bad or missing regex).") else "."
        return try {
            userFile(ctx).writeText(toJson(merge(readUser(ctx), p.rules)))
            val active = reload(ctx)
            tr("اتضافت ${p.rules.size} قاعدة", "Added ${p.rules.size} rules") + (if (p.skipped > 0) tr("، وتجاهلت ${p.skipped} غلط", ", ignored ${p.skipped} bad") else "") + tr(". المفعّل دلوقتي: $active.", ". Active now: $active.")
        } catch (e: Exception) { tr("مقدرتش أحفظ القواعد: ${e.message}", "Couldn't save the rules: ${e.message}") }
    }

    @Synchronized
    fun clearUser(ctx: Context): String {
        userFile(ctx).delete()
        val active = reload(ctx)
        return tr("اتمسحت قواعدك. المفعّل دلوقتي: $active (الافتراضية بس).", "Your rules were cleared. Active now: $active (defaults only).")
    }
}
