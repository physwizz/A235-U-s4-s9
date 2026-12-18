package com.projectzest.player

import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.alpha
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun TrackRow(t: Track, current: Boolean, store: Store, act: LibActions, onClick: () -> Unit, extra: List<Pair<String, () -> Unit>> = emptyList(), playing: Boolean = false, hint: String? = null, selecting: Boolean = false, selected: Boolean = false, onSelect: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fav = t.id in store.favorites
    val unknownArtist = stringResource(R.string.unknown_artist)
    val artistText = if (t.artist == unknownArtist && t.folder.isNotBlank()) folderName(t.folder) else t.artist
    // صف من غير كارت/إطار: فاصل رفيع بس. الأغنية الشغالة بس هي اللي ليها خلفية + شريط جانبي + equalizer على الغلاف
    val accent = Aurora.Accent
    val rowShape = RoundedCornerShape(Aurora.rMd)
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { haptic(); act.playNext(t); false }   // false = الصف يرجع مكانه
            SwipeToDismissBoxValue.EndToStart -> { haptic(); act.addToQueue(t); false }
            else -> false
        }
    })
    SwipeToDismissBox(
        state = swipe,
        modifier = Modifier.clip(rowShape),
        enableDismissFromStartToEnd = !selecting,
        enableDismissFromEndToStart = !selecting,
        backgroundContent = {
            val dir = swipe.dismissDirection
            if (dir != SwipeToDismissBoxValue.Settled) {
                val px = runCatching { kotlin.math.abs(swipe.requireOffset()) }.getOrDefault(0f)
                val toStart = dir == SwipeToDismissBoxValue.StartToEnd
                Box(Modifier.fillMaxSize(), contentAlignment = if (toStart) Alignment.CenterStart else Alignment.CenterEnd) {
                    Box(
                        Modifier.fillMaxHeight().width(with(LocalDensity.current) { px.toDp() })
                            .background(if (toStart) Color(0xFF2E7D5B).copy(alpha = .72f) else Aurora.Accent.copy(alpha = .62f))
                            .padding(horizontal = 16.dp),
                        contentAlignment = if (toStart) Alignment.CenterStart else Alignment.CenterEnd,
                    ) {
                        Icon(
                            if (toStart) Icons.Rounded.PlaylistPlay else Icons.Rounded.QueueMusic,
                            stringResource(if (toStart) R.string.play_next else R.string.add_to_queue),
                            tint = Aurora.Text, modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        },
    ) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (selected) accent.copy(alpha = .26f) else if (current) accent.copy(alpha = .14f) else Color.Transparent)
            .combinedClickable(onClick = if (selecting) onSelect else onClick, onLongClick = { haptic(); if (selecting) onSelect() else menu = true })
            .heightIn(min = 64.dp)
            .padding(start = 8.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // الضغط على الغلاف بيبدأ التحديد المتعدد
        val selectDesc = stringResource(R.string.select_song) + ": " + t.title
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(Aurora.rSm))
                .toggleable(value = selected, role = Role.Checkbox, onValueChange = { haptic(); onSelect() })
                .semantics { contentDescription = selectDesc },
            contentAlignment = Alignment.Center,
        ) {
            ArtBox(t, 96, 10.dp, Modifier.fillMaxSize(), fadeMs = 0)
            if (selected) Box(Modifier.fillMaxSize().background(accent.copy(alpha = .8f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = if (AuroraMode.light) Color.White else Aurora.Bg)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            // سطرين عشان نوع النسخة (Slowed / Reverb) ما يتقطعش
            Text(
                t.title, color = Aurora.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold, fontSize = ZestSize.title, style = ContentDirStyle,
            )
            Text(artistText + " · " + formatTime(t.durationMs), color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            if (hint != null) Text(hint, color = Aurora.Sub.copy(alpha = .75f), fontSize = ZestSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, style = ContentDirStyle)
        }
        if (fav) Icon(Icons.Rounded.Favorite, null, tint = Pink, modifier = Modifier.padding(end = 6.dp).size(16.dp))
        if (current) EqBars(animate = playing, color = Aurora.Accent, modifier = Modifier.padding(end = 4.dp))
        if (!selecting) HeaderIcon(Icons.Rounded.MoreVert, stringResource(R.string.more), Aurora.Sub) { menu = true }
        else Spacer(Modifier.width(12.dp))
    }
    }
    if (menu) {
        val sPlayNext = stringResource(R.string.play_next)
        val sQueue = stringResource(R.string.add_to_queue)
        val sFav = stringResource(if (fav) R.string.remove_from_favorites else R.string.add_to_favorites)
        val sPlaylist = stringResource(R.string.add_to_playlist)
        val sArtist = stringResource(R.string.go_to_artist)
        val sAlbum = stringResource(R.string.go_to_album)
        val sShare = stringResource(R.string.share_song)
        val sDetails = stringResource(R.string.details)
        val sSelect = stringResource(R.string.select_song)
        val sDelete = stringResource(R.string.delete_song)
        val msgCtx = androidx.compose.ui.platform.LocalContext.current
        ActionSheet(
            onDismiss = { menu = false },
            header = { TrackSheetHeader(t) },
            actions = buildList {
                add(SheetAction(Icons.Rounded.SkipNext, sPlayNext) { act.playNext(t) })
                add(SheetAction(Icons.Rounded.CheckCircle, sSelect) { onSelect() })
                add(SheetAction(Icons.Rounded.QueueMusic, sQueue) { act.addToQueue(t) })
                add(SheetAction(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, sFav, tint = if (fav) Pink else null) { toggleFavWithUndo(msgCtx, store, t.id) })
                add(SheetAction(Icons.Rounded.Add, sPlaylist) { picker = true })
                if (t.artist.isNotBlank() && t.id >= 0) add(SheetAction(Icons.Rounded.Person, sArtist) { act.openDetail(Detail(DetailKind.ARTIST, t.artist, t.artist)) })
                if (t.albumId > 0 && t.id >= 0) add(SheetAction(Icons.Rounded.Album, sAlbum) { act.openDetail(Detail(DetailKind.ALBUM, t.albumKey, t.album)) })
                add(SheetAction(Icons.Rounded.Share, sShare) {
                    try {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "audio/*"
                            putExtra(android.content.Intent.EXTRA_STREAM, t.uri)
                            clipData = android.content.ClipData.newRawUri("", t.uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(android.content.Intent.createChooser(send, t.title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { /* مفيش تطبيق يستقبل أو الملف اتمسح */ }
                })
                add(SheetAction(Icons.Rounded.Info, sDetails) { details = true })
                if (t.id >= 0 && UiPrefs.deleteAction) add(SheetAction(Icons.Rounded.DeleteForever, sDelete, tint = Aurora.Pink) {
                    // أندرويد 10+ النظام بيعرض نافذة تأكيد بنفسه، فمنكررهاش
                    if (android.os.Build.VERSION.SDK_INT >= 29) act.deleteTrack(t) else confirmDelete = true
                })
                extra.forEach { (label, action) -> add(SheetAction(Icons.Rounded.Delete, label) { action() }) }
            },
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.delete_song_q, t.title), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = { Text(stringResource(R.string.delete_song_msg)) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; act.deleteTrack(t) }) { Text(stringResource(R.string.delete_confirm), color = Aurora.Pink) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (details) AlertDialog(
        onDismissRequest = { details = false },
        confirmButton = { TextButton(onClick = { details = false }) { Text(stringResource(R.string.detail_close)) } },
        title = { Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DetailLine(stringResource(R.string.detail_artist), t.artist)
                DetailLine(stringResource(R.string.detail_album), t.album)
                DetailLine(stringResource(R.string.detail_album_artist), t.albumArtist)
                DetailLine(stringResource(R.string.detail_year), if (t.year > 0) t.year.toString() else "")
                DetailLine(stringResource(R.string.detail_duration), if (t.durationMs > 0) formatTime(t.durationMs) else "")
                DetailLine(stringResource(R.string.detail_format), fileExt(t.path))
                DetailLine(
                    stringResource(R.string.detail_added),
                    if (t.addedAt > 0) java.text.DateFormat.getDateInstance().format(java.util.Date(t.addedAt * 1000)) else "",
                )
                run {
                    val plays = store.counts.count(t.id)
                    val last = store.counts.lastPlayed(t.id)
                    DetailLine(
                        stringResource(R.string.detail_plays),
                        when {
                            plays <= 0 -> stringResource(R.string.plays_never)
                            last > 0 -> stringResource(R.string.plays_n_last, plays, android.text.format.DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString())
                            else -> stringResource(R.string.plays_n, plays)
                        },
                    )
                }
                DetailLine(stringResource(R.string.detail_folder), t.folder)
                DetailLine(stringResource(R.string.detail_path), t.path)
            }
        },
    )
    if (picker) PlaylistPicker(store, onPick = { n -> store.addToPlaylist(n, t.id); picker = false }, onDismiss = { picker = false })
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TrackList(tracks: List<Track>, ui: PlayerUi, store: Store, act: LibActions, extra: (Track) -> List<Pair<String, () -> Unit>> = { emptyList() }, scrollLabel: ((Int, Track) -> String)? = null, onBrowse: (() -> Unit)? = null, letterSections: Boolean = false, emptyText: String? = null) {
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = Aurora.Sub.copy(alpha = .7f), modifier = Modifier.size(48.dp))
                Text(emptyText ?: stringResource(R.string.nothing_here), color = Aurora.Sub, fontSize = ZestSize.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (onBrowse != null) ActionChip(stringResource(R.string.browse_songs), Icons.Rounded.MusicNote, Modifier.widthIn(min = 180.dp), filled = true) { onBrowse() }
            }
        }
        return
    }
    val listState = rememberLazyListState()
    val hints by produceState(emptyMap<Long, String>(), tracks) {
        value = withContext(Dispatchers.Default) { duplicateHints(tracks) }
    }
    // أقسام أبجدية بعناوين ثابتة (بس لما الترتيب بالعنوان/الفنان): [حرف، أول أغنية، آخر أغنية + 1]
    val sections = remember(tracks, letterSections) {
        if (!letterSections || scrollLabel == null) emptyList<Triple<String, Int, Int>>()
        else buildList {
            var start = 0
            while (start < tracks.size) {
                val letter = scrollLabel(start, tracks[start])
                var end = start + 1
                while (end < tracks.size && scrollLabel(end, tracks[end]) == letter) end++
                add(Triple(letter, start, end))
                start = end
            }
        }
    }
    val sectioned = sections.size > 1
    // رقم صف الـ LazyColumn لكل أغنية، ورقم الأغنية لكل صف (العناوين بتزوّد صف قبل أغانيها)
    val rowOfTrack = remember(sections, tracks.size) {
        IntArray(tracks.size).also { arr -> sections.forEachIndexed { si, sec -> for (i in sec.second until sec.third) arr[i] = i + si + 1 } }
    }
    val trackOfRow = remember(sections, tracks.size) {
        IntArray(tracks.size + sections.size).also { arr ->
            sections.forEachIndexed { si, sec ->
                arr[sec.second + si] = sec.second
                for (i in sec.second until sec.third) arr[i + si + 1] = i
            }
        }
    }
    val curTrack = remember(tracks, ui.current?.id) { tracks.indexOfFirst { it.id == ui.current?.id } }
    val curIdx = if (curTrack >= 0 && sectioned) rowOfTrack[curTrack] else curTrack
    // الأغنية الشغالة بره الجزء الظاهر (أو مستخبية ورا الدوك)
    val curHidden by remember(curIdx) {
        derivedStateOf {
            val info = listState.layoutInfo
            val bottom = info.viewportEndOffset - info.afterContentPadding
            curIdx >= 0 && info.visibleItemsInfo.none { it.index == curIdx && it.offset < bottom }
        }
    }
    // الأغنية الشغالة فوق الجزء الظاهر ولا تحته؟ (بيحدد اتجاه السهم)
    val curAbove by remember(curIdx) { derivedStateOf { curIdx < listState.firstVisibleItemIndex } }
    val jumpDesc = stringResource(R.string.jump_to_current)
    val liveDock = LocalDockLive.current
    val listPad = LocalListBottomPad.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf(emptySet<Long>()) }
    var pickForSelection by remember { mutableStateOf(false) }
    val chosen = remember(tracks, selection) { tracks.filter { it.id in selection } }
    val selecting = chosen.isNotEmpty()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.activity.compose.BackHandler(selecting) { selection = emptySet() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(1.dp),
            contentPadding = PaddingValues(top = LocalListTopPad.current, bottom = LocalListBottomPad.current),
        ) {
            val trackRow: @Composable (Int) -> Unit = { i ->
                val t = tracks[i]
                val isCur = ui.current?.id == t.id
                TrackRow(t, isCur, store, act, onClick = { act.play(tracks, i) }, extra = extra(t), playing = isCur && ui.playing, hint = hints[t.id],
                    selecting = selecting, selected = t.id in selection,
                    onSelect = { selection = if (t.id in selection) selection - t.id else selection + t.id })
            }
            if (sectioned) {
                sections.forEach { (letter, start, end) ->
                    stickyHeader(key = "sec_${start}_$letter") { SectionHeader(letter) }
                    items(end - start, key = { tracks[start + it].id }) { k ->
                        Box(Modifier.animateItem().fillMaxWidth()) { trackRow(start + k) }
                    }
                }
            } else {
                itemsIndexed(tracks, key = { _, t -> t.id }) { i, _ ->
                    Box(Modifier.animateItem().fillMaxWidth()) { trackRow(i) }
                }
            }
        }
        if (scrollLabel != null && tracks.size > 25) {
            if (sectioned) {
                FastScrollBar(listState, tracks.size + sections.size) { r ->
                    val ti = (trackOfRow.getOrNull(r) ?: r).coerceIn(0, tracks.size - 1)
                    scrollLabel(ti, tracks[ti])
                }
            } else FastScrollBar(listState, tracks.size) { i -> scrollLabel(i, tracks[i.coerceIn(0, tracks.size - 1)]) }
        }
        if (selecting) Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = LocalListBottomPad.current + 8.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(DockSurface)
                .border(1.dp, AuroraTone.edge, RoundedCornerShape(24.dp)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(Icons.Rounded.Close, stringResource(R.string.cancel), Aurora.Sub) { selection = emptySet() }
            Text(stringResource(R.string.n_selected, chosen.size), color = Aurora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconBtn(Icons.Rounded.SelectAll, stringResource(R.string.select_all), Aurora.Sub) { selection = tracks.mapTo(HashSet()) { it.id } }
            IconBtn(Icons.Rounded.QueueMusic, stringResource(R.string.add_to_queue), Aurora.Accent) { act.addAllToQueue(chosen); selection = emptySet() }
            IconBtn(Icons.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist), Aurora.Accent) { pickForSelection = true }
        }
        if (pickForSelection) PlaylistPicker(store, onPick = { n ->
            store.addAllToPlaylist(n, chosen.map { it.id })
            ZestMsg.show(ctx, ctx.getString(R.string.added_n_to_playlist, chosen.size, n))
            pickForSelection = false
            selection = emptySet()
        }, onDismiss = { pickForSelection = false })
        // pill صغيرة على اليمين فوق الـ mini player: سهم ↑/↓ حسب مكان الأغنية الشغالة، وتختفي لو ظاهرة
        androidx.compose.animation.AnimatedVisibility(
            visible = UiPrefs.locatePill && curHidden && !selecting,
            // بتمشي مع الدوك الحي: لما شريط التنقل يستخبى مع التمرير الـ pill بتنزل معاه بدل ما تفضل عايمة فوق
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp).offset {
                val live = liveDock?.intValue ?: 0
                val base = if (live > 0) live + 8.dp.roundToPx() else listPad.roundToPx()
                IntOffset(0, -(base + 8.dp.roundToPx()))
            },
            enter = androidx.compose.animation.fadeIn(tween(160)) + androidx.compose.animation.slideInVertically(tween(160)) { if (curAbove) -it / 2 else it / 2 },
            exit = androidx.compose.animation.fadeOut(tween(120)),
        ) {
            val pillShape = RoundedCornerShape(50)
            Row(
                Modifier.clip(pillShape).background(Aurora.Accent.copy(alpha = .94f))
                    .clickable { scope.launch { listState.animateScrollToItem((curIdx - 2).coerceAtLeast(0)) } }
                    .semantics { contentDescription = jumpDesc }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tint = if (AuroraMode.light) Color.White else Aurora.Bg
                Icon(if (curAbove) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = tint, modifier = Modifier.size(20.dp))
                Icon(Icons.Rounded.GraphicEq, null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** عنوان قسم (حرف) بيفضل ثابت فوق القايمة لحد ما القسم اللي بعده يزقّه. */
@Composable
private fun SectionHeader(letter: String) {
    Box(Modifier.fillMaxWidth().background(AuroraTone.base.copy(alpha = .96f)).padding(horizontal = ZestSpace.l, vertical = ZestSpace.xs)) {
        Text(letter, color = Aurora.Accent, fontSize = ZestSize.body, fontWeight = FontWeight.Bold)
    }
}

/** شريط سحب سريع: بيظهر وقت التمرير، اسحب المقبض وهيظهر حرف/رقم المكان. */
@Composable
fun BoxScope.FastScrollBar(state: LazyListState, count: Int, label: (Int) -> String) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var heightPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visible = true else { delay(1200); visible = false }
    }
    val fade by animateFloatAsState(if (visible) 1f else 0f, tween(220), label = "fastScroll")
    val thumbPx = with(density) { 48.dp.toPx() }
    val topPx = with(density) { LocalListTopPad.current.toPx() }
    val botPx = with(density) { LocalListBottomPad.current.toPx() }
    val travel = (heightPx - topPx - botPx - thumbPx).coerceAtLeast(1f)
    val denom = (count - 1).coerceAtLeast(1)
    val frac = if (dragging) dragFrac else (state.firstVisibleItemIndex.toFloat() / denom).coerceIn(0f, 1f)
    val y = (topPx + frac * travel).roundToInt()
    Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(1.dp).onSizeChanged { heightPx = it.height })
    if (fade > 0.02f) {
        Box(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.width(22.dp).height(48.dp)
                .pointerInput(count, heightPx) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true; dragFrac = (state.firstVisibleItemIndex.toFloat() / denom).coerceIn(0f, 1f) },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            dragFrac = (dragFrac + amount / travel).coerceIn(0f, 1f)
                            val idx = (dragFrac * (count - 1)).roundToInt()
                            scope.launch { state.scrollToItem(idx) }
                        },
                    )
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.padding(end = 3.dp).width(5.dp).height(40.dp).alpha(fade).clip(RoundedCornerShape(3.dp)).background(Aurora.Accent))
        }
        if (dragging) {
            val idx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
            Box(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(-with(density) { 36.dp.roundToPx() }, y) }
                    .size(48.dp).clip(RoundedCornerShape(14.dp)).background(Aurora.Accent),
                contentAlignment = Alignment.Center,
            ) { Text(label(idx), color = Color.White, fontSize = ZestSize.section, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

@Composable
fun GroupRow(title: String, subtitle: String, art: Track?, icon: ImageVector? = null, onDelete: (() -> Unit)? = null, onRename: (() -> Unit)? = null, onHide: (() -> Unit)? = null, onShuffle: (() -> Unit)? = null, large: Boolean = false, iconTint: Color? = null, onClick: () -> Unit) {
    val box = if (large) 64.dp else 48.dp
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Aurora.rSm))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = if (large) 12.dp else 10.dp, bottom = if (large) 12.dp else 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val boxBg = if (iconTint != null) Modifier.background(AuroraTone.fill) else Modifier.background(Aurora.Art)
            Box(Modifier.size(box).clip(RoundedCornerShape(if (large) 16.dp else 12.dp)).then(boxBg), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconTint ?: Color.White, modifier = Modifier.size(if (large) 28.dp else 22.dp))
            }
        } else {
            ArtBox(art, if (large) 192 else 96, if (large) 16.dp else 12.dp, Modifier.size(box).clip(RoundedCornerShape(if (large) 16.dp else 12.dp)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = Aurora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = ZestSize.title, style = ContentDirStyle)
            Text(subtitle, color = Aurora.Sub, fontSize = ZestSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (onShuffle != null) IconBtn(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), Aurora.Sub) { onShuffle() }
        if (onRename != null) IconBtn(Icons.Rounded.Edit, stringResource(R.string.rename_playlist), Aurora.Sub) { onRename() }
        if (onHide != null) IconBtn(Icons.Rounded.VisibilityOff, stringResource(R.string.exclude_folder), Aurora.Sub) { onHide() }
        if (onDelete != null) IconBtn(Icons.Rounded.Delete, stringResource(R.string.delete_playlist), Aurora.Sub) { onDelete() } else Spacer(Modifier.size(12.dp))
    }
}

