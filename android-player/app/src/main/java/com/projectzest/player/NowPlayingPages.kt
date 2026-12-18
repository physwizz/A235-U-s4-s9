package com.projectzest.player

import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * صفحات شاشة التشغيل اللي بتتسحب جنب الغلاف: الغلاف | الكلمات | الطابور.
 */

/** سحب أفقي على العنوان = السابق/التالي (انتقلت من الغلاف عشان الغلاف بقى بيتسحب بين الصفحات). */
internal fun Modifier.swipeToSkip(onPrev: () -> Unit, onNext: () -> Unit): Modifier = pointerInput(Unit) {
    var dx = 0f
    detectHorizontalDragGestures(
        onDragStart = { dx = 0f },
        onHorizontalDrag = { _, d -> dx += d },
        onDragEnd = { if (dx > 140f) onPrev() else if (dx < -140f) onNext() },
    )
}

/** تابات صغيرة تحت الغلاف (الغلاف / الكلمات / الطابور): بتوضّح إن فيه صفحات وبتنقل بالضغط (وكمان لـ TalkBack). */
@Composable
internal fun NpPageTabs(current: Int, onPick: (Int) -> Unit) {
    val labels = listOf(R.string.np_page_cover, R.string.lyrics, R.string.queue)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        labels.forEachIndexed { i, res ->
            val sel = i == current
            Text(
                stringResource(res), color = if (sel) Aurora.Accent else Aurora.Sub, fontSize = ZestSize.body,
                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(Aurora.rPill))
                    .background(if (sel) Aurora.Accent.copy(alpha = .20f) else Color.Transparent)
                    .selectable(selected = sel, onClick = { onPick(i) }, role = Role.Tab)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** صفحة الكلمات: السطر الحالي متلوّن والقايمة بتمشي معاه؛ الضغط على سطر متوقّت بيروح له. */
@Composable
internal fun LyricsPage(lines: List<LyricLine>?, onSeekTo: (Long) -> Unit, big: Boolean = false, onImport: (() -> Unit)? = null) {
    var full by remember { mutableStateOf(false) }
    Box(if (big) Modifier.fillMaxSize() else Modifier.fillMaxSize().glass(Aurora.rArt)) {
        if (lines == null) {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lyrics, null, tint = Aurora.Sub, modifier = Modifier.size(32.dp))
                Text(stringResource(R.string.lyrics_none), color = Aurora.Text, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(stringResource(R.string.lyrics_none_hint), color = Aurora.Sub, fontSize = ZestSize.body, textAlign = TextAlign.Center)
                if (onImport != null) ActionChip(stringResource(R.string.lyrics_import), Icons.Rounded.FileDownload, Modifier.padding(top = 8.dp).widthIn(min = 200.dp)) { onImport() }
            }
        } else {
            val pos by PlayerBus.position.collectAsState()
            val idxNow by remember(lines) { derivedStateOf { currentLyricIndex(lines, pos) } }
            val listState = rememberLazyListState()
            // لو المستخدم سحب القايمة بإيده، التمرير التلقائي يستنى شوية عشان ما يخطفش القراية منه
            var holdUntil by remember { mutableLongStateOf(0L) }
            LaunchedEffect(listState) {
                listState.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) holdUntil = android.os.SystemClock.elapsedRealtime() + 4000L }
            }
            LaunchedEffect(idxNow, holdUntil) {
                if (idxNow >= 0) {
                    val wait = holdUntil - android.os.SystemClock.elapsedRealtime()
                    if (wait > 0) kotlinx.coroutines.delay(wait)
                    listState.animateScrollToItem((idxNow - 2).coerceAtLeast(0))
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(), state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            ) {
                itemsIndexed(lines) { i, line ->
                    val on = i == idxNow
                    Text(
                        line.text,
                        color = if (on) Aurora.Accent else if (idxNow < 0 && line.timeMs < 0) Aurora.Text else Aurora.Sub,
                        fontSize = if (big) (if (on) 30.sp else 22.sp) else (if (on) 20.sp else 16.sp),
                        lineHeight = if (big) 40.sp else 26.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        style = ContentDirStyle,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = line.timeMs >= 0) { onSeekTo(line.timeMs) },
                    )
                }
            }
            if (!big) IconButton(onClick = { full = true }, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(Icons.Rounded.Fullscreen, stringResource(R.string.lyrics), tint = Aurora.Sub)
            }
        }
    }
    if (full) androidx.compose.ui.window.Dialog(
        onDismissRequest = { full = false },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(AuroraTone.base)) {
            LyricsPage(lines, onSeekTo, big = true, onImport = onImport)
            IconButton(onClick = { full = false }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Aurora.Text)
            }
        }
    }
}

