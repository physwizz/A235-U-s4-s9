@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.projectzest.files

import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.draw.alpha
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
private val dayFmt = SimpleDateFormat("d MMM", Locale.getDefault())
private val dayYearFmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

/** Day boundaries (today / yesterday / tomorrow / this year) are computed once a minute, not with three Calendar objects per row. */
private class DayEdges(val at: Long, val yesterday: Long, val today: Long, val tomorrow: Long, val year: Long, val nextYear: Long)
@Volatile private var dayEdges: DayEdges? = null

private fun edges(): DayEdges {
    val now = System.currentTimeMillis()
    dayEdges?.let { if (now - it.at in 0..60_000L) return it }
    val c = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val today = c.timeInMillis
    val yc = (c.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    val tc = (c.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, 1) }
    val yr = (c.clone() as java.util.Calendar).apply { set(java.util.Calendar.DAY_OF_YEAR, 1) }
    val ny = (yr.clone() as java.util.Calendar).apply { add(java.util.Calendar.YEAR, 1) }
    return DayEdges(now, yc.timeInMillis, today, tc.timeInMillis, yr.timeInMillis, ny.timeInMillis).also { dayEdges = it }
}

/** Short friendly date: Today 14:05, Yesterday, 4 Dec, 4 Dec 2025. The full date stays in the file info dialog. */
private fun relDate(ms: Long): String {
    val e = edges()
    val d = Date(ms)
    return when {
        ms >= e.today && ms < e.tomorrow -> tr("Today ", "اليوم ") + timeFmt.format(d)
        ms >= e.yesterday && ms < e.today -> tr("Yesterday", "امبارح")
        ms >= e.year && ms < e.nextYear -> dayFmt.format(d)
        else -> dayYearFmt.format(d)
    }
}

/** Colour labels a file can get (index 1..6, 0 = none). */
private val TAG_COLORS = listOf(
    Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFEAB308), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFA855F7),
)

private sealed interface Dlg {
    data object NewFolder : Dlg
    data object NewFile : Dlg
    data object Delete : Dlg
    data class DeleteFinal(val permanent: Boolean) : Dlg
    data object BulkRename : Dlg
    data class Rename(val item: FileItem) : Dlg
    data class RenameExt(val item: FileItem, val newName: String) : Dlg
    data class Cmds(val item: FileItem) : Dlg
    data class Perms(val item: FileItem) : Dlg
    data class Symlink(val item: FileItem) : Dlg
    data class Tag(val item: FileItem) : Dlg
    /** Named shortcut on the app's home page. */
    data class HomeLink(val path: String, val isFile: Boolean) : Dlg
    /** Launcher shortcut (Add to Home screen). */
    data class PinHome(val path: String, val isFile: Boolean) : Dlg
}

// ============================================================================ root of the UI

@Composable
fun FilesScreen(vm: FilesViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.undo)
    val movedMsg = stringResource(R.string.moved_trash)

    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }
    // "moved to trash" with an Undo button (works on every screen that shows this snackbar host)
    LaunchedEffect(vm.undoOffer) {
        if (vm.undoOffer.isNotEmpty()) {
            val r = snackbar.showSnackbar(movedMsg, actionLabel = undoLabel, withDismissAction = true, duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) vm.undoDelete() else vm.undoOffer = emptyList()
        }
    }

    ResultHaptics()
    val ed = vm.editing
    val screenKey = when { ed != null -> 2; vm.sub != null -> 1; else -> 0 }
    // soft cross-fade between the file list, a tool and the editor instead of an instant cut
    Crossfade(targetState = screenKey, animationSpec = tween(160), label = "screen") { k ->
        when (k) {
            2 -> vm.editing?.let { EditorScreen(vm, it, snackbar) }
            1 -> SubScreen(vm, snackbar)
            else -> BrowserPane(vm, snackbar)
        }
    }

    vm.viewer?.let { TextViewerDialog(vm, it) }
    vm.arc?.let { ArchiveBrowserDialog(vm, it) }
    vm.diff?.let { DiffDialog(vm, it) }
    vm.conflict?.let { ConflictDialog(vm, it) }
    vm.readerFile?.let { ReaderOverlay(vm, it) }
    if (!vm.tourDone && ed == null && vm.sub == null) TourDialog(vm)
}

@Composable
fun PermissionScreen(onGrant: () -> Unit, onRoot: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.systemBarsPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.perm_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.perm_desc), textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onGrant) { Text(stringResource(R.string.perm_grant)) }
            TextButton(onClick = onRoot) { Text(stringResource(R.string.perm_use_root)) }
        }
    }
}

// ============================================================================ small helpers

@Composable
private fun MI(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = if (icon == null) null else { { Icon(icon, null) } },
        onClick = onClick,
    )
}

private fun catLabel(c: Cat): String = when (c) {
    Cat.ALL -> tr("All", "الكل")
    Cat.IMAGES -> tr("Images", "صور")
    Cat.VIDEO -> tr("Video", "فيديو")
    Cat.AUDIO -> tr("Audio", "صوت")
    Cat.DOCS -> tr("Docs", "مستندات")
    Cat.APPS -> tr("Apps", "تطبيقات")
    Cat.ARCHIVES -> tr("Archives", "أرشيفات")
}

private fun iconFor(item: FileItem): ImageVector {
    if (item.isDir) return Icons.Rounded.Folder
    val n = item.name.lowercase()
    val ext = n.substringAfterLast('.', "")
    return when {
        ext == "apk" || ext == "xapk" || ext == "apks" -> Icons.Rounded.Android
        Archive.isZip(n) || Archive.isTar(n) || ext in setOf("rar", "7z", "gz") -> Icons.Rounded.FolderZip
        ext == "pdf" -> Icons.Rounded.PictureAsPdf
        Cat.AUDIO.matches(n) -> Icons.Rounded.AudioFile
        Cat.VIDEO.matches(n) -> Icons.Rounded.Videocam
        Cat.IMAGES.matches(n) -> Icons.Rounded.Image
        ext in setOf("sh", "kt", "java", "js", "py", "xml", "json", "gradle", "rc", "te") -> Icons.Rounded.Code
        else -> Icons.Rounded.Description
    }
}

/** Thumbnail for images / videos (not in root mode: the app cannot read those files directly), icon for the rest. */
@Composable
internal fun FileIcon(item: FileItem, root: Boolean, size: Dp, modifier: Modifier = Modifier, selected: Boolean = false, canPreview: Boolean = false, checked: Boolean = false) {
    if (checked) {
        Box(modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, Modifier.size(size * 0.6f), tint = MaterialTheme.colorScheme.onPrimary)
        }
        return
    }
    var preview by remember(item.path) { mutableStateOf(false) }
    if (preview) ImagePreview(item) { preview = false }
    val thumbable = !root && !item.isDir && (Thumbs.isImage(item.name) || Thumbs.isVideo(item.name))
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 2).roundToPx() }
    // starts from the memory cache when the thumbnail is already there, so scrolling back shows no icon flash
    val bmp by produceState<Bitmap?>(if (thumbable) Thumbs.peek(item.path, px) else null, item.path, thumbable, px) {
        value = if (thumbable) Thumbs.load(item.path, item.name, px) else null
    }
    val b = bmp
    val appIcon = rememberAppLite(item)?.icon
    if (appIcon != null) {
        Image(appIcon.asImageBitmap(), null, modifier.size(size).clip(RoundedCornerShape(8.dp)))
    } else if (b != null) {
        Image(
            b.asImageBitmap(), null,
            modifier.size(size).clip(RoundedCornerShape(8.dp))
                .then(if (canPreview && Thumbs.isImage(item.name)) Modifier.clickable { preview = true } else Modifier),
            contentScale = ContentScale.Crop,
        )
    } else if (item.isDir) {
        PaperFolder(modifier.size(size), if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
    } else {
        // one colour per kind of file in every theme; on a selected tile (primary background) the icon follows onPrimary
        val cs = MaterialTheme.colorScheme
        Icon(
            iconFor(item), null, modifier.size(size),
            tint = when {
                selected -> cs.onPrimary
                item.isDir -> cs.primary
                else -> kindColor(kindOf(item), cs.background.luminance() < 0.5f, cs.onSurfaceVariant)
            },
        )
    }
}

internal fun metaOf(item: FileItem, ctx: android.content.Context): String {
    val date = if (item.modified > 0) relDate(item.modified) else ""
    return if (item.isDir) date else Formatter.formatShortFileSize(ctx, item.size) + (if (date.isEmpty()) "" else " · $date")
}

private fun bulkPreview(items: List<FileItem>, template: String): List<String> {
    val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    return items.take(3).mapIndexed { i, f ->
        val dot = f.name.lastIndexOf('.')
        val hasExt = dot > 0 && !f.isDir
        val stem = if (hasExt) f.name.substring(0, dot) else f.name
        val ext = if (hasExt) f.name.substring(dot) else ""
        template.replace("{n}", String.format(Locale.US, "%03d", i + 1)).replace("{date}", date).replace("{name}", stem) + ext
    }
}

