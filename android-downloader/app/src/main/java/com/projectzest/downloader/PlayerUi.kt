package com.projectzest.downloader

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import android.media.AudioManager
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** شريط مشغّل صغير فوق شريط التنقل: بيظهر لما يكون فيه حاجة شغّالة أو واقفة مؤقتًا. */
@Composable
fun MiniPlayer() {
    val item = PlaybackHub.current ?: return
    val ctx = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().clickable { PlaybackHub.expanded = true }) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RemoteImage(item.thumbnail, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), placeholder = if (item.kind == Kind.AUDIO) Icons.Rounded.MusicNote else Icons.Rounded.Videocam)
            Column(Modifier.weight(1f)) {
                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                item.uploader?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            IconButton({ PlaybackHub.toggle() }) {
                Icon(if (PlaybackHub.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(if (PlaybackHub.playing) R.string.pause else R.string.resume))
            }
            IconButton({ PlaybackHub.stop(ctx) }) { Icon(Icons.Rounded.Close, stringResource(R.string.player_close)) }
        }
    }
}

/** المشغّل بالشاشة الكاملة (فيديو أو غلاف الأغنية + شريط التقدّم والتحكم). */
@Composable
fun FullPlayer() {
    val item = PlaybackHub.current
    if (!PlaybackHub.expanded || item == null) return
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        while (true) { PlaybackHub.refresh(); delay(500) }
    }
    var locked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(
        onDismissRequest = { if (!locked) PlaybackHub.expanded = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val bg = MaterialTheme.colorScheme.background
        var coverArgb by remember(item.thumbnail) { mutableStateOf<Int?>(null) }
        LaunchedEffect(item.thumbnail) {
            coverArgb = item.thumbnail?.let { u -> withContext(Dispatchers.IO) { ImageCache.load(u, 64)?.let { ImageCache.averageColor(it) } } }
        }
        val tint by animateColorAsState(coverArgb?.let { Color(it) } ?: bg, tween(600), label = "coverTint")
        Surface(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.42f), bg))), color = Color.Transparent) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ PlaybackHub.expanded = false }) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.player_collapse)) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ locked = true }) { Icon(Icons.Rounded.Lock, stringResource(R.string.player_lock)) }
                    if (item.kind == Kind.VIDEO) IconButton({
                        val at = PlaybackHub.playerOrNull()?.currentPosition ?: 0L
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { saveFrame(ctx, item, at) }
                            Toast.makeText(ctx, if (ok) R.string.saved_ok else R.string.save_failed, Toast.LENGTH_SHORT).show()
                        }
                    }) { Icon(Icons.Rounded.CameraAlt, stringResource(R.string.player_shot)) }
                    IconButton({ openItemExternally(ctx, item) }) { Icon(Icons.Rounded.OpenInNew, stringResource(R.string.player_open_with)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (item.kind == Kind.VIDEO) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { c ->
                                PlayerView(c).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    player = PlaybackHub.playerOrNull()
                                }
                            },
                            onRelease = { it.player = null },
                        )
                        SwipeControls()
                    } else {
                        RemoteImage(item.thumbnail, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)), placeholder = Icons.Rounded.MusicNote)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    item.uploader?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                var drag by remember { mutableStateOf<Float?>(null) }
                val frac = drag ?: PlaybackLogic.fraction(PlaybackHub.positionMs, PlaybackHub.durationMs)
                Slider(
                    value = frac,
                    onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let { PlaybackHub.seekToFraction(it) }; drag = null },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(PlaybackLogic.clock(drag?.let { (PlaybackHub.durationMs * it).toLong() } ?: PlaybackHub.positionMs), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(PlaybackLogic.clock(PlaybackHub.durationMs), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    ZestChip(
                        PlaybackHub.speed != 1f, { PlaybackHub.cycleSpeed() }, { Text(PlaybackLogic.speedLabel(PlaybackHub.speed)) },
                        Modifier.semantics { contentDescription = ctx.getString(R.string.player_speed) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, Modifier.size(18.dp)) },
                    )
                    IconButton({ PlaybackHub.prev() }) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.player_prev), Modifier.size(32.dp)) }
                    IconButton({ PlaybackHub.toggle() }, Modifier.size(64.dp)) {
                        Icon(
                            if (PlaybackHub.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (PlaybackHub.playing) R.string.pause else R.string.resume), Modifier.size(48.dp),
                        )
                    }
                    IconButton({ PlaybackHub.next() }, enabled = PlaybackHub.hasNext) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.player_next), Modifier.size(32.dp)) }
                    IconButton({ PlaybackHub.stop(ctx) }) { Icon(Icons.Rounded.Close, stringResource(R.string.player_close)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ PlaybackHub.seekBy(-10_000L) }) { Icon(Icons.Rounded.Replay10, stringResource(R.string.seek_back_10)) }
                    if (PlaybackHub.sleepMin == 0) IconButton({ PlaybackHub.cycleSleep() }) {
                        Icon(Icons.Rounded.Bedtime, stringResource(R.string.sleep_off))
                    } else ZestChip(
                        true, { PlaybackHub.cycleSleep() }, { Text(stringResource(R.string.sleep_min, PlaybackHub.sleepMin)) },
                        leadingIcon = { Icon(Icons.Rounded.Bedtime, null, Modifier.size(18.dp)) },
                    )
                    ZestChip(
                        PlaybackHub.abA >= 0, { PlaybackHub.pressAb() },
                        {
                            Text(
                                when {
                                    PlaybackHub.abB >= 0 -> "A-B ✓"
                                    PlaybackHub.abA >= 0 -> "A… B"
                                    else -> "A-B"
                                },
                            )
                        },
                        Modifier.semantics { contentDescription = ctx.getString(R.string.player_ab_loop) },
                        leadingIcon = { Icon(Icons.Rounded.Repeat, null, Modifier.size(18.dp)) },
                    )
                    IconButton({ PlaybackHub.seekBy(10_000L) }) { Icon(Icons.Rounded.Forward10, stringResource(R.string.seek_fwd_10)) }
                }
            }
            if (locked) Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { locked = false }) },
                contentAlignment = Alignment.TopCenter,
            ) { Text(stringResource(R.string.player_unlock_hint), Modifier.padding(top = 56.dp)) }
        }
    }
}

