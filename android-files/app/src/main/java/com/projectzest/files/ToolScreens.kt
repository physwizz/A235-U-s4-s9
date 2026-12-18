@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.text.style.TextAlign
import android.content.Context
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================ frame + helpers

private val toolDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

private fun toolTitle(s: Sub): String = when (s) {
    Sub.HUB -> stringResourceFree("Tools", "الأدوات")
    Sub.TERMINAL -> stringResourceFree("Terminal", "الترمنال")
    Sub.STORAGE -> stringResourceFree("Storage analysis", "تحليل التخزين")
    Sub.TRASH -> stringResourceFree("Trash", "سلة المحذوفات")
    Sub.AUDIT -> stringResourceFree("Audit log", "سجل العمليات")
    Sub.MOUNTS -> stringResourceFree("Mounts", "نقاط التركيب")
    Sub.BUILDPROP -> stringResourceFree("System files", "ملفات النظام")
    Sub.DEVICE -> stringResourceFree("Device info", "معلومات الجهاز")
    Sub.APPS -> stringResourceFree("Apps", "التطبيقات")
    Sub.LOGCAT -> "Logcat"
    Sub.MODULES -> stringResourceFree("Modules and boot scripts", "الموديولات وسكربتات الإقلاع")
    Sub.SNAPSHOTS -> stringResourceFree("Snapshots", "اللقطات")
    Sub.SETTINGS -> stringResourceFree("Settings", "الإعدادات")
    Sub.DESIGNS -> stringResourceFree("Design", "التصميم")
    Sub.RECENT -> stringResourceFree("Recent files", "الملفات الأخيرة")
    Sub.CONTENT -> stringResourceFree("Search inside files", "بحث داخل الملفات")
    Sub.IMAGES -> stringResourceFree("Images", "الصور")
    Sub.REBOOT, Sub.PROPS, Sub.ART, Sub.PROCS, Sub.KERNEL, Sub.THERMAL, Sub.DISPLAY, Sub.SECURITY, Sub.CRASHES -> quickTitle(s)
    Sub.FREEZE, Sub.FSCK -> easyTitle(s)
    Sub.ORGANIZE, Sub.PRIVACY, Sub.SELINUX, Sub.BATTERY, Sub.BATCH -> easy2Title(s)
    Sub.HASHCHECK, Sub.ROMAUDIT, Sub.ZIPBUILD, Sub.WRITERS -> easy3Title(s)
    Sub.ROMCMP, Sub.VAULT, Sub.BOOTTIME, Sub.DEBLOAT, Sub.CHARGEMON -> easy4Title(s)
    Sub.GAMESAVES, Sub.HOSTS, Sub.APPOPS, Sub.BINDS, Sub.APKTOOLS -> easy5Title(s)
    Sub.CLEAN, Sub.WIZARD, Sub.BOOTGUARD, Sub.TILES -> easy6Title(s)
    Sub.PERF, Sub.BOOTIMG, Sub.SYSAPP, Sub.BOOTANIM, Sub.APPDATA -> easy7Title(s)
    Sub.SATURATION, Sub.FLOATMON -> easy8Title(s)
    Sub.ROOTSTATUS, Sub.MODMGR, Sub.SUMGR, Sub.DENYLIST, Sub.ROOTLOGS, Sub.PANIC, Sub.SEPOLICY -> easy9Title(s)
    Sub.ROOTPREP, Sub.BOOTPATCH -> easy10Title(s)
    Sub.HEALTH -> stringResourceFree("Root health check", "فحص صحة الروت")
    Sub.GAMEMODE, Sub.NETUSAGE, Sub.WAKELOCKS, Sub.PRIVDNS, Sub.FIREWALL, Sub.HIDDENSET, Sub.MIGRATE, Sub.EXTSTORAGE,
    Sub.LOGTAIL, Sub.PRIVACYPAGE -> easy11Title(s)
    Sub.QUEUE, Sub.JUNK, Sub.SHIZUKU -> easy12Title(s)
    Sub.DEVELOPER -> developerTitle()
    Sub.APPICON -> appIconTitle()
}

private fun stringResourceFree(en: String, ar: String) = tr(en, ar)

private fun fileOf(path: String) = FileItem(File(path).name.ifEmpty { path }, path, false, 0, 0)

private fun goTo(vm: FilesViewModel, path: String) { vm.sub = null; vm.navigate(path) }

private fun openFile(vm: FilesViewModel, path: String) {
    val parent = Fs.parent(path)
    vm.sub = null
    if (parent != null) vm.navigate(parent)
    vm.openItem(fileOf(path))
}

/** Runs a root action off the main thread, logs it to the audit log and reports the result. */
internal fun toolOp(
    vm: FilesViewModel, scope: CoroutineScope, ctx: Context, action: String, detail: String,
    done: () -> Unit = {}, block: () -> String?,
) {
    if (!vm.rootMode) { vm.message = tr("Turn on root mode first", "شغّل وضع الروت الأول"); return }
    if (vm.dryRun) { vm.message = tr("Dry-run, nothing changed: $detail", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: $detail"); return }
    scope.launch {
        val e = withContext(Dispatchers.IO) { val r = block(); Audit.add(ctx, true, action, detail, r); r }
        vm.message = if (e == null) tr("Done", "تمّ") else ctx.getString(R.string.failed, e)
        done()
    }
}

@Composable
internal fun ToolFrame(
    vm: FilesViewModel, snackbar: SnackbarHostState, title: String,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val layout = layoutOf(ZileStyle.of(vm.designStyle))
    val cs = MaterialTheme.colorScheme
    val nav: @Composable () -> Unit = {
        IconButton(onClick = { vm.sub = if (vm.sub == Sub.HUB || vm.sub == vm.dockSub) null else if (vm.sub == Sub.DESIGNS || vm.sub == Sub.DEVELOPER || vm.sub == Sub.APPICON) Sub.SETTINGS else Sub.HUB }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
        }
    }
    val titleText: @Composable () -> Unit = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            when (layout) {
                ZileLayout.GRID -> TopAppBar(title = titleText, navigationIcon = nav, actions = actions)
                // LIST: flat bar on the page colour with a hairline under it
                ZileLayout.LIST -> Column {
                    TopAppBar(title = titleText, navigationIcon = nav, actions = actions,
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface))
                    HorizontalDivider(color = cs.outlineVariant)
                }
                // DENSE: terminal prompt as title, accent line under it
                ZileLayout.DENSE -> Column {
                    TopAppBar(
                        title = { Text("> " + title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace, fontSize = 16.sp) },
                        navigationIcon = nav, actions = actions,
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface),
                    )
                    HorizontalDivider(thickness = 1.dp, color = cs.primary.copy(alpha = 0.5f))
                }
                // BENTO: the bar is a floating rounded card with a centred title
                ZileLayout.BENTO -> Box(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(22.dp))) {
                    CenterAlignedTopAppBar(title = titleText, navigationIcon = nav, actions = actions,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surfaceContainerHigh))
                }
            }
        },
        content = content,
    )
}