// ============================================================================ browser

@Composable
private fun BarAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f).padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
internal fun BrowserScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var selMenuOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    val selecting = vm.selected.isNotEmpty()
    val rows = vm.visible
    // only walks the (possibly 10k+) rows while something is selected, and only again when the rows or the selection change
    val selection = vm.selected
    val selItems = remember(rows, selection) { if (selection.isEmpty()) emptyList() else rows.filter { it.path in selection } }
    LaunchedEffect(selecting) { if (!selecting) selMenuOpen = false }
    val clipboardMgr = LocalClipboardManager.current
    val copiedMsg = stringResource(R.string.copied)

    BackHandler(enabled = selecting || vm.canGoUp) {
        if (selecting) vm.clearSelection() else vm.up()
    }
    // a small tick when the selection changes: a stronger one for the first item
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(vm.selected.size) {
        when (vm.selected.size) {
            0 -> {}
            1 -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            else -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // floating dock: not part of the Scaffold's bottom bar any more, so the list scrolls under it with no band behind it.
    // (the full-width FULL style, the selection bar and the paste bar stay in the bottom bar as before)
    val floatDock = vm.dockOn && !selecting && vm.clipboard.isEmpty() && DockStyle.of(vm.dockStyle) != DockStyle.FULL
    val navInset = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockPad = if (floatDock) 96.dp + navInset else 0.dp
    val layoutDir = androidx.compose.ui.platform.LocalLayoutDirection.current

    // hardware keyboard: shortcuts (see KeyMap); the root keeps focus unless the search box or a dialog has it
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(searching, dialog == null) { if (!searching && dialog == null) runCatching { keyFocus.requestFocus() } }
    val onShortcut: (KeyMap.Act) -> Boolean = { act ->
        when (act) {
            KeyMap.Act.COPY -> if (selecting) { vm.copySelection(false); true } else false
            KeyMap.Act.CUT -> if (selecting) { vm.copySelection(true); true } else false
            KeyMap.Act.PASTE -> if (vm.clipboard.isNotEmpty()) { vm.paste(); true } else false
            KeyMap.Act.SELECT_ALL -> { vm.selectAll(); true }
            KeyMap.Act.DELETE -> if (selecting) { dialog = Dlg.Delete; true } else false
            KeyMap.Act.RENAME -> if (selItems.size == 1) { dialog = Dlg.Rename(selItems[0]); true } else false
            KeyMap.Act.ESCAPE -> if (selecting) { vm.clearSelection(); true } else false
            KeyMap.Act.REFRESH -> { vm.load(force = true); true }
            KeyMap.Act.NEW_FOLDER -> { dialog = Dlg.NewFolder; true }
            KeyMap.Act.UP -> if (vm.canGoUp) { vm.up(); true } else false
        }
    }

    Scaffold(
        modifier = Modifier.deskKeys(onShortcut).focusRequester(keyFocus).focusable(),
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = dockPad)) },
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = { Text(stringResource(R.string.selected_n, vm.selected.size)) },
                    navigationIcon = {
                        IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    },
                    actions = {
                        IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.select_all)) }
                    },
                )
            } else {
                val menuBox: @Composable () -> Unit = {
                        TransfersBadge(vm)
                        Box {
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.menu)) }
                            if (MenuStyle.of(vm.menuStyle) != MenuStyle.CLASSIC) {
                                val homeLabel = tr("Add this folder to Home", "ضيف المجلد ده للرئيسية")
                                val screenLabel = tr("Add this folder to Home screen", "ضيف المجلد ده لشاشة الهوم")
                                val bentoLabel = tr("Bento tiles", "بلاطات بينتو")
                                val gridLabel = stringResource(if (vm.gridMode) R.string.list_view else R.string.grid_view)
                                val hiddenLabel = stringResource(R.string.menu_hidden)
                                val nameLabel = stringResource(R.string.menu_sort_name)
                                val sizeLabel = stringResource(R.string.menu_sort_size)
                                val dateLabel = stringResource(R.string.menu_sort_date)
                                val toolsLabel = stringResource(R.string.tools)
                                val tabLabel = stringResource(R.string.new_tab)
                                val csvLabel = tr("Export this list (CSV)", "تصدير القائمة (CSV)")
                                StyledMainMenu(
                                    MenuStyle.of(vm.menuStyle), menuOpen, { menuOpen = false },
                                    listOf(
                                        MAct(MK.TOOLS, toolsLabel) { vm.dockSub = null; vm.sub = Sub.HUB },
                                        MAct(MK.NEW_TAB, tabLabel) { vm.newTab() },
                                        MAct(MK.HOME, homeLabel) { dialog = Dlg.HomeLink(vm.path, false) },
                                        MAct(MK.HOME_SCREEN, screenLabel) { dialog = Dlg.PinHome(vm.path, false) },
                                        MAct(MK.GRID, gridLabel, vm.gridMode) { vm.gridMode = !vm.gridMode; vm.saveSettings() },
                                        MAct(MK.BENTO, bentoLabel, vm.bentoTiles) { vm.bentoTiles = !vm.bentoTiles; vm.saveSettings() },
                                        MAct(MK.HIDDEN, hiddenLabel, vm.showHidden) { vm.toggleHidden() },
                                        MAct(MK.SORT_NAME, nameLabel, vm.sortBy == SortBy.NAME) { vm.setSort(SortBy.NAME) },
                                        MAct(MK.SORT_SIZE, sizeLabel, vm.sortBy == SortBy.SIZE) { vm.setSort(SortBy.SIZE) },
                                        MAct(MK.SORT_DATE, dateLabel, vm.sortBy == SortBy.DATE) { vm.setSort(SortBy.DATE) },
                                        MAct(MK.EXPORT, csvLabel) { vm.exportCsv() },
                                    ),
                                )
                            }
                            DropdownMenu(expanded = menuOpen && MenuStyle.of(vm.menuStyle) == MenuStyle.CLASSIC, onDismissRequest = { menuOpen = false }) {
                                val close = { menuOpen = false }
                                MI(stringResource(R.string.tools), Icons.Rounded.Build) { close(); vm.dockSub = null; vm.sub = Sub.HUB }
                                MI(stringResource(R.string.new_tab), Icons.Rounded.Add) { close(); vm.newTab() }
                                MI(tr("Add this folder to Home", "ضيف المجلد ده للرئيسية"), Icons.Rounded.Home) { close(); dialog = Dlg.HomeLink(vm.path, false) }
                                MI(tr("Add this folder to Home screen", "ضيف المجلد ده لشاشة الهوم"), Icons.Rounded.Apps) { close(); dialog = Dlg.PinHome(vm.path, false) }
                                MI(
                                    stringResource(if (vm.gridMode) R.string.list_view else R.string.grid_view),
                                    if (vm.gridMode) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                ) { close(); vm.gridMode = !vm.gridMode; vm.saveSettings() }
                                MI(tr("Bento tiles", "بلاطات بينتو"), if (vm.bentoTiles) Icons.Rounded.Check else Icons.Rounded.GridView) { close(); vm.bentoTiles = !vm.bentoTiles; vm.saveSettings() }
                                HorizontalDivider()
                                MI(stringResource(R.string.menu_hidden), if (vm.showHidden) Icons.Rounded.Check else null) { close(); vm.toggleHidden() }
                                MI(stringResource(R.string.menu_sort_name), if (vm.sortBy == SortBy.NAME) Icons.Rounded.Check else null) { close(); vm.setSort(SortBy.NAME) }
                                MI(stringResource(R.string.menu_sort_size), if (vm.sortBy == SortBy.SIZE) Icons.Rounded.Check else null) { close(); vm.setSort(SortBy.SIZE) }
                                MI(stringResource(R.string.menu_sort_date), if (vm.sortBy == SortBy.DATE) Icons.Rounded.Check else null) { close(); vm.setSort(SortBy.DATE) }
                                HorizontalDivider()
                                MI(tr("Export this list (CSV)", "تصدير القائمة (CSV)"), Icons.Rounded.Download) { close(); vm.exportCsv() }
                            }
                        }
                }
                // the bar colour also fills the status-bar area (clock / battery icons sit on top of it)
                Box(Modifier.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))) {
                RootBarTheme(vm.rootBarColor) {
                val hs = HeaderStyle.of(vm.headerStyle)
                if (hs != HeaderStyle.CLASSIC) {
                    ZileHeader(
                        hs,
                        HeaderData(
                            title = if (vm.path == "/") "/" else vm.path.substringAfterLast('/'),
                            rootMode = vm.rootMode, canGoUp = vm.canGoUp, items = rows.size,
                            onBack = { vm.up() },
                            onSearch = { searching = !searching; if (!searching) vm.query = "" },
                            onRoot = { vm.setRoot(!vm.rootMode) },
                            menu = menuBox,
                            path = { Breadcrumb(vm) },
                            sortLabel = when (vm.sortBy) { SortBy.NAME -> tr("Name", "الاسم"); SortBy.SIZE -> tr("Size", "الحجم"); else -> tr("Date", "التاريخ") },
                            gridMode = vm.gridMode,
                            onSort = { vm.setSort(when (vm.sortBy) { SortBy.NAME -> SortBy.SIZE; SortBy.SIZE -> SortBy.DATE; else -> SortBy.NAME }) },
                            onGrid = { vm.gridMode = !vm.gridMode; vm.saveSettings() },
                        ),
                    )
                } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (vm.rootMode) (LocalRootBarColor.current ?: MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)) else MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (vm.path == "/") "/" else vm.path.substringAfterLast('/'),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (vm.rootMode) {
                                    Text(
                                        "  ROOT",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                            Breadcrumb(vm)
                        }
                    },
                    navigationIcon = {
                        if (vm.canGoUp) {
                            IconButton(onClick = { vm.up() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.up)) }
                        }
                    },
                    actions = {
                        IconButton(onClick = { searching = !searching; if (!searching) vm.query = "" }) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.search))
                        }
                        IconButton(onClick = { vm.setRoot(!vm.rootMode) }) {
                            Icon(
                                Icons.Rounded.AdminPanelSettings,
                                stringResource(R.string.root_toggle),
                                tint = if (vm.rootMode) MaterialTheme.colorScheme.error else LocalContentColor.current,
                            )
                        }
                        menuBox()
                    },
                )
                }
                }
                }
            }
        },
        bottomBar = {
            Column {
            if (!floatDock) TransferStrip(vm, alone = !selecting && vm.clipboard.isEmpty() && !vm.dockOn)
            if (selecting) {
                // Paper design: dark floating pill with the three main actions
                Surface(
                    color = if (vm.dockColor != 0) Color(vm.dockColor) else MaterialTheme.colorScheme.inverseSurface,
                    contentColor = if (vm.dockColor != 0) onBarColor(Color(vm.dockColor)) else MaterialTheme.colorScheme.inverseOnSurface,
                    shape = RoundedCornerShape(32.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val single = selItems.singleOrNull()?.takeIf { !it.isDir }
                        BarAction(Icons.Rounded.ContentCopy, stringResource(R.string.copy), Modifier.weight(1f)) { vm.copySelection(false) }
                        BarAction(Icons.Rounded.ContentCut, stringResource(R.string.cut), Modifier.weight(1f)) { vm.copySelection(true) }
                        BarAction(Icons.Rounded.Share, stringResource(R.string.share), Modifier.weight(1f), enabled = single != null) { single?.let { vm.share(it) } }
                        BarAction(Icons.Rounded.Delete, stringResource(R.string.delete), Modifier.weight(1f)) { dialog = Dlg.Delete }
                        BarAction(Icons.Rounded.MoreHoriz, tr("More", "المزيد"), Modifier.weight(1f)) { selMenuOpen = true }
                    }
                }
            if (selecting && selMenuOpen) {
                androidx.compose.material3.ModalBottomSheet(onDismissRequest = { selMenuOpen = false }) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                                val close = { selMenuOpen = false }
                                MI(stringResource(R.string.select_all), Icons.Rounded.SelectAll) { close(); vm.selectAll() }
                                if (selItems.size == 1) {
                                    val one = selItems[0]
                                    val lower = one.name.lowercase()
                                    MI(stringResource(R.string.rename), Icons.Rounded.DriveFileRenameOutline) { close(); dialog = Dlg.Rename(one) }
                                    MI(stringResource(R.string.props), Icons.Rounded.Info) { close(); vm.showInfo(one) }
                                    MI(stringResource(R.string.copy_path), Icons.Rounded.ContentCopy) {
                                        close(); clipboardMgr.setText(AnnotatedString(one.path)); vm.message = copiedMsg
                                    }
                                    MI(tr("Copy as commands", "انسخ كأوامر"), Icons.Rounded.Terminal) { close(); dialog = Dlg.Cmds(one) }
                                    MI(
                                        if (one.path in vm.favorites) tr("Remove from favorites", "شيل من المفضلة") else tr("Add to favorites", "ضيف للمفضلة"),
                                        if (one.path in vm.favorites) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    ) { close(); vm.toggleFavorite(one.path) }
                                    MI(tr("Colour tag", "لون تمييز"), Icons.Rounded.Circle) { close(); dialog = Dlg.Tag(one) }
                                    MI(tr("Add to Home", "ضيف للرئيسية"), Icons.Rounded.Home) { close(); dialog = Dlg.HomeLink(one.path, !one.isDir) }
                                    MI(tr("Add to Home screen", "ضيف لشاشة الهوم"), Icons.Rounded.Apps) { close(); dialog = Dlg.PinHome(one.path, !one.isDir) }
                                    if (one.isDir) {
                                        MI(
                                            if (one.path in vm.locks) tr("Remove lock", "شيل القفل") else tr("Lock this folder", "اقفل المجلد"),
                                            if (one.path in vm.locks) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        ) { close(); vm.toggleLock(one.path) }
                                    } else {
                                        MI(stringResource(R.string.edit), Icons.Rounded.Edit) { close(); vm.openEditor(one) }
                                        MI(tr("Follow live", "تابع live"), Icons.Rounded.Visibility) { close(); vm.followLive(one) }
                                        MI(stringResource(R.string.share), Icons.Rounded.Share) { close(); vm.share(one) }
                                        MI(stringResource(R.string.open_with), Icons.Rounded.OpenInNew) { close(); vm.openWith(one) }
                                        if (vm.expert) {
                                            MI("Hex", Icons.Rounded.Memory) { close(); vm.hexView(one) }
                                            MI("Strings", Icons.Rounded.FormatListNumbered) { close(); vm.stringsView(one) }
                                        }
                                        if (lower.endsWith(".apk")) {
                                            MI(tr("APK info / install", "معلومات APK / تثبيت"), Icons.Rounded.Android) { close(); vm.apkView(one) }
                                        }
                                        if (lower.endsWith(".sh")) {
                                            MI(tr("Run script", "تشغيل السكربت"), Icons.Rounded.PlayArrow) { close(); vm.runScript(one, false) }
                                            if (vm.rootMode) MI(tr("Run script as root", "تشغيل السكربت كروت"), Icons.Rounded.Security) { close(); vm.runScript(one, true) }
                                        }
                                        if (ArcReader.supported(lower)) {
                                            MI(tr("Browse archive", "استعراض الأرشيف"), Icons.Rounded.FolderZip) { close(); vm.openArchive(one) }
                                            MI(tr("Extract here", "فك الضغط هنا"), Icons.Rounded.Unarchive) { close(); vm.extractHere(one) }
                                        }
                                    }
                                    if (vm.rootMode && vm.expert) {
                                        MI(tr("Permissions / owner / SELinux", "الصلاحيات / المالك / SELinux"), Icons.Rounded.Security) { close(); dialog = Dlg.Perms(one) }
                                        MI(tr("Create symlink", "إنشاء رابط رمزي"), Icons.Rounded.Link) { close(); dialog = Dlg.Symlink(one) }
                                    }
                                } else {
                                    MI(tr("Bulk rename", "إعادة تسمية جماعية"), Icons.Rounded.DriveFileRenameOutline) { close(); dialog = Dlg.BulkRename }
                                    if (selItems.size == 2) {
                                        val a = selItems[0]
                                        val b = selItems[1]
                                        if (!a.isDir && !b.isDir) MI(tr("Compare files", "مقارنة الملفين"), Icons.Rounded.Compare) { close(); vm.compareFiles(a, b) }
                                        if (a.isDir && b.isDir) MI(tr("Compare folders", "مقارنة المجلدين"), Icons.Rounded.Compare) { close(); vm.compareFolders(a, b) }
                                    }
                                }
                                HorizontalDivider()
                                // in root mode the archive is made by the system tar, so only tar.gz is offered there
                                if (!vm.rootMode) MI(tr("Compress to .zip", "ضغط zip"), Icons.Rounded.FolderZip) { close(); vm.compressSelected(true) }
                                MI(tr("Compress to .tar.gz", "ضغط tar.gz"), Icons.Rounded.FolderZip) { close(); vm.compressSelected(false) }
                    }
                }
            }
            } else if (vm.clipboard.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = { vm.paste() }) {
                            Icon(Icons.Rounded.ContentPaste, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.paste_n, vm.clipboard.size))
                        }
                        TextButton(onClick = { vm.clearClipboard() }) { Text(stringResource(R.string.clear)) }
                    }
                }
            }
            }
        },
        floatingActionButton = {
            if (!selecting && !vm.dockOn) {
                Box {
                    FloatingActionButton(onClick = { addOpen = true }, shape = androidx.compose.foundation.shape.CircleShape) { Icon(Icons.Rounded.Add, stringResource(R.string.add)) }
                    DropdownMenu(expanded = addOpen, onDismissRequest = { addOpen = false }) {
                        MI(stringResource(R.string.new_folder), Icons.Rounded.CreateNewFolder) { addOpen = false; dialog = Dlg.NewFolder }
                        MI(stringResource(R.string.new_file), Icons.Rounded.Description) { addOpen = false; dialog = Dlg.NewFile }
                        if (vm.clipboard.isNotEmpty()) MI(stringResource(R.string.paste_n, vm.clipboard.size), Icons.Rounded.ContentPaste) { addOpen = false; vm.paste() }
                    }
                }
            }
        },
    ) { inner ->
        var headerVisible by remember { mutableStateOf(true) }
        LaunchedEffect(vm.path) { headerVisible = true }
        val headerConn = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < -16f) headerVisible = false else if (available.y > 16f) headerVisible = true
                    return Offset.Zero
                }
            }
        }
        val contentPad = if (floatDock) PaddingValues(
            start = inner.calculateStartPadding(layoutDir), top = inner.calculateTopPadding(),
            end = inner.calculateEndPadding(layoutDir), bottom = 0.dp,
        ) else inner
        Column(Modifier.padding(contentPad).fillMaxSize().nestedScroll(headerConn)) {
            // ---- tab bar
            if (vm.tabs.size > 1) {
            ScrollableTabRow(selectedTabIndex = vm.tabIndex.coerceIn(0, (vm.tabs.size - 1).coerceAtLeast(0)), edgePadding = 8.dp) {
                vm.tabs.forEachIndexed { i, p ->
                    Tab(
                        selected = i == vm.tabIndex,
                        onClick = { vm.switchTab(i) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (p == "/") "/" else p.substringAfterLast('/'),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 110.dp),
                                )
                                if (vm.tabs.size > 1) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Close, stringResource(R.string.close), Modifier.clip(RoundedCornerShape(14.dp)).clickable { vm.closeTab(i) }.padding(16.dp).size(16.dp))
                                }
                            }
                        },
                    )
                }
                Tab(selected = false, onClick = { vm.newTab() }, icon = { Icon(Icons.Rounded.Add, stringResource(R.string.new_tab)) })
            }
            }

            if (searching) {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { IconButton(onClick = { vm.query = ""; searching = false }) { Icon(Icons.Rounded.Close, tr("Clear", "مسح")) } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            AnimatedVisibility(
                visible = headerVisible || selecting || searching,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
            // ---- storage meter (Paper design)
            if (!selecting && !searching && vm.bentoTiles) StoragePanel(vm, true, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), vm.storageColor)
            else if (!selecting && !searching && ZileStyle.of(vm.designStyle).roundedCards) StoragePanel(vm, false, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), vm.storageColor)

            // ---- quick places (+ favorites)
            val storage = stringResource(R.string.place_storage)
            val downloads = stringResource(R.string.place_downloads)
            val rootExtra by produceState(emptyList<Pair<String, String>>(), vm.rootMode) {
                value = if (!vm.rootMode) emptyList() else withContext(Dispatchers.IO) {
                    (RootShortcuts.dirs + RootShortcuts.files).filter { Fs.exists(it.first, true) }.map { it.second to it.first }
                }
            }
            val places = buildList {
                if (!vm.unpinPlaces) {
                    add(storage to vm.base)
                    add(downloads to Fs.join(vm.base, "Download"))
                }
                vm.homeLinks.forEach { (n, hp) -> add(n to hp) }
                vm.favorites.forEach { f -> add("★ " + (f.substringAfterLast('/').ifEmpty { "/" }) to f) }
                if (vm.rootMode && !vm.unpinSuggested) {
                    add("/" to "/"); add("/data" to "/data"); add("/system" to "/system")
                    add("/system/etc" to "/system/etc"); add("/vendor/etc" to "/vendor/etc"); add("/data/data" to "/data/data")
                    addAll(rootExtra)
                }
            }
            val chipSt = ChipStyle.of(vm.chipStyle)
            if (places.isNotEmpty() && !vm.hidePlaceChips) ChipsRow(
                chipSt,
                places.map { (label, p) ->
                    ChipItem(
                        label = label,
                        selected = vm.path == p,
                        icon = when {
                            label == storage -> Icons.Rounded.Storage
                            label == downloads -> Icons.Rounded.Download
                            label.startsWith("★") -> Icons.Rounded.Star
                            vm.homeLinks.any { it.second == p } -> if (java.io.File(p).isFile) Icons.Rounded.Description else Icons.Rounded.Link
                            else -> Icons.Rounded.Folder
                        },
                        dot = if (label == downloads) Color(0xFF6BB6F2) else Color(0xFF9AA7AD),
                        onClick = {
                            val hf = java.io.File(p)
                            if (RootShortcuts.isFile(p)) vm.openEditor(FileItem(p.substringAfterLast('/'), p, false, 0L, 0L))
                            else if (vm.homeLinks.any { it.second == p } && hf.isFile) vm.openWith(FileItem(hf.name, p, false, hf.length(), hf.lastModified()))
                            else vm.navigate(p)
                        },
                    )
                },
            )

            // ---- filter chips (file type)
            if (!vm.hideTypeChips) ChipsRow(
                chipSt,
                Cat.entries.map { c ->
                    ChipItem(
                        label = catLabel(c),
                        selected = vm.category == c,
                        icon = when (c) {
                            Cat.ALL -> Icons.Rounded.Apps
                            Cat.IMAGES -> Icons.Rounded.Image
                            Cat.VIDEO -> Icons.Rounded.Movie
                            Cat.AUDIO -> Icons.Rounded.MusicNote
                            Cat.DOCS -> Icons.Rounded.Description
                            Cat.APPS -> Icons.Rounded.Android
                            Cat.ARCHIVES -> Icons.Rounded.FolderZip
                        },
                        count = vm.catCount(c),
                        dot = when (c) {
                            Cat.IMAGES -> Color(0xFF6BB6F2)
                            Cat.VIDEO -> Color(0xFFFF7A6B)
                            Cat.AUDIO -> Color(0xFF7FD1A8)
                            Cat.DOCS -> Color(0xFFF2C46B)
                            Cat.APPS -> Color(0xFFB59CF2)
                            Cat.ARCHIVES -> Color(0xFFE59AC5)
                            else -> Color(0xFF9AA7AD)
                        },
                        onClick = { vm.category = c },
                    )
                },
            )

                }
            }

            // ---- running operations (queued) with a Cancel button
            if (vm.pending > 0) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(tr("Working... (${vm.pending} queued)", "جاري التنفيذ... (${vm.pending} في الطابور)"), Modifier.weight(1f))
                        TextButton(onClick = { vm.cancelOps() }) { Text(stringResource(R.string.cancel_op)) }
                    }
                }
            } else if (vm.loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }

            // slide the list a little: from the end when going deeper, from the start when going back
            var lastDepth by remember { mutableStateOf(vm.path.count { it == '/' }) }
            val slide = remember { androidx.compose.animation.core.Animatable(0f) }
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            LaunchedEffect(vm.path) {
                val depth = vm.path.count { it == '/' }
                val dir = depth.compareTo(lastDepth) * (if (rtl) -1 else 1)
                lastDepth = depth
                if (dir != 0) { slide.snapTo(dir * 48f); slide.animateTo(0f, tween(180)) }
            }
            // the spinner stays at least a moment, even when the folder re-reads instantly (otherwise a pull looks like it did nothing)
            var pulled by remember { mutableStateOf(false) }
            LaunchedEffect(pulled) {
                if (pulled) {
                    kotlinx.coroutines.delay(700)
                    androidx.compose.runtime.snapshotFlow { vm.loading }.first { !it }
                    pulled = false
                }
            }
            PullToRefreshBox(
                isRefreshing = pulled,
                onRefresh = { if (!pulled) { pulled = true; vm.load(force = true) } },
                modifier = Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationX = slide.value * density },
            ) {
                val err = vm.error
                val onDeleteSwipe = { item: FileItem -> vm.clearSelection(); vm.toggle(item.path); dialog = Dlg.Delete }
                // LazyVerticalGrid only composes what is on screen, so folder size is no reason to switch look;
                // only system paths in root mode go back to plain rows
                val tilesOk = vm.bentoTiles && !(vm.rootMode && !vm.path.startsWith(vm.base))
                when {
                    err != null -> Column(
                        // scrollable, so a pull-down still reaches PullToRefreshBox
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.err_open), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(err, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.load() }) { Text(stringResource(R.string.retry)) }
                    }
                    rows.isEmpty() && vm.loading -> SkeletonRows()
                    rows.isEmpty() -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                        val minH = maxHeight
                        // scrollable, so a pull-down still reaches PullToRefreshBox
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                            EmptyState(
                                Icons.Rounded.FolderOpen, stringResource(R.string.empty),
                                tr("Create a file or folder, or paste what you copied.", "اعمل ملف أو مجلد، أو الصق اللي نسخته."),
                                Modifier.heightIn(min = minH),
                            )
                        }
                    }
                    tilesOk -> {
                    val gs = rememberLazyGridState()
                    TrackFastScroll(5, { gs.firstVisibleItemIndex }, { gs.isScrollInProgress })
                    LazyVerticalGrid(
                        state = gs,
                        columns = GridCells.Fixed(hubCols(2)),
                        modifier = Modifier.fillMaxSize().warmOnPress(vm) { pos -> hitGrid(gs, pos) },
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = maxOf(88.dp, dockPad)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gridItems(
                            rows,
                            key = { it.path },
                            span = { if (it.isDir) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
                            contentType = { it.isDir },
                        ) { item ->
                            // only this cell is redrawn when its own selection changes, not every visible cell
                            val sel by remember(item.path) { derivedStateOf { item.path in vm.selected } }
                            val click: () -> Unit = { if (selecting) vm.toggle(item.path) else vm.openItem(item) }
                            if (item.isDir) {
                                BentoTile(vm, item, sel, click, { vm.toggle(item.path) }, { rows })
                            } else {
                                BentoFileRow(vm, item, sel, click, { vm.toggle(item.path) }, { rows })
                            }
                        }
                    }
                    }
                    vm.gridMode -> {
                    val gs = rememberLazyGridState()
                    TrackFastScroll(5, { gs.firstVisibleItemIndex }, { gs.isScrollInProgress })
                    LazyVerticalGrid(
                        state = gs,
                        columns = GridCells.Adaptive(if (vm.compact) 84.dp else 108.dp),
                        modifier = Modifier.fillMaxSize().warmOnPress(vm) { pos -> hitGrid(gs, pos) },
                        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 8.dp + dockPad),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gridItems(rows, key = { it.path }, contentType = { it.isDir }) { item ->
                            val sel by remember(item.path) { derivedStateOf { item.path in vm.selected } }
                            GridCell(
                                vm = vm,
                                item = item,
                                selected = sel,
                                onClick = { if (selecting) vm.toggle(item.path) else vm.openItem(item) },
                                onLongClick = { vm.toggle(item.path) },
                                dragRows = { rows },
                            )
                        }
                    }
                    }
                    else -> {
                    val ls = rememberLazyListState()
                    TrackFastScroll(5, { ls.firstVisibleItemIndex }, { ls.isScrollInProgress })
                    LazyColumn(
                        state = ls,
                        contentPadding = PaddingValues(bottom = dockPad),
                        modifier = (if (ZileStyle.of(vm.designStyle).roundedCards && layoutOf(ZileStyle.of(vm.designStyle)).let { it == ZileLayout.GRID || it == ZileLayout.LIST }) {
                            // wraps the rows (no fillMaxSize): the rounded card ends with the last row instead of a big empty block
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        } else {
                            Modifier.fillMaxSize()
                        }).warmOnPress(vm) { pos -> hitList(ls, pos) },
                    ) {
                        itemsIndexed(rows, key = { _, it -> it.path }, contentType = { _, it -> it.isDir }) { idx, item ->
                          Column {
                            // sorted by date: a small heading where the period changes (today, yesterday, this week ...)
                            if (vm.sortBy == SortBy.DATE && item.modified > 0L) {
                                val b = dateBucket(item.modified)
                                val prev = rows.getOrNull(idx - 1)
                                if (prev == null || prev.isDir != item.isDir || dateBucket(prev.modified) != b) {
                                    Text(b, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            val sel by remember(item.path) { derivedStateOf { item.path in vm.selected } }
                            val row = @Composable {
                                FileRow(
                                    vm = vm,
                                    item = item,
                                    selected = sel,
                                    onClick = { if (selecting) vm.toggle(item.path) else vm.openItem(item) },
                                    onLongClick = { vm.toggle(item.path) },
                                    dragRows = { rows },
                                )
                            }
                            // The swipe box stays in place while selecting (only switched off): if it was taken out, the row
                            // would be recreated under the finger on the first long press and the drag-out could not start.
                            if (vm.gestures) {
                                SwipeRow(enabled = !selecting, onCopy = { vm.copyOne(item.path) }, onDelete = { onDeleteSwipe(item) }, content = row)
                            } else {
                                row()
                            }
                          }
                        }
                    }
                    }
                }
            }
        }
        if (floatDock) {
            // the dock hovers over the list: no background, files scroll under it
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
              Column {
                TransferStrip(vm, alone = false) // running copies / moves sit just above the dock
                // slides away while you scroll down (same signal that hides the header), back when you scroll up or open the + menu
                AnimatedVisibility(
                    visible = headerVisible || addOpen,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                StyledDock(
                    DockStyle.of(vm.dockStyle), vm.dockColor,
                    buildList {
                        add(DockItem(Icons.Rounded.Home, tr("Files", "الملفات"), active = true) { vm.navigate(vm.base) })
                        add(DockItem(Icons.Rounded.Schedule, tr("Recent", "مؤخرًا")) { vm.dockSub = Sub.RECENT; vm.sub = Sub.RECENT })
                        if (vm.rootMode) add(DockItem(Icons.Rounded.Terminal, tr("Terminal", "ترمنال")) { vm.dockSub = Sub.TERMINAL; vm.sub = Sub.TERMINAL })
                    },
                    stringResource(R.string.add), { addOpen = true },
                ) {
                    DropdownMenu(expanded = addOpen, onDismissRequest = { addOpen = false }) {
                        MI(stringResource(R.string.new_folder), Icons.Rounded.CreateNewFolder) { addOpen = false; dialog = Dlg.NewFolder }
                        MI(stringResource(R.string.new_file), Icons.Rounded.Description) { addOpen = false; dialog = Dlg.NewFile }
                        if (vm.clipboard.isNotEmpty()) MI(stringResource(R.string.paste_n, vm.clipboard.size), Icons.Rounded.ContentPaste) { addOpen = false; vm.paste() }
                    }
                }
                }
              }
            }
        }
    }

    // ---- dialogs ----
    when (val d = dialog) {
        null -> {}
        is Dlg.HomeLink -> NameDialog(tr("Shortcut name", "اسم الاختصار"), d.path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }, stringResource(R.string.ok), { dialog = null }) {
            vm.addHomeLink(it, d.path); dialog = null
            vm.message = tr("Added to Home", "اتضاف للرئيسية")
        }
        is Dlg.PinHome -> {
            val pinCtx = LocalContext.current
            NameDialog(tr("Name on the Home screen", "الاسم على شاشة الهوم"), d.path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }, stringResource(R.string.ok), { dialog = null }) {
                dialog = null
                if (!HomeShortcuts.pin(pinCtx, it, d.path, d.isFile)) vm.message = tr("This launcher can't add shortcuts", "اللانشر ده مش بيدعم إضافة الاختصارات")
            }
        }
        Dlg.NewFolder -> NameDialog(stringResource(R.string.new_folder), "", stringResource(R.string.create), { dialog = null }) {
            vm.createFolder(it); dialog = null
        }
        Dlg.NewFile -> NameDialog(stringResource(R.string.new_file), "", stringResource(R.string.create), { dialog = null }) {
            vm.createFile(it); dialog = null
        }
        Dlg.Delete -> {
            var permanent by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                text = {
                    Column {
                        Text(stringResource(R.string.delete_q, vm.selected.size))
                        Row(
                            Modifier.fillMaxWidth().clickable { permanent = !permanent },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = permanent, onCheckedChange = { permanent = it })
                            Text(stringResource(R.string.delete_permanent), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (vm.deleteIsRisky) {
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.warn_protected), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        // inside system / app-data paths a second, stronger confirmation comes first
                        if (vm.deleteIsRisky) dialog = Dlg.DeleteFinal(permanent) else { vm.deleteSelected(permanent); dialog = null }
                    }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is Dlg.DeleteFinal -> {
            var understood by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                icon = { Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error) },
                title = { Text(stringResource(R.string.delete_final_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.delete_final_q), color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        vm.selected.take(5).forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                        if (vm.selected.size > 5) Text("+ ${vm.selected.size - 5}", style = MaterialTheme.typography.bodySmall)
                        Row(
                            Modifier.fillMaxWidth().clickable { understood = !understood },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = understood, onCheckedChange = { understood = it })
                            Text(stringResource(R.string.delete_final_ok), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = understood, onClick = { vm.deleteSelected(d.permanent); dialog = null }) {
                        Text(stringResource(R.string.delete_final_btn), color = if (understood) MaterialTheme.colorScheme.error else Color.Unspecified)
                    }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is Dlg.Rename -> NameDialog(stringResource(R.string.rename), d.item.name, stringResource(R.string.ok), { dialog = null }) {
            val n = it.trim()
            // a changed extension can stop the file from opening in its app: ask once before doing it
            if (Fs.validName(n) && RenameGuard.changed(d.item.name, n, d.item.isDir)) dialog = Dlg.RenameExt(d.item, n)
            else { vm.rename(d.item, it); dialog = null }
        }
        is Dlg.RenameExt -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(tr("Change the extension?", "تغيّر الامتداد؟")) },
            text = { Text(RenameGuard.warning(d.item.name, d.newName)) },
            confirmButton = { TextButton(onClick = { vm.rename(d.item, d.newName); dialog = null }) { Text(tr("Rename anyway", "غيّر برضه"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { dialog = Dlg.Rename(d.item) }) { Text(tr("Back", "رجوع")) } },
        )
        is Dlg.Cmds -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(tr("Copy as commands", "انسخ كأوامر")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileCmds.commands(d.item.path, d.item.isDir).forEach { c ->
                        Column(Modifier.fillMaxWidth().clickable { clipboardMgr.setText(AnnotatedString(c.text)); vm.message = copiedMsg; dialog = null }) {
                            Text(c.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(c.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.close)) } },
        )
        Dlg.BulkRename -> {
            var template by remember { mutableStateOf("{name}_{n}") }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(tr("Bulk rename", "إعادة تسمية جماعية")) },
                text = {
                    Column {
                        OutlinedTextField(value = template, onValueChange = { template = it }, singleLine = true, label = { Text(stringResource(R.string.name)) })
                        Spacer(Modifier.height(8.dp))
                        Text("{n} = 001, 002 ...   {name}   {date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        selItems.take(3).zip(bulkPreview(selItems, template)).forEach { (f, n) ->
                            Text("${f.name}  →  $n", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { vm.bulkRename(selItems, template); dialog = null }) { Text(stringResource(R.string.apply)) } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is Dlg.Perms -> PermsDialog(vm, d.item) { dialog = null }
        is Dlg.Symlink -> NameDialog(
            tr("Create symlink here", "إنشاء رابط رمزي هنا"), d.item.name + "_link", stringResource(R.string.create), { dialog = null },
        ) { vm.symlink(d.item, it); dialog = null }
        is Dlg.Tag -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(tr("Colour tag", "لون تمييز")) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TAG_COLORS.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(14.dp)).background(c)
                                .clickable { vm.setTag(d.item.path, i + 1); dialog = null },
                        )
                    }
                    IconButton(onClick = { vm.setTag(d.item.path, 0); dialog = null }) { Icon(Icons.Rounded.Close, tr("Clear", "مسح")) }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    vm.info?.let { inf -> InfoDialog(vm, inf, onPerms = { dialog = Dlg.Perms(inf.item); vm.info = null }) }
}

// ============================================================================ rows and grid cells

@Composable
private fun SwipeRow(enabled: Boolean, onCopy: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> onCopy()
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                else -> {}
            }
            false // the row always snaps back; the action itself happened
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val copy = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize()
                    .background(if (copy) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (copy) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(if (copy) Icons.Rounded.ContentCopy else Icons.Rounded.Delete, null)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

@Composable
private fun Badges(vm: FilesViewModel, item: FileItem) {
    val tag = vm.tags[item.path]?.toIntOrNull()
    if (tag != null && tag in 1..TAG_COLORS.size) {
        Box(Modifier.padding(end = 4.dp).size(10.dp).clip(RoundedCornerShape(5.dp)).background(TAG_COLORS[tag - 1]))
    }
    if (item.path in vm.favorites) Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = Color(0xFFEAB308))
    if (item.path in vm.locks) Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp))
    if (item.path in vm.notes) Icon(Icons.Rounded.Edit, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FileRow(vm: FilesViewModel, item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, dragRows: () -> List<FileItem>) {
    val ctx = LocalContext.current
    val app = rememberAppLite(item)
    val meta0 = remember(item) { metaOf(item, ctx) }
    val meta = if (app != null) item.name + (if (meta0.isEmpty()) "" else " · $meta0") else meta0
    val title = app?.label ?: item.name
    val cs = MaterialTheme.colorScheme
    // redrawn only when the selection becomes empty or not empty, not on every tick of another row
    val noSelection by remember { derivedStateOf { vm.selected.isEmpty() } }
    val click = Modifier.fileDragOut(vm, item, dragRows).combinedClickable(onClick = onClick, onLongClick = onLongClick).onSecondaryClick(onLongClick)
    when (layoutOf(ZileStyle.of(vm.designStyle))) {
        // DENSE: one monospace line per file, no icons bigger than text, name left / meta right
        ZileLayout.DENSE -> Row(
            click.fillMaxWidth().background(if (selected) cs.secondaryContainer else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileIcon(item, vm.rootMode, 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(item.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 13.sp)
            Badges(vm, item)
            Spacer(Modifier.width(8.dp))
            Text(meta, maxLines = 1, color = cs.onSurfaceVariant,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 10.sp)
        }

        // BENTO: every file is its own rounded card with a gap between cards
        ZileLayout.BENTO -> Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (selected) cs.secondaryContainer else cs.surfaceContainerHigh),
        ) {
            ListItem(
                modifier = click,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { FileIcon(item, vm.rootMode, if (vm.compact) 28.dp else 40.dp, canPreview = noSelection, checked = selected) },
                headlineContent = { Text(middleCut(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = if (vm.compact) null else { { Text(meta, style = MaterialTheme.typography.bodySmall, maxLines = 1) } },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Badges(vm, item)
                    }
                },
            )
        }

        // LIST: classic rows without dividers
        ZileLayout.LIST -> Column {
            ListItem(
                modifier = click,
                colors = ListItemDefaults.colors(containerColor = if (selected) cs.secondaryContainer else Color.Transparent),
                leadingContent = { FileIcon(item, vm.rootMode, if (vm.compact) 28.dp else 40.dp, canPreview = noSelection, checked = selected) },
                headlineContent = { Text(middleCut(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = if (vm.compact) null else { { Text(meta, style = MaterialTheme.typography.bodySmall, maxLines = 1) } },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Badges(vm, item)
                        if (vm.compact) Text(meta, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                },
            )
        }

        // GRID (default): original row
        ZileLayout.GRID -> ListItem(
            modifier = click,
            colors = ListItemDefaults.colors(containerColor = if (selected) cs.secondaryContainer else Color.Transparent),
            leadingContent = { FileIcon(item, vm.rootMode, if (vm.compact) 28.dp else 40.dp, canPreview = noSelection, checked = selected) },
            headlineContent = { Text(middleCut(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (vm.compact) null else { { Text(meta, style = MaterialTheme.typography.bodySmall, maxLines = 1) } },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Badges(vm, item)
                    if (vm.compact) Text(meta, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = cs.primary)
                }
            },
        )
    }
}

/** Clickable path: Internal > Download > Zest. Tap a part to jump back to that folder. */
@Composable
private fun Breadcrumb(vm: FilesViewModel) {
    val base = vm.base
    val parts = ArrayList<Pair<String, String>>()   // label to full path
    if (vm.path == base || vm.path.startsWith("$base/")) {
        parts.add(tr("Internal", "الداخلية") to base)
        var acc = base
        vm.path.removePrefix(base).split('/').filter { it.isNotEmpty() }.forEach { acc = "$acc/$it"; parts.add(it to acc) }
    } else {
        parts.add("/" to "/")
        var acc = ""
        vm.path.split('/').filter { it.isNotEmpty() }.forEach { acc = "$acc/$it"; parts.add(it to acc) }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(vm.path, parts.size) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, (label, p) ->
            if (i > 0) Text("›", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val last = i == parts.lastIndex
            Text(
                label, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !last) { vm.navigate(p) }.padding(horizontal = 4.dp, vertical = 3.dp),
            )
        }
    }
}

/** Heading for the date-sorted list. Day counts are plain 24-hour steps, not calendar days. */
@Composable
private fun dateBucket(ms: Long): String {
    val days = ((System.currentTimeMillis() - ms) / 86_400_000L).coerceAtLeast(0L)
    return when {
        days < 1 -> tr("Today", "النهارده")
        days < 2 -> tr("Yesterday", "إمبارح")
        days < 7 -> tr("This week", "الأسبوع ده")
        days < 30 -> tr("This month", "الشهر ده")
        days < 365 -> tr("This year", "السنة دي")
        else -> tr("Older", "أقدم")
    }
}

/** Grey placeholder rows while a slow folder (root mode) is loading; calmer than a lone spinner. */
@Composable
private fun SkeletonRows() {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.4f, 1f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "a")
    val c = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        repeat(9) {
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).graphicsLayer { alpha = a }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(c))
                Spacer(Modifier.width(12.dp))
                Column {
                    Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(8.dp)).background(c))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(8.dp)).background(c))
                }
            }
        }
    }
}