/** سطر في نافذة تفاصيل الأغنية (بيتخفي لو القيمة فاضية). */
@Composable
internal fun DetailLine(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(label, color = Aurora.Sub, fontSize = ZestSize.caption)
        Text(value, color = Aurora.Text, fontSize = ZestSize.body)
    }
}

/** equalizer صغير: 3 أعمدة بتتحرك لما الأغنية شغالة، وبتثبت لما تتوقف. */
@Composable
fun EqBars(animate: Boolean, color: Color = Color.White, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    if (animate && !reduce) {
        val t = rememberInfiniteTransition(label = "eq")
        val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "eqA")
        val b by t.animateFloat(1f, 0.3f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse), label = "eqB")
        val c by t.animateFloat(0.4f, 0.95f, infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse), label = "eqC")
        EqRow(a, b, c, color, modifier)
    } else {
        EqRow(0.45f, 0.45f, 0.45f, color, modifier)
    }
}

@Composable
private fun EqRow(a: Float, b: Float, c: Float, color: Color, modifier: Modifier) {
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.5.dp), verticalAlignment = Alignment.Bottom) {
        listOf(a, b, c).forEach { f ->
            Box(Modifier.width(3.dp).fillMaxHeight(f).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/** صف بيتسحب لاتجاهين (من غير حذف الصف): [onStart] ناحية البداية، [onEnd] ناحية النهاية. الصف بيرجع مكانه بعد السحبة. */
@Composable
fun SwipeActionRow(
    onStart: () -> Unit, onEnd: () -> Unit,
    startIcon: ImageVector, endIcon: ImageVector, startDesc: String, endDesc: String,
    startColor: Color, endColor: Color, shape: RoundedCornerShape = RoundedCornerShape(Aurora.rMd),
    content: @Composable () -> Unit,
) {
    val haptic = rememberHaptic()
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { haptic(); onStart(); false }
            SwipeToDismissBoxValue.EndToStart -> { haptic(); onEnd(); false }
            else -> false
        }
    })
    SwipeToDismissBox(
        state = swipe,
        modifier = Modifier.clip(shape),
        backgroundContent = {
            val dir = swipe.dismissDirection
            if (dir != SwipeToDismissBoxValue.Settled) {
                val px = runCatching { kotlin.math.abs(swipe.requireOffset()) }.getOrDefault(0f)
                val toStart = dir == SwipeToDismissBoxValue.StartToEnd
                Box(Modifier.fillMaxSize(), contentAlignment = if (toStart) Alignment.CenterStart else Alignment.CenterEnd) {
                    Box(
                        Modifier.fillMaxHeight().width(with(LocalDensity.current) { px.toDp() })
                            .background(if (toStart) startColor else endColor).padding(horizontal = 16.dp),
                        contentAlignment = if (toStart) Alignment.CenterStart else Alignment.CenterEnd,
                    ) {
                        Icon(if (toStart) startIcon else endIcon, if (toStart) startDesc else endDesc, tint = Aurora.Text, modifier = Modifier.size(24.dp))
                    }
                }
            }
        },
    ) { content() }
}
