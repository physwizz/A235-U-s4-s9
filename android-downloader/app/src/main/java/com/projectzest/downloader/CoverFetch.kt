package com.projectzest.downloader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Future
import java.util.concurrent.FutureTask

/**
 * بيجيب غلاف الأغنية بصيغة jpg بالتوازي مع التحميل نفسه، فلما yt-dlp يخلّص يكون الغلاف جاهز و[Id3Cover] يحطه.
 * بيوفّر تحويل الصورة (webp ← jpg) بـ FFmpeg مع كل ملف. أي فشل = الأغنية تتحفظ من غير غلاف (مش بتفشل).
 */
object CoverFetch {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"

    fun start(thumbnail: String?, out: File): Future<File?> {
        val task = FutureTask<File?> { fetch(CoverPlanLogic.candidates(thumbnail), out) }
        Thread(task, "cover-fetch").apply { isDaemon = true }.start()
        return task
    }

    fun fetch(candidates: List<String>, out: File): File? {
        for (u in candidates) {
            val bytes = runCatching { download(u) }.getOrNull() ?: continue
            val jpg = runCatching { toJpeg(bytes) }.getOrNull() ?: continue
            return runCatching { out.parentFile?.mkdirs(); out.writeBytes(jpg); out }.getOrNull() ?: continue
        }
        return null
    }

    private fun download(u: String): ByteArray? {
        val c = URL(u).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 6_000
            c.readTimeout = 8_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode != 200) return null
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            c.inputStream.use { ins ->
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > CoverPlanLogic.MAX_BYTES) return null
                }
            }
            return out.toByteArray().takeIf { it.size >= CoverPlanLogic.MIN_BYTES }
        } finally {
            c.disconnect()
        }
    }

    private fun toJpeg(b: ByteArray): ByteArray? {
        if (CoverPlanLogic.isJpeg(b)) return b
        val bmp = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return null
        return try {
            ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
        } finally {
            bmp.recycle()
        }
    }
}
