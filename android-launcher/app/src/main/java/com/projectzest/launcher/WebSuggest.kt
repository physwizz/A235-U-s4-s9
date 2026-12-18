package com.projectzest.launcher

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * اقتراحات الويب أثناء الكتابة. مقفولة افتراضياً (الإعدادات ← البحث)، وبتبعت اللي بتكتبه لجوجل (suggestqueries.google.com).
 * عشان الخصوصية:
 * - بتتنده بس لما مفيش أي تطبيق مطابق للكتابة (يعني غالباً بحث ويب مش اسم تطبيق)، ومش لو المخفية طابقت.
 * - مش بتتبعت أرقام طويلة (تليفون/كود) ولا إيميلات ولا روابط ولا نتايج حساب.
 * - من غير cookies ولا أي معرّف، وبـ HTTPS بس.
 */
object WebSuggest {
    private const val MAX_RESULTS = 5

    /** الاقتراحات متاحة بس لو صلاحية INTERNET معلنة في الـ Manifest (غير كده الإعداد بيتخفى). */
    fun available(ctx: android.content.Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.INTERNET) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** هل الكتابة دي مسموح تتبعت؟ (منطق صافي، متجرّب) */
    fun eligible(q: String): Boolean {
        val t = q.trim()
        if (t.length !in 2..60) return false
        if ('@' in t) return false
        if (t.count { it.isDigit() } >= 5) return false
        if (isWebAddress(t) || isPhoneNumber(t)) return false
        return true
    }

    /** رد جوجل: ["الاستعلام",["اقتراح١","اقتراح٢",...]]. بيرجّع قايمة فاضية لو الرد مش بالشكل ده. */
    fun parse(json: String, query: String): List<String> = runCatching {
        val arr = JSONArray(json).getJSONArray(1)
        (0 until arr.length()).map { arr.getString(it).trim() }
            .filter { it.isNotEmpty() && !it.equals(query.trim(), ignoreCase = true) }
            .distinct().take(MAX_RESULTS)
    }.getOrDefault(emptyList())

    fun url(q: String): String =
        "https://suggestqueries.google.com/complete/search?client=firefox&hl=" + Locale.getDefault().language + "&q=" + Uri.encode(q.trim())

    /** أي فشل (مفيش نت، timeout) = قايمة فاضية بدل رسالة خطأ. */
    suspend fun fetch(q: String): List<String> = withContext(Dispatchers.IO) {
        var c: HttpURLConnection? = null
        try {
            c = (URL(url(q)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000; readTimeout = 3000
                useCaches = false; instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            if (c.responseCode != 200) emptyList() else parse(c.inputStream.bufferedReader().use { it.readText() }, q)
        } catch (e: Exception) {
            emptyList()
        } finally {
            c?.disconnect()
        }
    }
}
