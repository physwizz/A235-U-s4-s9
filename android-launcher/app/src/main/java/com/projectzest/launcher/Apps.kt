package com.projectzest.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.text.Collator

/** بيجيب كل التطبيقات اللي ليها أيقونة في اللانشر، مرتبة أبجدياً (بيدعم العربي). */
object AppsRepo {
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { ri ->
                val ai = ri.activityInfo ?: return@mapNotNull null
                if (ai.packageName == ctx.packageName) return@mapNotNull null
                AppEntry(ComponentName(ai.packageName, ai.name).flattenToString(), ai.packageName, ri.loadLabel(pm).toString())
            }
            .distinctBy { it.key }
            .sortedWith(Comparator { a, b -> collator.compare(a.label, b.label) })
    }
}

/**
 * كاش للأيقونات. الأيقونات الـ adaptive بتترسم طبقة طبقة (خلفية + مقدمة) على مربع كامل،
 * وبعدين الواجهة بتقصّها بشكل موحّد، فكل الأيقونات بتبان بنفس الشكل مهما كان شكل قناع النظام.
 */
object IconCache {
    // الحجم بالبايت: ربع الـ heap على 16، بين 12 و32 ميجا (الأيقونة 160×160 ≈ 100 كيلو)
    private val maxBytes = (Runtime.getRuntime().maxMemory() / 16).toInt().coerceIn(12 shl 20, 32 shl 20)
    private val cache = object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = maxOf(1, value.width * value.height * 4)
    }

    // [tint] = 0 يعني أيقونة عادية، غير كده لون الأيقونات الـ themed (ARGB). بيدخل في مفتاح الكاش.
    private fun ck(key: String, tint: Int) = if (tint == 0) key else "$key|$tint"

    fun peek(key: String, tint: Int = 0): ImageBitmap? = cache.get(ck(key, tint))

    fun clear() = cache.evictAll()

    /** يمسح أيقونات تطبيق واحد بس (المفاتيح بالشكل pkg/activity). */
    fun evictPackage(pkg: String) {
        cache.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach { cache.remove(it) }
    }

    fun load(ctx: Context, key: String, tint: Int = 0): ImageBitmap {
        cache.get(ck(key, tint))?.let { return it }
        val pm = ctx.packageManager
        val drawable: Drawable = try {
            ComponentName.unflattenFromString(key)?.let { pm.getActivityIcon(it) } ?: pm.defaultActivityIcon
        } catch (e: Exception) {
            pm.defaultActivityIcon
        }
        val img = loadCustom(ctx, key) ?: fromPack(key) ?: render(drawable, tint = tint).let { orig ->
            // حزمة أيقونات مطبّقة بس ملهاش مدخل للتطبيق ده: نركّب الأصلية على خلفية الحزمة لو فيه
            (IconPacks.current?.let { IconPacks.fallback(it, key, orig) } ?: orig).asImageBitmap()
        }
        cache.put(ck(key, tint), img)
        return img
    }

    /** أيقونة التطبيق من حزمة الأيقونات المطبّقة (بدون هامش: أيقونات الحزم بتبقى ملو المربع). */
    private fun fromPack(key: String): ImageBitmap? {
        val pack = IconPacks.current ?: return null
        val d = IconPacks.drawableFor(pack, key) ?: return null
        return runCatching { render(d, pad = 0f).asImageBitmap() }.getOrNull()
    }

    // ---------- أيقونات مخصصة من الصور (بتتخزن في filesDir/icons وبتتغلب على أيقونة التطبيق) ----------
    private fun customDir(ctx: Context) = File(ctx.filesDir, "icons")

    private fun customFile(ctx: Context, key: String) =
        File(customDir(ctx), key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".png")

    fun hasCustom(ctx: Context, key: String): Boolean = customFile(ctx, key).exists()

    private fun loadCustom(ctx: Context, key: String): ImageBitmap? {
        val f = customFile(ctx, key)
        if (!f.exists()) return null
        return runCatching { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }.getOrNull()
    }

    /** بيقصّ الصورة مربع من النص ويصغّرها ويحفظها. بيرجّع false لو الصورة مش مقروءة. */
    fun saveCustom(ctx: Context, key: String, uri: Uri): Boolean = runCatching {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 640 && bounds.outHeight / sample > 640) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }!!
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = Bitmap.createScaledBitmap(square, 192, 192, true)
        val f = customFile(ctx, key)
        f.parentFile?.mkdirs()
        f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cache.snapshot().keys.filter { it == key || it.startsWith("$key|") }.forEach { cache.remove(it) }
        true
    }.getOrDefault(false)

    fun removeCustom(ctx: Context, key: String) {
        customFile(ctx, key).delete()
        cache.snapshot().keys.filter { it == key || it.startsWith("$key|") }.forEach { cache.remove(it) }
    }

    fun clearCustom(ctx: Context) {
        customDir(ctx).deleteRecursively()
        cache.evictAll()
    }

    private fun render(d: Drawable, px: Int = 160, tint: Int = 0, pad: Float = 0.08f): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && d is AdaptiveIconDrawable) {
            // الطبقة 108dp والمرئي منها 72dp في النص
            val layer = (px * 108f / 72f).toInt()
            val off = (px - layer) / 2
            // أندرويد 13+: لو التطبيق عنده طبقة monochrome نرسمها بلون التمييز على خلفية غامقة من نفس اللون
            val mono = if (tint != 0 && Build.VERSION.SDK_INT >= 33) d.monochrome else null
            if (mono != null) {
                c.drawColor(androidx.core.graphics.ColorUtils.blendARGB(tint, android.graphics.Color.BLACK, 0.82f))
                val m = mono.mutate()
                m.setTint(androidx.core.graphics.ColorUtils.blendARGB(tint, android.graphics.Color.WHITE, 0.55f))
                m.setBounds(off, off, off + layer, off + layer); m.draw(c)
                return bmp
            }
            d.background?.let { it.setBounds(off, off, off + layer, off + layer); it.draw(c) }
            d.foreground?.let { it.setBounds(off, off, off + layer, off + layer); it.draw(c) }
        } else {
            val inset = (px * pad).toInt()
            d.setBounds(inset, inset, px - inset, px - inset)
            d.draw(c)
        }
        return bmp
    }
}

/** بيتغير كل ما أيقونة مخصصة تتغير، عشان الواجهة تعيد تحميل الأيقونات. */
object IconRev {
    var rev by mutableIntStateOf(0)
}