/** Colour by file type, so a colour carries information: folders, media, audio and documents, everything else. */
@Composable
private fun bentoColors(item: FileItem): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when {
        item.isDir -> cs.primaryContainer to cs.onPrimaryContainer
        Cat.IMAGES.matches(item.name) || Cat.VIDEO.matches(item.name) -> cs.tertiaryContainer to cs.onTertiaryContainer
        Cat.AUDIO.matches(item.name) || Cat.DOCS.matches(item.name) -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.surfaceContainerHigh to cs.onSurface
    }
}

/** Fade-in that plays once per item. rememberSaveable survives the item leaving and re-entering a lazy list, so scrolling back does not flash. */
@Composable
private fun rememberAppear(): Float {
    var shown by rememberSaveable { mutableStateOf(false) }
    val seenBefore = remember { shown } // true when the item comes back into view: skip the animation
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(220), label = "appear")
    return if (seenBefore) 1f else a
}

/** Press-scale shared by the bento tile and row. */
@Composable
private fun rememberPress(src: MutableInteractionSource, to: Float): Float {
    val pressed by src.collectIsPressedAsState()
    return animateFloatAsState(if (pressed) to else 1f, tween(120), label = "press").value
}

/** Bento tile for a folder: soft fade-in and a small press-scale. */
@Composable
private fun BentoTile(vm: FilesViewModel, item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, dragRows: () -> List<FileItem>) {
    val ctx = LocalContext.current
    val app = rememberAppLite(item)
    val meta0 = remember(item) { metaOf(item, ctx) }
    val meta = if (app != null) item.name + (if (meta0.isEmpty()) "" else " · $meta0") else meta0
    val title = app?.label ?: item.name
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = bentoColors(item)
    val text = if (selected) cs.onPrimary else fg
    val src = remember { MutableInteractionSource() }
    val press = rememberPress(src, 0.96f)
    val appear = rememberAppear()
    Column(
        // min height, not fixed: a bigger system font scale makes the tile grow instead of cutting the name
        Modifier.fillMaxWidth().heightIn(min = if (vm.compact) 84.dp else 108.dp)
            .graphicsLayer { val k = press * (0.94f + 0.06f * appear); scaleX = k; scaleY = k; alpha = appear }
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) cs.primary else bg)
            .fileDragOut(vm, item, dragRows)
            .semantics { this.selected = selected }
            .combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick, onLongClick = onLongClick).onSecondaryClick(onLongClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FileIcon(item, vm.rootMode, 28.dp, selected = selected)
            Spacer(Modifier.weight(1f))
            Badges(vm, item)
            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = cs.onPrimary)
        }
        Column {
            Text(title, maxLines = if (vm.compact) 1 else 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, color = text)
            if (!vm.compact) Text(meta, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = text.copy(alpha = 0.7f))
        }
    }
}

