package com.projectzest.downloader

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
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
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

@Composable
internal fun SearchPill(vm: MainViewModel) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(32.dp), color = scheme.surface, border = BorderStroke(if (LocalZestFx.current.fancy) 1.dp else 2.dp, if (LocalZestFx.current.fancy) scheme.primary.copy(alpha = 0.55f) else scheme.primary)) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = vm.url, onValueChange = { vm.url = it },
                trailingIcon = {
                    val clip = LocalClipboardManager.current
                    androidx.compose.material3.IconButton({
                        vm.url = if (vm.url.isNotEmpty()) "" else clip.getText()?.text?.let { LinkLogic.extractUrl(it) ?: it }.orEmpty()
                    }) {
                        if (vm.url.isNotEmpty()) Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.remove))
                        else Icon(Icons.Rounded.ContentPaste, stringResource(R.string.paste))
                    }
                },
                modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text(stringResource(R.string.url_hint), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Text),
                keyboardActions = KeyboardActions(onGo = { vm.fetch() }),
            )
            ZestButton(onClick = { vm.fetch() }, enabled = !vm.fetching && vm.url.isNotBlank(), modifier = Modifier.height(48.dp)) {
                if (vm.fetching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = androidx.compose.material3.LocalContentColor.current)
                else Text(stringResource(R.string.fetch_short), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** [selected] = null يعني المربع زرار عادي مش اختيار. */
@Composable
internal fun HomeTile(icon: ImageVector, title: Int, sub: Int, accent: Color, selected: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    val click = if (selected == null) Modifier.clickable(onClick = onClick)
    else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.heightIn(min = 120.dp).clip(shape)
            .background(accent.copy(alpha = 0.16f))
            .border(2.dp, if (selected == true) accent else Color.Transparent, shape)
            .then(click).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(ZestSpace.s),
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = accent)
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(sub), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun NewTab(vm: MainViewModel, onStarted: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val pickTxt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importLinks(uri)
    }
    var pendingConvert by remember { mutableStateOf<Uri?>(null) }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingConvert = uri
    }
    pendingConvert?.let { u ->
        ConvertTargetDialog(
            onPick = { q -> vm.convertFile(u, q); pendingConvert = null; onStarted() },
            onDismiss = { pendingConvert = null },
        )
    }
    val paste: () -> Unit = {
        val t = clipboard.getText()?.text
        if (t != null) vm.url = LinkLogic.extractUrl(t) ?: t
    }
    // لينك اتكتب/اتلزق ووقف: نحلّله في الخلفية قبل ما المستخدم يدوس تحميل
    val lastLen = androidx.compose.runtime.remember { intArrayOf(0) }
    LaunchedEffect(vm.url) {
        // لصق (قفزة كبيرة) = نبدأ فورًا؛ كتابة بإيد = نستنّى لحد ما يقف
        val added = vm.url.length - lastLen[0]
        lastLen[0] = vm.url.length
        kotlinx.coroutines.delay(PrefetchLogic.typedDelayMs(added))
        vm.prefetchTyped()
    }
    Column(Modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(ZestSpace.l),
    ) {
        EngineBar(vm)
        if (vm.info == null && vm.results.isEmpty() && !vm.fetching) ZestHero()
        SearchPill(vm)
        ClipboardOffer(vm)
        if (vm.fetching && vm.info == null) {
            Skeleton()
            FetchStatusLine()
            if (vm.canPreChoose()) {
                ChoicePicker(vm)
                PendingDownloadButton(vm)
            }
        }
        listOfNotNull(vm.timing, Downloads.saveTiming).forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        if (vm.info == null && vm.results.isEmpty() && !vm.fetching) {
            val scheme = MaterialTheme.colorScheme
            HomeActions(vm, paste) { pickTxt.launch(arrayOf("text/plain")) }
        }
        if (vm.info == null && vm.results.isEmpty() && !vm.fetching) {
            HomeTile(Icons.Rounded.Refresh, R.string.convert_title, R.string.convert_sub, MaterialTheme.colorScheme.primary, null, Modifier.fillMaxWidth()) {
                pickMedia.launch(arrayOf("video/*", "audio/*"))
            }
        }
        if (vm.info == null && vm.results.isEmpty() && !vm.fetching && vm.recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.recent), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { vm.clearRecent() }) { Text(stringResource(R.string.recent_clear), style = MaterialTheme.typography.bodySmall) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                vm.recent.forEach { r ->
                    ZestChip(false, { vm.useRecent(r) }, { Text(r, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) }, trailingIcon = {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button) { vm.removeRecent(r) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, stringResource(R.string.remove), Modifier.size(18.dp)) }
                    })
                }
            }
        }
        vm.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.engine_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (vm.isList) {
            if (vm.pickerOpen) PlaylistPicker(vm, onStarted)
            TextButton(onClick = { vm.openPicker() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PlaylistPlay, null)
                Text(stringResource(R.string.picker_open, vm.results.size), Modifier.padding(start = 8.dp))
            }
            ChoicePicker(vm)
            Text(
                stringResource(R.string.picked_summary, vm.picked.size, vm.results.size, FormatLogic.formatDuration(vm.pickedDurationSec).ifEmpty { "0:00" }),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            if (vm.kind == Kind.AUDIO) {
                val est = SizeEstimateLogic.mp3(vm.pickedDurationSec, vm.bitrate)
                val free = LocalContext.current.cacheDir.usableSpace
                if (PickSizeLogic.warn(est, free)) {
                    Text(
                        stringResource(R.string.pick_size_warn, FormatLogic.formatSize(est), FormatLogic.formatSize(free)),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZestSpace.s), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.selectAll() }) { Text(stringResource(R.string.select_all)) }
                TextButton(onClick = { vm.selectNone() }) { Text(stringResource(R.string.select_none)) }
                TextButton(onClick = { vm.selectFirst(10) }) { Text(stringResource(R.string.select_first, 10)) }
                TextButton(onClick = { vm.selectFirst(25) }) { Text(stringResource(R.string.select_first, 25)) }
            }
            var kw by rememberSaveable { mutableStateOf("") }
            val kwCtx = LocalContext.current
            OutlinedTextField(
                value = kw, onValueChange = { kw = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp),
                placeholder = { Text(stringResource(R.string.match_hint)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                TextButton(onClick = {
                    val n = vm.selectMatching(kw, add = true)
                    Undo.say(kwCtx.getString(R.string.match_count, n))
                }, enabled = kw.isNotBlank()) { Text(stringResource(R.string.select_match)) }
                TextButton(onClick = {
                    val n = vm.selectMatching(kw, add = false)
                    Undo.say(kwCtx.getString(R.string.match_count, n))
                }, enabled = kw.isNotBlank()) { Text(stringResource(R.string.deselect_match)) }
            }
            DropdownChip(
                vm.maxLenMin != 0,
                if (vm.maxLenMin == 0) stringResource(R.string.max_len_off) else stringResource(R.string.max_len, vm.maxLenMin),
                LengthLogic.STEPS.map { m ->
                    (if (m == 0) stringResource(R.string.max_len_off) else stringResource(R.string.max_len, m)) to { vm.setMaxLen(m) }
                },
            )
            if (!vm.isBatch) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                ZestChip(vm.numberList, { vm.toggleNumberList() }, { Text(stringResource(R.string.number_list)) })
                ZestChip(vm.listFolder, { vm.toggleListFolder() }, { Text(stringResource(R.string.list_folder)) })
            }
            OptionsSheetButton(vm, enabled = true)
            if (!vm.isBatch && SubscriptionLogic.isSubscribable(vm.url)) {
                TextButton(onClick = { vm.subscribe(vm.url) }, enabled = !vm.subBusy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.subscribe))
                }
            }
        }
        val downloadsNow by Downloads.items.collectAsState() // عشان علامة "موجود" تتحدّث
        // عناصر القايمة نفسها بتتعرض في شاشة الاختيار (LazyColumn) بدل ما نرسم 500 صف هنا
        if (vm.info == null && !vm.isList) vm.results.forEach { r ->
            val already = vm.isList && downloadsNow.isNotEmpty() && vm.hasAlready(r.url)
            Row(Modifier.clickable { if (vm.isList) vm.toggle(r.url) else vm.pick(r) }, verticalAlignment = Alignment.CenterVertically) {
                if (vm.isList) androidx.compose.material3.Checkbox(r.url in vm.picked, { vm.toggle(r.url) })
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    InfoCard(r.info)
                    if (already) Text(stringResource(R.string.already_short), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        vm.info?.let { info ->
            if (vm.results.isNotEmpty()) TextButton(onClick = { vm.backToResults() }) { Text(stringResource(R.string.back_results)) }
            InfoCard(info)
            vm.playlistOffer?.let {
                TextButton(onClick = { vm.openOfferedPlaylist() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PlaylistPlay, null)
                    Text(stringResource(R.string.playlist_offer), Modifier.padding(start = 8.dp))
                }
            }
            Presets(vm, onStarted)
            UserPresets(vm)
            ChoicePicker(vm)
            val section = ClipLogic.section(vm.clipFrom, vm.clipTo, info.durationSec)
            var more by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.advanced))
                ExpandArrow(more)
            }
            if (more) {
            OutlinedTextField(
                value = vm.customName, onValueChange = { vm.customName = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp),
                label = { Text(stringResource(R.string.file_name)) }, placeholder = { Text(info.title, maxLines = 1) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
                TextButton(onClick = { vm.saveThumbnail() }, enabled = !vm.extraBusy && info.thumbnail != null) { Text(stringResource(R.string.save_thumbnail)) }
                TextButton(onClick = { vm.saveDescription() }, enabled = !vm.extraBusy) { Text(stringResource(R.string.save_description)) }
            }
            ClipSlider(vm, info.durationSec)
            ClipFields(vm, invalid = section == null)
            MetaFields(vm)
            OptionsSheetButton(vm, enabled = section == "")
            AdvancedFormats(vm)
            }
        }
        Text(stringResource(R.string.legal_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    if (vm.isList) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            ZestButton(onClick = { vm.downloadPicked(); onStarted() }, enabled = vm.picked.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Download, null)
                Text(stringResource(R.string.download_selected, vm.picked.size), Modifier.padding(start = 8.dp))
            }
        }
    } else vm.info?.let { info ->
        val section = ClipLogic.section(vm.clipFrom, vm.clipTo, info.durationSec)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            val downloads by Downloads.items.collectAsState() // عشان التنبيه يتحدّث مع القايمة
            if (remember(downloads, vm.kind, vm.audioFormat, vm.videoHeight, section) { vm.alreadyHave() }) {
                Text(stringResource(R.string.already_have), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            }
            ZestButton(onClick = { if (vm.startDownload()) onStarted() }, enabled = section != null, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Download, null)
                Text(stringResource(R.string.download), Modifier.padding(start = 8.dp))
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SponsorChip(vm: MainViewModel, enabled: Boolean) {
    ZestChip(vm.skipSponsors && enabled, { vm.toggleSkipSponsors() }, { Text(stringResource(R.string.skip_sponsors)) }, enabled = enabled)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NormalizeChip(vm: MainViewModel) {
    if (vm.kind != Kind.AUDIO) return
    ZestChip(vm.normalize, { vm.toggleNormalize() }, { Text(stringResource(R.string.normalize)) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BitrateChip(vm: MainViewModel) {
    if (vm.kind != Kind.AUDIO || vm.audioFormat != "mp3") return
    DropdownChip(
        vm.bitrate != 0,
        if (vm.bitrate == 0) stringResource(R.string.bitrate_best) else stringResource(R.string.bitrate, vm.bitrate),
        BitrateLogic.STEPS.map { k ->
            (if (k == 0) stringResource(R.string.bitrate_best) else stringResource(R.string.bitrate, k)) to { vm.chooseBitrate(k) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FpsChip(vm: MainViewModel) {
    if (vm.kind != Kind.VIDEO) return
    ZestChip(vm.fps30, { vm.toggleFps30() }, { Text(stringResource(R.string.fps30)) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterChip(vm: MainViewModel, enabled: Boolean) {
    ZestChip(vm.chapters && enabled, { vm.toggleChapters() }, { Text(stringResource(R.string.chapters)) }, enabled = enabled)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SplitChip(vm: MainViewModel, enabled: Boolean) {
    ZestChip(vm.splitChapters && enabled, { vm.toggleSplitChapters() }, { Text(stringResource(R.string.split_chapters)) }, enabled = enabled)
}

/** كلمات الأغنية: للصوت بس، ومش مع القص أو تخطي الإعلانات أو التقسيم (التوقيتات بتتزحزح). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsChip(vm: MainViewModel, enabled: Boolean, skipSponsors: Boolean, split: Boolean) {
    if (vm.kind != Kind.AUDIO) return
    val ok = enabled && !skipSponsors && !split
    ZestChip(vm.lyrics && ok, { vm.toggleLyrics() }, { Text(stringResource(R.string.lyrics)) }, enabled = ok)
    if (vm.lyrics && ok) Text(stringResource(R.string.lyrics_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** زر "صيغ متقدّمة" + اختيار الصيغة اللي اخترتها + تسجيل البث المباشر من أوله. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedFormats(vm: MainViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s), verticalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        val chosen = vm.chosenFormat
        ZestChip(chosen != null, {
            if (chosen != null) vm.chooseFormat(null) else { open = true; if (vm.formats == null) vm.loadFormats() }
        }, {
            Text(if (chosen != null) stringResource(R.string.adv_chosen, FormatPickLogic.label(chosen)) else stringResource(R.string.adv_formats))
        }, trailingIcon = if (chosen != null) ({ Icon(Icons.Rounded.Close, stringResource(R.string.remove), Modifier.size(16.dp)) }) else null)
        if (vm.isLiveNow) ZestChip(vm.liveFromStart, { vm.toggleLiveFromStart() }, { Text(stringResource(R.string.live_from_start)) })
    }
    if (vm.isLiveNow) Text(stringResource(R.string.live_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.adv_formats)) },
        text = {
            val list = vm.formats
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ZestSpace.xs)) {
                when {
                    vm.formatsBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.adv_loading), Modifier.padding(start = 10.dp))
                    }
                    vm.formatsError != null -> {
                        Text(vm.formatsError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { vm.loadFormats() }) { Text(stringResource(R.string.retry)) }
                    }
                    list.isNullOrEmpty() -> Text(stringResource(R.string.adv_none), style = MaterialTheme.typography.bodyMedium)
                    else -> list.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.chooseFormat(f); open = false }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(FormatPickLogic.label(f), style = MaterialTheme.typography.bodyMedium)
                                val tag = when {
                                    f.hasVideo && f.hasAudio -> R.string.adv_tag_both
                                    f.hasVideo -> R.string.adv_tag_video_only
                                    else -> R.string.adv_tag_audio
                                }
                                Text(stringResource(tag), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubtitleChip(vm: MainViewModel, enabled: Boolean) {
    if (vm.kind != Kind.VIDEO) return
    Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        ZestChip(vm.subtitles && enabled, { vm.toggleSubtitles() }, { Text(stringResource(R.string.subtitles)) }, enabled = enabled)
        if (vm.subtitles && enabled) {
            DropdownChip(false, stringResource(R.string.sub_langs, vm.subLangs), FormatLogic.SUB_LANGS.map { l ->
                stringResource(R.string.sub_langs, l) to { vm.chooseSubLangs(l) }
            })
        }
    }
}

@Composable
internal fun ClipFields(vm: MainViewModel, invalid: Boolean) {
    Text(stringResource(R.string.clip_title), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        OutlinedTextField(
            value = vm.clipFrom, onValueChange = { vm.clipFrom = it }, modifier = Modifier.weight(1f), singleLine = true, isError = invalid,
            label = { Text(stringResource(R.string.clip_from)) }, placeholder = { Text("0:30") },
        )
        OutlinedTextField(
            value = vm.clipTo, onValueChange = { vm.clipTo = it }, modifier = Modifier.weight(1f), singleLine = true, isError = invalid,
            label = { Text(stringResource(R.string.clip_to)) }, placeholder = { Text("1:45") },
        )
    }
    if (invalid) Text(stringResource(R.string.clip_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun EngineBar(vm: MainViewModel) {
    val state by Engine.state.collectAsState()
    val version by Engine.version.collectAsState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        if (state == Engine.State.READY) {
            TextButton(onClick = { vm.updateEngine() }, enabled = !vm.updating) {
                Text(stringResource(R.string.engine_ready, version ?: ""), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Icon(Icons.Rounded.Update, stringResource(R.string.engine_update), Modifier.padding(start = 6.dp).size(18.dp))
            }
        }
    }
    if (state != Engine.State.READY) {
        val text = if (state == Engine.State.LOADING) stringResource(R.string.engine_loading)
        else stringResource(R.string.engine_failed, Engine.initError ?: "")
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    vm.updateMsg?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
}

@Composable
internal fun InfoCard(info: MediaInfo) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(ZestSpace.m)) {
            RemoteImage(info.thumbnail, Modifier.size(width = 112.dp, height = 70.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f)) {
                Text(info.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                val sub = listOfNotNull(info.uploader, FormatLogic.formatDuration(info.durationSec).ifEmpty { null }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ChoicePicker(vm: MainViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        ZestChip(vm.kind == Kind.AUDIO, { vm.kind = Kind.AUDIO }, { Text(stringResource(R.string.audio)) })
        ZestChip(vm.kind == Kind.VIDEO, { vm.kind = Kind.VIDEO }, { Text(stringResource(R.string.video)) })
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        if (vm.kind == Kind.AUDIO) {
            FormatLogic.AUDIO_FORMATS.forEach { f ->
                val d = vm.info?.durationSec ?: 0
                val size = if (vm.sizes.isEmpty()) 0L else AudioFormatLogic.estimate(f, d, vm.bitrate, vm.sizes["m4a"] ?: 0L)
                ZestChip(vm.audioFormat == f, { vm.audioFormat = f }, { Text(f.uppercase() + sizeSuffix(size)) })
            }
        } else {
            val best = stringResource(R.string.best)
            FormatLogic.VIDEO_HEIGHTS.forEach { h ->
                ZestChip(vm.videoHeight == h, { vm.videoHeight = h }, {
                    Text((if (h == 0) best else "${h}p") + sizeSuffix(vm.sizes[h.toString()] ?: 0L))
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClipSlider(vm: MainViewModel, duration: Int) {
    if (duration < 2) return
    val from = (ClipLogic.parseTime(vm.clipFrom) ?: 0).coerceIn(0, duration - 1)
    val to = (ClipLogic.parseTime(vm.clipTo) ?: duration).coerceIn(from + 1, duration)
    RangeSlider(
        value = from.toFloat()..to.toFloat(),
        valueRange = 0f..duration.toFloat(),
        onValueChange = { r ->
            val a = r.start.toInt().coerceIn(0, duration - 1)
            val b = r.endInclusive.toInt().coerceIn(a + 1, duration)
            vm.clipFrom = if (a == 0) "" else FormatLogic.formatDuration(a)
            vm.clipTo = if (b == duration) "" else FormatLogic.formatDuration(b)
        },
    )
}

@Composable
internal fun MetaFields(vm: MainViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(stringResource(R.string.meta_edit)) }
    if (!open) return
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickCover(uri)
    }
    OutlinedTextField(vm.metaTitle, { vm.metaTitle = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.meta_title)) })
    OutlinedTextField(vm.metaArtist, { vm.metaArtist = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.meta_artist)) })
    if (vm.kind == Kind.AUDIO && vm.audioFormat == "mp3") TextButton(onClick = { picker.launch(arrayOf("image/*")) }) {
        Text(stringResource(if (vm.cover == null) R.string.meta_cover else R.string.meta_cover_set))
    }
}