@Composable
internal fun Confirm(text: String, onYes: () -> Unit, onNo: () -> Unit, undo: String? = null, ok: String? = null) {
    val haptic = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = onNo,
        text = { Text(if (undo == null) text else text + "\n\n" + tr("Can it be undone? ", "هل يمكن التراجع؟ ") + undo) },
        confirmButton = { TextButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onYes() }) { Text(ok ?: stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PromptDialog(title: String, label: String, onOk: (String) -> Unit, onNo: () -> Unit) {
    var v by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, singleLine = true, label = { Text(label) }) },
        confirmButton = { TextButton(enabled = v.isNotBlank(), onClick = { onOk(v.trim()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun Note(text: String, pad: PaddingValues) {
    Box(Modifier.fillMaxSize().padding(pad).padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun NeedRoot(vm: FilesViewModel, pad: PaddingValues, content: @Composable () -> Unit) {
    if (vm.rootMode) content() else Note(tr("This tool needs root mode (shield icon on the main screen).", "الأداة دي محتاجة وضع الروت (أيقونة الدرع في الشاشة الرئيسية)."), pad)
}

@Composable
internal fun Mono(text: String, modifier: Modifier = Modifier, size: Int = 12) =
    Text(text, modifier, fontFamily = FontFamily.Monospace, fontSize = size.sp)

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

/** Swatch colours offered for the root bar and the floating bottom bar. */
private val BAR_SWATCHES = listOf(
    0xFF7A1F1F, 0xFFB3261E, 0xFFD2541B, 0xFFB7791F, 0xFF2E7D32, 0xFF00796B,
    0xFF1565C0, 0xFF283593, 0xFF6A1B9A, 0xFFAD1457, 0xFF37474F, 0xFF000000,
    0xFFFFFFFF, 0xFFF5F5F5, 0xFFFFE0B2, 0xFFB3E5FC,
).map { it.toInt() }

/** Title + swatch row + hex box for picking a bar colour. 0 = automatic (the theme's own colour). */
@Composable
private fun BarColorRow(title: String, hint: String, value: Int, onChange: (Int) -> Unit) {
    Text(title, Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
    Text(hint, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Box(
                Modifier.size(40.dp).clip(CircleShape).border(if (value == 0) 3.dp else 1.dp, if (value == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onChange(0) },
                contentAlignment = Alignment.Center,
            ) { Text(tr("Auto", "تلقائي"), style = MaterialTheme.typography.labelSmall) }
        }
        items(BAR_SWATCHES) { c ->
            val sel = value == c
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                    .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onChange(c) },
                contentAlignment = Alignment.Center,
            ) { if (sel) Text("✓", color = onBarColor(Color(c))) }
        }
    }
    val text = androidx.compose.runtime.remember(value) {
        androidx.compose.runtime.mutableStateOf(if (value == 0) "" else String.format("%06X", value and 0xFFFFFF))
    }
    OutlinedTextField(
        value = text.value,
        onValueChange = { v ->
            val clean = v.trim().removePrefix("#").uppercase().filter { it in "0123456789ABCDEF" }.take(6)
            text.value = clean
            if (clean.length == 6) onChange((0xFF000000L or clean.toLong(16)).toInt())
        },
        label = { Text(tr("Custom colour (hex, e.g. 7A1F1F)", "لون مخصص (hex مثل 7A1F1F)")) },
        singleLine = true,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
    )
}

// ============================================================================ entry point

@Composable
fun SubScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val sub = vm.sub ?: return
    BackHandler { vm.sub = if (sub == Sub.HUB || sub == Sub.IMAGES || sub == vm.dockSub) null else if (sub == Sub.DESIGNS || sub == Sub.DEVELOPER || sub == Sub.APPICON) Sub.SETTINGS else Sub.HUB }
    if (sub == Sub.IMAGES) { ImageViewer(vm); return }
    when (sub) {
        Sub.HUB -> ToolFrame(vm, snackbar, toolTitle(sub)) { HubScreen(vm, it) }
        Sub.TERMINAL -> ToolFrame(vm, snackbar, toolTitle(sub)) { TerminalScreen(vm, it) }
        Sub.STORAGE -> ToolFrame(vm, snackbar, toolTitle(sub)) { StorageScreen(vm, it) }
        Sub.TRASH -> TrashScreen(vm, snackbar)
        Sub.AUDIT -> AuditScreen(vm, snackbar)
        Sub.MOUNTS -> ToolFrame(vm, snackbar, toolTitle(sub)) { MountsScreen(vm, it) }
        Sub.BUILDPROP -> ToolFrame(vm, snackbar, toolTitle(sub)) { SystemFilesScreen(vm, it) }
        Sub.DEVICE -> ToolFrame(vm, snackbar, toolTitle(sub)) { DeviceScreen(vm, it) }
        Sub.APPS -> ToolFrame(vm, snackbar, toolTitle(sub)) { AppsScreen(vm, it) }
        Sub.LOGCAT -> LogcatScreen(vm, snackbar)
        Sub.MODULES -> ToolFrame(vm, snackbar, toolTitle(sub)) { ModulesScreen(vm, it) }
        Sub.SNAPSHOTS -> ToolFrame(vm, snackbar, toolTitle(sub)) { SnapshotsScreen(vm, it) }
        Sub.SETTINGS -> ToolFrame(vm, snackbar, toolTitle(sub)) { SettingsScreen(vm, it) }
        Sub.DESIGNS -> ToolFrame(vm, snackbar, toolTitle(sub)) { DesignPickerScreen(vm, it) }
        Sub.RECENT -> ToolFrame(vm, snackbar, toolTitle(sub)) { RecentScreen(vm, it) }
        Sub.CONTENT -> ToolFrame(vm, snackbar, toolTitle(sub)) { ContentSearchScreen(vm, it) }
        Sub.REBOOT -> ToolFrame(vm, snackbar, toolTitle(sub)) { RebootScreen(vm, it) }
        Sub.PROPS -> ToolFrame(vm, snackbar, toolTitle(sub)) { PropsScreen(vm, it) }
        Sub.ART -> ToolFrame(vm, snackbar, toolTitle(sub)) { ArtScreen(vm, it) }
        Sub.PROCS -> ToolFrame(vm, snackbar, toolTitle(sub)) { ProcsScreen(vm, it) }
        Sub.KERNEL -> KernelScreen(vm, snackbar)
        Sub.THERMAL -> ToolFrame(vm, snackbar, toolTitle(sub)) { ThermalScreen(vm, it) }
        Sub.DISPLAY -> ToolFrame(vm, snackbar, toolTitle(sub)) { DisplayScreen(vm, it) }
        Sub.SECURITY -> ToolFrame(vm, snackbar, toolTitle(sub)) { SecurityScreen(vm, it) }
        Sub.CRASHES -> ToolFrame(vm, snackbar, toolTitle(sub)) { CrashScreen(vm, it) }
        Sub.FREEZE -> ToolFrame(vm, snackbar, toolTitle(sub)) { FreezeScreen(vm, it) }
        Sub.FSCK -> ToolFrame(vm, snackbar, toolTitle(sub)) { FsckScreen(vm, it) }
        Sub.ORGANIZE -> ToolFrame(vm, snackbar, toolTitle(sub)) { OrganizeScreen(vm, it) }
        Sub.PRIVACY -> ToolFrame(vm, snackbar, toolTitle(sub)) { PrivacyScreen(vm, it) }
        Sub.SELINUX -> ToolFrame(vm, snackbar, toolTitle(sub)) { SelinuxScreen(vm, it) }
        Sub.BATTERY -> ToolFrame(vm, snackbar, toolTitle(sub)) { BatteryScreen(vm, it) }
        Sub.BATCH -> ToolFrame(vm, snackbar, toolTitle(sub)) { BatchScreen(vm, it) }
        Sub.HASHCHECK -> ToolFrame(vm, snackbar, toolTitle(sub)) { SysHashScreen(vm, it) }
        Sub.ROMAUDIT -> ToolFrame(vm, snackbar, toolTitle(sub)) { RomAuditScreen(vm, it) }
        Sub.ZIPBUILD -> ToolFrame(vm, snackbar, toolTitle(sub)) { ZipBuilderScreen(vm, it) }
        Sub.WRITERS -> ToolFrame(vm, snackbar, toolTitle(sub)) { WritersScreen(vm, it) }
        Sub.ROMCMP -> ToolFrame(vm, snackbar, toolTitle(sub)) { RomCompareScreen(vm, it) }
        Sub.VAULT -> ToolFrame(vm, snackbar, toolTitle(sub)) { VaultScreen(vm, it) }
        Sub.BOOTTIME -> ToolFrame(vm, snackbar, toolTitle(sub)) { BootTimeScreen(vm, it) }
        Sub.DEBLOAT -> ToolFrame(vm, snackbar, toolTitle(sub)) { DebloatScreen(vm, it) }
        Sub.CHARGEMON -> ToolFrame(vm, snackbar, toolTitle(sub)) { ChargeMonScreen(vm, it) }
        Sub.GAMESAVES -> ToolFrame(vm, snackbar, toolTitle(sub)) { GameSavesScreen(vm, it) }
        Sub.HOSTS -> ToolFrame(vm, snackbar, toolTitle(sub)) { HostsScreen(vm, it) }
        Sub.APPOPS -> ToolFrame(vm, snackbar, toolTitle(sub)) { AppOpsScreen(vm, it) }
        Sub.BINDS -> ToolFrame(vm, snackbar, toolTitle(sub)) { BindsScreen(vm, it) }
        Sub.APKTOOLS -> ToolFrame(vm, snackbar, toolTitle(sub)) { ApkToolsScreen(vm, it) }
        Sub.CLEAN -> ToolFrame(vm, snackbar, toolTitle(sub)) { CleanScreen(vm, it) }
        Sub.WIZARD -> ToolFrame(vm, snackbar, toolTitle(sub)) { WizardScreen(vm, it) }
        Sub.BOOTGUARD -> ToolFrame(vm, snackbar, toolTitle(sub)) { BootGuardScreen(vm, it) }
        Sub.TILES -> ToolFrame(vm, snackbar, toolTitle(sub)) { TilesScreen(vm, it) }
        Sub.PERF -> ToolFrame(vm, snackbar, toolTitle(sub)) { PerfScreen(vm, it) }
        Sub.BOOTIMG -> ToolFrame(vm, snackbar, toolTitle(sub)) { BootImgScreen(vm, it) }
        Sub.SYSAPP -> ToolFrame(vm, snackbar, toolTitle(sub)) { SysAppScreen(vm, it) }
        Sub.BOOTANIM -> ToolFrame(vm, snackbar, toolTitle(sub)) { BootAnimScreen(vm, it) }
        Sub.APPDATA -> ToolFrame(vm, snackbar, toolTitle(sub)) { AppDataScreen(vm, it) }
        Sub.SATURATION -> ToolFrame(vm, snackbar, toolTitle(sub)) { SaturationScreen(vm, it) }
        Sub.FLOATMON -> ToolFrame(vm, snackbar, toolTitle(sub)) { FloatMonScreen(vm, it) }
        Sub.ROOTSTATUS -> ToolFrame(vm, snackbar, toolTitle(sub)) { RootStatusScreen(vm, it) }
        Sub.MODMGR -> ToolFrame(vm, snackbar, toolTitle(sub)) { ModMgrScreen(vm, it) }
        Sub.SUMGR -> ToolFrame(vm, snackbar, toolTitle(sub)) { SuMgrScreen(vm, it) }
        Sub.DENYLIST -> ToolFrame(vm, snackbar, toolTitle(sub)) { DenyListScreen(vm, it) }
        Sub.ROOTLOGS -> ToolFrame(vm, snackbar, toolTitle(sub)) { RootLogsScreen(vm, it) }
        Sub.PANIC -> ToolFrame(vm, snackbar, toolTitle(sub)) { PanicScreen(vm, it) }
        Sub.SEPOLICY -> ToolFrame(vm, snackbar, toolTitle(sub)) { SePolicyScreen(vm, it) }
        Sub.ROOTPREP -> ToolFrame(vm, snackbar, toolTitle(sub)) { RootPrepScreen(vm, it) }
        Sub.BOOTPATCH -> ToolFrame(vm, snackbar, toolTitle(sub)) { BootPatchScreen(vm, it) }
        Sub.HEALTH -> ToolFrame(vm, snackbar, toolTitle(sub)) { RootHealthScreen(vm, it) }
        Sub.GAMEMODE -> ToolFrame(vm, snackbar, toolTitle(sub)) { GameModeScreen(vm, it) }
        Sub.NETUSAGE -> ToolFrame(vm, snackbar, toolTitle(sub)) { NetUsageScreen(vm, it) }
        Sub.WAKELOCKS -> ToolFrame(vm, snackbar, toolTitle(sub)) { WakeLocksScreen(vm, it) }
        Sub.PRIVDNS -> ToolFrame(vm, snackbar, toolTitle(sub)) { PrivateDnsScreen(vm, it) }
        Sub.FIREWALL -> ToolFrame(vm, snackbar, toolTitle(sub)) { FirewallScreen(vm, it) }
        Sub.HIDDENSET -> ToolFrame(vm, snackbar, toolTitle(sub)) { HiddenSettingsScreen(vm, it) }
        Sub.MIGRATE -> ToolFrame(vm, snackbar, toolTitle(sub)) { MigrationScreen(vm, it) }
        Sub.EXTSTORAGE -> ToolFrame(vm, snackbar, toolTitle(sub)) { ExtStorageScreen(vm, it) }
        Sub.LOGTAIL -> ToolFrame(vm, snackbar, toolTitle(sub)) { LogTailScreen(vm, it) }
        Sub.PRIVACYPAGE -> ToolFrame(vm, snackbar, toolTitle(sub)) { PrivacyPageScreen(vm, it) }
        Sub.QUEUE -> ToolFrame(vm, snackbar, toolTitle(sub)) { QueueScreen(vm, it) }
        Sub.JUNK -> ToolFrame(vm, snackbar, toolTitle(sub)) { JunkScreen(vm, it) }
        Sub.SHIZUKU -> ToolFrame(vm, snackbar, toolTitle(sub)) { ShizukuScreen(vm, it) }
        Sub.DEVELOPER -> ToolFrame(vm, snackbar, toolTitle(sub)) { DeveloperScreen(vm, it) }
        Sub.APPICON -> ToolFrame(vm, snackbar, toolTitle(sub)) { AppIconScreen(vm, it) }
        Sub.IMAGES -> Unit
    }
}

// ============================================================================ hub

private data class Tile(val sub: Sub, val icon: ImageVector, val root: Boolean = false)

@Composable
private fun HubScreen(vm: FilesViewModel, pad: PaddingValues) {
    val allTiles = remember {
        listOf(
            Tile(Sub.TERMINAL, Icons.Rounded.Terminal),
            Tile(Sub.STORAGE, Icons.Rounded.PieChart),
            Tile(Sub.CONTENT, Icons.Rounded.Search),
            Tile(Sub.RECENT, Icons.Rounded.History),
            Tile(Sub.TRASH, Icons.Rounded.DeleteSweep),
            Tile(Sub.AUDIT, Icons.Rounded.FactCheck),
            Tile(Sub.APPS, Icons.Rounded.Apps),
            Tile(Sub.DEVICE, Icons.Rounded.PhoneAndroid),
            Tile(Sub.LOGCAT, Icons.Rounded.BugReport),
            Tile(Sub.BUILDPROP, Icons.Rounded.Description, root = true),
            Tile(Sub.MOUNTS, Icons.Rounded.Storage, root = true),
            Tile(Sub.MODULES, Icons.Rounded.Extension, root = true),
            Tile(Sub.SNAPSHOTS, Icons.Rounded.Camera, root = true),
            Tile(Sub.REBOOT, Icons.Rounded.PowerSettingsNew, root = true),
            Tile(Sub.PROPS, Icons.Rounded.Tune),
            Tile(Sub.ART, Icons.Rounded.Speed, root = true),
            Tile(Sub.PROCS, Icons.Rounded.Memory),
            Tile(Sub.KERNEL, Icons.Rounded.DeveloperBoard),
            Tile(Sub.THERMAL, Icons.Rounded.Thermostat),
            Tile(Sub.DISPLAY, Icons.Rounded.Brightness6, root = true),
            Tile(Sub.SECURITY, Icons.Rounded.Security),
            Tile(Sub.CRASHES, Icons.Rounded.Warning, root = true),
            Tile(Sub.FREEZE, Icons.Rounded.AcUnit, root = true),
            Tile(Sub.FSCK, Icons.Rounded.Healing, root = true),
            Tile(Sub.ORGANIZE, Icons.Rounded.AutoFixHigh),
            Tile(Sub.PRIVACY, Icons.Rounded.PrivacyTip),
            Tile(Sub.SELINUX, Icons.Rounded.Policy, root = true),
            Tile(Sub.BATTERY, Icons.Rounded.BatteryFull),
            Tile(Sub.BATCH, Icons.Rounded.Backup, root = true),
            Tile(Sub.HASHCHECK, Icons.Rounded.Fingerprint),
            Tile(Sub.ROMAUDIT, Icons.Rounded.GppMaybe),
            Tile(Sub.ZIPBUILD, Icons.Rounded.FolderZip),
            Tile(Sub.WRITERS, Icons.Rounded.Save, root = true),
            Tile(Sub.ROMCMP, Icons.Rounded.Compare),
            Tile(Sub.VAULT, Icons.Rounded.Lock),
            Tile(Sub.BOOTTIME, Icons.Rounded.Timer, root = true),
            Tile(Sub.DEBLOAT, Icons.Rounded.DeleteSweep, root = true),
            Tile(Sub.CHARGEMON, Icons.Rounded.BatteryChargingFull),
            Tile(Sub.GAMESAVES, Icons.Rounded.SportsEsports, root = true),
            Tile(Sub.HOSTS, Icons.Rounded.Block, root = true),
            Tile(Sub.APPOPS, Icons.Rounded.AdminPanelSettings, root = true),
            Tile(Sub.BINDS, Icons.Rounded.Link, root = true),
            Tile(Sub.APKTOOLS, Icons.Rounded.Android),
            Tile(Sub.CLEAN, Icons.Rounded.CleaningServices),
            Tile(Sub.WIZARD, Icons.Rounded.Checklist, root = true),
            Tile(Sub.BOOTGUARD, Icons.Rounded.HealthAndSafety, root = true),
            Tile(Sub.TILES, Icons.Rounded.Widgets, root = true),
            Tile(Sub.PERF, Icons.Rounded.Speed, root = true),
            Tile(Sub.BOOTIMG, Icons.Rounded.Memory),
            Tile(Sub.SYSAPP, Icons.Rounded.Android, root = true),
            Tile(Sub.BOOTANIM, Icons.Rounded.Movie),
            Tile(Sub.APPDATA, Icons.Rounded.Storage, root = true),
            Tile(Sub.SATURATION, Icons.Rounded.Palette, root = true),
            Tile(Sub.FLOATMON, Icons.Rounded.Layers),
            Tile(Sub.HEALTH, Icons.Rounded.HealthAndSafety, root = true),
            Tile(Sub.GAMEMODE, Icons.Rounded.VideogameAsset, root = true),
            Tile(Sub.NETUSAGE, Icons.Rounded.DataUsage),
            Tile(Sub.WAKELOCKS, Icons.Rounded.BatteryAlert, root = true),
            Tile(Sub.PRIVDNS, Icons.Rounded.Dns),
            Tile(Sub.FIREWALL, Icons.Rounded.Shield, root = true),
            Tile(Sub.HIDDENSET, Icons.Rounded.Tune),
            Tile(Sub.MIGRATE, Icons.Rounded.SwapHoriz),
            Tile(Sub.EXTSTORAGE, Icons.Rounded.SdCard, root = true),
            Tile(Sub.LOGTAIL, Icons.Rounded.Visibility),
            Tile(Sub.PRIVACYPAGE, Icons.Rounded.VerifiedUser),
            Tile(Sub.QUEUE, Icons.Rounded.SwapVert),
            Tile(Sub.JUNK, Icons.Rounded.DeleteSweep),
            Tile(Sub.SHIZUKU, Icons.Rounded.Key),
            Tile(Sub.ROOTSTATUS, Icons.Rounded.Dashboard, root = true),
            Tile(Sub.MODMGR, Icons.Rounded.Extension, root = true),
            Tile(Sub.SUMGR, Icons.Rounded.AdminPanelSettings, root = true),
            Tile(Sub.DENYLIST, Icons.Rounded.VisibilityOff, root = true),
            Tile(Sub.ROOTLOGS, Icons.Rounded.History, root = true),
            Tile(Sub.PANIC, Icons.Rounded.Warning, root = true),
            Tile(Sub.SEPOLICY, Icons.Rounded.Rule, root = true),
            Tile(Sub.ROOTPREP, Icons.Rounded.FactCheck),
            Tile(Sub.BOOTPATCH, Icons.Rounded.Build),
            Tile(Sub.SETTINGS, Icons.Rounded.Settings),
            Tile(Sub.DEVELOPER, Icons.Rounded.Code),
        )
    }
    // Beginner view (Expert mode off): root tools and the root / boot categories are hidden
    val tiles = if (vm.expert) allTiles else allTiles.filter { !it.root && hubCat(it.sub) !in listOf(HubCat.ROOT, HubCat.BOOT, HubCat.SYSTEM) && it.sub != Sub.DEVELOPER && it.sub != Sub.TERMINAL }
    val query = vm.hubQuery
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) tiles else tiles.filter {
        toolTitle(it.sub).lowercase().contains(q) || it.sub.name.lowercase().contains(q) || (q == "root" && it.root)
    }
    val sel = HubCat.real.firstOrNull { it.name == vm.hubCatSel }.takeIf { q.isEmpty() }
    val groups = HubCat.real
        .filter { sel == null || it == sel }
        .map { c -> c to shown.filter { hubCat(it.sub) == c } }.filter { it.second.isNotEmpty() }
    // pinned tools first, then the last ones opened: the first group of the four main layouts (only on the unfiltered view)
    val favTiles = (vm.toolFavs + vm.toolRecent).distinct().mapNotNull { n -> tiles.firstOrNull { it.sub.name == n } }.take(8)
    val mainGroups: Groups = if (q.isEmpty() && sel == null && favTiles.isNotEmpty()) listOf(HubCat.FAVS to favTiles) + groups else groups
    val hubScope = rememberCoroutineScope()
    val picked = ToolsLayout.of(vm.toolsLayout)
    val mode = if (picked != ToolsLayout.AUTO) picked else when (layoutOf(ZileStyle.of(vm.designStyle))) {
        ZileLayout.GRID -> ToolsLayout.GRID
        ZileLayout.LIST -> ToolsLayout.LIST
        ZileLayout.DENSE -> ToolsLayout.DENSE
        ZileLayout.BENTO -> ToolsLayout.BENTO
    }
    val layout = when (mode) {
        ToolsLayout.DENSE, ToolsLayout.TERM -> ZileLayout.DENSE
        ToolsLayout.BENTO -> ZileLayout.BENTO
        ToolsLayout.LIST, ToolsLayout.COMPACT -> ZileLayout.LIST
        else -> ZileLayout.GRID
    }
    val showChips = mode in listOf(ToolsLayout.GRID, ToolsLayout.LIST, ToolsLayout.DENSE, ToolsLayout.BENTO, ToolsLayout.COMPACT, ToolsLayout.ICONS)
    var showPicker by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    if (showPicker) ToolsLayoutDialog(vm) { showPicker = false }

    Column(Modifier.fillMaxSize().padding(pad)) {
        OutlinedTextField(
            query, { vm.hubQuery = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { IconButton(onClick = { showPicker = true }) { Icon(Icons.Rounded.ViewModule, tr("Change layout", "غيّر الشكل")) } },
            placeholder = { Text(tr("Search tools", "دوّر في الأدوات")) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (!vm.expert) {
            Text(
                tr("Root and boot tools are hidden. Turn on Expert mode in Settings to see all of them.", "أدوات الروت والإقلاع مخفية. فعّل وضع الخبير من الإعدادات عشان تشوفها كلها."),
                Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!vm.hubTipDone && q.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                    .background(cs.secondaryContainer).padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Star, null, Modifier.size(18.dp), tint = cs.onSecondaryContainer)
                Spacer(Modifier.width(12.dp))
                Text(
                    tr("Long-press a tool to pin it to the top.", "اضغط ضغطة طويلة على أي أداة علشان تثبّتها فوق."),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = cs.onSecondaryContainer,
                )
                TextButton(onClick = { vm.dismissHubTip() }) { Text(tr("Got it", "تمام")) }
            }
        }
        if (q.isEmpty() && showChips) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun pick(name: String) {
                    vm.hubCatSel = name
                    hubScope.launch { vm.hubListState.scrollToItem(0); vm.hubGridState.scrollToItem(0) }
                }
                item { FilterChip(selected = sel == null, onClick = { pick("") }, label = { Text(tr("All", "الكل") + " (${tiles.size})") }) }
                items(HubCat.real.toList()) { c ->
                    FilterChip(
                        selected = sel == c, onClick = { pick(c.name) },
                        leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                        label = { Text(tr(c.en, c.ar) + " (${tiles.count { hubCat(it.sub) == c }})") },
                    )
                }
            }
        }
        if (groups.isEmpty()) {
            EmptyState(Icons.Rounded.SearchOff, tr("No tool matches", "مفيش أداة مطابقة"), tr("Try another word, or clear the search box.", "جرّب كلمة تانية أو امسح خانة البحث."))
        }
        when (mode) {
            ToolsLayout.AUTO -> Unit
            ToolsLayout.RAIL -> RailLayout(vm, tiles, groups, sel, q.isEmpty())
            ToolsLayout.COMPACT -> ToolRows(vm, mainGroups, Modifier.fillMaxSize())
            ToolsLayout.ICONS -> IconsLayout(vm, groups)
            ToolsLayout.CARDS -> CardsLayout(vm, tiles, groups, sel, q)
            ToolsLayout.HOME -> LandingLayout(vm, tiles, groups, sel, q, false)
            ToolsLayout.SIMPLE -> LandingLayout(vm, tiles, groups, sel, q, true)
            ToolsLayout.STRIPS -> StripsLayout(vm, groups)
            ToolsLayout.TERM -> TermLayout(vm, groups)
            ToolsLayout.GRID -> LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = vm.hubGridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                mainGroups.forEach { (cat, list) ->
                    item(span = { GridItemSpan(maxLineSpan) }) { HubHeader(cat, list.size, layout) }
                    gridItems(list) { t ->
                        Card(Modifier.fillMaxWidth().toolClick(vm, t.sub)) {
                            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(t.icon, null, tint = cs.primary)
                                Spacer(Modifier.height(8.dp))
                                Text(toolTitle(t.sub), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                                if (t.root) RootPill()
                            }
                        }
                    }
                }
            }

            // LIST: one tool per full-width row, icon on the left, root tag on the right
            ToolsLayout.LIST -> LazyColumn(Modifier.fillMaxSize(), state = vm.hubListState) {
                mainGroups.forEach { (cat, list) ->
                    item { HubHeader(cat, list.size, layout) }
                    items(list) { t ->
                        ListItem(
                            modifier = Modifier.toolClick(vm, t.sub),
                            leadingContent = { Icon(t.icon, null, tint = cs.primary) },
                            headlineContent = { Text(toolTitle(t.sub), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingContent = if (t.root) {
                                { RootPill() }
                            } else null,
                        )
                        HorizontalDivider(Modifier.padding(start = 56.dp), color = cs.outlineVariant)
                    }
                }
            }

            // DENSE: terminal-style, 3 small outlined cells per row, monospace labels, no fill
            ToolsLayout.DENSE -> LazyVerticalGrid(
                columns = GridCells.Fixed(hubCols(3)),
                state = vm.hubGridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mainGroups.forEach { (cat, list) ->
                    item(span = { GridItemSpan(maxLineSpan) }) { HubHeader(cat, list.size, layout) }
                    gridItems(list) { t ->
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = 76.dp)
                                .border(1.dp, cs.outlineVariant, RoundedCornerShape(4.dp))
                                .toolClick(vm, t.sub)
                                .padding(8.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Icon(t.icon, null, Modifier.size(18.dp), tint = cs.primary)
                                if (t.root) Text("#", style = MaterialTheme.typography.labelSmall, color = cs.error, fontFamily = FontFamily.Monospace)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("> " + toolTitle(t.sub), maxLines = 2, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }

            // BENTO: 2 columns, the first tile of each group is a wide hero tile, rotating container colours
            ToolsLayout.BENTO -> LazyVerticalGrid(
                columns = GridCells.Fixed(hubCols(2)),
                state = vm.hubGridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                mainGroups.forEach { (cat, list) ->
                    item(span = { GridItemSpan(maxLineSpan) }) { HubHeader(cat, list.size, layout) }
                    gridItemsIndexed(list, span = { i, _ -> GridItemSpan(if (i % 5 == 0) 2 else 1) }) { i, t ->
                        val bg = when (i % 4) { 0 -> cs.primaryContainer; 1 -> cs.surfaceContainerHigh; 2 -> cs.secondaryContainer; else -> cs.tertiaryContainer }
                        val wide = i % 5 == 0
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = if (wide) 84.dp else 118.dp)
                                .clip(RoundedCornerShape(22.dp)).background(bg)
                                .toolClick(vm, t.sub).padding(16.dp),
                        ) {
                            if (wide) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(t.icon, null, Modifier.size(32.dp), tint = cs.primary)
                                    Spacer(Modifier.width(16.dp))
                                    Text(toolTitle(t.sub), Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.titleMedium)
                                    if (t.root) RootPill()
                                }
                            } else {
                                Column(Modifier.align(Alignment.BottomStart)) {
                                    Icon(t.icon, null, Modifier.size(28.dp), tint = cs.primary)
                                    Spacer(Modifier.height(12.dp))
                                    Text(toolTitle(t.sub), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                                    if (t.root) RootPill()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class HubCat(val en: String, val ar: String, val icon: ImageVector) {
    BASIC("Basics", "الأساسيات", Icons.Rounded.Home),
    FILES("Files and cleanup", "الملفات والتنظيف", Icons.Rounded.Folder),
    APPS("Apps", "التطبيقات", Icons.Rounded.Apps),
    DEVICE("Device and performance", "الجهاز والأداء", Icons.Rounded.Speed),
    SECURITY("Security and privacy", "الأمان والخصوصية", Icons.Rounded.Shield),
    LOGS("Logs and history", "السجلات", Icons.Rounded.Article),
    ROOT("Root centre", "مركز الروت", Icons.Rounded.Key),
    BOOT("Boot and flashing", "الإقلاع والفلاش", Icons.Rounded.RocketLaunch),
    SYSTEM("System (advanced)", "النظام (متقدم)", Icons.Rounded.Settings),
    /** Not a real category: the pinned + recently opened tools, shown first in the main layouts. */
    FAVS("Pinned and recent", "المثبّتة وآخر ما فتحت", Icons.Rounded.Star);

    companion object { val real: List<HubCat> by lazy { entries.filter { it != FAVS } } }
}

private fun hubCat(s: Sub): HubCat = when (s) {
    Sub.TERMINAL, Sub.STORAGE, Sub.CONTENT, Sub.RECENT, Sub.TRASH, Sub.SETTINGS, Sub.DEVELOPER, Sub.MIGRATE, Sub.QUEUE -> HubCat.BASIC
    Sub.ORGANIZE, Sub.CLEAN, Sub.ZIPBUILD, Sub.GAMESAVES, Sub.WRITERS, Sub.EXTSTORAGE, Sub.JUNK -> HubCat.FILES
    Sub.APPS, Sub.FREEZE, Sub.DEBLOAT, Sub.SYSAPP, Sub.APKTOOLS, Sub.APPDATA, Sub.APPOPS, Sub.BATCH -> HubCat.APPS
    Sub.DEVICE, Sub.PROCS, Sub.KERNEL, Sub.THERMAL, Sub.BATTERY, Sub.CHARGEMON, Sub.BOOTTIME, Sub.PERF,
    Sub.FLOATMON, Sub.ART, Sub.DISPLAY, Sub.SATURATION, Sub.PROPS, Sub.TILES, Sub.GAMEMODE, Sub.NETUSAGE, Sub.WAKELOCKS -> HubCat.DEVICE
    Sub.SECURITY, Sub.PRIVACY, Sub.ROMAUDIT, Sub.HASHCHECK, Sub.HOSTS, Sub.VAULT, Sub.PRIVDNS, Sub.FIREWALL, Sub.PRIVACYPAGE -> HubCat.SECURITY
    Sub.HEALTH, Sub.ROOTSTATUS, Sub.MODMGR, Sub.SUMGR, Sub.DENYLIST, Sub.PANIC, Sub.ROOTPREP,
    Sub.MODULES, Sub.SHIZUKU -> HubCat.ROOT
    Sub.BOOTPATCH, Sub.BOOTIMG, Sub.BOOTGUARD, Sub.BOOTANIM, Sub.WIZARD, Sub.REBOOT, Sub.ROMCMP,
    Sub.SNAPSHOTS -> HubCat.BOOT
    Sub.AUDIT, Sub.LOGCAT, Sub.CRASHES, Sub.ROOTLOGS, Sub.LOGTAIL -> HubCat.LOGS
    else -> HubCat.SYSTEM
}

@Composable
private fun HubHeader(cat: HubCat, count: Int, layout: ZileLayout) {
    val label = tr(cat.en, cat.ar)
    when (layout) {
        ZileLayout.DENSE -> Text("## ${label.lowercase()} ($count)", Modifier.padding(start = 2.dp, top = 8.dp), fontFamily = FontFamily.Monospace,
            fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        ZileLayout.BENTO -> Text(label, Modifier.padding(start = 8.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
        else -> Text("$label  ·  $count", Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp, end = 4.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

// ---- extra Tools hub layouts (picked with the layout button next to the search box)

private typealias Groups = List<Pair<HubCat, List<Tile>>>

/** Tap opens the tool, long-press pins / unpins it (pinned tools show in the Favorites layout). */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.toolClick(vm: FilesViewModel, s: Sub): Modifier = composed {
    // a small press-down scale (same feel as the file tiles) and a tick when a tool is pinned
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.97f else 1f, label = "toolpress")
    val haptic = LocalHapticFeedback.current
    this.graphicsLayer { scaleX = k; scaleY = k }.combinedClickable(
        interactionSource = src,
        indication = LocalIndication.current,
        onClick = { vm.openTool(s) },
        onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val on = s.name !in vm.toolFavs
            vm.toggleToolFav(s.name)
            vm.message = if (on) tr("Pinned to favorites", "اتثبتت في المفضلة") else tr("Removed from favorites", "اتشالت من المفضلة")
        },
    )
}

@Composable
private fun RootPill() {
    val cs = MaterialTheme.colorScheme
    Text(
        "root", Modifier.clip(RoundedCornerShape(999.dp)).background(cs.errorContainer).padding(horizontal = 9.dp, vertical = 3.dp),
        fontSize = 11.sp, color = cs.onErrorContainer,
    )
}

@Composable
private fun ToolRows(vm: FilesViewModel, groups: Groups, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(modifier, state = vm.hubListState) {
        if (header != null) item { header() }
        groups.forEach { (cat, list) ->
            item { HubHeader(cat, list.size, ZileLayout.LIST) }
            items(list) { t ->
                val fav = t.sub.name in vm.toolFavs
                ListItem(
                    modifier = Modifier.toolClick(vm, t.sub),
                    leadingContent = { Icon(t.icon, null, tint = cs.primary) },
                    headlineContent = { Text(toolTitle(t.sub), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = if (t.root || fav) {
                        {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (fav) Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = cs.tertiary)
                                if (t.root) RootPill()
                            }
                        }
                    } else null,
                )
                HorizontalDivider(Modifier.padding(start = 56.dp), color = cs.outlineVariant)
            }
        }
    }
}

@Composable
private fun BackHeader(vm: FilesViewModel, title: String) {
    Row(
        Modifier.fillMaxWidth().clickable { vm.hubCatSel = "" }.padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

private fun catIcon(c: HubCat): ImageVector = when (c) {
    HubCat.BASIC -> Icons.Rounded.Terminal
    HubCat.FILES -> Icons.Rounded.CleaningServices
    HubCat.APPS -> Icons.Rounded.Apps
    HubCat.DEVICE -> Icons.Rounded.Speed
    HubCat.SECURITY -> Icons.Rounded.Security
    HubCat.ROOT -> Icons.Rounded.AdminPanelSettings
    HubCat.BOOT -> Icons.Rounded.Build
    HubCat.SYSTEM -> Icons.Rounded.Storage
    HubCat.LOGS -> Icons.Rounded.History
    HubCat.FAVS -> Icons.Rounded.Star
}

/** Landing pages (cards / favorites / simple) show a category screen first; this says whether to show the tools instead. */
private fun inDetail(vm: FilesViewModel, sel: HubCat?, q: String) = sel != null || q.isNotEmpty() || vm.hubCatSel == "ALL"

@Composable
private fun DetailRows(vm: FilesViewModel, groups: Groups, sel: HubCat?, q: String) {
    val hdr: (@Composable () -> Unit)? = if (q.isEmpty()) {
        { BackHeader(vm, if (sel != null) tr(sel.en, sel.ar) else tr("All tools", "كل الأدوات")) }
    } else null
    ToolRows(vm, groups, Modifier.fillMaxSize(), hdr)
}

// E: category rail + tool rows
@Composable
private fun RailLayout(vm: FilesViewModel, tiles: List<Tile>, groups: Groups, sel: HubCat?, showRail: Boolean) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    fun pick(name: String) {
        vm.hubCatSel = name
        scope.launch { vm.hubListState.scrollToItem(0) }
    }
    Row(Modifier.fillMaxSize()) {
        if (showRail) {
            Column(
                Modifier.width(76.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                RailItem(Icons.Rounded.Dashboard, tr("All", "الكل"), tiles.size, sel == null) { pick("") }
                HubCat.real.forEach { c ->
                    RailItem(catIcon(c), tr(c.en, c.ar), tiles.count { hubCat(it.sub) == c }, sel == c) { pick(c.name) }
                }
            }
            VerticalDivider(color = cs.outlineVariant)
        }
        ToolRows(vm, groups, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (selected) cs.primary else cs.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            label, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            color = if (selected) cs.onSecondaryContainer else cs.onSurface,
        )
        Text("$count", fontSize = 10.sp, color = cs.onSurfaceVariant)
    }
}

// B: launcher-style icon grid
@Composable
private fun IconsLayout(vm: FilesViewModel, groups: Groups) {
    val cs = MaterialTheme.colorScheme
    LazyVerticalGrid(
        columns = GridCells.Fixed(hubCols(4)), state = vm.hubGridState, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { (cat, list) ->
            item(span = { GridItemSpan(maxLineSpan) }) { HubHeader(cat, list.size, ZileLayout.GRID) }
            gridItems(list) { t ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toolClick(vm, t.sub).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Box(Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                            Icon(t.icon, null, Modifier.size(26.dp), tint = cs.primary)
                        }
                        if (t.root) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(cs.error))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(toolTitle(t.sub), fontSize = 12.sp, lineHeight = 15.sp, minLines = 2, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// C: big category cards, tap one to see its tools
@Composable
private fun CardsLayout(vm: FilesViewModel, tiles: List<Tile>, groups: Groups, sel: HubCat?, q: String) {
    if (inDetail(vm, sel, q)) { DetailRows(vm, groups, sel, q); return }
    val cs = MaterialTheme.colorScheme
    val tints = listOf(cs.primaryContainer to cs.onPrimaryContainer, cs.tertiaryContainer to cs.onTertiaryContainer,
        cs.secondaryContainer to cs.onSecondaryContainer, cs.surfaceContainerHigh to cs.onSurface)
    LazyVerticalGrid(
        columns = GridCells.Fixed(hubCols(2)), state = vm.hubGridState, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        gridItemsIndexed(HubCat.real.toList()) { i, c ->
            val (bg, on) = tints[i % tints.size]
            Column(
                Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(22.dp)).background(bg)
                    .clickable { vm.hubCatSel = c.name }.padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(catIcon(c), null, Modifier.size(28.dp), tint = on)
                Column {
                    Text(tr(c.en, c.ar), style = MaterialTheme.typography.titleSmall, color = on)
                    Text("${tiles.count { hubCat(it.sub) == c }} " + tr("tools", "أداة"), style = MaterialTheme.typography.labelMedium, color = on)
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(22.dp)).background(cs.primary)
                    .clickable { vm.hubCatSel = "ALL" }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(tr("All tools", "كل الأدوات"), style = MaterialTheme.typography.titleSmall, color = cs.onPrimary)
                Text("${tiles.size}", style = MaterialTheme.typography.titleSmall, color = cs.onPrimary)
            }
        }
    }
}

// D (simple = false): favorites, recent, categories.  H (simple = true): most used as big buttons, categories.
@Composable
private fun LandingLayout(vm: FilesViewModel, tiles: List<Tile>, groups: Groups, sel: HubCat?, q: String, simple: Boolean) {
    if (inDetail(vm, sel, q)) { DetailRows(vm, groups, sel, q); return }
    val cs = MaterialTheme.colorScheme
    val byName = tiles.associateBy { it.sub.name }
    val favs = vm.toolFavs.mapNotNull { byName[it] }
    val recents = vm.toolRecent.mapNotNull { byName[it] }
    val defaults = listOf(Sub.TERMINAL, Sub.STORAGE, Sub.DEVICE, Sub.THERMAL, Sub.CLEAN).mapNotNull { byName[it.name] }
    val pills = if (simple) (recents + defaults).distinctBy { it.sub }.take(5) else recents.take(3)
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(hubCols(4)), state = vm.hubGridState, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!simple) {
            item(span = full) { Text(tr("Favorites", "المفضلة"), style = MaterialTheme.typography.labelLarge, color = cs.primary) }
            if (favs.isEmpty()) item(span = full) {
                Text(tr("Long-press any tool to pin it here", "دوس مطوّلًا على أي أداة عشان تتثبت هنا"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            gridItems(favs.take(8)) { t ->
                Column(
                    Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(14.dp)).background(cs.primaryContainer)
                        .toolClick(vm, t.sub).padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Icon(t.icon, null, Modifier.size(24.dp), tint = cs.primary)
                    Text(toolTitle(t.sub), fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = cs.onPrimaryContainer)
                }
            }
        }
        item(span = full) {
            Text(if (simple) tr("Most used", "الأكثر استخدامًا") else tr("Recently used", "استخدمتها مؤخرًا"), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        if (pills.isEmpty()) item(span = full) {
            Text(tr("Tools you open will show here", "الأدوات اللي بتفتحها هتظهر هنا"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        gridItems(pills, span = { GridItemSpan(maxLineSpan) }) { t ->
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(cs.surfaceContainerLow).border(1.dp, cs.outlineVariant, shape)
                    .toolClick(vm, t.sub).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(14.dp)).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(t.icon, null, Modifier.size(20.dp), tint = cs.primary)
                }
                Spacer(Modifier.width(16.dp))
                Text(toolTitle(t.sub), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.root) RootPill()
            }
        }
        item(span = full) {
            Text(if (simple) tr("Browse by category", "تصفح حسب الفئة") else tr("All categories", "كل الفئات"), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        gridItems(HubCat.real.toList(), span = { GridItemSpan(2) }) { c ->
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(cs.secondaryContainer)
                    .clickable { vm.hubCatSel = c.name }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(tr(c.en, c.ar) + " · " + tiles.count { hubCat(it.sub) == c }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSecondaryContainer)
            }
        }
    }
}

// G: one swipeable row per category
@Composable
private fun StripsLayout(vm: FilesViewModel, groups: Groups) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), state = vm.hubListState, contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        groups.forEach { (cat, list) ->
            item {
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr(cat.en, cat.ar), style = MaterialTheme.typography.titleSmall)
                        Text("${list.size}", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(list) { t ->
                            val shape = RoundedCornerShape(22.dp)
                            Column(
                                Modifier.width(120.dp).height(120.dp).clip(shape).background(cs.surfaceContainerLow).border(1.dp, cs.outlineVariant, shape)
                                    .toolClick(vm, t.sub).padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(t.icon, null, Modifier.size(20.dp), tint = cs.primary)
                                }
                                Text(toolTitle(t.sub), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (t.root) RootPill() else Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// F: dark green terminal look, 2 columns
@Composable
private fun TermLayout(vm: FilesViewModel, groups: Groups) {
    val fg = Color(0xFFB6F2CB); val dim = Color(0xFF7FA38C); val warn = Color(0xFFFFB27A); val line = Color(0xFF2C4036)
    LazyVerticalGrid(
        columns = GridCells.Fixed(hubCols(2)), state = vm.hubGridState, modifier = Modifier.fillMaxSize().background(Color(0xFF0E1411)),
        contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Text("\$ tools --list", fontFamily = FontFamily.Monospace, fontSize = 15.sp, color = fg) }
        groups.forEach { (cat, list) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("## " + tr(cat.en, cat.ar).lowercase() + " (${list.size})", Modifier.padding(top = 8.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = dim)
            }
            gridItems(list) { t ->
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 68.dp).border(1.dp, line, RoundedCornerShape(8.dp)).toolClick(vm, t.sub).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Icon(t.icon, null, Modifier.size(18.dp), tint = fg)
                        if (t.root) Text("#", fontFamily = FontFamily.Monospace, color = warn)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("> " + toolTitle(t.sub), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = fg)
                }
            }
        }
    }
}

@Composable
fun ToolsLayoutDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Tools layout", "شكل قايمة الأدوات")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ToolsLayout.entries.forEach { l ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.toolsLayout = l.key; vm.hubCatSel = ""; vm.saveSettings(); onDismiss() }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = vm.toolsLayout == l.key, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(tr(l.en, l.ar), style = MaterialTheme.typography.bodyLarge)
                            Text(tr(l.noteEn, l.noteAr), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current Tools layout and opens the picker. */
@Composable
fun ToolsLayoutRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) ToolsLayoutDialog(vm) { open = false }
    val l = ToolsLayout.of(vm.toolsLayout)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(tr("Tools layout", "شكل قايمة الأدوات"), style = MaterialTheme.typography.titleMedium)
        Text(tr(l.en, l.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


// ============================================================================ terminal

@Composable
private fun TerminalScreen(vm: FilesViewModel, pad: PaddingValues) {
    var cmd by remember { mutableStateOf("") }
    var asRoot by remember { mutableStateOf(vm.rootMode) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var guardRisk by remember { mutableStateOf<CommandGuard.Risk?>(null) }
    val log = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(log.size) { if (log.isNotEmpty()) listState.animateScrollToItem(log.lastIndex) }

    fun run(confirmed: Boolean = false) {
        val c = cmd.trim()
        if (c.isEmpty() || busy) return
        if (asRoot && !vm.rootMode) { vm.message = tr("Turn on root mode first", "شغّل وضع الروت الأول"); return }
        if (!confirmed) { CommandGuard.assess(c)?.let { guardRisk = it; return } }
        cmd = ""
        log.add("$ $c")
        busy = true
        scope.launch {
            val out = vm.execTerminal(c, asRoot)
            log.add(out.trimEnd().ifEmpty { "(no output)" })
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Mono(vm.path, Modifier.weight(1f))
            Text("root", style = MaterialTheme.typography.labelMedium)
            Switch(checked = asRoot, onCheckedChange = { asRoot = it }, modifier = Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton(onClick = { menu = true }) { Text(tr("Saved / history", "المحفوظ / السجل")) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    vm.snippets.forEach { line ->
                        val name = line.substringBefore('\t'); val c = line.substringAfter('\t')
                        DropdownMenuItem(
                            text = { Text("$name:  $c", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Rounded.Bookmark, null) },
                            trailingIcon = { IconButton(onClick = { vm.removeSnippet(line) }) { Icon(Icons.Rounded.Close, tr("Clear", "مسح")) } },
                            onClick = { cmd = c; menu = false },
                        )
                    }
                    vm.aliases.forEach { line ->
                        DropdownMenuItem(
                            text = { Text("$" + line.replace("=", " = "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { IconButton(onClick = { vm.removeAlias(line) }) { Icon(Icons.Rounded.Close, tr("Clear", "مسح")) } },
                            onClick = { cmd = cmd + "$" + line.substringBefore('='); menu = false },
                        )
                    }
                    if (vm.snippets.isNotEmpty() || vm.aliases.isNotEmpty()) HorizontalDivider()
                    vm.history.take(15).forEach { h ->
                        DropdownMenuItem(text = { Text(h, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = { cmd = h; menu = false })
                    }
                }
            }
            TextButton(enabled = cmd.isNotBlank(), onClick = { saving = true }) { Text(tr("Save command", "احفظ الأمر")) }
            TextButton(onClick = { log.clear() }) { Text(stringResource(R.string.clear)) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), state = listState) {
            items(log.size) { i ->
                val t = log[i]
                Mono(t, Modifier.padding(vertical = 2.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = cmd, onValueChange = { cmd = it }, singleLine = true,
                placeholder = { Text(tr("command", "الأمر")) }, modifier = Modifier.weight(1f),
            )
            IconButton(enabled = cmd.isNotBlank() && !busy, onClick = { run() }) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.run)) }
        }
    }
    if (saving) PromptDialog(tr("Save command", "احفظ الأمر"), stringResource(R.string.name), { vm.addSnippet(it, cmd); saving = false }, { saving = false })
    guardRisk?.let { r ->
        Confirm(tr(r.en, r.ar) + "\n\n" + tr("Run it anyway?", "تنفّذه برضه؟"), { guardRisk = null; run(true) }, { guardRisk = null })
    }
}

// ============================================================================ storage analysis

internal data class Row3(val title: String, val sub: String, val path: String?)

@Composable
private fun StorageScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf("folders") }
    val modes = listOf(
        "folders" to tr("Biggest folders", "أكبر المجلدات"),
        "largest" to tr("Largest files", "أكبر الملفات"),
        "old" to tr("Old files (180d)", "ملفات قديمة (180 يوم)"),
        "empty" to tr("Empty folders", "مجلدات فاضية"),
        "dups" to tr("Duplicates", "ملفات مكررة"),
    )
    val key = "$mode|${vm.path}|${vm.rootMode}"
    var tick by remember(key) { mutableIntStateOf(0) }
    var loading by remember(key) { mutableStateOf(false) }
    var rows by remember(key) { mutableStateOf<List<Row3>?>(vm.storageCache[key]) }
    LaunchedEffect(key, tick) {
        // seen before and no refresh asked: show it right away, no scan
        if (tick == 0 && vm.storageCache[key] != null) { rows = vm.storageCache[key]; return@LaunchedEffect }
        loading = true
        val dir = vm.path; val r = vm.rootMode
        try {
            val final = withContext(Dispatchers.IO) {
                fun fmt(f: Found) = Formatter.formatFileSize(ctx, f.size)
                fun show(list: List<Found>): List<Row3> = when (mode) {
                    "folders" -> list.map { Row3(File(it.path).name, fmt(it), it.path) }
                    "largest" -> list.map { Row3(File(it.path).name, "${fmt(it)}  ${it.path}", it.path) }
                    "old" -> list.map { Row3(File(it.path).name, "${toolDate.format(Date(it.modified))}  ${fmt(it)}", it.path) }
                    else -> list.map { Row3(File(it.path).name, it.path, it.path) }
                }
                // each batch shows what was found so far; ensureActive() stops the scan when the tab/folder changes
                val partial: (List<Found>) -> Unit = { part -> ensureActive(); rows = show(part) }
                when (mode) {
                    "folders" -> show(Analyze.folders(dir, r, partial))
                    "largest" -> show(Analyze.largest(dir, r, emit = partial))
                    "old" -> show(Analyze.old(dir, r, emit = partial))
                    "empty" -> show(Analyze.emptyDirs(dir, r, partial))
                    else -> Analyze.duplicates(dir, r).flatMapIndexed { gi, g ->
                        g.map { Row3(File(it.path).name, "#${gi + 1}  ${fmt(it)}  ${it.path}", it.path) }
                    }
                }
            }
            rows = final
            vm.storageCache[key] = final
        } finally {
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().padding(pad)) {
        Mono(vm.path, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(modes) { (k, label) -> FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(label) }) }
            item {
                FilterChip(selected = false, enabled = !loading, onClick = { tick++ }, label = { Text(tr("Refresh", "تحديث")) })
            }
            item {
                FilterChip(selected = false, onClick = {
                    vm.viewer = TextViewState("df", Shell.run("df -h 2>/dev/null", vm.rootMode).out.ifBlank { "?" })
                }, label = { Text("df") })
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        val list = rows
        if (list == null) Unit
        else if (list.isEmpty()) { if (!loading) EmptyScreen(PaddingValues(), Icons.Rounded.SearchOff, tr("Nothing found", "مفيش نتائج"), tr("Try a shorter or different name.", "جرّب اسم أقصر أو مختلف.")) }
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list) { r ->
                ListItem(
                    headlineContent = { Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(r.sub, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.clickable { r.path?.let { p -> goTo(vm, if (File(p).isDirectory) p else Fs.parent(p) ?: p) } },
                )
            }
        }
    }
}

// ============================================================================ search inside files / recent

@Composable
private fun ContentSearchScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var byName by remember { mutableStateOf(true) }   // names come from the index (instant), contents are a grep
    var results by remember { mutableStateOf<List<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var indexTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // make sure the index exists and is not old; the count is shown under the field
    LaunchedEffect(indexTick) { withContext(Dispatchers.IO) { runCatching { NameIndexSync.ensureFresh(ctx, vm.base, force = indexTick > 0) } } }
    val indexed by produceState(0L, indexTick, busy) { value = withContext(Dispatchers.IO) { runCatching { NameIndex.get(ctx).count() }.getOrDefault(0L) } }
    fun go() {
        if (q.isBlank() || busy) return
        busy = true
        val dir = vm.path; val r = vm.rootMode; val text = q.trim()
        scope.launch {
            results = withContext(Dispatchers.IO) { Analyze.grep(dir, text, r) }
            busy = false
        }
    }
    // by name: search as you type, one query on the index
    LaunchedEffect(q, byName, vm.path, indexed) {
        if (!byName) return@LaunchedEffect
        if (q.isBlank()) { results = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(120)
        val dir = vm.path
        results = withContext(Dispatchers.IO) { runCatching { NameIndex.get(ctx).search(q, dir).map { it.path } }.getOrDefault(emptyList()) }
    }
    Column(Modifier.fillMaxSize().padding(pad)) {
        Mono(vm.path, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = byName, onClick = { byName = true; results = null }, label = { Text(tr("By name (instant)", "بالاسم (لحظي)")) })
            FilterChip(selected = !byName, onClick = { byName = false; results = null }, label = { Text(tr("Inside files", "جوه الملفات")) })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text(if (byName) tr("Part of a name", "جزء من الاسم") else tr("Text to find", "النص المطلوب")) })
            if (!byName) IconButton(enabled = q.isNotBlank() && !busy, onClick = { go() }) { Icon(Icons.Rounded.Search, stringResource(R.string.search)) }
        }
        if (byName) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (NameIndexSync.isBuilding) tr("Indexing...", "بيتفهرس...") else tr("$indexed names indexed", "$indexed اسم متفهرس"),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(enabled = !NameIndexSync.isBuilding, onClick = { indexTick++ }) { Text(tr("Rebuild", "إعادة بناء")) }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val list = results
        if (list != null && list.isEmpty() && !busy) EmptyScreen(PaddingValues(), Icons.Rounded.SearchOff,
            if (byName) tr("No name matches", "مفيش اسم مطابق") else tr("No file contains it", "مفيش ملف فيه النص ده"),
            tr("Check the spelling or search a different folder.", "راجع الكتابة أو دوّر في مجلد تاني."))
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list.orEmpty()) { p ->
                ListItem(
                    headlineContent = { Text(File(p).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(p, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.clickable { if (File(p).isDirectory) goTo(vm, p) else openFile(vm, p) },
                )
            }
        }
    }
}

@Composable
private fun RecentScreen(vm: FilesViewModel, pad: PaddingValues) {
    if (vm.recent.isEmpty()) { EmptyScreen(pad, Icons.Rounded.Schedule, tr("No recent files yet", "لسه مفيش ملفات أخيرة"), tr("Files you open will show up here.", "الملفات اللي هتفتحها هتظهر هنا.")); return }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(vm.recent) { p ->
            ListItem(
                headlineContent = { Text(File(p).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(p, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(Icons.Rounded.InsertDriveFile, null) },
                modifier = Modifier.clickable { openFile(vm, p) },
            )
        }
    }
}

// ============================================================================ trash

@Composable
private fun TrashScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    var confirmEmpty by remember { mutableStateOf(false) }
    val entries by produceState<List<TrashEntry>?>(null, vm.loading, vm.rootMode) {
        value = withContext(Dispatchers.IO) { Trash.list(vm.base, vm.rootMode) }
    }
    ToolFrame(vm, snackbar, toolTitle(Sub.TRASH), actions = {
        IconButton(enabled = !entries.isNullOrEmpty(), onClick = { confirmEmpty = true }) { Icon(Icons.Rounded.DeleteForever, stringResource(R.string.empty_trash)) }
    }) { pad ->
        val list = entries
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))
            list.isEmpty() -> EmptyScreen(pad, Icons.Rounded.DeleteOutline, tr("The trash is empty", "السلة فاضية"), tr("Deleted files wait here until you empty it.", "الملفات المحذوفة بتستنى هنا لحد ما تفضّي السلة."))
            else -> LazyColumn(Modifier.fillMaxSize().padding(pad)) {
                items(list) { e ->
                    ListItem(
                        headlineContent = { Text(File(e.original).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(e.original, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { vm.trashRestore(e) }) { Icon(Icons.Rounded.RestoreFromTrash, stringResource(R.string.restore)) }
                                IconButton(onClick = { vm.trashPurge(e) }) { Icon(Icons.Rounded.DeleteForever, stringResource(R.string.delete)) }
                            }
                        },
                    )
                }
            }
        }
    }
    if (confirmEmpty) Confirm(tr("Delete everything in the trash permanently?", "تمسح كل اللي في السلة نهائيًا؟"), { confirmEmpty = false; vm.trashEmpty() }, { confirmEmpty = false }, ok = stringResource(R.string.delete))
}

// ============================================================================ audit log

@Composable
private fun AuditScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmUndo by remember { mutableStateOf(false) }
    val lines by produceState<List<String>?>(null, tick) { value = withContext(Dispatchers.IO) { Audit.read(ctx) } }
    val verdict by produceState<AuditChain.Verdict?>(null, tick) { value = withContext(Dispatchers.IO) { Audit.verify(ctx) } }
    val undo by produceState<Pair<String, String>?>(null, tick, vm.rootMode) {
        value = if (vm.rootMode) withContext(Dispatchers.IO) { AutoSnap.latest(vm.base) } else null
    }
    ToolFrame(vm, snackbar, toolTitle(Sub.AUDIT), actions = {
        IconButton(enabled = undo != null, onClick = { confirmUndo = true }) { Icon(Icons.AutoMirrored.Rounded.Undo, tr("Undo last change", "تراجع عن آخر تعديل")) }
        IconButton(onClick = {
            val dest = File(File(vm.base, "Download").also { it.mkdirs() }, "zest_audit.log")
            vm.message = if (Audit.export(ctx, dest)) tr("Saved to Download/zest_audit.log", "اتحفظ في Download/zest_audit.log") else ctx.getString(R.string.failed, "export")
        }) { Icon(Icons.Rounded.Download, tr("Export", "تصدير")) }
        IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.DeleteSweep, stringResource(R.string.clear)) }
    }) { pad ->
        val list = lines
        Column(Modifier.fillMaxSize().padding(pad)) {
            SwitchRow(tr("Snapshot before risky changes (root)", "لقطة قبل أي تعديل خطر (روت)"), vm.autoSnap) { vm.changeAutoSnap(it) }
            Text(
                tr("Edits and permanent deletes inside system folders are saved first, so the undo button can put the last one back. The newest 20 are kept.",
                    "التعديل والحذف النهائي داخل مجلدات النظام بيتحفظوا الأول، فزر التراجع يرجّع آخر واحد. بيتحفظ آخر 20."),
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (val v = verdict) {
                is AuditChain.Verdict.Ok -> Text(
                    tr("Log chain checked: ${v.chained} lines match" + (if (v.legacy > 0) ", ${v.legacy} older lines have no seal" else ""),
                        "سلسلة السجل سليمة: ${v.chained} سطر مطابق" + (if (v.legacy > 0) "، و${v.legacy} سطر أقدم من غير ختم" else "")),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                )
                is AuditChain.Verdict.Broken -> Text(
                    tr("Log was changed: line ${v.line} does not match the line before it", "السجل اتعدّل: السطر ${v.line} مش مطابق للي قبله"),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
                )
                AuditChain.Verdict.TailCut -> Text(
                    tr("Log was changed: the newest lines were removed", "السجل اتعدّل: آخر السطور اتشالت"),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
                )
                else -> Unit
            }
            if (list.isNullOrEmpty()) Note(tr("No operations recorded", "مفيش عمليات متسجلة"), PaddingValues())
            else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                items(list) { l ->
                    Mono(l, Modifier.padding(vertical = 3.dp), 11)
                    HorizontalDivider()
                }
            }
        }
    }
    undo?.let { (file, src) ->
        if (confirmUndo) Confirm(
            tr("Put back $src from the snapshot taken before the last change (${File(file).name})? What is there now is overwritten.",
                "ترجّع $src من اللقطة قبل آخر تعديل (${File(file).name})؟ اللي موجود دلوقتي هيتكتب فوقه."),
            { confirmUndo = false; toolOp(vm, scope, ctx, "undo", src, { tick++ }) { AutoSnap.undoLast(vm.base) } },
            { confirmUndo = false },
        )
    }
    if (confirmClear) Confirm(tr("Clear the audit log?", "تمسح سجل العمليات؟"), { Audit.clear(ctx); tick++; confirmClear = false }, { confirmClear = false })
}

// ============================================================================ mounts

@Composable
private fun MountsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<MountInfo?>(null) }
    val mounts by produceState<List<MountInfo>?>(null, tick) { value = withContext(Dispatchers.IO) { Sys.mounts() } }
    val list = mounts
    if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))
    else LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { m ->
            ListItem(
                headlineContent = { Text(m.point) },
                supportingContent = { Text("${m.dev}  ${m.type}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                trailingContent = { Text(if (m.rw) "rw" else "ro", color = if (m.rw) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { pending = m },
            )
        }
    }
    pending?.let { m ->
        val toRw = !m.rw
        Confirm(
            tr("Remount ${m.point} as ${if (toRw) "read-write" else "read-only"}?", "تعيد تركيب ${m.point} كـ ${if (toRw) "قراءة وكتابة" else "قراءة فقط"}؟"),
            {
                pending = null
                toolOp(vm, scope, ctx, "remount", "${m.point} ${if (toRw) "rw" else "ro"}", { tick++ }) { Sys.remount(m.point, toRw) }
            },
            { pending = null },
            undo = tr("Yes, remount it the other way.", "نعم، بإعادة التركيب بالوضع السابق."),
        )
    }
}

// ============================================================================ system files

private val SYSTEM_FILES = listOf(
    "/system/build.prop", "/vendor/build.prop", "/product/etc/build.prop", "/system_ext/etc/build.prop", "/odm/etc/build.prop",
    "/vendor/etc/floating_feature.xml", "/system/etc/floating_feature.xml", "/system/etc/hosts", "/vendor/default.prop",
)

@Composable
private fun SystemFilesScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val present by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.IO) { SYSTEM_FILES.filter { Fs.exists(it, true) } }
    }
    val list = present
    if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))
    else if (list.isEmpty()) Note(tr("None of the known files was found", "مفيش أي ملف من الملفات المعروفة موجود"), pad)
    else LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { p ->
            ListItem(
                headlineContent = { Text(File(p).name) },
                supportingContent = { Text(p, style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(Icons.Rounded.Description, null) },
                trailingContent = { IconButton(onClick = { goTo(vm, Fs.parent(p) ?: "/") }) { Icon(Icons.Rounded.FolderOpen, tr("Open folder", "افتح المجلد")) } },
                modifier = Modifier.clickable { vm.openEditor(fileOf(p)) },
            )
        }
    }
}

// ============================================================================ device info

@Composable
private fun DeviceScreen(vm: FilesViewModel, pad: PaddingValues) {
    val clip = LocalClipboardManager.current
    val info by produceState<List<Pair<String, String>>?>(null) { value = withContext(Dispatchers.IO) { Sys.deviceInfo() } }
    val list = info
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { (k, v) ->
            ListItem(
                headlineContent = { Text(v.ifBlank { "-" }) },
                supportingContent = { Text(k, style = MaterialTheme.typography.bodySmall) },
                modifier = Modifier.clickable { clip.setText(AnnotatedString(v)); vm.message = tr("Copied", "اتنسخ") },
            )
        }
    }
}

// ============================================================================ apps

@Composable
private fun AppsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf<AppRow?>(null) }
    var confirmUninstall by remember { mutableStateOf<AppRow?>(null) }
    val apps by produceState<List<AppRow>?>(null, tick) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    // a phone can have 500+ apps: filter only when the list, the system switch or the search text change
    val shown = remember(apps, showSystem, q) {
        apps?.filter {
            (showSystem || !it.system) && (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true))
        }
    }
    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text(stringResource(R.string.search)) })
            FilterChip(selected = showSystem, onClick = { showSystem = !showSystem }, label = { Text(tr("System", "النظام")) }, modifier = Modifier.padding(start = 8.dp))
        }
        if (shown == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LazyColumn(Modifier.fillMaxSize()) {
            items(shown) { a ->
                ListItem(
                    headlineContent = { Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(a.pkg + if (!a.enabled) "  (disabled)" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.clickable { picked = a },
                )
            }
        }
    }
    picked?.let { a ->
        val clip = LocalClipboardManager.current
        val dl = File(vm.base, "Download")
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Mono(a.pkg + "\nuid ${a.uid}\n" + a.apk, size = 11)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { clip.setText(AnnotatedString(a.pkg)); vm.message = tr("Copied", "اتنسخ"); picked = null }) { Text(stringResource(R.string.copy)) }
                    TextButton(onClick = { picked = null; goTo(vm, Fs.parent(a.apk) ?: "/") }) { Text(tr("Open APK folder", "افتح مجلد الـ APK")) }
                    TextButton(onClick = { picked = null; goTo(vm, "/data/data/${a.pkg}") }) { Text(tr("Open data folder", "افتح مجلد البيانات")) }
                    TextButton(onClick = {
                        picked = null
                        if (!vm.rootMode) vm.message = tr("Turn on root mode first", "شغّل وضع الروت الأول")
                        else scope.launch { vm.message = withContext(Dispatchers.IO) { Sys.appDataSize(a.pkg) } }
                    }) { Text(tr("Data size", "حجم البيانات")) }
                    TextButton(onClick = {
                        picked = null
                        toolOp(vm, scope, ctx, if (a.enabled) "app-disable" else "app-enable", a.pkg, { tick++ }) { Sys.setAppEnabled(a.pkg, !a.enabled) }
                    }) { Text(if (a.enabled) tr("Disable", "تعطيل") else tr("Enable", "تفعيل")) }
                    TextButton(onClick = {
                        picked = null
                        val dest = "${dl.absolutePath}/${a.pkg}_${stamp()}.tar.gz"
                        toolOp(vm, scope, ctx, "app-backup", dest) { dl.mkdirs(); Sys.backupAppData(a.pkg, dest) }
                    }) { Text(tr("Back up data to Download", "نسخ احتياطي للبيانات في Download")) }
                    TextButton(onClick = {
                        picked = null
                        toolOp(vm, scope, ctx, "app-restore", a.pkg) {
                            val latest = Shell.run("ls -t ${Shell.q(dl.absolutePath)}/${a.pkg}_*.tar.gz 2>/dev/null | head -1", true).out.trim()
                            if (latest.isEmpty()) tr("No backup found in Download", "مفيش نسخة احتياطية في Download") else Sys.restoreAppData(a.pkg, latest)
                        }
                    }) { Text(tr("Restore latest backup", "استرجاع آخر نسخة احتياطية")) }
                    TextButton(onClick = { confirmUninstall = a; picked = null }) {
                        Text(tr("Uninstall for this user", "إلغاء التثبيت لهذا المستخدم"), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    confirmUninstall?.let { a ->
        Confirm(
            tr("Uninstall ${a.pkg} for the current user? Removing a system app can break the phone.", "تلغي تثبيت ${a.pkg}؟ إلغاء تثبيت تطبيق نظام ممكن يبوّظ الموبايل."),
            { confirmUninstall = null; toolOp(vm, scope, ctx, "app-uninstall", a.pkg, { tick++ }) { Sys.uninstallForUser(a.pkg) } },
            { confirmUninstall = null },
            ok = tr("Uninstall", "إلغاء التثبيت"),
            undo = tr("Partly. A system app can usually be reinstalled, but its data is lost.", "جزئيًا. يمكن غالبًا إعادة تثبيت تطبيق النظام، لكن بياناته تُفقد."),
        )
    }
}

// ============================================================================ logcat

@Composable
private fun LogcatScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val clip = LocalClipboardManager.current
    var tick by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf("") }
    val text by produceState<String?>(null, tick, vm.rootMode) { value = null; value = withContext(Dispatchers.IO) { Sys.logcat(vm.rootMode) } }
    ToolFrame(vm, snackbar, toolTitle(Sub.LOGCAT), actions = {
        IconButton(onClick = { tick++ }) { Icon(Icons.Rounded.Refresh, tr("Refresh", "تحديث")) }
        IconButton(enabled = text != null, onClick = { clip.setText(AnnotatedString(text.orEmpty())); vm.message = tr("Copied", "اتنسخ") }) { Icon(Icons.Rounded.ContentCopy, tr("Copy", "نسخ")) }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                filter, { filter = it }, singleLine = true, placeholder = { Text(tr("Filter lines", "فلتر السطور")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            val t = text
            if (t == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                val lines = remember(t, filter) { t.lineSequence().filter { filter.isBlank() || it.contains(filter, true) }.toList().takeLast(1000) }
                if (lines.isEmpty()) Note(tr("No log lines (without root, only this app's log is readable)", "مفيش سطور (من غير روت بتقرا سجل التطبيق ده بس)"), PaddingValues())
                else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) { items(lines) { Mono(it, Modifier.padding(vertical = 1.dp), 11) } }
            }
        }
    }
}

// ============================================================================ modules and boot scripts

@Composable
private fun ModulesScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val data by produceState<Pair<List<Sys.ModuleRow>, List<Sys.ScriptRow>>?>(null, tick) {
        value = withContext(Dispatchers.IO) { Sys.modules() to Sys.scripts() }
    }
    val d = data
    if (d == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    if (d.first.isEmpty() && d.second.isEmpty()) { Note(tr("No modules or boot scripts found", "مفيش موديولات ولا سكربتات إقلاع"), pad); return@NeedRoot }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(d.first) { m ->
            ListItem(
                headlineContent = { Text(m.name) },
                supportingContent = { Text(m.id, style = MaterialTheme.typography.bodySmall) },
                trailingContent = {
                    Switch(checked = !m.disabled, onCheckedChange = { on ->
                        toolOp(vm, scope, ctx, "module", "${m.id} ${if (on) "enable" else "disable"}", { tick++ }) { Sys.setModuleDisabled(m.id, !on) }
                    })
                },
            )
        }
        if (d.second.isNotEmpty()) item { HorizontalDivider() }
        items(d.second) { s ->
            ListItem(
                headlineContent = { Text(s.name) },
                supportingContent = { Text(s.dir, style = MaterialTheme.typography.bodySmall) },
                trailingContent = {
                    Switch(checked = s.executable, onCheckedChange = { on ->
                        toolOp(vm, scope, ctx, "boot-script", "${s.dir}/${s.name} ${if (on) "enable" else "disable"}", { tick++ }) { Sys.setScriptEnabled(s, on) }
                    })
                },
                modifier = Modifier.clickable { vm.openEditor(fileOf("${s.dir}/${s.name}")) },
            )
        }
    }
}

// ============================================================================ snapshots and partition dumps

@Composable
private fun SnapshotsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val data by produceState<Pair<List<Pair<String, String>>, List<String>>?>(null, tick) {
        value = withContext(Dispatchers.IO) { Sys.snapshots(vm.base) to Sys.partitions() }
    }
    val d = data
    if (d == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        item {
            ListItem(
                headlineContent = { Text(tr("Snapshot the current folder", "خُد لقطة من المجلد الحالي")) },
                supportingContent = { Text(vm.path, style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(Icons.Rounded.AddAPhoto, null) },
                modifier = Modifier.clickable {
                    val src = vm.path
                    toolOp(vm, scope, ctx, "snapshot", src, { tick++ }) { Sys.snapshot(src, vm.base) }
                },
            )
            HorizontalDivider()
        }
        items(d.first) { (file, src) ->
            ListItem(
                headlineContent = { Text(File(file).name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(src, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                trailingContent = {
                    Row {
                        IconButton(onClick = {
                            confirm = tr("Restore $src from this snapshot? Files with the same name are overwritten.", "تسترجع $src من اللقطة دي؟ الملفات بنفس الاسم هتتكتب فوقها.") to {
                                toolOp(vm, scope, ctx, "snapshot-restore", file, { vm.load() }) { Sys.restoreSnapshot(file, src) }
                            }
                        }) { Icon(Icons.Rounded.Restore, stringResource(R.string.restore)) }
                        IconButton(onClick = {
                            confirm = tr("Delete this snapshot?", "تمسح اللقطة دي؟") to {
                                toolOp(vm, scope, ctx, "snapshot-delete", file, { tick++ }) {
                                    Shell.run("rm -f ${Shell.q(file)} ${Shell.q("$file.src")}", true).errText()
                                }
                            }
                        }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                    }
                },
            )
        }
        if (d.second.isNotEmpty()) {
            item {
                HorizontalDivider()
                Text(tr("Dump a partition to Download", "اعمل نسخة من بارتشن في Download"), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            }
            items(d.second) { name ->
                ListItem(
                    headlineContent = { Text(name) },
                    leadingContent = { Icon(Icons.Rounded.Memory, null) },
                    modifier = Modifier.clickable {
                        val dest = "${File(vm.base, "Download").absolutePath}/${name}_${stamp()}.img"
                        confirm = tr("Write $name to $dest?", "تكتب $name في $dest؟") to {
                            toolOp(vm, scope, ctx, "dump-partition", "$name -> $dest") { File(dest).parentFile?.mkdirs(); Sys.dumpPartition(name, dest) }
                        }
                    },
                )
            }
        }
    }
    confirm?.let { (text, yes) -> Confirm(text, { confirm = null; yes() }, { confirm = null }) }
}

// ============================================================================ settings

@Composable
private fun SettingsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val clip = LocalClipboardManager.current
    var pending by remember { mutableStateOf<ConfigShare.Parsed?>(null) }
    fun importText(text: String) {
        val c = ConfigShare.parse(text)
        if (c == null) vm.message = tr("Not a Zile config", "ده مش ملف إعدادات Zile") else pending = c
    }
    pending?.let { c ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("Import config", "استيراد الإعدادات")) },
            text = {
                Text(tr(
                    "${c.aliases.size} aliases, ${c.snippets.size} scripts, ${c.groups.size} freeze groups.\nScripts are only saved, never run. Merge keeps what you have; Replace overwrites these three lists.",
                    "${c.aliases.size} alias، ${c.snippets.size} سكربت، ${c.groups.size} مجموعة تجميد.\nالسكربتات بتتحفظ بس ومابتتنفّذش. الدمج بيحافظ على اللي عندك، والاستبدال بيمسح القوايم دي.",
                ))
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { vm.applyConfig(c, true); pending = null }) { Text(tr("Merge", "دمج")) }
                    TextButton(onClick = { vm.applyConfig(c, false); pending = null }) { Text(tr("Replace", "استبدال"), color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
        Text(tr("Design", "التصميم"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
        DesignEntryRow(vm)
        ToolsLayoutRow(vm)
        HeaderStyleRow(vm)
        ChipStyleRow(vm)
        StorageStyleRow(vm)
        MenuStyleRow(vm)
        SwitchRow(tr("Floating bottom bar", "الشريط العايم تحت"), vm.showDock) { vm.showDock = it; vm.saveSettings() }
        if (vm.showDock) DockStyleRow(vm)
        AppIconEntryRow(vm)
        BarColorRow(
            tr("Root bar colour", "لون شريط الروت"),
            tr("The top bar while root mode is on.", "الشريط العلوي لما وضع الروت يكون شغال."),
            vm.rootBarColor,
        ) { vm.rootBarColor = it; vm.saveSettings() }
        BarColorRow(
            tr("Storage panel colour", "لون لوحة التخزين"),
            tr("The panel with used / total storage at the top.", "اللوحة اللي فوق وفيها المساحة المستخدمة."),
            vm.storageColor,
        ) { vm.storageColor = it; vm.saveSettings() }
        if (vm.dockOn) BarColorRow(
            tr("Bottom bar colour", "لون الشريط السفلي"),
            tr("The floating bar at the bottom.", "الشريط العائم تحت."),
            vm.dockColor,
        ) { vm.dockColor = it; vm.saveSettings() }
        HomeCustomizeSettings(vm)
        val lookNow = ZileStyle.of(vm.designStyle)
        if (lookNow.darkOnly || lookNow.lightOnly) {
            Text(
                if (lookNow.darkOnly) tr("This design is dark only, so the theme choice below is ignored.", "التصميم ده داكن فقط، فاختيار الثيم تحت مش هيأثر.")
                else tr("This design is light only, so the theme choice below is ignored.", "التصميم ده فاتح فقط، فاختيار الثيم تحت مش هيأثر."),
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(tr("Theme", "الثيم"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to tr("System", "النظام"), "light" to tr("Light", "فاتح"), "dark" to tr("Dark", "داكن")).forEach { (k, label) ->
                FilterChip(selected = vm.themeMode == k, onClick = { vm.themeMode = k; vm.saveSettings() }, label = { Text(label) })
            }
        }
        Text(tr("Font size", "حجم الخط") + "  ${(vm.fontScale * 100).toInt()}%", Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall)
        Slider(
            value = vm.fontScale, onValueChange = { vm.fontScale = it }, onValueChangeFinished = { vm.saveSettings() },
            valueRange = 0.8f..1.4f, modifier = Modifier.padding(horizontal = 16.dp),
        )
        HorizontalDivider()
        SwitchRow(tr("Expert mode (extra menu items, root and boot tools)", "وضع الخبير (عناصر قائمة إضافية وأدوات الروت والإقلاع)"), vm.expert) { vm.expert = it; vm.saveSettings() }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            SwitchRow(tr("Dynamic colours (from your wallpaper)", "ألوان ديناميكية (من الخلفية)"), vm.dynamicColor) { vm.dynamicColor = it; vm.saveSettings() }
        }
        SwitchRow(tr("Grid view", "العرض الشبكي"), vm.gridMode) { vm.gridMode = it; vm.saveSettings() }
        SwitchRow(tr("Full screen (hide status and navigation bars)", "ملء الشاشة (إخفاء شريط الحالة والتنقل)"), vm.fullScreen) { vm.fullScreen = it; vm.saveSettings() }
        if (vm.fullScreen) SwitchRow(tr("Hide the navigation bar too", "إخفاء شريط التنقل كمان"), vm.fullNav) { vm.fullNav = it; vm.saveSettings() }
        SwitchRow(tr("Bento tiles (colored folder tiles)", "بلاطات بينتو (مجلدات ملونة)"), vm.bentoTiles) { vm.bentoTiles = it; vm.saveSettings() }
        SwitchRow(tr("Compact list", "قائمة مضغوطة"), vm.compact) { vm.compact = it; vm.saveSettings() }
        SwitchRow(tr("Swipe gestures", "إيماءات السحب"), vm.gestures) { vm.gestures = it; vm.saveSettings() }
        SwitchRow(tr("Ask for device lock before root mode", "اطلب قفل الجهاز قبل وضع الروت"), vm.rootProtect) { vm.rootProtect = it; vm.saveSettings() }
        SwitchRow(tr("Dry-run (show commands, change nothing)", "تجربة بدون تنفيذ (يعرض الأوامر ومايغيّرش حاجة)"), vm.dryRun) { vm.dryRun = it }
        LowSpaceSettings()
        VerifyHashSettings()
        ComfortSettings(vm)
        HorizontalDivider()
        TextButton(onClick = { vm.exportSettings() }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Export settings to Download", "صدّر الإعدادات إلى Download")) }
        TextButton(onClick = { vm.importSettings() }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Import settings from Download", "استورد الإعدادات من Download")) }
        HorizontalDivider()
        Text(tr("Share config (aliases, scripts, freeze groups)", "مشاركة الإعدادات (aliases والسكربتات ومجموعات التجميد)"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
        TextButton(onClick = { vm.shareConfig() }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Share config file", "شارك ملف الإعدادات")) }
        TextButton(onClick = { clip.setText(AnnotatedString(vm.configText())); vm.message = tr("Copied", "اتنسخ") }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Copy config", "انسخ الإعدادات")) }
        TextButton(onClick = { vm.saveConfigToDownload() }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Save config to Download", "احفظ الإعدادات في Download")) }
        TextButton(onClick = { importText(clip.getText()?.text.orEmpty()) }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Import config from clipboard", "استورد الإعدادات من الحافظة")) }
        TextButton(onClick = { importText(vm.readConfigFromDownload().orEmpty()) }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Import config from Download", "استورد الإعدادات من Download")) }
        HorizontalDivider()
        TextButton(onClick = { vm.tourDone = false; vm.saveSettings(); vm.sub = null }, Modifier.padding(horizontal = 8.dp)) {
            Text(tr("Show the tour again", "اعرض الجولة تاني"))
        }
        HorizontalDivider()
        TextButton(onClick = { vm.sub = Sub.DEVELOPER }, Modifier.padding(horizontal = 8.dp)) {
            Text(tr("About the developer", "عن المطوّر"))
        }
    }
}

// ============================================================================ image viewer

@Composable
private fun ImageViewer(vm: FilesViewModel) {
    val list = vm.imageList
    var index by remember { mutableStateOf(vm.imageIndex.coerceIn(0, (list.size - 1).coerceAtLeast(0))) }
    if (list.isEmpty()) { vm.sub = null; return }
    val item = list[index]
    val bmp by produceState<Bitmap?>(null, item.path) { value = null; value = withContext(Dispatchers.IO) { Thumbs.decode(item.path, 2048) } }
    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text("${item.name}  (${index + 1}/${list.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.sub = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = { IconButton(onClick = { vm.share(item) }) { Icon(Icons.Rounded.Share, stringResource(R.string.share)) } },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).background(Color.Black), contentAlignment = Alignment.Center) {
            val b = bmp
            if (b == null) LinearProgressIndicator(Modifier.fillMaxWidth(0.5f))
            else {
                val zoom = remember(item.path) { ZoomState() }
                Image(b.asImageBitmap(), item.name, Modifier.fillMaxSize().zoomable(zoom), contentScale = ContentScale.Fit)
            }
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(enabled = index > 0, onClick = { index-- }) { Icon(Icons.Rounded.ChevronLeft, tr("Previous", "السابق"), tint = Color.White) }
                IconButton(enabled = index < list.lastIndex, onClick = { index++ }) { Icon(Icons.Rounded.ChevronRight, tr("Next", "التالي"), tint = Color.White) }
            }
        }
    }
}