/** Files under the folder tiles: a full-width rounded row, tinted by type. */
@Composable
private fun BentoFileRow(vm: FilesViewModel, item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, dragRows: () -> List<FileItem>) {
    val ctx = LocalContext.current
    val app = rememberAppLite(item)
    val meta0 = remember(item) { metaOf(item, ctx) }
    val meta = if (app != null) item.name + (if (meta0.isEmpty()) "" else " · $meta0") else meta0
    val title = app?.label ?: item.name
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = bentoColors(item)
    val text = if (selected) cs.onPrimary else fg
    val src = remember { MutableInteractionSource() }
    val press = rememberPress(src, 0.98f)
    val appear = rememberAppear()
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer { scaleX = press; scaleY = press; alpha = appear }
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.primary else bg)
            .fileDragOut(vm, item, dragRows)
            .semantics { this.selected = selected }
            .combinedClickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick, onLongClick = onLongClick).onSecondaryClick(onLongClick)
            .padding(horizontal = 14.dp, vertical = if (vm.compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item, vm.rootMode, if (vm.compact) 24.dp else 32.dp, selected = selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, color = text)
            if (!vm.compact) Text(meta, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = text.copy(alpha = 0.7f))
        }
        Badges(vm, item)
        if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = cs.onPrimary)
    }
}

