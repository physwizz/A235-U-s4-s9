package com.projectzest.log

import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** اختصارات الضغطة الطويلة على أيقونة التطبيق (res/xml/shortcuts.xml). */
const val ACTION_SC_READ = "com.projectzest.log.action.READ_LOGCAT"
const val ACTION_SC_ANALYZE = "com.projectzest.log.action.ANALYZE_RECORDING"
const val ACTION_SC_LIVE = "com.projectzest.log.action.LIVE_LOG"

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ZestFonts.init(this)
        // بعد تدوير الشاشة savedInstanceState != null: النتائج أصلاً في الـ ViewModel، فما نحللش تاني
        if (savedInstanceState == null) handle(intent)
        setContent { App(vm, this) }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermission()   // رجع من الإعدادات أو بعد أمر adb؟ نحدّث حالة READ_LOGS
        CrashBoard.poke()        // كراش حصل والتطبيق في الخلفية؟ الشارة تتحدّث
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        // فتح عادي من الأيقونة (ACTION_MAIN): نفضل على آخر تبويب المستخدم اختاره.
        // أي حاجة جاية من برّه (إشعار، Widget، مشاركة، اختصار) نتيجتها بتظهر في تبويب التحليل
        if (i != null && i.action != Intent.ACTION_MAIN) vm.tab = 0
        when {
            i == null -> {}
            i.action == ACTION_SC_READ -> vm.readLogcat()
            i.action == ACTION_SC_ANALYZE -> vm.analyzeRecording()
            i.action == ACTION_SC_LIVE -> vm.selectTab(1)
            i.getBooleanExtra(EXTRA_READ_NOW, false) -> vm.readLogcat()
            i.getBooleanExtra(EXTRA_SHOW_WIDGET_CRASH, false) -> vm.showWidgetCrash()
            i.hasExtra(EXTRA_BEFORE) -> { vm.showLiveLast(); vm.showBefore(i.getStringExtra(EXTRA_BEFORE).orEmpty()) }
            i.getBooleanExtra(CrashWatchService.EXTRA_SHOW_LIVE, false) -> vm.showLiveLast()
            i.action == Intent.ACTION_SEND -> {
                val text = i.getStringExtra(Intent.EXTRA_TEXT)
                val uri = streamExtra(i)
                if (!text.isNullOrBlank()) vm.analyze(text) else if (uri != null) vm.openUri(uri)
            }
            i.action == Intent.ACTION_VIEW -> i.data?.let { vm.openUri(it) }
        }
    }

    @Suppress("DEPRECATION")
    private fun streamExtra(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM)
}

private class Danger(val title: String, val text: String, val label: String, val run: () -> Unit)

private class TabDef(val label: String, val icon: ImageVector)

private val TABS: List<TabDef> get() = listOf(
    TabDef(tr("تحليل", "Analyze"), Icons.Filled.BugReport),
    TabDef(tr("لايف", "Live"), Icons.Outlined.Subject),
    TabDef(tr("مراقبة", "Monitor"), Icons.Outlined.Visibility),
    TabDef(tr("الأرشيف", "Archive"), Icons.Outlined.History),
    TabDef(tr("الإعدادات", "Settings"), Icons.Outlined.Settings),
)

/** أيقونة التبويب، ومعاها شارة لو [badge] != null ("" = نقطة بس). */
@Composable
private fun TabIcon(t: TabDef, badge: String?, badgeDesc: String? = null) {
    if (badge == null) Icon(t.icon, null)
    else {
        // الشارة بتتقرا بوصف (TalkBack): "٣ نتيجة" / "المراقبة شغالة" بدل ما تتجاهل
        val sem = Modifier.semantics { contentDescription = badgeDesc ?: badge }
        BadgedBox(badge = { if (badge.isEmpty()) Badge(sem) else Badge(sem) { Text(badge) } }) { Icon(t.icon, null) }
    }
}

