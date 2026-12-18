package com.projectzest.site

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray

/** One community project, added from the admin panel (GET /projects). */
data class CommunityProject(
    val id: String, val title: String, val description: String, val url: String,
    val image: String, val author: String, val tag: String, val date: Long,
)

object Community {
    private const val CACHE_KEY = "projectsCache"

    internal fun parse(text: String): List<CommunityProject> {
        val a = JSONArray(text)
        val out = ArrayList<CommunityProject>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val url = o.optString("url")
            if (!url.startsWith("https://")) continue
            val img = o.optString("image")
            out += CommunityProject(
                id = o.optString("id"), title = o.optString("title"), description = o.optString("description"),
                url = url, image = if (img.startsWith("https://")) img else "",
                author = o.optString("author"), tag = o.optString("tag"), date = o.optLong("date"),
            )
        }
        return out
    }

    /** The list saved by the last successful fetch, so the screen is not empty offline. */
    fun cached(ctx: android.content.Context): List<CommunityProject> = try {
        Settings.get(ctx).getString(CACHE_KEY, null)?.let { parse(it) } ?: emptyList()
    } catch (_: Exception) { emptyList() }

    suspend fun fetch(ctx: android.content.Context): Res<List<CommunityProject>> = withContext(Dispatchers.IO) {
        try {
            Http.client.newCall(Request.Builder().url("${Cfg.API}/projects").header("Cache-Control", "no-cache").build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) return@withContext Res.Err(r.code, body)
                val list = parse(body)
                if (body.length < 400_000) Settings.get(ctx).edit().putString(CACHE_KEY, body).apply()
                Res.Ok(list)
            }
        } catch (e: Exception) { Res.Err(0, e.message ?: "network") }
    }

    /** Small cover loader (no image library in the app): downloads with OkHttp and shrinks while decoding. */
    suspend fun loadImage(url: String, maxWidth: Int = 900): Bitmap? = withContext(Dispatchers.IO) {
        try {
            Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext null
                val bytes = r.body?.bytes() ?: return@withContext null
                if (bytes.size > 6_000_000) return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (_: Exception) { null }
    }
}

@Composable
private fun ProjectCover(url: String) {
    val bmp by produceState<Bitmap?>(null, url) { value = Community.loadImage(url) }
    bmp?.let {
        Image(
            it.asImageBitmap(), null,
            Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

/** Projects made by the community. The list is managed from the admin panel ("Community Projects"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommunityScreen() {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(Community.cached(ctx)) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        loading = true
        when (val r = Community.fetch(ctx)) {
            is Res.Ok -> { items = r.value; failed = false }
            is Res.Err -> failed = true
        }
        loading = false
        refreshing = false
    }
    Page(refreshing = refreshing, onRefresh = { refreshing = true; attempt++ }) {
        Title(stringResource(R.string.community_title))
        Muted(stringResource(R.string.community_intro))
        if (loading && items.isEmpty()) SkeletonCards()
        else if (items.isEmpty()) {
            if (failed) ZErrorRetry(stringResource(R.string.community_error), stringResource(R.string.community_retry)) { attempt++ }
            else ZEmpty(stringResource(R.string.community_empty))
        } else if (failed) Muted(stringResource(R.string.community_offline))
        items.forEach { p ->
            GlassCard {
                if (p.image.isNotEmpty()) ProjectCover(p.image)
                if (p.tag.isNotBlank()) FlowRow { Pill(p.tag) }
                Text(p.title, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold)
                if (p.author.isNotBlank()) Muted(stringResource(R.string.community_by, p.author))
                if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(shape = RoundedCornerShape(16.dp), onClick = { ctx.openUrl(p.url) }) { Text(stringResource(R.string.community_open)) }
                    OutlinedButton(border = glassBorder(), shape = RoundedCornerShape(16.dp), onClick = { ctx.shareText("${p.title}\n${p.url}") }) { Text(stringResource(R.string.community_share)) }
                }
            }
        }
    }
}