@Composable
private fun GridCell(vm: FilesViewModel, item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, dragRows: () -> List<FileItem>) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .fileDragOut(vm, item, dragRows)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).onSecondaryClick(onLongClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(if (vm.compact) 52.dp else 72.dp), contentAlignment = Alignment.Center) {
            FileIcon(item, vm.rootMode, if (vm.compact) 52.dp else 72.dp)
            Row(Modifier.align(Alignment.TopEnd)) { Badges(vm, item) }
            if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.BottomEnd), tint = MaterialTheme.colorScheme.primary)
        }
        Text(rememberAppLite(item)?.label ?: item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text(stringResource(R.string.name)) })
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================================================================ dialog: permissions / owner / SELinux

/** 4-digit octal text of a mode, e.g. 420 -> "0644". */
internal fun toOctal(mode: Int): String = String.format(Locale.US, "%04o", mode and 0xFFF)

private val OWNER_REGEX = Regex("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+)?$")

@Composable
fun PermsDialog(vm: FilesViewModel, item: FileItem, onDismiss: () -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var origMode by remember { mutableStateOf(0) }
    var mode by remember { mutableStateOf(0) }
    var octal by remember { mutableStateOf("0000") }
    var origOwner by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf("") }
    var origCtx by remember { mutableStateOf("") }
    var selinux by remember { mutableStateOf("") }
    var recursive by remember { mutableStateOf(false) }

    LaunchedEffect(item.path) {
        val (p, c) = withContext(Dispatchers.IO) { Fs.perms(item.path, true) to Sys.selinux(item.path, true) }
        // p looks like "644 root root"
        failed = p == null
        val parts = p?.trim()?.split(" ").orEmpty()
        val m = parts.getOrNull(0)?.toIntOrNull(8) ?: 0
        origMode = m; mode = m; octal = toOctal(m)
        if (parts.size >= 3) { origOwner = parts[1] + ":" + parts[2]; owner = origOwner }
        origCtx = c ?: ""; selinux = origCtx
        loaded = true
    }

    fun setMode(m: Int) { mode = m and 0xFFF; octal = toOctal(mode) }

    val ownerOk = owner.isBlank() || OWNER_REGEX.matches(owner.trim())
    val ctxOk = selinux.isBlank() || !selinux.contains(' ')
    val changed = mode != origMode || (owner.isNotBlank() && owner.trim() != origOwner) || (selinux.isNotBlank() && selinux.trim() != origCtx)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Permissions", "الصلاحيات")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(item.path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(8.dp))
                if (!loaded) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (failed) {
                    Text(tr("Could not read the permissions (root access is needed).", "مقدرتش أقرأ الصلاحيات (محتاج صلاحية روت)."), color = MaterialTheme.colorScheme.error)
                } else {
                    // ---- chmod grid: rows = owner / group / others, columns = read / write / execute
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1.3f))
                        listOf(tr("Read", "قراءة"), tr("Write", "كتابة"), tr("Exec", "تنفيذ")).forEach {
                            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    val rows = listOf(tr("Owner", "المالك") to 6, tr("Group", "المجموعة") to 3, tr("Others", "الباقي") to 0)
                    rows.forEach { (label, shift) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1.3f))
                            listOf(4, 2, 1).forEach { bit ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Checkbox(
                                        checked = ((mode shr shift) and bit) != 0,
                                        onCheckedChange = { on ->
                                            val mask = bit shl shift
                                            setMode(if (on) mode or mask else mode and mask.inv())
                                        },
                                    )
                                }
                            }
                        }
                    }
                    // ---- special bits
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        listOf("setuid" to 4, "setgid" to 2, "sticky" to 1).forEach { (label, bit) ->
                            val mask = bit shl 9
                            Row(
                                Modifier.weight(1f).clickable { setMode(mode xor mask) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = (mode and mask) != 0, onCheckedChange = { on -> setMode(if (on) mode or mask else mode and mask.inv()) })
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = octal,
                        onValueChange = { t ->
                            val clean = t.filter { it in '0'..'7' }.take(4)
                            octal = clean
                            if (clean.length >= 3) mode = clean.toInt(8) and 0xFFF
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.chmod_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    // ---- chown
                    OutlinedTextField(
                        value = owner,
                        onValueChange = { owner = it.trim() },
                        singleLine = true,
                        isError = !ownerOk,
                        label = { Text(tr("Owner  user:group", "المالك  مستخدم:مجموعة")) },
                        supportingText = { Text("root:root   system:system   1000:1000") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // ---- SELinux
                    OutlinedTextField(
                        value = selinux,
                        onValueChange = { selinux = it.trim() },
                        singleLine = true,
                        isError = !ctxOk,
                        label = { Text("SELinux context") },
                        supportingText = { Text("u:object_r:system_file:s0") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { vm.restoreContext(item); onDismiss() }) {
                        Text(tr("Restore default context (restorecon)", "رجّع السياق الافتراضي (restorecon)"))
                    }
                    if (item.isDir) {
                        Row(
                            Modifier.fillMaxWidth().clickable { recursive = !recursive },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = recursive, onCheckedChange = { recursive = it })
                            Text(tr("Apply to everything inside (-R)", "طبّق على كل اللي جوّه (-R)"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (Fs.isProtected(item.path)) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.warn_protected), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = loaded && !failed && changed && ownerOk && ctxOk && octal.length >= 3,
                onClick = {
                    if (mode != origMode) vm.applyMode(item, toOctal(mode), recursive)
                    if (owner.isNotBlank() && owner.trim() != origOwner) vm.applyOwner(item, owner.trim(), recursive)
                    if (selinux.isNotBlank() && selinux.trim() != origCtx) vm.applyContext(item, selinux.trim(), recursive)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================================================================ dialog: extended file info

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false, onClick: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

@Composable
fun InfoDialog(vm: FilesViewModel, inf: InfoState, onPerms: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val copied = stringResource(R.string.copied)
    val item = inf.item
    var note by remember(item.path) { mutableStateOf(inf.note ?: "") }

    // a folder's size takes a moment (du), so it is measured here and not before the dialog opens
    val folderSize by produceState<String?>(null, item.path) {
        value = if (!item.isDir) null else withContext(Dispatchers.IO) {
            val r = Shell.run("du -sk ${Shell.q(item.path)} 2>/dev/null", vm.rootMode)
            r.out.trim().substringBefore('\t').toLongOrNull()?.let { Formatter.formatFileSize(ctx, it * 1024L) } ?: "?"
        }
    }

    val save = { if (note.trim() != (inf.note ?: "")) vm.setNote(item.path, note) }
    val close = { save(); vm.info = null }
    val copy = { text: String -> clip.setText(AnnotatedString(text)); vm.message = copied }

    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                InfoRow(stringResource(R.string.prop_path), item.path, true) { copy(item.path) }
                InfoRow(
                    stringResource(R.string.prop_type),
                    if (item.isDir) stringResource(R.string.type_folder)
                    else item.name.substringAfterLast('.', "").uppercase().ifEmpty { stringResource(R.string.type_file) },
                )
                InfoRow(
                    stringResource(R.string.prop_size),
                    if (item.isDir) (folderSize ?: "…") else "${Formatter.formatFileSize(ctx, item.size)}  (${item.size} B)",
                )
                if (item.modified > 0) InfoRow(stringResource(R.string.prop_modified), dateFmt.format(Date(item.modified)))
                inf.perms?.let { InfoRow(stringResource(R.string.prop_perms), it, true) }
                inf.selinux?.let { InfoRow("SELinux", it, true) { copy(it) } }
                inf.times?.let { InfoRow(tr("Times / inode", "التواريخ / inode"), it, true) }
                inf.sha?.let { InfoRow(stringResource(R.string.prop_sha), it, true) { copy(it) } }
                inf.md5?.let { InfoRow("MD5", it, true) { copy(it) } }
                inf.exif?.let { InfoRow("EXIF", it) }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(tr("Note (stays on this phone)", "ملاحظة (بتفضل على الموبايل ده)")) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
            }
        },
        confirmButton = { TextButton(onClick = { close() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            if (inf.perms != null) {
                TextButton(onClick = { save(); onPerms() }) { Text(stringResource(R.string.chmod)) }
            }
        },
    )
}

// ============================================================================ dialog: text viewer (hex / strings / script output / archive list / APK info)

@Composable
fun TextViewerDialog(vm: FilesViewModel, st: TextViewState) {
    val clip = LocalClipboardManager.current
    val copied = stringResource(R.string.copied)
    var filter by remember(st) { mutableStateOf("") }
    var wrap by remember(st) { mutableStateOf(false) }
    val shown = remember(st, filter) {
        val t = if (filter.isBlank()) st.text
        else st.text.lineSequence().filter { it.contains(filter, ignoreCase = true) }.joinToString("\n")
        // one Text with hundreds of thousands of characters gets slow, so the view is capped
        if (t.length > 200_000) t.substring(0, 200_000) + "\n…" else t
    }
    Dialog(onDismissRequest = { vm.viewer = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding()) {
                TopAppBar(
                    title = { Text(st.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { IconButton(onClick = { vm.viewer = null }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                    actions = {
                        st.apkItem?.let { apk ->
                            IconButton(onClick = { vm.installApk(apk) }) { Icon(Icons.Rounded.Download, tr("Install", "تثبيت")) }
                        }
                        IconButton(onClick = { wrap = !wrap }) {
                            Icon(Icons.Rounded.WrapText, tr("Wrap lines", "التفاف السطور"), tint = if (wrap) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                        }
                        IconButton(onClick = { clip.setText(AnnotatedString(st.text)); vm.message = copied }) {
                            Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy))
                        }
                    },
                )
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    singleLine = true,
                    placeholder = { Text(tr("Filter lines", "فلتر السطور")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val v = rememberScrollState()
                    val h = rememberScrollState()
                    Text(
                        shown,
                        modifier = Modifier.fillMaxSize().verticalScroll(v)
                            .then(if (wrap) Modifier else Modifier.horizontalScroll(h))
                            .padding(8.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        softWrap = wrap,
                    )
                }
            }
        }
    }
}

// ============================================================================ dialog: diff (shown before a save and for "compare files")

@Composable
fun DiffDialog(vm: FilesViewModel, st: DiffState) {
    val added = st.lines.count { it.kind == '+' }
    val removed = st.lines.count { it.kind == '-' }
    val close = { vm.diff = null }
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding()) {
                TopAppBar(
                    title = {
                        Column {
                            Text(st.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("+$added   -$removed", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    navigationIcon = { IconButton(onClick = { close() }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                )
                if (st.warn) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.warn_protected),
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (st.lines.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(tr("No differences", "مفيش اختلافات"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(st.lines) { l ->
                            val bg = when (l.kind) {
                                '+' -> Color(0x3322C55E)
                                '-' -> Color(0x33EF4444)
                                else -> Color.Transparent
                            }
                            Text(
                                "${l.kind} ${l.text}",
                                Modifier.fillMaxWidth().background(bg).padding(horizontal = 8.dp, vertical = 1.dp),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = dialogBottomLift()),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val confirm = st.onConfirm
                    if (confirm != null) {
                        TextButton(onClick = { close() }) { Text(stringResource(R.string.cancel)) }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { vm.diff = null; confirm() }) {
                            Icon(Icons.Rounded.Save, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.save))
                        }
                    } else {
                        Button(onClick = { close() }) { Text(stringResource(R.string.close)) }
                    }
                }
            }
        }
    }
}

// ============================================================================ dialog: first-run tour

@Composable
fun TourDialog(vm: FilesViewModel) {
    val steps = remember {
        listOf(
            Triple(
                Icons.Rounded.FolderOpen,
                tr("Welcome to Zile", "أهلاً بيك في Zile"),
                tr(
                    "Browse, search and sort your files. Long-press an item to select it, then copy, move, rename, compress or delete from the top bar.",
                    "تصفّح ملفاتك وابحث ورتّب. اضغط ضغطة طويلة على أي عنصر علشان تحدده، وبعدها انسخ أو انقل أو غيّر الاسم أو اضغط أو احذف من الشريط اللي فوق.",
                ),
            ),
            Triple(
                Icons.Rounded.DeleteSweep,
                tr("Nothing is lost by accident", "مفيش حاجة بتضيع بالغلط"),
                tr(
                    "Deleted items go to an in-app trash with an Undo button. Every edit shows exactly what changed before it is saved, and a .bak copy is kept.",
                    "اللي بتحذفه بيروح لسلة جوه التطبيق وفيه زر تراجع. وأي تعديل بيوريك بالظبط إيه اللي اتغيّر قبل الحفظ، وبتتحفظ نسخة .bak.",
                ),
            ),
            Triple(
                Icons.Rounded.Build,
                tr("Tools and root", "الأدوات والروت"),
                tr(
                    "Menu > Tools has the terminal, storage analysis, apps, logs and more; long-press a tool to pin it. The shield icon turns on root mode. You can replay this tour from Settings.",
                    "القائمة > الأدوات فيها الترمنال وتحليل التخزين والتطبيقات والسجلات وأكتر، واضغط ضغطة طويلة على أداة علشان تثبّتها. أيقونة الدرع بتشغّل وضع الروت. وتقدر تعيد الجولة من الإعدادات.",
                ),
            ),
        )
    }
    var i by remember { mutableStateOf(0) }
    val last = steps.lastIndex
    val finish = { vm.tourDone = true; vm.saveSettings() }
    val step = steps[i.coerceIn(0, last)]

    AlertDialog(
        onDismissRequest = { finish() },
        icon = { Icon(step.first, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(step.second) },
        text = {
            Column {
                Text(step.third)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    steps.indices.forEach { n ->
                        Box(
                            Modifier.size(if (n == i) 18.dp else 6.dp, 6.dp).clip(RoundedCornerShape(3.dp))
                                .background(if (n == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (i >= last) finish() else { i += 1 } }) {
                Text(stringResource(if (i >= last) R.string.done else R.string.next))
            }
        },
        dismissButton = {
            Row {
                if (i > 0) TextButton(onClick = { i -= 1 }) { Text(stringResource(R.string.back)) }
                if (i < last) TextButton(onClick = { finish() }) { Text(stringResource(R.string.skip)) }
            }
        },
    )
}