/** فوق الفيديو: سحب رأسي في النص الشمال = السطوع (للمشغّل بس)، وفي اليمين = صوت الوسائط. */
@Composable
private fun SwipeControls() {
    val ctx = LocalContext.current
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    var hint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(hint) { if (hint != null) { delay(900); hint = null } }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var left = true
            var start = 0f
            var up = 0f
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            detectVerticalDragGestures(
                onDragStart = { at ->
                    left = at.x < size.width / 2
                    up = 0f
                    start = if (left) window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                    else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                },
                onVerticalDrag = { _, dy ->
                    up -= dy
                    val level = SwipeLogic.level(start, up, size.height)
                    if (left) window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = level.coerceAtLeast(0.01f) } }
                    else runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).roundToInt(), 0) }
                    hint = (if (left) "☀ " else "🔊 ") + (level * 100).roundToInt() + "%"
                },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        hint?.let { Surface(shape = RoundedCornerShape(8.dp)) { Text(it, Modifier.padding(12.dp)) } }
    }
}

/** الفريم اللي عند الوقت ده → Pictures/<المجلد الأساسي>. */
private fun saveFrame(ctx: Context, item: DownloadItem, atMs: Long): Boolean {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(ctx, Uri.parse(item.savedUri))
        val frame = r.getFrameAtTime(atMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: return false
        val bytes = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val root = RootFolderLogic.resolve(ctx.getSharedPreferences("app", 0).getString("rootFolder", null))
        val name = FormatLogic.safeFileName(item.title, 90) + " [" + PlaybackLogic.clock(atMs).replace(':', '.') + "].jpg"
        MediaSaver.saveSmall(ctx, bytes, true, root, name, "image/jpeg") != null
    } catch (_: Exception) {
        false
    } finally {
        runCatching { r.release() }
    }
}
