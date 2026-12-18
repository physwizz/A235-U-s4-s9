package com.projectzest.downloader

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** بيحفظ الملف النهائي في Music/<المجلد الأساسي> أو Movies/<المجلد الأساسي> (الافتراضي ZestDownloads) فيظهر في Zplayer والمعرض. */
object MediaSaver {
    fun save(ctx: Context, file: File, title: String, kind: Kind, subfolder: String? = null, root: String = RootFolderLogic.DEFAULT): Uri {
        val ext = file.extension.lowercase()
        val base = FormatLogic.safeFileName(title)
        val mime = FormatLogic.mimeFor(ext, kind)
        return if (Build.VERSION.SDK_INT >= 29) saveScoped(ctx, file, "$base.$ext", mime, kind, subfolder, root)
        else saveLegacy(ctx, file, base, ext, mime, kind, subfolder, root)
    }

    /** بيحذف ملف اتحفظ قبل كده (content:// أو مسار ملف). false لو فشل أو مش موجود. */
    fun delete(ctx: Context, saved: String): Boolean = try {
        val uri = Uri.parse(saved)
        if (uri.scheme == "content") ctx.contentResolver.delete(uri, null, null) > 0
        else uri.path?.let { File(it).delete() } ?: false
    } catch (_: Exception) {
        false
    }

    /**
     * بينقل ملف اتحفظ قبل كده لسلة المحذوفات بتاعة النظام (أندرويد 11+، IS_TRASHED). النظام بيمسحه لوحده بعد 30 يوم،
     * وتقدر ترجّعه من "سلة المحذوفات" في المعرض أو تطبيق الملفات. false لو مش مدعوم أو فشل (والمتصل بيرجع للحذف العادي).
     */
    fun trash(ctx: Context, saved: String): Boolean = try {
        val uri = Uri.parse(saved)
        if (Build.VERSION.SDK_INT < 30 || uri.scheme != "content") false else {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
            ctx.contentResolver.update(uri, values, null, null) > 0
        }
    } catch (_: Exception) {
        false
    }

    /** بيغيّر اسم ملف اتحفظ قبل كده (أندرويد 10+). بيرجّع الاسم الجديد، أو null لو فشل. */
    fun rename(ctx: Context, saved: String, input: String): String? = try {
        val uri = Uri.parse(saved)
        if (Build.VERSION.SDK_INT < 29 || uri.scheme != "content") null else {
            val old = ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
            val name = old?.let { RenameLogic.newName(it, input) }
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }
            if (name != null && ctx.contentResolver.update(uri, values, null, null) > 0) name else null
        }
    } catch (_: Exception) {
        null // بعد إعادة تسطيب التطبيق أندرويد بيمنع تعديل الملفات القديمة
    }

    /** بيحفظ ملف صغير (صورة أو نص) في Pictures أو Documents جوّا المجلد الأساسي. null لو فشل. */
    fun saveSmall(ctx: Context, bytes: ByteArray, picture: Boolean, folder: String, name: String, mime: String): Uri? = try {
        val top = if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOCUMENTS
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = if (picture) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$top/$folder")
            }
            val uri = ctx.contentResolver.insert(collection, values) ?: throw IllegalStateException("insert failed")
            try {
                (ctx.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("cannot open output stream")).use { it.write(bytes) }
            } catch (e: Exception) {
                runCatching { ctx.contentResolver.delete(uri, null, null) }
                throw e
            }
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(top), folder).apply { mkdirs() }
            var dest = File(dir, name)
            var n = 1
            while (dest.exists()) { dest = File(dir, name.substringBeforeLast('.') + " (${n++})." + name.substringAfterLast('.')) }
            dest.writeBytes(bytes)
            MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf(mime), null)
            Uri.fromFile(dest)
        }
    } catch (_: Exception) {
        null
    }

    /**
     * بيحفظ ملف الكلمات (.lrc) في Documents/<المجلد الأساسي>/Lyrics باسم الأغنية. مش جنب الأغنية في Music لأن
     * أندرويد 10+ مبيسمحش بملفات غير صوتية هناك. Zplayer بيلاقيه لو اخترت Documents/<المجلد الأساسي> كمجلد كلمات في إعداداته.
     * بيرجّع false لو فشل (الأغنية نفسها مش بتتأثر).
     */
    fun saveLyrics(ctx: Context, file: File, audioBaseName: String, root: String): Boolean = try {
        val name = LyricsLogic.fileName(audioBaseName)
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/" + root + "/" + LyricsLogic.DIR)
            }
            val uri = resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: throw IllegalStateException("insert failed")
            try {
                (resolver.openOutputStream(uri) ?: throw IllegalStateException("cannot open output stream")).use { o -> file.inputStream().use { it.copyTo(o) } }
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), root), LyricsLogic.DIR).apply { mkdirs() }
            var dest = File(dir, name)
            var n = 1
            while (dest.exists()) { dest = File(dir, name.removeSuffix(".lrc") + " ($n).lrc"); n++ }
            file.copyTo(dest)
        }
        true
    } catch (_: Exception) {
        false
    }

    private fun saveScoped(ctx: Context, file: File, name: String, mime: String, kind: Kind, subfolder: String?, root: String): Uri {
        val audio = kind == Kind.AUDIO
        val collection = if (audio) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) + "/" + root + (subfolder?.let { "/$it" } ?: ""))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(collection, values) ?: throw IllegalStateException("MediaStore insert failed")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IllegalStateException("cannot open output stream")
            out.use { o -> file.inputStream().use { it.copyTo(o, 1 shl 20) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return uri
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(ctx: Context, file: File, base: String, ext: String, mime: String, kind: Kind, subfolder: String?, folder: String): Uri {
        val base0 = Environment.getExternalStoragePublicDirectory(if (kind == Kind.AUDIO) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES)
        val dir = File(File(base0, folder), subfolder ?: "").apply { mkdirs() }
        var dest = File(dir, "$base.$ext")
        var n = 1
        while (dest.exists()) { dest = File(dir, "$base ($n).$ext"); n++ }
        file.copyTo(dest, bufferSize = 1 shl 20)
        val latch = CountDownLatch(1)
        var scanned: Uri? = null
        MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf(mime)) { _, uri -> scanned = uri; latch.countDown() }
        latch.await(5, TimeUnit.SECONDS)
        return scanned ?: Uri.fromFile(dest)
    }
}
