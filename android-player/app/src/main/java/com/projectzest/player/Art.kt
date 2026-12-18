package com.projectzest.player

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// الكاش بالحجم (بالبايت) مش بعدد الصور: صورة 640px بتاخد حوالي 1.6MB
private val artCache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt().coerceAtLeast(4 * 1024 * 1024)) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

/** غلاف الأغنية من MediaStore (null لو مفيش). */
fun loadArt(ctx: Context, t: Track, px: Int): Bitmap? {
    // بالـ uri مش الـ id: الملفات الخارجية (فتح من مدير الملفات) كلها id بتاعها -1
    val key = "${t.uri}:$px"
    artCache.get(key)?.let { return it }
    val bmp: Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 29) {
            ctx.contentResolver.loadThumbnail(t.uri, Size(px, px), null)
        } else {
            val u = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), t.albumId)
            ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) }
        }
    } catch (e: Exception) {
        null
    }
    if (bmp != null) artCache.put(key, bmp)
    return bmp
}

/** لون الغلاف الغالب (صورة صغيرة 64px من الكاش). null = مفيش غلاف أو غلاف رمادي. */
fun artTint(ctx: Context, t: Track): Int? {
    val bmp = loadArt(ctx, t, 64) ?: return null
    return try {
        val soft = if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return null else bmp
        val small = Bitmap.createScaledBitmap(soft, 24, 24, true)
        val px = IntArray(24 * 24)
        small.getPixels(px, 0, 24, 0, 0, 24, 24)
        dominantColor(px)
    } catch (e: Exception) {
        null
    }
}

@Composable
fun rememberArtTint(t: Track?): Color? {
    val ctx = LocalContext.current
    val raw = produceState<Color?>(null, t?.uri) {
        value = if (t == null) null else withContext(Dispatchers.IO) { artTint(ctx, t)?.let { Color(it) } }
    }.value
    return withContrastFloor(raw)
}

/**
 * غلاف الأغنية مع انتقال ناعم (crossfade) لما الأغنية تتغيّر.
 * [fadeMs] مدة الانتقال؛ 0 = من غير أنيميشن (صفوف القوائم).
 */
@Composable
fun ArtBox(t: Track?, px: Int, iconSize: Dp, modifier: Modifier, fadeMs: Int = 320) {
    val ctx = LocalContext.current
    val art = produceState<ImageBitmap?>(null, t?.uri, px) {
        value = if (t == null) null else withContext(Dispatchers.IO) { loadArt(ctx, t, px)?.asImageBitmap() }
    }.value
    Box(modifier.background(if (art == null) artFallbackBrush(t) else Aurora.Art), contentAlignment = Alignment.Center) {
        if (fadeMs <= 0) {
            ArtContent(art, iconSize, t)
        } else {
            // انتقال ناعم بين أغنية والتانية (والـ placeholder لو لسه بيتحمّل)
            Crossfade(targetState = t?.uri to art, animationSpec = tween(fadeMs), label = "artFade") { (_, bmp) ->
                ArtContent(bmp, iconSize, t)
            }
        }
    }
}

@Composable
private fun ArtContent(art: ImageBitmap?, iconSize: Dp, t: Track?) {
    val letter = t?.title?.firstOrNull { it.isLetterOrDigit() }?.uppercase()
    if (art != null) {
        Image(bitmap = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else if (letter != null) {
        androidx.compose.material3.Text(
            letter, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (iconSize.value * 1.3f).coerceAtLeast(18f).dp.toSp() },
        )
    } else {
        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(iconSize))
    }
}

private fun artHue(t: Track): Float {
    val seed = (t.album.ifBlank { t.title } + "|" + t.artist).hashCode()
    return (((seed % 360) + 360) % 360).toFloat()
}

private fun hsvColor(h: Float, sat: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h % 360f, sat, v)))

/** غلاف بديل بلون مشتق من اسم الأغنية/الفنان، فكل أغنية من غير غلاف ليها لون مختلف بدل البنفسجي الموحّد. */
fun artFallbackBrush(t: Track?): Brush {
    if (t == null) return Aurora.Art
    val hue = artHue(t)
    return Brush.linearGradient(listOf(hsvColor(hue, .55f, .85f), hsvColor(hue + 50f, .65f, .60f)))
}

/** لون الأغنية للخلفية: الغالب من الغلاف، وإلا نفس لون الغلاف البديل (فشاشة التشغيل متتغيّرش لونها عن القايمة). */
fun artFallbackColor(t: Track): Color = hsvColor(artHue(t), .60f, .78f)

@Composable
fun rememberTrackTint(t: Track?): Color? {
    val ctx = LocalContext.current
    val raw = produceState<Color?>(null, t?.uri) {
        value = if (t == null) null else withContext(Dispatchers.IO) { artTint(ctx, t)?.let { Color(it) } ?: artFallbackColor(t) }
    }.value
    return withContrastFloor(raw)
}

/** لون الغلاف بعد ما نضمن له تباين [MIN_UI_CONTRAST] على الخلفية الحالية (الداكنة/الفاتحة/AMOLED)، عشان شريط التقدّم والموجة يفضلوا باينين. */
@Composable
private fun withContrastFloor(raw: Color?): Color? {
    val bg = AuroraTone.base
    return remember(raw, bg) { raw?.let { Color(ensureContrast(it.toArgb(), bg.toArgb(), MIN_UI_CONTRAST)) } }
}
