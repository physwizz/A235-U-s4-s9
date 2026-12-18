package com.projectzest.downloader

import org.json.JSONArray
import java.io.File

/** حجم تقريبي لكل اختيار من قايمة الصيغ بتاعة yt-dlp. المفاتيح: ارتفاع الفيديو ("720"، "0" = الأعلى) و"m4a". */
object SizeEstimateLogic {
    private class F(val height: Int, val video: Boolean, val audio: Boolean, val avc: Boolean, val m4a: Boolean, val rate: Double, val size: Long)

    fun estimate(arr: JSONArray?, durationSec: Int): Map<String, Long> {
        if (arr == null) return emptyMap()
        val all = (0 until arr.length()).mapNotNull { n ->
            val o = arr.optJSONObject(n) ?: return@mapNotNull null
            val v = o.optString("vcodec", "")
            val a = o.optString("acodec", "")
            val h = o.optInt("height", 0)
            val tbr = o.optDouble("tbr", 0.0).let { if (it.isNaN()) 0.0 else it }
            val size = o.optLong("filesize", 0L).takeIf { it > 0 }
                ?: o.optLong("filesize_approx", 0L).takeIf { it > 0 }
                ?: (tbr * 125 * durationSec).toLong()
            val video = v != "none" && h > 0
            val audio = a != "none" && (a.isNotEmpty() && a != "null" || !video)
            if (size <= 0 || (!video && !audio)) null
            else F(h, video, audio, v.startsWith("avc"), o.optString("ext") == "m4a", tbr, size)
        }
        val audios = all.filter { it.audio && !it.video }
        val bestAudio = (audios.filter { it.m4a }.ifEmpty { audios }).maxByOrNull { it.rate }
        val out = HashMap<String, Long>()
        bestAudio?.let { out["m4a"] = it.size }
        for (max in FormatLogic.VIDEO_HEIGHTS) {
            // نفس ترتيب اختيار التحميل: H.264 الأول، وبعدين أعلى ارتفاع في الحد
            val fit = all.filter { it.video && (max == 0 || it.height <= max) }
            val best = fit.filter { it.avc }.ifEmpty { fit }.maxWithOrNull(compareBy<F>({ it.height }, { it.rate })) ?: continue
            out[max.toString()] = best.size + if (best.audio) 0L else bestAudio?.size ?: 0L
        }
        return out
    }

    /** حجم MP3 من المدة والـ bitrate (0 = أعلى جودة VBR، حوالي 245). */
    fun mp3(durationSec: Int, bitrate: Int): Long = durationSec * (if (bitrate > 0) bitrate else 245) * 125L
}

/** خيارات ffmpeg لكتابة الاسم والفنان اللي المستخدم كتبهم. yt-dlp بيقسم النص بقواعد shell. */
object MetaArgsLogic {
    private fun quote(v: String) = "'" + v.replace("'", "'\\''") + "'"

    fun args(title: String?, artist: String?): List<List<String>> {
        val parts = listOfNotNull(
            title?.takeIf { it.isNotBlank() }?.let { "-metadata " + quote("title=$it") },
            artist?.takeIf { it.isNotBlank() }?.let { "-metadata " + quote("artist=$it") },
        )
        return if (parts.isEmpty()) emptyList() else listOf(listOf("--postprocessor-args", "Metadata:" + parts.joinToString(" ")))
    }
}

/** بيبدّل صورة الغلاف (APIC) في تاج ID3v2.3/2.4 لملف MP3. */
object Id3Cover {
    /** التاج الجديد + مكان بداية الصوت في الملف الأصلي. */
    private class Built(val tag: ByteArray, val audioStart: Int)

