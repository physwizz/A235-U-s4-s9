package com.projectzest.downloader

import java.io.File
import java.io.FileOutputStream

/**
 * كتابة وقراءة آمنة لملفات الحالة الصغيرة (history.json وsubs.json).
 * `writeText` العادي بيقصّ الملف أول ما يفتحه، فلو العملية اتقتلت في النص الملف بيبقى ناقص والسجل كله بيروح.
 *
 * الكتابة: ملف مؤقت `.tmp` + fsync + rename فوق الأصلي (rename في نفس الـ filesystem ذرّي)، وقبلها بنسيب نسخة `.bak`
 * من آخر نسخة **سليمة** (نسخة تالفة عمرها ما بتكتب فوق `.bak` السليم).
 * القراءة: الأصلي ثم `.tmp` ثم `.bak`، أول واحد يتفسّر بنجاح. لو التلاتة تالفين بنسيب نسخة `.corrupt` من الأصلي
 * بدل ما أول كتابة جاية تمسحه، وبنرجّع null.
 */
object SafeFile {
    private fun tmp(f: File) = File(f.path + ".tmp")
    private fun bak(f: File) = File(f.path + ".bak")
    private fun corrupt(f: File) = File(f.path + ".corrupt")

    /** [isValid] بتحكم على المحتوى القديم قبل ما ننسخه لـ `.bak` (مثلًا: بيتفسّر كـ JSON؟). */
    fun write(f: File, text: String, isValid: (String) -> Boolean = { true }) {
        val t = tmp(f)
        FileOutputStream(t).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (f.isFile) {
            val old = runCatching { f.readText(Charsets.UTF_8) }.getOrNull()
            if (old != null && old.isNotBlank() && isValid(old)) runCatching { f.copyTo(bak(f), overwrite = true) }
        }
        if (!t.renameTo(f)) {
            // نادرًا: rename فشل (filesystem غريب). ننسخ بدل ما نضيّع الكتابة.
            t.copyTo(f, overwrite = true)
            t.delete()
        }
    }

    /** [parse] لازم ترمي استثناء لو النص مش صالح. null يعني مفيش ولا نسخة سليمة (أو الملف أصلًا مش موجود). */
    fun <T : Any> read(f: File, parse: (String) -> T): T? {
        for (c in listOf(f, tmp(f), bak(f))) {
            if (!c.isFile) continue
            val r = runCatching { parse(c.readText(Charsets.UTF_8)) }.getOrNull()
            if (r != null) return r
        }
        if (f.isFile && f.length() > 0) runCatching { f.copyTo(corrupt(f), overwrite = true) }
        return null
    }
}
