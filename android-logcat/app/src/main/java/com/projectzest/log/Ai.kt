package com.projectzest.log

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * اختياري: بيبعت مشكلة واحدة لـ Anthropic API بمفتاح المستخدم.
 * الخطوات: preview() بيطلّع النص بعد شيل البيانات الحساسة (Redact) => المستخدم بيشوفه ويعدّله => explain() بيبعت نفس النص بالظبط.
 */
object Ai {
    const val DEFAULT_MODEL = "claude-sonnet-5-5"
    const val MAX_SEND = 6000

    private val INSTRUCTION: String get() = tr("أنت مساعد لمطوري أندرويد. اشرح باختصار وبالعربي سبب الكراش ده واقترح إصلاح ", "You are an assistant for Android developers. Briefly explain the cause of this crash and suggest a fix ") +
        tr("(مع مثال Kotlin لو مناسب).\n\n", "(with a Kotlin example if appropriate).\n\n")

    /** النص اللي هيتبعت (بعد الـ redaction) — ده اللي بيتعرض للمستخدم قبل الإرسال. */
    fun preview(f: Finding): String = Redact.apply(f.markdown()).take(MAX_SEND)

    fun explain(key: String, model: String, text: String): String = try {
        val body = JSONObject()
            .put("model", model.trim().ifBlank { DEFAULT_MODEL })
            .put("max_tokens", 900)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", INSTRUCTION + text.take(MAX_SEND))))
        val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 60000
        c.doOutput = true
        c.setRequestProperty("x-api-key", key)
        c.setRequestProperty("anthropic-version", "2023-06-01")
        c.setRequestProperty("content-type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val ok = c.responseCode in 200..299
        val txt = (if (ok) c.inputStream else c.errorStream).bufferedReader().use { it.readText() }
        if (!ok) tr("خطأ ${c.responseCode}: ${txt.take(200)}", "Error ${c.responseCode}: ${txt.take(200)}")
        else {
            val arr = JSONObject(txt).getJSONArray("content")
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { it.optString("type") == "text" }
                .joinToString("\n") { it.getString("text") }
                .ifBlank { tr("الرد فاضي.", "Empty response.") }
        }
    } catch (e: Exception) {
        tr("فشل الاتصال: ${e.message}", "Connection failed: ${e.message}")
    }
}