@Composable
internal fun LtrBlock(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: MainViewModel, activity: Activity) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var showSources by rememberSaveable { mutableStateOf(false) }
    var showOpts by rememberSaveable { mutableStateOf(false) }
    var showAdv by rememberSaveable { mutableStateOf(false) }
    var danger by remember { mutableStateOf<Danger?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var histRev by rememberSaveable { mutableStateOf(0) }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var keyDraft by rememberSaveable { mutableStateOf("") }
    var modelDraft by rememberSaveable { mutableStateOf("") }
    val watching by CrashWatchService.running.collectAsState()

    val results = vm.results
    val visible = remember(results, vm.sort, vm.group, vm.search, vm.pkgFilter, vm.pinned.toList()) {
        // المثبّتة الأول (الترتيب ثابت جوه كل مجموعة)
        results?.let { Arrange.refine(Arrange.apply(it, vm.sort, vm.group), vm.search, vm.pkgFilter).sortedByDescending { f -> f.sig in vm.pinned } }.orEmpty()
    }
    // أكتر من تطبيق في النتايج: نجمّعهم تحت عناوين قابلة للطي
    val grouped = remember(visible) { Arrange.needsPkgGroups(visible) }
    val pkgGroups = remember(visible, grouped) { if (grouped) Arrange.byPackage(visible) else emptyList() }
    var showFilter by rememberSaveable { mutableStateOf(false) }
    var archQ by rememberSaveable { mutableStateOf("") }
    var archSort by rememberSaveable { mutableStateOf(0) }   // 0 الأحدث، 1 الأكتر مشاكل، 2 حسب التطبيق
    // تابلت أو landscape: شريط التنقل ينتقل لجنب الشاشة
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 600 || cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
    val twoCol = cfg.screenWidthDp >= 900   // تابلت عريض: عمودين للنتايج
    val crashTick = CrashBoard.tick.longValue
    val lastCrashAt = remember(vm.tab, watching, vm.note, crashTick) { CrashBoard.lastAt(ctx) }
    val unseenCrashes = remember(vm.tab, crashTick) { CrashBoard.unseen(ctx) }
    // فتح تبويب المراقبة = الكراشات الجديدة اتشافت، فالشارة ترجع نقطة/تختفي
    LaunchedEffect(vm.tab, crashTick) { if (vm.tab == 2) CrashBoard.markSeen(ctx) }
    // remember مينفعش جوه LazyColumn (مش @Composable)، فالأرشيف بيتحسب هنا
    val histEntries = remember(vm.tab, histRev, results) { if (vm.tab == 3) vm.history.all() else emptyList() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var hookDraft by rememberSaveable { mutableStateOf("") }
    var ghRepoDraft by rememberSaveable { mutableStateOf("") }
    var ghTokDraft by rememberSaveable { mutableStateOf("") }
    var clearConfirm by rememberSaveable { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openUri(uri)
    }
    val mapPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadMapping(uri)
    }
    val symPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.loadSymbols(uris)
    }
    val rulesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importRules(uri)
    }
    val notifPicker = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.say(tr("من غير إذن الإشعارات مش هيظهرلك تنبيه الكراش (الخدمة هتشتغل برضه).", "Without notification permission you won't see the crash alert (the service will still run)."))
        CrashWatchService.start(ctx)
    }

    fun toggleWatch() {
        if (watching) CrashWatchService.stop(ctx)
        else if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPicker.launch(Manifest.permission.POST_NOTIFICATIONS)
        else CrashWatchService.start(ctx)
    }

    fun toggleRecord() {
        if (watching && vm.recordOn) {
            vm.setRecording(false)
            CrashWatchService.start(ctx)   // المراقبة تفضل شغالة من غير تسجيل
        } else {
            vm.setRecording(true)
            if (watching) CrashWatchService.start(ctx) else toggleWatch()
        }
    }

    // شارة التبويب: عدد النتايج / كراشات جديدة (رقم) أو المراقبة شغالة (نقطة) / الصلاحية ناقصة (نقطة)
    fun badgeDescFor(i: Int): String? = when (i) {
        0 -> results?.size?.takeIf { it > 0 }?.let { tr("$it نتيجة", "$it results") }
        2 -> when {
            unseenCrashes > 0 -> tr("${unseenCrashes} كراش جديد", "${unseenCrashes} new crashes")
            watching -> tr("المراقبة شغالة", "Monitoring is on")
            else -> null
        }
        4 -> if (!vm.logsGranted && !vm.rootMode) tr("الصلاحية ناقصة", "Permission missing") else null
        else -> null
    }
    fun badgeFor(i: Int): String? = when (i) {
        0 -> results?.size?.takeIf { it > 0 }?.toString()
        2 -> TabBadges.monitor(unseenCrashes, watching)
        4 -> if (!vm.logsGranted && !vm.rootMode) "" else null
        else -> null
    }

    // مسح النتايج من غير نافذة تأكيد: بيرجّع بزرار "تراجع"
    fun clearWithUndo() {
        val undo = vm.clearResultsUndoable()
        scope.launch {
            val r = snack.showSnackbar(tr("اتمسحت النتايج", "Results cleared"), actionLabel = tr("تراجع", "Undo"), duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) undo()
        }
    }

    fun explain(f: Finding) {
        if (vm.aiKey.isBlank()) { modelDraft = vm.aiModel; showKey = true } else vm.openAiPreview(f)
    }

    // كارت مشكلة واحدة (بيتستخدم في القايمة العادية وفي القايمة المجمّعة حسب التطبيق)
    val findingCard: @Composable (Finding, Boolean) -> Unit = { f, startOpen ->
        FindingCard(
            f, f.sig in vm.isNew, vm.ai[f.sig], startExpanded = startOpen,
            pinned = f.sig in vm.pinned, onPin = { vm.togglePin(f.sig) },
            onCopy = { clip.setText(AnnotatedString(f.summary())); haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onShare = { Sharing.text(ctx, f.markdown()) },
            onIssue = { Sharing.text(ctx, f.issueTitle() + "\n\n" + f.markdown()) },
            onAi = { explain(f) },
            onWeb = {
                val q = java.net.URLEncoder.encode(Redact.apply(f.title).take(150), "UTF-8")
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://stackoverflow.com/search?q=$q"))) }
                catch (e: Exception) { vm.say(tr("مفيش متصفح.", "No browser.")) }
            },
            onHook = { vm.openOutPreview(f, "hook") },
            onGithub = { vm.openOutPreview(f, "github") },
            onBefore = { vm.showBefore(f.time) },
            appPkg = vm.actionPkg(f), root = vm.rootMode,
            onAppAction = act@{ a ->
                val p = vm.actionPkg(f) ?: return@act
                when (a) {
                    "settings" -> try {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", p, null)))
                    } catch (e: Exception) { vm.say(tr("مقدرتش أفتح إعدادات $p.", "Couldn't open settings for $p.")) }
                    "clear" -> clearConfirm = p
                    "stop" -> danger = Danger(tr("إيقاف إجباري؟", "Force stop?"), tr("$p هيتقفل فوراً وممكن تضيع بيانات مش متسيّفة.", "$p will be closed immediately and unsaved data may be lost."), tr("أوقف", "Stop")) { vm.appAction(p, "stop") }
                    else -> vm.appAction(p, a)
                }
            },
        )
    }

    // الحالة (تقدّم + رسالة) وأدوات النتايج: بتتعرض في القايمة العادية وفي لوحة القايمة بالتابلت
    val statusBlock: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (vm.bugPct != null) BugProgressCard(vm.bugPct ?: 0, (System.currentTimeMillis() - vm.bugStartMs) / 1000) { vm.cancelBugreport() }
                            else if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if (vm.note.isNotEmpty()) NoteBanner(vm.note)
                            if (!vm.logsGranted && !vm.rootMode && vm.note.contains("READ_LOGS")) TextButton({
                                clip.setText(AnnotatedString("adb shell pm grant ${ctx.packageName} android.permission.READ_LOGS"))
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }) { Text(tr("انسخ أمر adb", "Copy adb command")) }
                            if (vm.tab != 0 && results != null) TextButton({ vm.tab = 0 }) { Text(tr("افتح النتايج (${results.size} مشكلة)", "Open results (${results.size} issues)")) }
                        }
    }
    val resultsControls: @Composable () -> Unit = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SummaryBar(results.orEmpty(), visible.size)
                                    FilterBar(vm, onOpen = { showFilter = true })
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ZOutlined({
                                            if (!Sharing.html(ctx, vm.reportHtml(visible))) vm.say(tr("مقدرتش أجهّز التقرير.", "Couldn't prepare the report."))
                                        }, Modifier.weight(1f)) { Text(tr("تقرير HTML", "HTML report")) }
                                        ZOutlined({ Sharing.pdf(activity, vm.reportHtml(visible)) }, Modifier.weight(1f)) {
                                            Text("PDF")
                                        }
                                        ZOutlined({ clearWithUndo() }, Modifier.weight(1f)) { Text(tr("امسح", "Clear"), color = MaterialTheme.colorScheme.error) }
                                    }
                                }
    }
    val showStatus = vm.busy || vm.note.isNotEmpty() || (vm.tab != 0 && results != null)
    val twoPane = twoCol && vm.tab == 0 && !results.isNullOrEmpty() && visible.isNotEmpty()

    CompositionLocalProvider(LocalLayoutDirection provides (if (Lang.ar) LayoutDirection.Rtl else LayoutDirection.Ltr), LocalCompact provides vm.compact) {
        ZestTheme(vm.themeMode, vm.accent, vm.dynamicColor) {
            BackHandler(enabled = vm.tab != 0) { vm.tab = 0 }
            AuroraBackground {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    topBar = {
                        ZestTopBar(
                            if (vm.tab == 0) "Zest Log" else TABS[vm.tab.coerceIn(0, TABS.lastIndex)].label,
                            vm.rootMode,
                            compact = vm.tab == 1,
                        )
                    },
                    floatingActionButton = {
                        if (!vm.busy && vm.tab != 1 && (vm.tab != 0 || results != null)) ZestFab(Icons.Filled.BugReport, tr("افحص المشاكل", "Check for problems"), label = tr("افحص", "Scan")) { vm.tab = 0; vm.readLogcat() }
                    },
                    snackbarHost = { SnackbarHost(snack) },
                    bottomBar = {
                        if (!wide) FloatingPillBar {
                            TABS.forEachIndexed { i, t ->
                                PillItem(selected = vm.tab == i, label = t.label, onClick = { vm.selectTab(i) }) {
                                    TabIcon(t, badgeFor(i), badgeDescFor(i))
                                }
                            }
                        }
                    },
                ) { pad ->
                // المحتوى بياخد مسافة فوق وعلى الجنب بس: من تحت بيكمّل ورا الكبسولة العايمة (القايمة عندها مسافة آخرها عشان آخر عنصر ما يتغطاش)
                val layoutDir = LocalLayoutDirection.current
                Row(Modifier.padding(start = pad.calculateStartPadding(layoutDir), end = pad.calculateEndPadding(layoutDir), top = pad.calculateTopPadding()).fillMaxSize()) {
                if (wide) NavigationRail(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                    windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                ) {
                    // في landscape الموبايل الارتفاع قليل: الأيقونات تتسكرول والاسم بيظهر للتبويب المختار بس
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TABS.forEachIndexed { i, t ->
                            NavigationRailItem(
                                selected = vm.tab == i, onClick = { vm.selectTab(i) },
                                icon = { TabIcon(t, badgeFor(i), badgeDescFor(i)) },
                                label = { Text(t.label, maxLines = 1) },
                                alwaysShowLabel = cfg.screenHeightDp >= 480,
                            )
                        }
                    }
                }
                // على الشاشات العريضة جداً المحتوى بيتوسّط بعرض أقصى عشان السطور ما تبقاش طويلة
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                AnimatedContent(
                    targetState = vm.tab, modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn() + slideInHorizontally { dir * it / 12 }) togetherWith (fadeOut() + slideOutHorizontally { -dir * it / 12 })
                    }, label = "tabs",
                ) { tab ->
                if (tab == 1) LiveScreen(needsPermission = !vm.logsGranted && !vm.rootMode, modifier = Modifier.fillMaxWidth().widthIn(max = if (twoCol) 1280.dp else 840.dp).fillMaxHeight())
                else if (twoPane && tab == 0) FindingsTwoPane(
                    visible, pkgGroups, grouped, { it in vm.collapsedPkgs }, { vm.togglePkg(it) }, { it.sig in vm.isNew },
                    header = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (showStatus) statusBlock()
                            resultsControls()
                        }
                    },
                    detail = { f -> findingCard(f, true) },
                    modifier = Modifier.fillMaxSize(),
                ) else PullToRefreshBox(
                    isRefreshing = vm.busy && tab == 0,
                    onRefresh = { when (tab) { 0 -> if (!vm.busy) vm.readLogcat(); 3 -> histRev++; else -> {} } },
                    modifier = Modifier.fillMaxWidth().widthIn(max = if (twoCol) 1280.dp else 840.dp).fillMaxHeight(),
                ) { LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // الحالة (تقدّم + رسالة) ظاهرة في كل التبويبات عشان أي زرار تدوسه تشوف نتيجته
                    if (showStatus) item { statusBlock() }

                    when (tab) {
                        // ================================================= ١) تحليل
                        0 -> {
                            if (results == null) item {
                                val primary = MaterialTheme.colorScheme.primary
                                GlassCard {
                                    Pill(tr("تحليل الكراشات والـ ANR", "Crash and ANR analysis"))
                                    Text(
                                        buildAnnotatedString { append("Zest "); withStyle(SpanStyle(color = primary)) { append("Log") } },
                                        fontSize = ZSize.Display, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold,
                                    )
                                    Muted(tr("اعرف التطبيق بيقفل أو بيعلّق ليه.", "Find out why an app closes or freezes."))
                                    ZButton({ vm.readLogcat() }, Modifier.fillMaxWidth().height(52.dp)) {
                                        Text(if (vm.rootMode) tr("افحص المشاكل (root)", "Check for problems (root)") else tr("افحص المشاكل", "Check for problems"), fontWeight = FontWeight.Bold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ZOutlined({ filePicker.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text(tr("افتح ملف", "Open file")) }
                                        ZOutlined({ vm.analyze(clip.getText()?.text ?: "") }, Modifier.weight(1f)) { Text(tr("الصق نص", "Paste text")) }
                                    }
                                }
                            } else item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ZButton({ vm.readLogcat() }, Modifier.weight(1f)) { Text(tr("افحص المشاكل", "Check for problems")) }
                                    ZOutlined({ filePicker.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text(tr("افتح ملف", "Open file")) }
                                    ZOutlined({ vm.analyze(clip.getText()?.text ?: "") }, Modifier.weight(1f)) { Text(tr("الصق", "Paste")) }
                                }
                            }
                            // أول تشغيل: بيختفي لوحده أول ما الصلاحية أو root يتفعّل، أو بـ "تخطّي"، ومبيرجعش
                            if (results == null && !vm.onboardDone) item {
                                StartCard(
                                    ctx.packageName,
                                    permDone = vm.logsGranted || vm.rootMode,
                                    analyzed = remember(results) { vm.history.all().isNotEmpty() },
                                    onEnableRoot = { vm.toggleRoot() },
                                    onDev = {
                                        try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                        catch (e: Exception) { vm.say(tr("مقدرتش أفتح خيارات المطور.", "Couldn't open Developer options.")) }
                                    },
                                    onCopyCmd = {
                                        clip.setText(AnnotatedString("adb shell pm grant ${ctx.packageName} android.permission.READ_LOGS"))
                                        vm.say(tr("اتنسخ أمر adb.", "adb command copied."))
                                    },
                                    rootMode = vm.rootMode, granted = vm.logsGranted, checkedOnce = vm.permChecked,
                                    onCheck = { vm.checkPermission() },
                                    onSkip = { vm.skipOnboarding() },
                                    onSample = { vm.analyzeSample() },
                                )
                            }

                            // مصادر تانية (مطوية)
                            if (results == null && vm.devMode) item {
                                GlassCard {
                                    Row(Modifier.fillMaxWidth().clickable { showSources = !showSources }, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Kicker(tr("مصادر تانية للوج", "Other log sources"))
                                            Muted(tr("كراشات قديمة، أسباب إنهاء، kernel، bugreport", "Old crashes, exit reasons, kernel, bugreport"))
                                        }
                                        ExpandArrow(showSources)
                                    }
                                    AnimatedVisibility(showSources) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            val needRoot = { vm.say(tr("محتاج root. فعّله من تبويب الإعدادات.", "Needs root. Enable it from the Settings tab.")) }
                                            Text(tr("من غير root", "Without root"), fontWeight = FontWeight.Bold)
                                            SourceRow(Icons.Outlined.History, tr("تاريخ الكراشات (DropBox)", "Crash history (DropBox)"), tr("كراشات وANR قديمة حتى لو اللوج ما كانش شغال", "Old crashes and ANRs even if the log wasn't running")) { vm.readDropBox() }
                                            SourceRow(
                                                Icons.Outlined.PowerSettingsNew,
                                                if (vm.rootMode) tr("أسباب الإنهاء لكل التطبيقات", "Exit reasons for all apps") else tr("أسباب الإنهاء (ExitInfo)", "Exit reasons (ExitInfo)"),
                                                tr("ليه أندرويد قفل التطبيق آخر مرة", "Why Android last closed the app"),
                                            ) { vm.readExitInfo() }
                                            TermRow("DropBox" to "dropbox", "ExitInfo" to "exitinfo")
                                            Text(tr("بصلاحية root", "With root"), fontWeight = FontWeight.Bold)
                                            if (!vm.rootMode) Muted(tr("الأقسام دي مقفولة لحد ما تفعّل root من تبويب الإعدادات.", "These sections are locked until you enable root from the Settings tab."))
                                            SourceRow(Icons.Outlined.Timer, tr("التطبيق علّق (ANR)", "App froze (ANR)"), tr("traces التطبيقات اللي علّقت", "Traces of apps that hung"), locked = !vm.rootMode) { if (vm.rootMode) vm.readAnrRoot() else needRoot() }
                                            SourceRow(Icons.Outlined.WarningAmber, tr("كراشات النظام العميقة", "Deep system crashes"), tr("كراشات native (SIGSEGV وأخواتها)", "Native crashes (SIGSEGV and friends)"), locked = !vm.rootMode) { if (vm.rootMode) vm.readTombstonesRoot() else needRoot() }
                                            SourceRow(Icons.Outlined.Terminal, tr("لوج الكيرنل", "Kernel log"), "dmesg + pstore", locked = !vm.rootMode) { if (vm.rootMode) vm.readKernelRoot() else needRoot() }
                                            TermRow("pstore" to "pstore", "Tombstones" to "tombstones")
                                            SourceRow(Icons.Filled.BugReport, tr("bugreport كامل", "Full bugreport"), tr("لقطة كاملة للجهاز وتحليلها (1-3 دقايق)", "A full device snapshot and its analysis (1-3 minutes)"), locked = !vm.rootMode, enabled = !vm.busy) {
                                                if (vm.rootMode) vm.captureBugreport() else needRoot()
                                            }
                                            SourceRow(
                                                Icons.Outlined.RestartAlt,
                                                when (vm.bootLogger) { true -> tr("شيل مسجّل الإقلاع", "Remove boot logger"); false -> tr("ثبّت مسجّل الإقلاع", "Install boot logger"); null -> tr("مسجّل الإقلاع…", "Boot logger…") },
                                                tr("بيحفظ لوج بداية التشغيل", "Saves the startup log"), locked = !vm.rootMode, enabled = !vm.busy,
                                            ) { if (vm.rootMode) vm.toggleBootLogger() else needRoot() }
                                            SourceRow(Icons.Outlined.Description, tr("حلّل الإقلاع اللي فات", "Analyze the last boot"), tr("من مسجّل الإقلاع", "From the boot logger"), locked = !vm.rootMode) { if (vm.rootMode) vm.readBootLog() else needRoot() }
                                            TermRow("bugreport" to "bugreport", tr("مسجّل الإقلاع", "Boot logger") to "bootlogger")
                                        }
                                    }
                                }
                            }

                            // خيارات التحليل (مطوية)
                            if (results == null && vm.devMode) item {
                                val optSummary = buildList<String> {
                                    if (vm.retrace != null) add("mapping ✓")
                                    if (vm.symLibs > 0) add(tr("رموز ✓", "Symbols ✓"))
                                    if (vm.filterQ.isNotBlank()) add(tr("فلتر ✓", "Filter ✓"))
                                }.joinToString(" • ")
                                GlassCard {
                                    Row(Modifier.fillMaxWidth().clickable { showOpts = !showOpts }, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Kicker(tr("خيارات التحليل", "Analysis options"))
                                            Muted(if (optSummary.isEmpty()) tr("mapping، رموز native، فلتر", "mapping, native symbols, filter") else optSummary)
                                        }
                                        ExpandArrow(showOpts)
                                    }
                                    AnimatedVisibility(showOpts) {
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ZOutlined({ mapPicker.launch(arrayOf("*/*")) }, Modifier.weight(1f)) {
                                                Text(if (vm.retrace != null) "mapping ✓" else "mapping.txt")
                                            }
                                            ZOutlined({ symPicker.launch(arrayOf("*/*")) }, Modifier.weight(1f)) {
                                                Text(if (vm.symLibs > 0) tr("رموز (${vm.symLibs}) ✓", "Symbols (${vm.symLibs}) ✓") else tr("رموز .so", ".so symbols"))
                                            }
                                        }
                                        TermRow("mapping" to "mapping", tr("رموز native", "Native symbols") to "symbols")
                                        OutlinedTextField(vm.filterQ, { vm.filterQ = it }, Modifier.fillMaxWidth(), singleLine = true,
                                            label = { Text(tr("فلتر: pid أو tag أو نص (اختياري)", "Filter: pid, tag or text (optional)")) })
                                        OutlinedTextField(vm.label, { vm.label = it }, Modifier.fillMaxWidth(), singleLine = true,
                                            label = { Text(tr("اسم الإصدار للأرشيف (اختياري)", "Release name for the archive (optional)")) })
                                    }
 }
                                }
                            }

                            if (results?.isEmpty() == true || vm.fixed.isNotEmpty()) item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (results?.isEmpty() == true) {
                                        EmptyState(Icons.Outlined.CheckCircle, tr("ما لقيتش أي مشكلة", "No issues found"), if (vm.logsGranted || vm.rootMode) tr("مفيش كراش ولا ANR في اللوج ده.", "No crash or ANR in this log.") else tr("مفيش مشاكل في اللي اتقرا. لو كنت بتفحص الموبايل: التطبيق شايف مشاكله هو بس لحد ما تفعّل الصلاحية من الإعدادات.", "Nothing found in what was read. If you were checking the phone: the app only sees its own problems until you enable the permission in Settings."), actionLabel = tr("اقرأ اللوج دلوقتي", "Read the log now"), art = true) { vm.readLogcat() }
                                    }
                                    if (vm.fixed.isNotEmpty()) Text(tr("اتصلّح من آخر تحليل: ", "Fixed since the last analysis: ") + vm.fixed.joinToString(tr("، ", ", ")),
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }

                            if (!results.isNullOrEmpty()) item { TopProblemCard(results) }
                            if (!results.isNullOrEmpty()) item { resultsControls() }
                            if (!results.isNullOrEmpty() && visible.isEmpty()) item {
                                EmptyState(Icons.Outlined.SearchOff, tr("مفيش نتايج بالفلتر ده", "No results with this filter"), tr("جرّب تشيل فلتر أو تغيّر كلمة البحث.", "Try removing a filter or changing the search word."), actionLabel = tr("إعادة ضبط الفلتر", "Reset filter")) { resetFilters(vm) }
                            }
                            if (grouped) {
                                for (g in pkgGroups) {
                                    val collapsed = g.pkg in vm.collapsedPkgs
                                    item(key = "pkg:" + g.pkg) { PackageHeader(g.pkg, g.items, collapsed) { vm.togglePkg(g.pkg) } }
                                    if (!collapsed) items(g.items, key = { it.sig }) { f -> Box(Modifier.animateItem()) { findingCard(f, false) } }
                                }
                            } else {
                                if (twoCol) items(visible.chunked(2), key = { it.first().sig }) { pair ->
                                    Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        for (f in pair) Box(Modifier.weight(1f)) { findingCard(f, false) }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                } else items(visible, key = { it.sig }) { f -> Box(Modifier.animateItem()) { findingCard(f, false) } }
                            }
                        }

                        // ================================================= ٣) مراقبة
                        2 -> {
                            item {
                                MonitorStatusCard(
                                    watching = watching, recording = watching && vm.recordOn, live = vm.liveScreen,
                                    lastCrashAt = lastCrashAt, busy = vm.busy,
                                    dev = vm.devMode,
                                    onToggleWatch = { toggleWatch() },
                                    onToggleRecord = { toggleRecord() },
                                    onToggleLive = { vm.selectTab(1) },
                                    onAnalyze = { vm.tab = 0; vm.analyzeRecording() },
                                    onClearRecording = {
                                        danger = Danger(tr("مسح التسجيل؟", "Delete recording?"), tr("ملفات التسجيل هتتمسح ومينفعش ترجع.", "The recording files will be deleted and can't be restored."), tr("امسح", "Clear")) { vm.clearRecording() }
                                    },
                                )
                            }
                            item {
                                val last = remember(lastCrashAt) { if (lastCrashAt > 0) CrashBoard.last(ctx) else null }
                                if (last == null) EmptyState(Icons.Outlined.CheckCircle, tr("مفيش كراش اتلقط لسه", "No crash captured yet"), tr("أول ما يحصل كراش أو ANR والمراقبة شغالة هيظهر هنا وفي الودجت.", "As soon as a crash or ANR happens while monitoring is on, it will show up here and in the widget."))
                                else {
                                    val tone = bucketColor(Arrange.bucket(last))
                                    GlassCard(accent = tone) {
                                        Kicker(tr("آخر كراش اتلقط", "Last captured crash"))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Pill(last.kind, color = tone, icon = bucketIcon(Arrange.bucket(last)))
                                            Muted(ArText.ago(lastCrashAt, System.currentTimeMillis()))
                                        }
                                        LtrBlock { Text(last.title, fontFamily = LogMono, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                                        if (last.pkg.isNotBlank()) Muted(last.pkg)
                                        ZOutlined({ vm.tab = 0; vm.showWidgetCrash() }, Modifier.fillMaxWidth()) { Text(tr("افتحه في التحليل", "Open in analysis")) }
                                    }
                                }
                            }
                            if (vm.devMode) item {
                                GlassCard {
                                    Kicker(tr("خيارات وإحصائيات", "Options and statistics"))
                                    MonitorTools(vm)
                                }
                            }
                        }

                        // ================================================= ٤) الأرشيف
                        3 -> {
                            val entries = histEntries.filter { archQ.isBlank() || it.label.contains(archQ, true) || it.pkg.contains(archQ, true) }.let { l ->
                                when (archSort) { 1 -> l.sortedByDescending { it.sigs.size }; 2 -> l.sortedBy { it.pkg }; else -> l }
                            }
                            if (histEntries.isEmpty()) item {
                                EmptyState(Icons.Outlined.Inbox, tr("الأرشيف فاضي", "Archive is empty"), tr("لسه ما عملتش أي تحليل. اقرأ اللوج وأي نتيجة هتتحفظ هنا تلقائياً (آخر 30).", "No analyses yet. Read the log and every result is saved here automatically (last 30)."), actionLabel = tr("اقرأ اللوج دلوقتي", "Read the log now"), art = true) { vm.tab = 0; vm.readLogcat() }
                            } else {
                                item { Muted(tr("اضغط على تحليل لفتحه. علّم اتنين عشان تقارنهم. اسحب أي تحليل لمسحه.", "Tap an analysis to open it. Mark two to compare them. Swipe any analysis to delete it.")) }
                                item {
                                    val pkgs = histEntries.map { it.pkg }.filter { it.isNotBlank() }.distinct()
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            archQ, { archQ = it }, Modifier.fillMaxWidth(), singleLine = true,
                                            label = { Text(tr("بحث بالاسم أو الـ package", "Search by name or package")) }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                        )
                                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ZChip(archSort == 0, { archSort = 0 }, label = { Text(tr("الأحدث", "Newest")) })
                                            ZChip(archSort == 1, { archSort = 1 }, label = { Text(tr("الأكتر مشاكل", "Most issues")) })
                                            ZChip(archSort == 2, { archSort = 2 }, label = { Text(tr("حسب التطبيق", "By app")) })
                                        }
                                        if (pkgs.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            ZChip(archQ.isBlank(), { archQ = "" }, label = { Text(tr("الكل", "All")) })
                                            for (p in pkgs) ZChip(archQ == p, { archQ = if (archQ == p) "" else p }, label = { Text(p) })
                                        }
                                    }
                                }
                                if (entries.isEmpty()) item {
                                    EmptyState(Icons.Outlined.SearchOff, tr("مفيش تحليل بالبحث ده", "No analyses match this search"), tr("غيّر كلمة البحث أو اختار \"الكل\".", "Change the search word or choose \"All\"."), actionLabel = tr("امسح البحث", "Clear search")) { archQ = "" }
                                }
                                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                items(entries, key = { "${it.time}:${it.file}" }) { e ->
                                    val picked = vm.cmpSel.any { it.time == e.time }
                                    val errC = MaterialTheme.colorScheme.error
                                    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { target ->
                                        if (target != SwipeToDismissBoxValue.Settled) {
                                            vm.deleteHistory(e); histRev++
                                            scope.launch {
                                                val r = snack.showSnackbar(tr("اتمسح التحليل", "Analysis deleted"), actionLabel = tr("تراجع", "Undo"), duration = SnackbarDuration.Short)
                                                if (r == SnackbarResult.ActionPerformed) vm.restoreHistory(e) else vm.dropHistoryFile(e)
                                                histRev++
                                            }
                                            true
                                        } else false
                                    })
                                    SwipeToDismissBox(
                                        dismiss,
                                        modifier = Modifier.animateItem(),
                                        backgroundContent = {
                                            Box(
                                                Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(errC.copy(alpha = 0.22f)).padding(horizontal = 24.dp),
                                                contentAlignment = Alignment.Center,
                                            ) { Icon(Icons.Outlined.Delete, tr("امسح", "Clear"), tint = errC) }
                                        },
                                    ) {
                                        GlassCard(Modifier.clickable(enabled = e.file.isNotEmpty(), onClickLabel = tr("افتح التحليل", "Open analysis"), role = Role.Button) { vm.openHistory(e); vm.tab = 0 }, highlight = picked) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Checkbox(picked, { vm.toggleCompare(e) }, Modifier.semantics {
                                                    contentDescription = tr("اختار للمقارنة: ", "Select to compare: ") + e.label.ifBlank { tr("تحليل بدون اسم", "Unnamed analysis") }
                                                })
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(e.label.ifBlank { tr("تحليل بدون اسم", "Unnamed analysis") }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Muted(fmt.format(Date(e.time)))
                                                    Text(
                                                        e.pkg.ifBlank { tr("بدون package", "No package") }, fontFamily = LogMono, fontSize = ZSize.Caption,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Pill(tr("${e.sigs.size} مشكلة", "${e.sigs.size} issues"), color = if (e.sigs.isEmpty()) Color(0xFF22C55E) else MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                                if (vm.cmpSel.size == 2) item {
                                    val (a, b) = vm.cmpSel.sortedBy { it.time }
                                    val (newer, fixedList, common) = History.compare(a, b)
                                    GlassCard {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(tr("مقارنة: ${a.label.ifBlank { "الأقدم" }} ← ${b.label.ifBlank { "الأحدث" }}", "Compare: ${a.label.ifBlank { "Oldest" }} ← ${b.label.ifBlank { "Newest" }}"), fontWeight = FontWeight.Bold)
                                            CompareLine(tr("جديد", "New"), newer.size, newer.joinToString(tr("، ", ", ")), MaterialTheme.colorScheme.error)
                                            CompareLine(tr("اتصلّح", "Fixed"), fixedList.size, fixedList.joinToString(tr("، ", ", ")), Color(0xFF22C55E))
                                            CompareLine(tr("مشترك", "Common"), null, "$common", MaterialTheme.colorScheme.onSurfaceVariant)
                                            TextButton({ vm.clearCompare() }) { Text(tr("امسح الاختيار", "Clear selection")) }
                                        }
                                    }
                                }
                                item {
                                    TextButton({ danger = Danger(tr("مسح الأرشيف؟", "Clear the archive?"), tr("كل التحليلات المحفوظة هتتمسح ومينفعش ترجع.", "All saved analyses will be deleted and can't be restored."), tr("امسح", "Clear")) { vm.history.clear(); histRev++ } }) {
                                        Text(tr("امسح الأرشيف", "Clear archive"), color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }

                        // ================================================= ٥) الإعدادات (الشكل أولاً لأنه الأكتر تغييراً، والمتقدم في الآخر)
                        else -> {
                            item {
                                GlassCard {
                                    Row(Modifier.fillMaxWidth().toggleable(vm.devMode, role = Role.Switch) { vm.changeDevMode(it) }, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Kicker(tr("وضع المطورين", "Developer mode"))
                                            Muted(tr("أدوات متقدمة: مصادر لوج تانية، mapping، التسجيل، Webhook وGitHub.", "Advanced tools: more log sources, mapping, recording, webhook and GitHub."))
                                        }
                                        Switch(vm.devMode, null)
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    KickerIcon(Icons.Outlined.Palette, tr("الشكل", "Appearance"))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ZChip(vm.langMode == Lang.AUTO, { vm.setLang(Lang.AUTO); activity.recreate() }, label = { Text("Language: Auto / تلقائي") })
                                        ZChip(vm.langMode == Lang.ARABIC, { vm.setLang(Lang.ARABIC); activity.recreate() }, label = { Text("العربية") })
                                        ZChip(vm.langMode == Lang.ENGLISH, { vm.setLang(Lang.ENGLISH); activity.recreate() }, label = { Text("English") })
                                    }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ZChip(vm.themeMode == 0, { vm.setTheme(0) }, label = { Text(tr("النظام", "System")) })
                                        ZChip(vm.themeMode == 1, { vm.setTheme(1) }, label = { Text(tr("فاتح", "Light")) })
                                        ZChip(vm.themeMode == 2, { vm.setTheme(2) }, label = { Text(tr("كحلي", "Midnight")) })
                                        ZChip(vm.themeMode == 3, { vm.setTheme(3) }, label = { Text(tr("أسود", "Black")) })
                                        ZChip(vm.themeMode == 4, { vm.setTheme(4) }, label = { Text(tr("بنفسجي ليلي", "Violet")) })
                                        ZChip(vm.themeMode == 5, { vm.setTheme(5) }, label = { Text(tr("أخضر غابة", "Forest")) })
                                        ZChip(vm.themeMode == 6, { vm.setTheme(6) }, label = { Text(tr("موكا", "Mocha")) })
                                        ZChip(vm.themeMode == 7, { vm.setTheme(7) }, label = { Text(tr("فحمي", "Slate")) })
                                    }
                                    if (vm.devMode && Build.VERSION.SDK_INT >= 31) ZChip(vm.dynamicColor, { vm.setDynamic(!vm.dynamicColor) }, label = { Text(tr("ألوان الجهاز (Material You)", "Device colors (Material You)")) })
                                    if (vm.devMode) ZChip(vm.compact, { vm.changeCompact(!vm.compact) }, label = { Text(tr("عرض مضغوط", "Compact view")) })
                                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                                        ACCENTS.forEach { (k, c) ->
                                            val sel = vm.accent == k && !vm.dynamicColor
                                            // مساحة لمس 48dp والدايرة المرئية 34dp
                                            Box(
                                                Modifier.size(48.dp).clip(CircleShape)
                                                    .selectable(selected = sel, role = Role.RadioButton, onClick = { vm.chooseAccent(k) })
                                                    .semantics { contentDescription = tr("لون ", "Color ") + accentLabel(k) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(Modifier.size(34.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                                                    if (sel) Icon(Icons.Filled.Check, null, tint = onAccent(c))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    KickerIcon(Icons.Outlined.AdminPanelSettings, tr("الصلاحيات و root", "Permissions and root"))
                                    Text(
                                        if (vm.logsGranted) tr("✓ READ_LOGS مفعّلة", "✓ READ_LOGS enabled")
                                        else if (vm.rootMode) tr("✓ root مفعّل: مش محتاج READ_LOGS", "✓ Root enabled: READ_LOGS not needed")
                                        else tr("التطبيق شايف مشاكله هو بس. عشان يشوف الباقي: فعّل root، أو وصّل الموبايل بالكمبيوتر وشغّل أمر adb.", "The app only sees its own problems. To see others: enable root, or connect to a computer and run the adb command."),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    TermRow("READ_LOGS" to "readlogs", "Root" to "root")
                                    if (vm.rootMode) ZTonal({ vm.toggleRoot() }, Modifier.fillMaxWidth()) { Text(tr("Root ✓ مفعّل (دوس لإلغائه)", "Root ✓ enabled (tap to disable)")) }
                                    else ZButton({ vm.toggleRoot() }, Modifier.fillMaxWidth()) { Text(tr("فعّل root", "Enable root")) }
                                    if (!vm.logsGranted && vm.rootMode) {
                                        ZOutlined({ vm.grantLogsWithRoot() }, Modifier.fillMaxWidth()) { Text(tr("اديني READ_LOGS بالروت (عشان DropBox كمان)", "Grant me READ_LOGS with root (for DropBox too)")) }
                                    }
                                    if (!vm.logsGranted && !vm.rootMode) {
                                        ReadLogsHelp(
                                            pkg = ctx.packageName, granted = vm.logsGranted, rootMode = vm.rootMode, checkedOnce = vm.permChecked,
                                            onOpenDev = {
                                                try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                                catch (e: Exception) { vm.say(tr("مقدرتش أفتح خيارات المطور.", "Couldn't open Developer options.")) }
                                            },
                                            onCopyCmd = {
                                                clip.setText(AnnotatedString(PermissionGuide.command(ctx.packageName)))
                                                vm.say(tr("اتنسخ أمر adb.", "adb command copied."))
                                            },
                                            onCheck = { vm.checkPermission() },
                                        )
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    KickerIcon(Icons.Outlined.CloudUpload, tr("الإرسال والذكاء الاصطناعي (اختياري)", "Sending and AI (optional)"))
                                    Muted(tr("مفيش حاجة بتتبعت غير لما تعاين النص وتدوس \"ابعت\".", "Nothing is sent until you preview the text and tap \"Send\"."))
                                    ZOutlined({ modelDraft = vm.aiModel; showKey = true }, Modifier.fillMaxWidth()) {
                                        Text(if (vm.aiKey.isBlank()) tr("شرح بالـ AI: ضيف مفتاح", "AI explanation: add a key") else tr("شرح بالـ AI: المفتاح محفوظ", "AI explanation: key saved"))
                                    }
                                    if (vm.devMode) ZOutlined({ hookDraft = vm.webhookUrl; ghRepoDraft = vm.ghRepo; ghTokDraft = ""; showSettings = true }, Modifier.fillMaxWidth()) {
                                        Text(tr("Webhook (Slack/Discord) وGitHub Issues", "Webhook (Slack/Discord) and GitHub Issues"))
                                    }
                                }
                            }
                            item {
                                GlassCard {
                                    Row(Modifier.fillMaxWidth().clickable { showAdv = !showAdv }, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            KickerIcon(Icons.Outlined.Tune, tr("متقدم", "Advanced"))
                                            Muted(tr("قواعد، نقل الإعدادات، مسح البيانات المحمّلة", "Rules, settings transfer, clearing loaded data"))
                                        }
                                        ExpandArrow(showAdv)
                                    }
                                    AnimatedVisibility(showAdv) {
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        ZOutlined({ rulesPicker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
                                            Text(tr("استيراد قواعد JSON (${vm.rulesActive} شغالة)", "Import JSON rules (${vm.rulesActive} active)"))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ZOutlined({
                                                clip.setText(AnnotatedString(vm.exportSettings())); vm.say(tr("اتنسخت الإعدادات (من غير مفاتيح).", "Settings copied (without keys)."))
                                            }, Modifier.weight(1f)) { Text(tr("انسخ الإعدادات", "Copy settings")) }
                                            ZOutlined({ vm.importSettings(clip.getText()?.text ?: "") }, Modifier.weight(1f)) {
                                                Text(tr("استورد من الحافظة", "Import from clipboard"))
                                            }
                                        }
                                        if (results == null && vm.symLibs == 0 && vm.rulesUser == 0) Muted(tr("مفيش نتايج ولا رموز ولا قواعد محمّلة.", "No results, symbols or rules loaded."))
                                        if (results != null) ZOutlined({ clearWithUndo() }, Modifier.fillMaxWidth()) {
                                            Text(tr("امسح النتايج", "Clear results"), color = MaterialTheme.colorScheme.error)
                                        }
                                        if (vm.symLibs > 0) ZOutlined({ vm.clearSymbols() }, Modifier.fillMaxWidth()) {
                                            Text(tr("امسح الرموز (${vm.symLibs})", "Clear symbols (${vm.symLibs})"), color = MaterialTheme.colorScheme.error)
                                        }
                                        if (vm.rulesUser > 0) ZOutlined({ vm.clearUserRules() }, Modifier.fillMaxWidth()) {
                                            Text(tr("امسح قواعدي (${vm.rulesUser})", "Clear my rules (${vm.rulesUser})"), color = MaterialTheme.colorScheme.error)
                                        }
                                    }
 }
                                }
                            }
                            item { Muted("Zest Log 1.6 • ${ctx.packageName}") }
                        }
                    }
                }   // LazyColumn
                }   // PullToRefreshBox
                }   // AnimatedContent
                }   // Box
                }   // Row
                }   // Scaffold
            }   // AuroraBackground

            if (showFilter && !results.isNullOrEmpty()) FilterSheet(vm, results, visible.size) { showFilter = false }

            clearConfirm?.let { p ->
                ZDialog(
                    onDismissRequest = { clearConfirm = null },
                    title = { Text(tr("مسح بيانات التطبيق؟", "Clear app data?")) },
                    text = { Text(tr("كل بيانات $p هتتمسح (تسجيل الدخول والإعدادات والملفات الداخلية) ومينفعش ترجع.", "All data of $p will be deleted (sign-in, settings, internal files) and can't be restored.")) },
                    confirmButton = {
                        TextButton({ vm.appAction(p, "clear"); clearConfirm = null }) { Text(tr("امسح", "Clear"), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton({ clearConfirm = null }) { Text(tr("إلغاء", "Cancel")) } },
                )
            }

            danger?.let { d ->
                ZDialog(
                    onDismissRequest = { danger = null },
                    title = { Text(d.title) },
                    text = { Text(d.text) },
                    confirmButton = { TextButton({ d.run(); danger = null }) { Text(d.label, color = MaterialTheme.colorScheme.error) } },
                    dismissButton = { TextButton({ danger = null }) { Text(tr("إلغاء", "Cancel")) } },
                )
            }

            vm.aiDraft?.let { d ->
                var text by remember(d) { mutableStateOf(d.text) }
                ZDialog(
                    onDismissRequest = { vm.cancelAi() },
                    title = { Text(tr("معاينة قبل الإرسال", "Preview before sending")) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("ده بالظبط اللي هيتبعت ${if (d.mode == "ai") "لـ Anthropic (الموديل: ${vm.aiModel})" else if (d.mode == "github") "كـ GitHub Issue" else "للـ webhook"}. الأسرار والإيميلات والـ IP اتشالت تلقائياً ", "This is exactly what will be sent ${if (d.mode == "ai") "to Anthropic (model: ${vm.aiModel})" else if (d.mode == "github") "as a GitHub Issue" else "to the webhook"}. Secrets, emails and IPs were removed automatically. ") +
                                tr("لكن ده best-effort: راجع النص وعدّله لو فيه حاجة تانية.", "But this is best-effort: review the text and edit it if there is anything else."))
                            LtrBlock {
                                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 300.dp),
                                    textStyle = TextStyle(fontFamily = LogMono, fontSize = ZSize.Caption))
                            }
                        }
                    },
                    confirmButton = { TextButton({ vm.sendAi(text) }) { Text(tr("ابعت", "Send")) } },
                    dismissButton = { TextButton({ vm.cancelAi() }) { Text(tr("إلغاء", "Cancel")) } },
                )
            }

            if (showSettings) ZDialog(
                onDismissRequest = { showSettings = false },
                title = { Text(tr("Webhook وGitHub", "Webhook and GitHub")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("الإرسال الخارجي: بيعدّي على Redact دايماً وبتشوف النص وتوافق قبل أي إرسال. الرابط والـ token محفوظين على الجهاز بدون تشفير إضافي.", "External sending always goes through Redact and you see the text and approve before anything is sent. The URL and token are stored on the device without extra encryption."),
                            fontSize = ZSize.Body)
                        LtrBlock {
                            OutlinedTextField(hookDraft, { hookDraft = it }, singleLine = true, label = { Text("Webhook (Slack/Discord) https://…") })
                            OutlinedTextField(ghRepoDraft, { ghRepoDraft = it }, singleLine = true, label = { Text("GitHub repo: owner/name") })
                            OutlinedTextField(ghTokDraft, { ghTokDraft = it }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text(if (vm.ghToken.isBlank()) "GitHub token (issues:write)" else tr("token محفوظ (اكتب جديد للتغيير)", "Token saved (type a new one to change)")) })
                        }
                    }
                },
                confirmButton = {
                    TextButton({
                        vm.webhookUrl = hookDraft; vm.ghRepo = ghRepoDraft; vm.ghToken = ghTokDraft
                        ghTokDraft = ""; showSettings = false
                    }) { Text(tr("حفظ", "Save")) }
                },
                dismissButton = { TextButton({ showSettings = false }) { Text(tr("إغلاق", "Close")) } },
            )

            if (showKey) ZDialog(
                onDismissRequest = { showKey = false },
                title = { Text(tr("إعدادات AI", "AI settings")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("زرار \"اشرح بالـ AI\" بيبعت الـ trace (بعد معاينتك) لخدمة Anthropic على الإنترنت بمفتاحك. ", "The \"Explain with AI\" button sends the trace (after your preview) to Anthropic's service over the internet using your key. ") +
                            tr("المفتاح محفوظ على الجهاز بدون تشفير إضافي. مفيش حاجة بتتبعت غير لما تدوس \"ابعت\".", "The key is stored on the device without extra encryption. Nothing is sent until you tap \"Send\"."))
                        OutlinedTextField(keyDraft, { keyDraft = it }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text(if (vm.aiKey.isBlank()) tr("المفتاح", "Key") else tr("مفتاح محفوظ (اكتب جديد للتغيير)", "Key saved (type a new one to change)")) })
                        LtrBlock {
                            OutlinedTextField(modelDraft, { modelDraft = it }, singleLine = true,
                                label = { Text(tr("اسم الموديل", "Model name")) })
                        }
                    }
                },
                confirmButton = {
                    TextButton({
                        vm.saveKey(keyDraft)
                        vm.aiModel = modelDraft
                        keyDraft = ""; showKey = false
                    }) { Text(tr("حفظ", "Save")) }
                },
                dismissButton = {
                    TextButton({ vm.clearKey(); keyDraft = ""; showKey = false }) { Text(tr("امسح المفتاح", "Clear key")) }
                },
            )
        }
    }
}

