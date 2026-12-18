package com.projectzest.log

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** إرسال مشكلة لـ Webhook (Slack/Discord/عام) أو كـ GitHub Issue. النص بيعدّي على Redact دايماً وبيتعرض للمستخدم قبل الإرسال. */
object Integrations {
    const val MAX = 6000

    fun preview(f: Finding): String = Redact.apply(f.markdown()).take(MAX)

    private fun post(url: String, body: String, headers: Map<String, String>): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json; charset=utf-8")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to txt
        } finally { c.disconnect() }
    }

    /** Slack بيقرا "text" وDiscord بيقرا "content": بنبعت الاتنين. */
    fun webhook(url: String, text: String): String = try {
        if (!url.startsWith("https://")) tr("الـ webhook لازم يبدأ بـ https://", "The webhook must start with https://")
        else {
            val body = JSONObject().put("text", text).put("content", text.take(1900)).toString()
            val (code, txt) = post(url, body, emptyMap())
            if (code in 200..299) tr("اتبعت للـ webhook ✓", "Sent to the webhook ✓") else tr("الـ webhook رجّع $code: ${txt.take(150)}", "The webhook returned $code: ${txt.take(150)}")
        }
    } catch (e: Exception) { tr("فشل الإرسال: ${e.message}", "Send failed: ${e.message}") }

    fun github(repo: String, token: String, title: String, text: String): String = try {
        if (!Regex("""[\w.\-]+/[\w.\-]+""").matches(repo)) tr("اسم الريبو لازم يبقى owner/name", "The repo name must be owner/name")
        else {
            val body = JSONObject().put("title", Redact.apply(title).take(200)).put("body", text).toString()
            val (code, txt) = post("https://api.github.com/repos/$repo/issues", body, mapOf(
                "Authorization" to "Bearer $token", "Accept" to "application/vnd.github+json",
                "User-Agent" to "ZestLog", "X-GitHub-Api-Version" to "2022-11-28"))
            if (code == 201) tr("اتعمل Issue: ", "Issue created: ") + (try { JSONObject(txt).optString("html_url") } catch (e: Exception) { "" })
            else tr("GitHub رجّع $code: ${txt.take(150)}", "GitHub returned $code: ${txt.take(150)}")
        }
    } catch (e: Exception) { tr("فشل الإرسال: ${e.message}", "Send failed: ${e.message}") }
}
