@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.projectzest.downloader

import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.*
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

@Composable
internal fun accent(c: Color) =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) lerp(c, Color.Black, 0.45f) else c

@Composable
private fun RowBase(onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean, end: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZestSpace.m),
    ) {
        Box(Modifier.weight(1f)) { label() }
        end()
    }
}

@Composable
internal fun SwitchRow(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean = true) =
    RowBase(onClick, label, enabled) { Switch(selected, null, enabled = enabled) }

@Composable
internal fun ChoiceRow(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean = true) =
    RowBase(onClick, label, enabled) { RadioButton(selected, null, enabled = enabled) }

@Composable
internal fun CycleRow(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean = true) =
    RowBase(onClick, label, enabled) { Icon(Icons.Rounded.Refresh, null) }

@Composable
internal fun HomeActions(vm: MainViewModel, onPaste: () -> Unit, onTxt: () -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(Kind.VIDEO to R.string.video, Kind.AUDIO to R.string.audio).forEachIndexed { i, (kind, name) ->
            SegmentedButton(vm.kind == kind, { vm.kind = kind }, SegmentedButtonDefaults.itemShape(i, 2)) {
                Text(stringResource(name))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        OutlinedButton(onPaste, Modifier.weight(1f)) { Text(stringResource(R.string.paste)) }
        OutlinedButton(onTxt, Modifier.weight(1f)) { Text(stringResource(R.string.tile_txt)) }
    }
}

@Composable
internal fun ClipboardOffer(vm: MainViewModel) {
    val clipboard = LocalClipboardManager.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var link by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focused) {
        if (focused && vm.url.isBlank()) link = clipboard.getText()?.text?.let { LinkLogic.extractUrl(it) }
    }
    val found = link ?: return
    if (vm.url.isNotBlank()) return
    Card(onClick = { vm.url = found; link = null; vm.fetch() }) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(stringResource(R.string.clip_offer))
            Text(found, maxLines = 1, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun Skeleton() {
    val a by rememberInfiniteTransition(label = "s").animateFloat(
        0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a",
    )
    Box(
        Modifier.fillMaxWidth().height(90.dp).alpha(a)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
    )
}

/** تقرير السرعة: آخر 20 تحليل (الدومين والأزمنة بس) مع نسخ وحذف. */
@Composable
internal fun PerfReportDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var rows by remember { mutableStateOf(PerfLog.load(ctx)) }
    val env = remember { Engine.envReport() }
    val text = PerfLogic.format(rows, env)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.perf_report)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (rows.isEmpty() && env.isEmpty()) stringResource(R.string.perf_empty) else text, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { clip.setText(AnnotatedString(text)) }, enabled = rows.isNotEmpty() || env.isNotEmpty()) { Text(stringResource(R.string.copy)) } },
        dismissButton = {
            Row {
                TextButton(onClick = { PerfLog.clear(ctx); rows = emptyList() }, enabled = rows.isNotEmpty()) { Text(stringResource(R.string.perf_clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
    )
}

/** سطر حالة تحت الـ skeleton: المحرّك بيجهز (أول تشغيل) ولا بنكلّم المصدر. */
@Composable
internal fun FetchStatusLine() {
    val st by Engine.state.collectAsState()
    Text(
        stringResource(if (st == Engine.State.LOADING) R.string.engine_preparing else R.string.engine_contacting),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
    )
}

/** زرار "نزّل أول ما يجهز": بيظهر والتحليل شغّال، وبيبدّل شكله لما يتجدول. */
@Composable
internal fun PendingDownloadButton(vm: MainViewModel) {
    if (!vm.canPreChoose()) return
    val waiting = vm.startWhenReady
    ZestButton(onClick = { vm.downloadWhenReady() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        if (waiting) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Text(stringResource(R.string.waiting_ready), Modifier.padding(start = 10.dp))
        } else Text(stringResource(R.string.download_when_ready))
    }
}

@Composable
internal fun EmptyDownloads(onAdd: () -> Unit) {
    Column(Modifier.padding(ZestSpace.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ZestSpace.m)) {
        Box(
            Modifier.size(104.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Download, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary) }
        Text(stringResource(R.string.no_downloads), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.empty_share_tip), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Button(onAdd) { Text(stringResource(R.string.add_link)) }
    }
}

@Composable
internal fun SwipeRow(onShare: (() -> Unit)?, onDelete: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val share by rememberUpdatedState(onShare)
    val delete by rememberUpdatedState(onDelete)
    val haptic = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it != SwipeToDismissBoxValue.Settled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (it == SwipeToDismissBoxValue.StartToEnd) share?.invoke()
        if (it == SwipeToDismissBoxValue.EndToStart) delete?.invoke()
        false
    })
    val shareLabel = stringResource(R.string.share)
    val removeLabel = stringResource(R.string.remove_from_list)
    SwipeToDismissBox(
        state = state,
        modifier = modifier.semantics {
            customActions = listOfNotNull(
                onShare?.let { f -> CustomAccessibilityAction(shareLabel) { f(); true } },
                onDelete?.let { f -> CustomAccessibilityAction(removeLabel) { f(); true } },
            )
        },
        enableDismissFromStartToEnd = onShare != null,
        enableDismissFromEndToStart = onDelete != null,
        backgroundContent = {
            val toShare = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), if (toShare) Alignment.CenterStart else Alignment.CenterEnd) {
                Icon(if (toShare) Icons.Rounded.Share else Icons.Rounded.Close, null)
            }
        },
    ) { content() }
}