    /** [head] لازم يشمل الهيدر والتاج كله (الصوت مش لازم). null لو التاج بنسخة أو flags مش مدعومة. */
    private fun build(head: ByteArray, jpeg: ByteArray): Built? {
        var version = 3
        var audioStart = 0
        val kept = java.io.ByteArrayOutputStream()
        if (head.size > 10 && String(head, 0, 3, Charsets.ISO_8859_1) == "ID3") {
            version = head[3].toInt()
            // إصدار أو flags مش مدعومين: منلمسش الملف
            if (version !in 3..4 || head[5].toInt() != 0) return null
            val end = minOf(10 + syncsafe(head, 6), head.size)
            audioStart = end
            var p = 10
            while (p + 10 <= end && head[p].toInt() != 0) {
                val len = if (version == 4) syncsafe(head, p + 4) else plain(head, p + 4)
                if (len < 0 || p + 10 + len > end) break
                if (String(head, p, 4, Charsets.ISO_8859_1) != "APIC") kept.write(head, p, 10 + len)
                p += 10 + len
            }
        }
        val body = java.io.ByteArrayOutputStream()
        body.write(0) // ترميز النص ISO-8859-1
        body.write("image/jpeg".toByteArray(Charsets.ISO_8859_1)); body.write(0)
        body.write(3) // الغلاف الأمامي
        body.write(0) // وصف فاضي
        body.write(jpeg)
        kept.write("APIC".toByteArray(Charsets.ISO_8859_1))
        kept.write(if (version == 4) toSyncsafe(body.size()) else toPlain(body.size()))
        kept.write(0); kept.write(0)
        body.writeTo(kept)
        val out = java.io.ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.ISO_8859_1))
        out.write(version); out.write(0); out.write(0)
        out.write(toSyncsafe(kept.size()))
        kept.writeTo(out)
        return Built(out.toByteArray(), audioStart)
    }

    fun replace(mp3: ByteArray, jpeg: ByteArray): ByteArray {
        val b = build(mp3, jpeg) ?: return mp3
        val out = java.io.ByteArrayOutputStream(b.tag.size + mp3.size - b.audioStart)
        out.write(b.tag)
        out.write(mp3, b.audioStart, mp3.size - b.audioStart)
        return out.toByteArray()
    }

    /**
     * بيحط الغلاف في الملف من غير ما يحمّله كله في الذاكرة (الملفات الطويلة ممكن تبقى مئات الميجا):
     * بنقرا التاج بس، وبنكتب ملف مؤقت جنبه (تاج جديد + نسخ الصوت)، وبعدين نبدّله.
     */
    fun apply(file: File, cover: File) {
        if (file.extension.lowercase() != "mp3" || !cover.isFile) return
        val jpeg = cover.readBytes()
        val head: ByteArray = java.io.RandomAccessFile(file, "r").use { raf ->
            val h = ByteArray(10)
            val n = raf.read(h)
            val tagLen = if (n == 10 && String(h, 0, 3, Charsets.ISO_8859_1) == "ID3") syncsafe(h, 6) else 0
            val len = minOf(10L + maxOf(tagLen, 0), raf.length()).toInt()
            val buf = ByteArray(len)
            raf.seek(0)
            raf.readFully(buf)
            buf
        }
        val built = build(head, jpeg) ?: return
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            java.io.FileOutputStream(tmp).use { out ->
                out.write(built.tag)
                java.io.FileInputStream(file).use { ins ->
                    var skip = built.audioStart.toLong()
                    while (skip > 0) { val s = ins.skip(skip); if (s <= 0) break; skip -= s }
                    val buf = ByteArray(64 * 1024)
                    while (true) { val r = ins.read(buf); if (r < 0) break; out.write(buf, 0, r) }
                }
            }
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private fun syncsafe(b: ByteArray, at: Int): Int = (0..3).fold(0) { acc, i -> (acc shl 7) or (b[at + i].toInt() and 0x7F) }
    private fun plain(b: ByteArray, at: Int): Int = (0..3).fold(0) { acc, i -> (acc shl 8) or (b[at + i].toInt() and 0xFF) }
    private fun toSyncsafe(n: Int) = ByteArray(4) { ((n shr (21 - it * 7)) and 0x7F).toByte() }
    private fun toPlain(n: Int) = ByteArray(4) { ((n shr (24 - it * 8)) and 0xFF).toByte() }
}
