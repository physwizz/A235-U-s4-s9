package com.projectzest.downloader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast

/** منطق ربط التحميلات بمشغّل Zplayer (بدون أي اعتماد على أندرويد عشان يتختبر). */
object ZplayerLogic {
    const val PACKAGE = "com.projectzest.player"

    private val TOPIC = Regex("""\s*[-–—]\s*Topic\s*$""", RegexOption.IGNORE_CASE)
    private val VEVO = Regex("""\s*VEVO\s*$""", RegexOption.IGNORE_CASE)

    /** اسم القناة → اسم فنان نضيف: "Adele - Topic" و"AdeleVEVO" بيبقوا "Adele". */
    fun cleanArtist(uploader: String?): String? {
        val t = uploader?.replace(TOPIC, "")?.replace(VEVO, "")?.trim().orEmpty()
        return t.ifEmpty { null }
    }

    /** قيمة تاج ناقصة في MediaStore (فاضية أو "<unknown>"). */
    fun missing(v: String?): Boolean = v.isNullOrBlank() || v.trim().equals("<unknown>", ignoreCase = true)

    /** اسم الألبوم لعناصر قايمة التشغيل: اسم القايمة نفسه، فتتجمّع مع بعض في Zplayer. */
    fun album(playlist: String?): String? = playlist?.trim()?.takeIf { it.isNotEmpty() }

    fun track(index: Int, total: Int): Int? = if (index > 0 && total > 0) index else null
}

object ZplayerApp {
    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(ZplayerLogic.PACKAGE, 0); true
    } catch (_: Exception) { false }

    /** بيفتح الأغنية في Zplayer على طول (من غير شاشة اختيار التطبيق). */
    fun open(ctx: Context, item: DownloadItem) {
        val uri = item.savedUri?.let { Uri.parse(it) } ?: return
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*")
            .setPackage(ZplayerLogic.PACKAGE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(i)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.zplayer_missing, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * بعد حفظ الأغنية: لو التاجات (الفنان/الألبوم/رقم المقطع) ناقصة في MediaStore نكمّلها من بيانات التحميل،
     * فتظهر مرتبة في Zplayer. اللي موجود فعلًا في الملف (من yt-dlp) ما بنلمسوش.
     */
    fun fillTags(ctx: Context, uri: Uri, uploader: String?, playlist: String?, index: Int, total: Int) {
        if (uri.scheme != "content") return
        try {
            val r = ctx.contentResolver
            var artist: String? = null
            var album: String? = null
            var track = 0
            r.query(uri, arrayOf(MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.TRACK), null, null, null)?.use { c ->
                if (c.moveToFirst()) { artist = c.getString(0); album = c.getString(1); track = c.getInt(2) }
            }
            val v = android.content.ContentValues()
            if (ZplayerLogic.missing(artist)) ZplayerLogic.cleanArtist(uploader)?.let { v.put(MediaStore.Audio.Media.ARTIST, it) }
            if (ZplayerLogic.missing(album)) ZplayerLogic.album(playlist)?.let { v.put(MediaStore.Audio.Media.ALBUM, it) }
            if (track == 0) ZplayerLogic.track(index, total)?.let { v.put(MediaStore.Audio.Media.TRACK, it) }
            if (v.size() > 0) r.update(uri, v, null, null)
        } catch (_: Exception) {
            // مفيش صلاحية أو الجهاز مش بيسمح: التاجات اللي في الملف كافية
        }
    }
}
