package com.projectzest.log

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import java.io.File

/** مشاركة نص، ومشاركة تقرير HTML كملف (FileProvider)، وحفظه PDF عن طريق شاشة الطباعة بتاعة النظام. */
object Sharing {
    fun text(ctx: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(send, null))
    }

    /** ملف لازم يكون جوه cacheDir/reports. */
    fun file(ctx: Context, f: File, mime: String): Boolean = try {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        ctx.startActivity(Intent.createChooser(send, null))
        true
    } catch (e: Exception) { false }

    /** بيشارك النص كملف .md (الاسم بيتنضّف). */
    fun markdownFile(ctx: Context, name: String, text: String): Boolean = try {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60).ifBlank { "finding" } + ".md")
        f.writeText(text)
        file(ctx, f, "text/markdown")
    } catch (e: Exception) { false }

    fun html(ctx: Context, html: String): Boolean = try {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, "zest-log-report.html")
        f.writeText(html)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/html")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        ctx.startActivity(Intent.createChooser(send, null))
        true
    } catch (e: Exception) { false }

    // لازم نمسك الـ WebView لحد ما شاشة الطباعة تاخد الـ adapter
    private var holder: WebView? = null

    /** بيفتح شاشة الطباعة؛ اختار "حفظ كـ PDF" كوجهة. */
    fun pdf(activity: Activity, html: String) {
        val wv = WebView(activity)
        holder = wv
        var done = false
        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (done) return
                done = true
                val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val name = "zest-log-report"
                pm.print(name, view.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
            }
        }
        wv.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }
}