internal object Undo {
    val host = SnackbarHostState()
    private val scope = MainScope()
    fun say(message: String) {
        scope.launch(AndroidUiDispatcher.Main) { host.currentSnackbarData?.dismiss(); host.showSnackbar(message, duration = SnackbarDuration.Short) }
    }
    fun remove(item: DownloadItem, message: String, action: String) {
        Downloads.remove(item.id)
        scope.launch(AndroidUiDispatcher.Main) {
            if (host.showSnackbar(message, action, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) Downloads.restore(item)
        }
    }
}

@Composable
internal fun DoneHaptic(done: Int) {
    val haptic = LocalHapticFeedback.current
    var last by remember { mutableIntStateOf(done) }
    LaunchedEffect(done) {
        if (done > last) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        last = done
    }
}

@Composable
internal fun found(q: String, id: Int) = q.isBlank() || LocalContext.current.getString(id).contains(q.trim(), ignoreCase = true)

@Composable
internal fun GroupTitle(id: Int) =
    Text(stringResource(id), Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

@Composable
internal fun <T> SheetRow(title: String, values: List<T>, current: T, label: (T) -> String, next: () -> Unit, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    RowBase({ open = true }, { Text(title) }, enabled) { Icon(Icons.Rounded.MoreVert, null) }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        values.forEach { v ->
            ChoiceRow(v == current, {
                // الـ ViewModel عنده next بس، فبنلف لحد القيمة المطلوبة
                val from = values.indexOf(current)
                repeat((values.indexOf(v) - from + values.size) % values.size) { next() }
                open = false
            }, { Text(label(v), Modifier.padding(start = 24.dp)) })
        }
    }
}

@Composable
internal fun <T> PickRow(title: @Composable () -> Unit, values: List<T>, current: T, item: @Composable (T) -> Unit, next: () -> Unit, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    RowBase({ open = true }, title, enabled) { Icon(Icons.Rounded.MoreVert, null) }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            values.forEach { v ->
                ChoiceRow(v == current, {
                    repeat((values.indexOf(v) - values.indexOf(current) + values.size) % values.size) { next() }
                    open = false
                }, { Box(Modifier.padding(start = 24.dp)) { item(v) } })
            }
        }
    }
}

@Composable
internal fun Presets(vm: MainViewModel, onStarted: () -> Unit = {}) {
    // ضغطة واحدة: يضبط الصيغة ويبدأ التحميل (startDownload بيرجع false لو في مشكلة زي القص الغلط)
    fun audio(rate: Int) {
        vm.kind = Kind.AUDIO
        vm.audioFormat = AudioFormatLogic.clamp("mp3")
        vm.chooseBitrate(rate)
        if (vm.startDownload()) onStarted()
    }
    fun video(height: Int) { vm.kind = Kind.VIDEO; vm.videoHeight = height; if (vm.startDownload()) onStarted() }
    Text(stringResource(R.string.quick_download), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZestSpace.s)) {
        AssistChip({ audio(320) }, { Text("MP3 320") })
        AssistChip({ audio(128) }, { Text("MP3 128") })
        AssistChip({ video(1080) }, { Text("1080p") })
        AssistChip({ video(480) }, { Text("480p") })
    }
}

@Composable
internal fun DoneMark(done: Boolean) {
    val wasDone = remember { done }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(done) {
        if (done && !wasDone) { show = true; delay(1500); show = false }
    }
    AnimatedVisibility(show, enter = scaleIn() + fadeIn(), exit = fadeOut()) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** عنوان الرئيسية في الثيمات الجديدة (Aurora وأخواتها). */
@Composable
internal fun ZestHero() {
    val fx = LocalZestFx.current
    androidx.compose.foundation.layout.Column(Modifier.padding(top = 4.dp)) {
        Text(stringResource(R.string.hero_a), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
        Text(stringResource(R.string.hero_b), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, brush = fx.gradient))
        Text(stringResource(R.string.hero_sub), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
