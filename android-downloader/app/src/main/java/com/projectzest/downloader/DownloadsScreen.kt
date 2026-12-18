package com.projectzest.downloader

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun DownloadsTab(items: List<DownloadItem>, window: DlWindow, parallel: Int, onParallel: (Int) -> Unit, onAdd: () -> Unit) {
    var filterIdx by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortIdx by rememberSaveable { mutableStateOf(0) }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var kindIdx by rememberSaveable { mutableStateOf(0) }
    var confirmCancelAll by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        text = { Text(stringResource(R.string.confirm_clear)) },
        confirmButton = { TextButton(onClick = { confirmClear = false; Downloads.clearFinished() }) { Text(stringResource(R.string.confirm_yes)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
    )
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val selCtx = LocalContext.current
    fun endSelect() { selecting = false; selected = emptySet(); confirmDelete = false }
    androidx.activity.compose.BackHandler(enabled = selecting) { endSelect() }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyDownloads(onAdd)
        }
        return
    }
    val filters = DlFilter.values()
    val filter = filters[filterIdx.coerceIn(0, filters.size - 1)]
    val sort = DlSort.values()[sortIdx.coerceIn(0, DlSort.values().size - 1)]
    val shown = SortLogic.sort(items.filter { FilterLogic.matches(it.status, filter) && FilterLogic.matchesQuery(it.title, it.uploader, query) && (!favOnly || it.favorite) && KindFilterLogic.matches(it.kind, kindIdx) }, sort)
        .sortedByDescending { it.favorite } // المثبّت فوق، والترتيب المختار زي ما هو
    val totalBytes = items.filter { it.status == Status.DONE }.sumOf { it.sizeBytes }
    if (confirmCancelAll) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmCancelAll = false },
            text = { Text(stringResource(R.string.confirm_cancel_all, items.count { it.status.active })) },
            confirmButton = { TextButton(onClick = { confirmCancelAll = false; Downloads.cancelAll() }) { Text(stringResource(R.string.confirm_yes)) } },
            dismissButton = { TextButton(onClick = { confirmCancelAll = false }) { Text(stringResource(R.string.file_clean_cancel)) } },
        )
    }
    // التحديد للخلصان والفاشل والملغي بس، ومن المعروض بس (عشان منمسحش حاجة مش باينة)
    val selectable = shown.filter { !it.status.active && it.status != Status.PAUSED }
    val chosen = selectable.filter { it.id in selected }
    if (confirmDelete) {
        var alsoFile by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_selected_title, chosen.size)) },
            text = { AlsoDeleteFileRow(alsoFile) { alsoFile = it } },
            confirmButton = {
                TextButton(onClick = {
                    if (alsoFile) chosen.forEach { item ->
                        Downloads.removeWithFile(item.id) { ok ->
                            if (!ok) Toast.makeText(selCtx, R.string.file_delete_failed, Toast.LENGTH_SHORT).show()
                        }
                    } else chosen.forEach { Downloads.remove(it.id) }
                    endSelect()
                }) {
                    Text(
                        stringResource(if (alsoFile) R.string.delete_confirm else R.string.remove),
                        color = if (alsoFile) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(ZestSpace.m)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                var menu by remember { mutableStateOf(false) }
                val exportCtx = LocalContext.current
                    val sortName = stringResource(when (sort) {
                        DlSort.NEWEST -> R.string.sort_newest
                        DlSort.OLDEST -> R.string.sort_oldest
                        DlSort.TITLE -> R.string.sort_title
                        DlSort.SIZE -> R.string.sort_size
                        DlSort.LONGEST -> R.string.sort_longest
                    })
                var ordering by remember { mutableStateOf(false) }
                if (ordering) QueueDialog(items) { ordering = false }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.tab_downloads), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.browser_more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable
                            fun Entry(label: String, enabled: Boolean = true, action: () -> Unit) {
                                DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = { menu = false; action() })
                            }
                            if (items.count { it.status == Status.QUEUED } > 1) Entry(stringResource(R.string.queue_order)) { ordering = true }
                            Entry(stringResource(R.string.open_downloads)) {
                                runCatching { exportCtx.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
                            }
                            if (items.any { it.status.active || it.status == Status.QUEUED }) {
                                Entry(stringResource(R.string.parallel_quick) + " " + zestNum(parallel)) { onParallel(ParallelLogic.next(parallel)) }
                            }
                            Entry(stringResource(R.string.select_mode)) { if (selecting) endSelect() else selecting = true }
                            Entry(stringResource(R.string.sort_label, sortName)) { sortIdx = sort.next().ordinal }
                            Entry(stringResource(R.string.copy_links), shown.isNotEmpty()) {
                                val text = LinkExport.join(shown.map { it.url })
                                exportCtx.getSystemService(android.content.ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("urls", text))
                                Toast.makeText(exportCtx, exportCtx.getString(R.string.links_copied, shown.size), Toast.LENGTH_SHORT).show()
                            }
                            Entry(stringResource(R.string.export_csv), shown.isNotEmpty()) {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_SUBJECT, "zest-downloads.csv")
                                    .putExtra(Intent.EXTRA_TEXT, CsvLogic.export(shown))
                                exportCtx.startActivity(Intent.createChooser(send, null))
                            }
                            if (items.any { it.status.pausable }) Entry(stringResource(R.string.pause_all)) { Downloads.pauseAll() }
                            if (items.any { it.status == Status.PAUSED }) Entry(stringResource(R.string.resume_all)) { Downloads.resumeAll() }
                            if (items.any { it.status.active }) Entry(stringResource(R.string.cancel_all)) { if (items.count { it.status.active } > 1) confirmCancelAll = true else Downloads.cancelAll() }
                            if (items.any { it.status == Status.FAILED }) Entry(stringResource(R.string.retry_failed)) { Downloads.retryFailed() }
                            if (items.any { !it.status.active }) Entry(stringResource(R.string.clear_finished)) { confirmClear = true }
                        }
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(stringResource(R.string.search_downloads)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.recent_clear)) }
                    },
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                    filters.forEach { f ->
                        val n = items.count { FilterLogic.matches(it.status, f) }
                        val label = stringResource(when (f) {
                            DlFilter.ALL -> R.string.filter_all
                            DlFilter.ACTIVE -> R.string.filter_active
                            DlFilter.DONE -> R.string.filter_done
                            DlFilter.FAILED -> R.string.filter_failed
                        })
                        ZestChip(filter == f, { filterIdx = f.ordinal }, { Text("$label ($n)") })
                    }
                    ZestChip(favOnly, { favOnly = !favOnly }, {
                        Icon(Icons.Rounded.Star, stringResource(R.string.favorites_filter), Modifier.size(18.dp))
                    })
                    val kindAll = stringResource(R.string.kind_all)
                    val kindAudio = stringResource(R.string.audio)
                    val kindVideo = stringResource(R.string.video)
                    DropdownChip(
                        kindIdx != 0, when (kindIdx) { 1 -> kindAudio; 2 -> kindVideo; else -> kindAll },
                        listOf<Pair<String, () -> Unit>>(kindAll to { kindIdx = 0 }, kindAudio to { kindIdx = 1 }, kindVideo to { kindIdx = 2 }),
                    )
                }
                if (selecting) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(ZestSpace.xs)) {
                    TextButton(onClick = { selected = selectable.map { it.id }.toSet() }) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { selected = selectable.map { it.id }.toSet() - selected }) { Text(stringResource(R.string.invert_selection)) }
                    TextButton(onClick = { shareMany(selCtx, chosen) }, enabled = chosen.any { it.status == Status.DONE }) { Text(stringResource(R.string.share)) }
                    TextButton(onClick = { chosen.filter { !it.favorite }.forEach { Downloads.toggleFavorite(it.id) }; endSelect() }, enabled = chosen.isNotEmpty()) { Text(stringResource(R.string.favorite)) }
                    TextButton(onClick = { confirmDelete = true }, enabled = chosen.isNotEmpty()) { Text(stringResource(R.string.remove) + " (${chosen.size})") }
                }
                val summary = listOfNotNull(
                    if (totalBytes > 0) stringResource(R.string.total_size, FormatLogic.formatSize(totalBytes)) else null,
                    QueueEtaLogic.of(items)?.let { q -> stringResource(R.string.queue_eta, q.count, FormatLogic.formatEta(q.sec)) },
                )
                if (summary.isNotEmpty()) Text(
                    summary.joinToString("  ·  "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM),
                )
                if (window != DlWindow.OFF && items.any { it.status.active } &&
                    !window.allows(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))) {
                    Text(
                        stringResource(R.string.window_waiting, window.label()),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            item { Text(stringResource(R.string.no_matches), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        }
        items(shown, key = { it.id }) { row ->
            val playCtx = LocalContext.current
            val play = {
                val q = PlaybackLogic.queue(shown, row.id)
                if (q != null) PlaybackHub.play(playCtx, q.first, q.second, expand = row.kind == Kind.VIDEO)
                else openItemExternally(playCtx, row)
            }
            if (selecting && !row.status.active && row.status != Status.PAUSED) Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(row.id in selected, { on -> selected = if (on) selected + row.id else selected - row.id })
                Box(Modifier.weight(1f)) { DownloadRow(row, onPlay = play, onUploader = { query = it }) }
            } else DownloadRow(row, onPlay = play, onUploader = { query = it }, modifier = Modifier.animateItem(), onSelect = {
                if (!row.status.active && row.status != Status.PAUSED) { selecting = true; selected = setOf(row.id) }
            })
        }
    }
    ScrollTop(listState, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
internal fun DownloadRow(item: DownloadItem, onPlay: () -> Unit, onSelect: () -> Unit = {}, onUploader: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    var info by remember { mutableStateOf(false) }
    if (info) DetailsDialog(item, statusText(item)) { info = false }
    val ctx = LocalContext.current
    var askDelete by remember { mutableStateOf(false) }
    var askName by remember { mutableStateOf(false) }
    if (askName) {
        var name by remember { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { askName = false },
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    askName = false
                    Downloads.rename(item.id, name) { ok ->
                        Toast.makeText(ctx, if (ok) R.string.renamed else R.string.rename_failed, Toast.LENGTH_SHORT).show()
                    }
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.proxy_save)) }
            },
            dismissButton = { TextButton(onClick = { askName = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (askDelete) {
        var alsoFile by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = {
                Column {
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    AlsoDeleteFileRow(alsoFile) { alsoFile = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    if (alsoFile) Downloads.removeWithFile(item.id) { ok ->
                        Toast.makeText(ctx, if (ok) R.string.file_deleted else R.string.file_delete_failed, Toast.LENGTH_SHORT).show()
                    } else Downloads.remove(item.id)
                }) {
                    Text(
                        stringResource(if (alsoFile) R.string.delete_confirm else R.string.remove),
                        color = if (alsoFile) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    // ضغطة على الصف: الخلصان بيتشغّل، والباقي بيفتح التفاصيل (فيها الخطأ والخيارات)
    val rowTap: () -> Unit = { if (item.status == Status.DONE) onPlay() else info = true }
    // الصورة هي الزرار الأساسي: تشغيل للخلصان، وإيقاف/استئناف/إعادة للباقي (من غير زرار تاني ياخد مكان العنوان)
    val thumbAction: () -> Unit = when {
        item.status.pausable -> ({ Downloads.pause(item.id) })
        item.status == Status.PAUSED -> ({ Downloads.resume(item.id) })
        item.status == Status.DONE -> onPlay
        item.status == Status.FAILED || item.status == Status.CANCELED -> ({ Downloads.retry(item.id) })
        else -> rowTap
    }
    val thumbBadge: Pair<ImageVector, Int>? = when {
        item.status.pausable -> Icons.Rounded.Pause to R.string.pause
        item.status == Status.PAUSED -> Icons.Rounded.PlayArrow to R.string.resume
        item.status == Status.FAILED || item.status == Status.CANCELED -> Icons.Rounded.Refresh to R.string.retry
        else -> null
    }
    val kindIcon = if (item.kind == Kind.AUDIO) Icons.Rounded.MusicNote else Icons.Rounded.Videocam
    SwipeRow(
        modifier = modifier,
        onShare = if (item.status == Status.DONE) ({ shareItem(ctx, item) }) else null,
        onDelete = if (!item.status.active && item.status != Status.PAUSED) ({ Undo.remove(item, ctx.getString(R.string.removed), ctx.getString(R.string.undo)) }) else null,
    ) {
    Card(modifier = Modifier.combinedClickable(onClick = rowTap, onLongClick = onSelect), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(ZestSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(width = 88.dp, height = 50.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = thumbAction),
                contentAlignment = Alignment.Center,
            ) {
                RemoteImage(item.thumbnail, Modifier.fillMaxSize(), placeholder = kindIcon)
                Icon(
                    kindIcon, null,
                    Modifier.align(Alignment.TopStart).padding(4.dp).size(18.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(2.dp),
                    tint = Color.White,
                )
                if (item.durationSec > 0) Text(
                    FormatLogic.formatDuration(item.durationSec),
                    Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(horizontal = 5.dp, vertical = 1.dp),
                    color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontFeatureSettings = TNUM),
                )
                thumbBadge?.let { (icon, label) ->
                    Icon(
                        icon, stringResource(label),
                        Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0x99000000)).padding(4.dp),
                        tint = Color.White,
                    )
                }
                DoneMark(item.status == Status.DONE)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ZestSpace.xs)) {
                Text(
                    (if (item.favorite) "★ " else "") + item.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.combinedClickable(onClick = rowTap, onLongClick = { copyUrl(ctx, item.url) }),
                )
                val statusColor = if (item.status == Status.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZestSpace.xs)) {
                    val statusIcon = when (item.status) {
                        Status.DONE -> androidx.compose.material.icons.Icons.Rounded.CheckCircle
                        Status.FAILED -> androidx.compose.material.icons.Icons.Rounded.Error
                        Status.PAUSED -> androidx.compose.material.icons.Icons.Rounded.PauseCircle
                        Status.QUEUED -> androidx.compose.material.icons.Icons.Rounded.Schedule
                        Status.CANCELED -> androidx.compose.material.icons.Icons.Rounded.Cancel
                        Status.PROCESSING -> androidx.compose.material.icons.Icons.Rounded.Sync
                        Status.DOWNLOADING -> Icons.Rounded.Download
                    }
                    Icon(statusIcon, null, Modifier.size(14.dp), tint = if (item.status == Status.DONE) MaterialTheme.colorScheme.primary else statusColor)
                    Text(statusText(item), fontWeight = if (item.status == Status.DOWNLOADING) FontWeight.Bold else null, color = statusColor, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TNUM), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (item.status == Status.FAILED) ErrorHintLogic.of(item.error)?.let { h ->
                    Text(stringResource(hintRes(h)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                if (item.status == Status.DOWNLOADING) SpeedGraph(Downloads.speeds[item.id].orEmpty())
                when (item.status) {
                    Status.DOWNLOADING, Status.PAUSED ->
                        if (isPreparing(item)) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                            LinearProgressIndicator(progress = { item.progress / 100f }, modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)))
                            Text(zestNum(item.progress.toInt()) + "%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM))
                        }
                    Status.QUEUED, Status.PROCESSING -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                    else -> {}
                }
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.browser_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    @Composable
                    fun Entry(label: Int, icon: ImageVector, danger: Boolean = false, action: () -> Unit) {
                        val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        DropdownMenuItem(
                            text = { Text(stringResource(label), color = if (danger) tint else MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(icon, null, tint = tint) }, onClick = { menu = false; action() },
                        )
                    }
                    when {
                        item.status.pausable -> Entry(R.string.pause, Icons.Rounded.Pause) { Downloads.pause(item.id) }
                        item.status == Status.PAUSED -> Entry(R.string.resume, Icons.Rounded.PlayArrow) { Downloads.resume(item.id) }
                        item.status == Status.DONE -> Entry(R.string.open, Icons.Rounded.PlayArrow) { onPlay() }
                        item.status == Status.FAILED || item.status == Status.CANCELED -> Entry(R.string.retry, Icons.Rounded.Refresh) { Downloads.retry(item.id) }
                    }
                    Entry(R.string.item_details, Icons.Rounded.Info) { info = true }
                    Entry(R.string.copy_title, Icons.Rounded.ContentCopy) {
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("title", item.title))
                    }
                    item.uploader?.takeIf { it.isNotBlank() }?.let { u -> Entry(R.string.same_uploader, Icons.Rounded.Person) { onUploader(u) } }
                    if (item.status == Status.QUEUED) Entry(R.string.move_first, Icons.Rounded.VerticalAlignTop) {
                        if (Downloads.prioritize(item.id)) Toast.makeText(ctx, R.string.moved_first, Toast.LENGTH_SHORT).show()
                    }
                    if (item.status.active || item.status == Status.PAUSED) Entry(R.string.cancel, Icons.Rounded.Close) { Downloads.cancel(item.id) }
                    if (item.status == Status.DONE) {
                        Entry(R.string.share, Icons.Rounded.Share) { shareItem(ctx, item) }
                        Entry(R.string.open_with, Icons.Rounded.OpenInNew) { openItemExternally(ctx, item) }
                        Entry(if (item.favorite) R.string.unfavorite else R.string.favorite, Icons.Rounded.Star) { Downloads.toggleFavorite(item.id) }
                        // المقسّم لفصول ملفات كتير، وأندرويد 9 وأقدم مبيغيّرش الاسم من MediaStore
                        if (item.parts <= 1 && android.os.Build.VERSION.SDK_INT >= 29) Entry(R.string.rename, Icons.Rounded.Edit) { askName = true }
                        val (otherKind, otherQuality) = FormatLogic.otherFormat(item.kind)
                        if (!item.url.startsWith("file:")) Entry(if (otherKind == Kind.AUDIO) R.string.get_audio else R.string.get_video, Icons.Rounded.Download) {
                            if (Downloads.findSame(item.url, otherKind, otherQuality, "") != null) {
                                Toast.makeText(ctx, R.string.already_have, Toast.LENGTH_SHORT).show()
                            } else {
                                Downloads.enqueue(item.url, MediaInfo(item.title, item.thumbnail, item.uploader, item.durationSec), otherKind, otherQuality)
                                Toast.makeText(ctx, R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                            }
                        }
                        if (item.kind == Kind.AUDIO && ZplayerApp.installed(ctx)) Entry(R.string.open_in_zplayer, Icons.Rounded.MusicNote) { ZplayerApp.open(ctx, item) }
                    }
                    HorizontalDivider()
                    if (item.url.startsWith("http")) Entry(R.string.share_link, Icons.Rounded.Share) { shareLink(ctx, item.url) }
                    if (SourceLogic.openable(item.url)) Entry(R.string.open_source, Icons.Rounded.OpenInBrowser) { openSource(ctx, item.url) }
                    Entry(R.string.copy_link, Icons.Rounded.Link) { copyUrl(ctx, item.url) }
                    if (item.status == Status.DONE || item.status == Status.FAILED || item.status == Status.CANCELED) {
                        HorizontalDivider()
                        Entry(R.string.remove, Icons.Rounded.Delete, danger = true) {
                            if (item.status == Status.DONE) askDelete = true else Downloads.remove(item.id)
                        }
                    }
                }
            }
        }
    }
    }
}

/** خيار "احذف الملف كمان" كـ checkbox داخل حوار الحذف (بدل 3 زراير فوق بعض). */
@Composable
private fun AlsoDeleteFileRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Checkbox(checked, null)
        Text(stringResource(R.string.delete_file), Modifier.padding(start = ZestSpace.s))
    }
}

internal fun copyUrl(ctx: Context, url: String) {
    ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("url", url))
    Toast.makeText(ctx, R.string.link_copied, Toast.LENGTH_SHORT).show()
}

/** المستنيين بالترتيب: اسحب من العلامة لفوق أو لتحت. */
@Composable
internal fun QueueDialog(items: List<DownloadItem>, onClose: () -> Unit) {
    var order by remember { mutableStateOf(Downloads.queued()) }
    val byId = items.associateBy { it.id }
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    var drag by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(0f) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.queue_order)) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                order.filter { byId[it]?.status == Status.QUEUED }.forEach { id ->
                    androidx.compose.runtime.key(id) {
                        Row(
                            Modifier.fillMaxWidth().height(56.dp)
                                .zIndex(if (drag == id) 1f else 0f)
                                .graphicsLayer { translationY = if (drag == id) offset else 0f },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(byId[id]?.title.orEmpty(), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Box(
                                Modifier.size(48.dp).pointerInput(id) {
                                    detectDragGestures(
                                        onDragStart = { drag = id; offset = 0f },
                                        onDragEnd = { drag = null; offset = 0f; Downloads.reorder(order) },
                                        onDragCancel = { drag = null; offset = 0f; Downloads.reorder(order) },
                                    ) { change, delta ->
                                        change.consume()
                                        offset += delta.y
                                        val i = order.indexOf(id)
                                        val j = if (offset > rowPx / 2) i + 1 else if (offset < -rowPx / 2) i - 1 else i
                                        if (j != i && j in order.indices) {
                                            order = order.toMutableList().apply { add(j, removeAt(i)) }
                                            offset += if (j > i) -rowPx else rowPx
                                        }
                                    }
                                },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.DragHandle, stringResource(R.string.queue_order)) }
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun SpeedGraph(values: List<Float>) {
    if (values.size < 3) return
    val color = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(vertical = 2.dp).size(width = 0.dp, height = 24.dp)) {
        val top = values.maxOrNull()?.takeIf { it > 0f } ?: return@Canvas
        val step = size.width / (SpeedGraphLogic.SAMPLES - 1)
        for (n in 1 until values.size) drawLine(
            color,
            androidx.compose.ui.geometry.Offset((n - 1) * step, size.height * (1 - values[n - 1] / top)),
            androidx.compose.ui.geometry.Offset(n * step, size.height * (1 - values[n] / top)),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

internal fun hintRes(h: ErrorHint): Int = when (h) {
    ErrorHint.INTERRUPTED -> R.string.hint_interrupted
    ErrorHint.PRIVATE -> R.string.hint_private
    ErrorHint.SIGN_IN -> R.string.hint_sign_in
    ErrorHint.GEO -> R.string.hint_geo
    ErrorHint.RATE_LIMIT -> R.string.hint_rate_limit
    ErrorHint.UNAVAILABLE -> R.string.hint_unavailable
    ErrorHint.STORAGE -> R.string.hint_storage
    ErrorHint.NETWORK -> R.string.hint_network
    ErrorHint.OUTDATED -> R.string.hint_outdated
    ErrorHint.SIZE_LIMIT -> R.string.hint_size_limit
    ErrorHint.DURATION_LIMIT -> R.string.hint_duration_limit
    ErrorHint.SHORT_LIMIT -> R.string.hint_short_limit
}

// الحالة بتبقى DOWNLOADING من أول ما الشغل يبدأ، لكن yt-dlp لسه بيشغّل Python ويقرا اللينك: مفيش نسبة ولا سرعة لحد ما أول بايتات توصل
internal fun isPreparing(item: DownloadItem): Boolean = item.status == Status.DOWNLOADING && item.progress < 1f && item.speed == null && item.etaSec <= 0

@Composable
internal fun statusText(item: DownloadItem): String = when (item.status) {
    Status.QUEUED -> stringResource(R.string.status_queued)
    Status.DOWNLOADING -> if (isPreparing(item)) stringResource(R.string.status_preparing) else
        (if (item.etaSec > 0) stringResource(R.string.status_downloading_eta, item.progress.toInt(), FormatLogic.formatEta(item.etaSec))
        else stringResource(R.string.status_downloading, item.progress.toInt())) +
            (item.speed?.let { " · $it" } ?: "")
    Status.PROCESSING -> stringResource(R.string.status_processing)
    Status.DONE -> stringResource(if (item.kind == Kind.AUDIO) R.string.status_done_audio else R.string.status_done_video) +
        (if (item.parts > 1) " · " + stringResource(R.string.parts_count, item.parts) else "") +
        if (item.sizeBytes > 0) " · " + FormatLogic.formatSize(item.sizeBytes) else ""
    Status.FAILED -> stringResource(R.string.status_failed, item.error ?: "")
    Status.CANCELED -> stringResource(R.string.status_canceled)
    Status.PAUSED -> stringResource(R.string.status_paused, item.progress.toInt())
}

// بيفتح الملف بأي مشغّل (Zplayer بيستقبل الصوت من الـ intent filter بتاعه).
internal fun openItemExternally(ctx: Context, item: DownloadItem) {
    val uri = item.savedUri?.let { Uri.parse(it) } ?: return
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (item.kind == Kind.AUDIO) "audio/*" else "video/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(Intent.createChooser(i, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
    }
}

internal fun shareMany(ctx: Context, items: List<DownloadItem>) {
    val uris = ArrayList(items.filter { it.status == Status.DONE }.mapNotNull { i -> i.savedUri?.let { Uri.parse(it) }?.takeIf { it.scheme == "content" } })
    if (uris.isEmpty()) {
        Toast.makeText(ctx, R.string.cannot_share, Toast.LENGTH_SHORT).show()
        return
    }
    val clip = ClipData.newRawUri(null, uris.first())
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = clip
    ctx.startActivity(Intent.createChooser(send, null))
}

internal fun shareItem(ctx: Context, item: DownloadItem) {
    // content:// بس: مشاركة file:// بتوقّع التطبيق على أندرويد 7+
    val uri = item.savedUri?.let { Uri.parse(it) }?.takeIf { it.scheme == "content" }
    if (uri == null) {
        Toast.makeText(ctx, R.string.cannot_share, Toast.LENGTH_SHORT).show()
        return
    }
    val i = Intent(Intent.ACTION_SEND).setType(if (item.kind == Kind.AUDIO) "audio/*" else "video/*")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri(item.title, uri)
    ctx.startActivity(Intent.createChooser(i, null))
}

