package com.projectzest.log

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * آخر 30 تحليل في SharedPreferences. كل تحليل مربوط باسم الـ package (pkg) بتاع أكتر تطبيق ظهر فيه،
 * والمقارنة ("جديد" / "اتصلّح") بتتم مع آخر تحليل لنفس الـ package بس.
 */
class History(ctx: Context) {
    data class Entry(
        val time: Long,
        val label: String,
        val sigs: List<String>,
        val titles: List<String>,
        val pkg: String = "",
        val file: String = "",   // اسم ملف الـ findings الكاملة ("" = أرشيف قديم بدون تفاصيل)
    )

    class Diff(val isNew: Set<String>, val fixed: List<String>)

    private val sp = ctx.getSharedPreferences("history", Context.MODE_PRIVATE)

    private fun strings(a: JSONArray): List<String> = (0 until a.length()).map { a.getString(it) }

    /** كاش في الذاكرة: الـ UI بينده all() مع كل إعادة رسم، فمنعيدش قراءة وتحليل الـ JSON كل مرة. */
    @Volatile private var cache: List<Entry>? = null

    @Synchronized fun all(): List<Entry> = cache ?: load().also { cache = it }

    private fun load(): List<Entry> = try {
        val a = JSONArray(sp.getString("e", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Entry(o.getLong("t"), o.getString("l"), strings(o.getJSONArray("s")), strings(o.getJSONArray("n")),
                o.optString("p", ""), o.optString("f", ""))   // الأرشيف القديم بدون package/ملف => ""
        }
    } catch (e: Exception) { emptyList() }

    fun last(): Entry? = all().firstOrNull()

    /** آخر تحليل لنفس الـ package (أو لنفس "بدون package" لو pkg فاضي). */
    fun lastFor(pkg: String): Entry? = forPackage(all(), pkg)

    private val dir = File(ctx.filesDir, "history")
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    @Synchronized fun add(label: String, fs: List<Finding>, pkg: String = Analyzer.mainPackage(fs)) {
        val now = System.currentTimeMillis()
        val fname = "$now.json"
        // الإدخال بيتسجّل في الكاش والـ prefs فوراً (الـ UI بيقراه على طول)، وملف التفاصيل التقيل بيتكتب في الخلفية
        val entry = Entry(now, label, fs.map { it.sig }, fs.map { "${it.kind}: ${it.title}" }, pkg, fname)
        val all = (listOf(entry) + all())
        save(all.take(30))
        for (old in all.drop(30)) if (old.file.isNotEmpty()) File(dir, old.file).delete()
        writer.execute {
            try {
                dir.mkdirs()
                val tmp = File(dir, "$fname.tmp")
                tmp.writeText(findingsToJson(fs).toString())
                if (!tmp.renameTo(File(dir, fname))) tmp.delete()   // كتابة ذرّية: مفيش ملف نص مكتوب
            } catch (e: Exception) { /* load() بيتعامل مع الملف الناقص: "التحليل مش متخزن بالكامل" */ }
        }
    }

    /** الـ findings الكاملة لتحليل قديم، أو null لو مش متخزنة. */
    fun load(e: Entry): List<Finding>? = try {
        if (e.file.isEmpty()) null else findingsFromJson(JSONArray(File(dir, e.file).readText()))
    } catch (ex: Exception) { null }

    private fun save(list: List<Entry>) {
        cache = list
        val a = JSONArray()
        for (e in list) {
            a.put(JSONObject().put("t", e.time).put("l", e.label)
                .put("s", JSONArray(e.sigs)).put("n", JSONArray(e.titles)).put("p", e.pkg).put("f", e.file))
        }
        sp.edit().putString("e", a.toString()).apply()
    }

    /** يمسح تحليل واحد من الأرشيف. [deleteFile] = false يسيب ملف التفاصيل عشان "تراجع" (بعدها [dropFile] أو [restore]). */
    @Synchronized fun remove(time: Long, deleteFile: Boolean = true) {
        val all = all()
        val gone = all.firstOrNull { it.time == time } ?: return
        save(all.filter { it.time != time })
        if (deleteFile) dropFile(gone)
    }

    /** يرجّع تحليل اتمسح (الأحدث أولاً زي الأصل). */
    @Synchronized fun restore(e: Entry) {
        val all = all()
        if (all.any { it.time == e.time }) return
        save((all + e).sortedByDescending { it.time }.take(30))
    }

    fun dropFile(e: Entry) { if (e.file.isNotEmpty()) File(dir, e.file).delete() }

    @Synchronized fun clear() {
        cache = emptyList()
        sp.edit().remove("e").apply()
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        /** مقارنة تحليلين: (جديد في b، اتصلّح من a، عدد المشترك). */
        fun compare(a: Entry, b: Entry): Triple<List<String>, List<String>, Int> {
            val onlyB = b.sigs.indices.filter { b.sigs[it] !in a.sigs }.map { b.titles[it] }
            val onlyA = a.sigs.indices.filter { a.sigs[it] !in b.sigs }.map { a.titles[it] }
            return Triple(onlyB, onlyA, b.sigs.count { it in a.sigs })
        }

        fun findingsToJson(fs: List<Finding>): JSONArray {
            val a = JSONArray()
            for (f in fs) a.put(JSONObject()
                .put("kind", f.kind).put("title", f.title).put("message", f.message)
                .put("why", f.why).put("fix", f.fix).put("frame", f.frame ?: JSONObject.NULL)
                .put("trace", f.trace).put("count", f.count).put("severity", f.severity)
                .put("pkg", f.pkg).put("index", f.index).put("time", f.time)
                .put("context", JSONArray(f.context)))
            return a
        }

        fun findingsFromJson(a: JSONArray): List<Finding> = (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val ctxArr = o.optJSONArray("context")
            Finding(
                kind = o.getString("kind"), title = o.getString("title"), message = o.optString("message", ""),
                why = o.optString("why", ""), fix = o.optString("fix", ""),
                frame = if (o.isNull("frame")) null else o.getString("frame"),
                trace = o.optString("trace", ""), count = o.optInt("count", 1),
                severity = o.optInt("severity", SEV_CRASH), pkg = o.optString("pkg", ""),
                index = o.optInt("index", 0), time = o.optString("time", ""),
                context = if (ctxArr == null) emptyList() else (0 until ctxArr.length()).map { ctxArr.getString(it) },
            )
        }

        /** القايمة بتبدأ بالأحدث. */
        fun forPackage(entries: List<Entry>, pkg: String): Entry? = entries.firstOrNull { it.pkg == pkg }

        /** prev = null (أول تحليل للـ package ده) => مفيش "جديد" ولا "اتصلّح". */
        fun diff(prev: Entry?, r: List<Finding>): Diff {
            if (prev == null) return Diff(emptySet(), emptyList())
            val now = r.map { it.sig }.toSet()
            return Diff(
                now.filter { it !in prev.sigs }.toSet(),
                prev.sigs.indices.filter { prev.sigs[it] !in now }.map { prev.titles[it] },
            )
        }
    }
}