/** صفحة الطابور: الأغنية الحالية متلوّنة وبتفتح عليها، والضغط على أي أغنية بيقفز لها. "عرض الكل" بيفتح شاشة الطابور الكاملة (ترتيب/حذف). */
@Composable
internal fun QueuePage(ui: PlayerUi, onJump: (Int) -> Unit, onOpenFull: () -> Unit) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = ui.index.coerceAtLeast(0))
    var query by remember { mutableStateOf("") }
    // البحث بيتطبّق بعد ما تبطّل تكتب لحظة، عشان الطابور الطويل ما يتفلترش مع كل حرف
    var applied by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isBlank()) applied = "" else { kotlinx.coroutines.delay(180); applied = query }
    }
    val searching = applied.isNotBlank()
    // الأغاني اللي بتطابق البحث مع فهرسها الأصلي في الطابور (عشان القفز يروح للأغنية الصح)
    val shown = remember(ui.queue, applied) {
        if (applied.isBlank()) ui.queue.mapIndexed { i, t -> i to t }
        else buildList { ui.queue.forEachIndexed { i, t -> if (matches(applied, t.title, t.artist, t.album)) add(i to t) } }
    }
    LaunchedEffect(ui.index, searching) { if (ui.index >= 0 && !searching) listState.animateScrollToItem(ui.index) }
    Column(Modifier.fillMaxSize().glass(Aurora.rArt)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.queue), color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.title)
                Text(stringResource(R.string.n_songs, ui.queue.size), color = Aurora.Sub, fontSize = ZestSize.caption)
            }
            TextButton(onClick = onOpenFull) { Text(stringResource(R.string.see_all), color = Aurora.Accent) }
        }
        // خانة بحث صغيرة بتظهر بس لو الطابور طويل
        if (ui.queue.size >= QUEUE_SEARCH_MIN) {
            BasicTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                textStyle = TextStyle(color = Aurora.Text, fontSize = ZestSize.body, textDirection = TextDirection.Content),
                cursorBrush = SolidColor(Aurora.Accent),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(Aurora.rPill)).background(AuroraTone.fill).padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = Aurora.Sub, modifier = Modifier.size(18.dp))
                        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(stringResource(R.string.queue_search_hint), color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1)
                            inner()
                        }
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.clear), tint = Aurora.Sub, modifier = Modifier.size(18.dp))
                        }
                    }
                },
            )
        }
        if (searching && shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.queue_search_none), color = Aurora.Sub, fontSize = ZestSize.body)
            }
        } else LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            itemsIndexed(shown, key = { _, p -> p.first }) { _, (i, t) ->
                val cur = i == ui.index
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(Aurora.rMd))
                        .background(if (cur) Aurora.Accent.copy(alpha = .22f) else Color.Transparent)
                        .clickable { onJump(i) }.padding(start = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { QueueRowInfo(t, cur) }
            }
        }
    }
}

/** محتوى صف الطابور (غلاف + عنوان/فنان + مدة): مشترك بين صفحة الطابور في Now Playing وشاشة الطابور الكاملة. */
@Composable
internal fun RowScope.QueueRowInfo(t: Track, cur: Boolean) {
    ArtBox(t, 96, 22.dp, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), fadeMs = 0)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(t.title, color = if (cur) Aurora.Accent else Aurora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, fontSize = ZestSize.body, style = ContentDirStyle)
        Text(t.artist, color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle)
    }
    Text(formatTime(t.durationMs), color = Aurora.Sub, fontSize = ZestSize.caption)
}

/** أقل طول للطابور عشان تظهر خانة البحث. */
internal const val QUEUE_SEARCH_MIN = 12

/** كارت التلميح بتاع الإيماءات: بيظهر مرة واحدة على الغلاف، والضغط عليه يقفله. */
@Composable
internal fun GestureCoach(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Aurora.rLg)
    Column(
        modifier.fillMaxWidth(.92f).background(AuroraTone.base.copy(alpha = .94f), shape).glass(Aurora.rLg)
            .clickable(onClick = onDismiss).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.coach_title), color = Aurora.Text, fontWeight = FontWeight.Bold, fontSize = ZestSize.title)
        CoachRow(Icons.Rounded.Swipe, stringResource(R.string.coach_swipe_title))
        CoachRow(Icons.Rounded.Lyrics, stringResource(R.string.coach_pages))
        CoachRow(Icons.Rounded.TouchApp, stringResource(R.string.coach_double))
        CoachRow(Icons.Rounded.VolumeUp, stringResource(R.string.coach_volume))
        Text(
            stringResource(R.string.coach_dismiss), color = Aurora.Accent, fontWeight = FontWeight.SemiBold, fontSize = ZestSize.body,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
private fun CoachRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Aurora.Accent, modifier = Modifier.size(20.dp))
        Text(text, color = Aurora.Text, fontSize = ZestSize.body, modifier = Modifier.padding(start = 12.dp))
    }
}
