package com.projectzest.log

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
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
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

// نُقلت من MainActivity.kt: كروت المشاكل وعرض الـ trace (بدون تغيير في السلوك).
@Composable
internal fun CompareLine(label: String, count: Int?, items: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(if (count != null) "$label ($count)" else label, color = color)
        Text(items.ifBlank { "—" }, Modifier.weight(1f), fontSize = ZSize.Body)
    }
}

@Composable
internal fun StartCard(
    pkg: String, permDone: Boolean, analyzed: Boolean,
    onEnableRoot: () -> Unit, onDev: () -> Unit, onCopyCmd: () -> Unit, onSkip: () -> Unit,
    onSample: () -> Unit,
    rootMode: Boolean = false, granted: Boolean = permDone, checkedOnce: Boolean = false, onCheck: () -> Unit = {},
) {
    val done = (if (permDone) 1 else 0) + (if (analyzed) 1 else 0)
    GlassCard(highlight = true) {
        Kicker(if (done == 2) tr("كله جاهز", "All set") else tr("خطوتين وتبدأ (${ArText.digits(done)} من ٢)", "Two steps to start (${ArText.digits(done)} of 2)"))
        StepRow(tr("١", "1"), tr("اديني صلاحية قراءة لوج باقي التطبيقات", "Grant permission to read other apps' logs"), Icons.Outlined.AdminPanelSettings, done = permDone) {
            Muted(tr("جهازك روت؟ فعّله بضغطة ومش محتاج الكمبيوتر. غير كده شغّل أمر adb مرة واحدة.", "Is your device rooted? Enable it with one tap, no computer needed. Otherwise run an adb command once."))
            ZButton(onEnableRoot, Modifier.fillMaxWidth()) { Text(tr("فعّل root", "Enable root")) }
            ReadLogsHelp(pkg, granted, rootMode, checkedOnce, onOpenDev = onDev, onCopyCmd = onCopyCmd, onCheck = onCheck)
        }
        StepRow(tr("٢", "2"), tr("دوس \"اقرأ logcat\" فوق", "Tap \"Read logcat\" above"), Icons.Filled.BugReport, done = analyzed) {
            Muted(tr("ولو معاك ملف لوج جاهز اختار \"افتح ملف\" ومش محتاج الخطوة ١.", "If you already have a log file, choose \"Open file\" and you don't need step 1."))
            ZOutlined(onSample, Modifier.fillMaxWidth()) { Text(tr("جرّب لوج تجريبي (من غير صلاحيات)", "Try a sample log (no permissions needed)")) }
        }
        TextButton(onSkip) { Text(if (done == 2) tr("تمام، ابدأ", "Done, start") else tr("تخطّي", "Skip")) }
    }
}

internal fun accentLabel(k: String) = when (k) {
    "blue" -> tr("أزرق", "Blue"); "purple" -> tr("بنفسجي", "Purple"); "green" -> tr("أخضر", "Green"); "gray" -> tr("رمادي", "Gray")
    "red" -> tr("أحمر", "Red"); "orange" -> tr("برتقالي", "Orange"); "teal" -> tr("تركواز", "Teal"); else -> k
}

/** سطر مختصر لمشكلة في قايمة التابلت. */
@Composable
internal fun FindingRow(f: Finding, selected: Boolean, isNew: Boolean, onClick: () -> Unit) {
    val tone = bucketColor(Arrange.bucket(f))
    GlassCard(Modifier.clickable(onClick = onClick).semantics { this.selected = selected }, highlight = selected, accent = tone) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(f.kind, color = tone, icon = bucketIcon(Arrange.bucket(f)))
            if (f.count > 1) Text("×${f.count}", fontWeight = FontWeight.Bold)
            if (isNew) Pill(tr("جديد", "New"), color = MaterialTheme.colorScheme.tertiary)
        }
        LtrBlock {
            Text(f.title, fontFamily = LogMono, fontWeight = FontWeight.SemiBold, fontSize = ZSize.Body,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (f.pkg.isNotBlank()) Text(f.pkg, fontFamily = LogMono, fontSize = ZSize.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** تابلت عريض: قايمة المشاكل في جنب وتفاصيل المختارة في الجنب التاني. */
@Composable
internal fun FindingsTwoPane(
    visible: List<Finding>, pkgGroups: List<PkgGroup>, grouped: Boolean,
    isCollapsed: (String) -> Boolean, onTogglePkg: (String) -> Unit, isNew: (Finding) -> Boolean,
    header: @Composable () -> Unit, detail: @Composable (Finding) -> Unit, modifier: Modifier = Modifier,
) {
    var selSig by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = visible.firstOrNull { it.sig == selSig } ?: visible.first()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LazyColumn(
            Modifier.weight(0.42f).fillMaxHeight(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { header() }
            if (grouped) {
                for (g in pkgGroups) {
                    val c = isCollapsed(g.pkg)
                    item(key = "pkg:" + g.pkg) { PackageHeader(g.pkg, g.items, c) { onTogglePkg(g.pkg) } }
                    if (!c) items(g.items, key = { it.sig }) { f ->
                        Box(Modifier.animateItem()) { FindingRow(f, f.sig == selected.sig, isNew(f)) { selSig = f.sig } }
                    }
                }
            } else {
                items(visible, key = { it.sig }) { f ->
                    Box(Modifier.animateItem()) { FindingRow(f, f.sig == selected.sig, isNew(f)) { selSig = f.sig } }
                }
            }
        }
        Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 16.dp, top = 16.dp, bottom = 88.dp)) {
            key(selected.sig) { detail(selected) }
        }
    }
}

/** كل سطر من الـ trace (الأصلي، المظلّل). السطور بتتعرض كل واحد لوحده عشان الضغطة الطويلة تنسخ السطر. */
internal fun highlightLines(f: Finding, bg: Color, fg: Color, q: String = "", qBg: Color = Color.Transparent): List<Pair<String, AnnotatedString>> =
    f.trace.lines().map { line ->
        line to buildAnnotatedString {
            if (Arrange.isOwnLine(line, f.pkg)) {
                withStyle(SpanStyle(background = bg, color = fg, fontWeight = FontWeight.Bold)) { append(line) }
            } else append(line)
            if (q.isNotBlank()) {
                var at = line.indexOf(q, 0, ignoreCase = true)
                while (at >= 0) {
                    addStyle(SpanStyle(background = qBg, fontWeight = FontWeight.ExtraBold), at, at + q.length)
                    at = line.indexOf(q, at + q.length, ignoreCase = true)
                }
            }
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TraceView(f: Finding, hideSys: Boolean, q: String, bg: Color, fg: Color, qBg: Color) {
    val clipM = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var copied by remember(f.sig) { mutableStateOf<String?>(null) }
    LaunchedEffect(copied) { if (copied != null) { delay(1800); copied = null } }
    val lines = remember(f.trace, f.pkg, hideSys, q, bg, fg, qBg) {
        highlightLines(if (hideSys) f.copy(trace = Arrange.hideSystem(f.trace)) else f, bg, fg, q, qBg)
    }
    LtrBlock {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            for ((raw, styled) in lines) {
                Text(
                    styled,
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClickLabel = tr("انسخ السطر", "Copy line"),
                        onLongClick = {
                            clipM.setText(AnnotatedString(raw.trim()))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            copied = raw.trim()
                        },
                    ).padding(vertical = 3.dp),
                    fontFamily = LogMono, fontSize = LogFont.sp.sp, softWrap = false,
                )
            }
        }
    }
    if (copied != null) Text(tr("اتنسخ ✓ ", "Copied ✓ ") + copied.orEmpty().take(60), fontSize = ZSize.Body, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    else Muted(tr("اضغط مطوّلاً على أي سطر لنسخه.", "Long-press any line to copy it."))
}

@Composable
internal fun FindingCard(
    f: Finding, isNew: Boolean, aiText: String?,
    onCopy: () -> Unit, onShare: () -> Unit, onIssue: () -> Unit, onAi: () -> Unit,
    onWeb: () -> Unit, onHook: () -> Unit, onGithub: () -> Unit,
    appPkg: String? = null, root: Boolean = false, onAppAction: (String) -> Unit = {},
    onBefore: () -> Unit = {}, startExpanded: Boolean = false,
    pinned: Boolean = false, onPin: () -> Unit = {},
) {
    var expanded by rememberSaveable(f.sig) { mutableStateOf(startExpanded) }
    var open by rememberSaveable(f.sig) { mutableStateOf(false) }
    var ctxOpen by rememberSaveable(f.sig) { mutableStateOf(false) }
    var hideSys by rememberSaveable(f.sig) { mutableStateOf(true) }
    var traceQ by rememberSaveable(f.sig) { mutableStateOf("") }
    val clipM = LocalClipboardManager.current
    val qBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val hlBg = MaterialTheme.colorScheme.tertiaryContainer
    val hlFg = MaterialTheme.colorScheme.onTertiaryContainer
    val tone = bucketColor(Arrange.bucket(f))
    GlassCard(Modifier.clickable(
        onClickLabel = if (expanded) tr("اطوي المشكلة", "Collapse issue") else tr("افتح المشكلة", "Expand issue"),
        role = Role.Button,
    ) { expanded = !expanded }, accent = tone) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(f.kind, color = tone, icon = bucketIcon(Arrange.bucket(f)))
                if (f.count > 1) Text("×${f.count}", fontWeight = FontWeight.Bold)
                if (isNew) Pill(tr("جديد", "New"), color = MaterialTheme.colorScheme.tertiary)
                if (pinned) Icon(Icons.Filled.PushPin, tr("مثبّتة", "Pinned"), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                ExpandArrow(expanded)
            }
            AppHeadline(f)
            if (expanded) LtrBlock {
                Text(f.title, fontFamily = LogMono, fontWeight = FontWeight.SemiBold,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                if (expanded && f.message.isNotBlank()) Text(f.message, fontFamily = LogMono, fontSize = ZSize.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(tr("السبب المحتمل: ${f.why}", "Likely cause: ${f.why}"), maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            if (expanded) {
            // الحل أهم سطر في الكارت: بلوك ملوّن بأيقونة بدل نص عادي
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Lightbulb, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("جرّب كده", "Try this"), fontWeight = FontWeight.Bold, fontSize = ZSize.Body, color = MaterialTheme.colorScheme.primary)
                        Text(f.fix)
                    }
                }
            }
            if (f.frame != null) {
                Text(tr("أول سطر من كودك:", "First line of your code:"), fontWeight = FontWeight.Bold)
                LtrBlock {
                    Surface(color = hlBg, shape = MaterialTheme.shapes.small) {
                        Text(f.frame, Modifier.padding(8.dp), fontFamily = LogMono, fontSize = ZSize.Caption, color = hlFg)
                    }
                }
            }
            // أقسام الكارت كشرايح في صف واحد (بدل 3 أزرار نصية ورا بعض): الـ trace / السياق / اللي حصل قبله
            if (f.trace.isNotBlank() || f.context.isNotEmpty() || f.time.isNotBlank()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (f.trace.isNotBlank()) ZChip(open, { open = !open; if (open) ctxOpen = false },
                        label = { Text(tr("التفاصيل التقنية (${ArText.digits(f.trace.lines().size)})", "Trace (${ArText.digits(f.trace.lines().size)})")) })
                    if (f.context.isNotEmpty()) ZChip(ctxOpen, { ctxOpen = !ctxOpen; if (ctxOpen) open = false },
                        label = { Text(tr("السياق (${ArText.digits(f.context.size)})", "Context (${ArText.digits(f.context.size)})")) })
                    if (f.time.isNotBlank()) ZChip(false, onBefore, label = { Text(tr("اللي حصل قبله", "What happened before")) })
                }
            }
            if (f.trace.isNotBlank()) {
                if (open) {
                    Text(tr("الأسطر المظلّلة من كودك", "Highlighted lines from your code"), fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val hidden = remember(f.trace) { f.trace.lines().size - Arrange.hideSystem(f.trace).lines().size }
                    if (hidden > 0) ZChip(
                        hideSys, { hideSys = !hideSys },
                        label = { Text(if (hideSys) tr("اتخفّى ${ArText.digits(hidden)} سطر نظام • اعرضهم", "${ArText.digits(hidden)} system lines hidden • show them") else tr("اخفي أسطر النظام", "Hide system lines")) },
                    )
                    val matches = remember(f.trace, hideSys, traceQ) {
                        if (traceQ.isBlank()) 0
                        else Regex(Regex.escape(traceQ), RegexOption.IGNORE_CASE).findAll(if (hideSys) Arrange.hideSystem(f.trace) else f.trace).count()
                    }
                    OutlinedTextField(
                        traceQ, { traceQ = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(tr("بحث في الـ trace", "Search in trace") + if (traceQ.isNotBlank()) " (${ArText.digits(matches)})" else "") },
                        trailingIcon = if (traceQ.isNotBlank()) ({
                            IconButton({ traceQ = "" }) { Icon(Icons.Outlined.Close, tr("امسح البحث", "Clear search")) }
                        }) else null,
                    )
                    LogFontButtons()
                    TraceView(f, hideSys, traceQ, hlBg, hlFg, qBg)
                    TextButton({ clipM.setText(AnnotatedString(f.trace)) }) { Text(tr("انسخ الـ trace كله", "Copy the whole trace")) }
                }
            }
            if (f.context.isNotEmpty()) {
                if (ctxOpen) {
                    val logColors = rememberLogColors()
                    val ctxStyled = remember(f.context, logColors) { colorizeLog(f.context, logColors) }
                    LogFontButtons()
                    LtrBlock {
                        Text(ctxStyled, Modifier.horizontalScroll(rememberScrollState()),
                            fontFamily = LogMono, fontSize = LogFont.sp.sp, softWrap = false,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (aiText != null) Text(aiText)
            if (appPkg != null) Text(tr("التطبيق: $appPkg", "App: $appPkg"), fontSize = ZSize.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var menu by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ZButton(onAi, Modifier.weight(1f)) { Text(tr("اشرح بالـ AI", "Explain with AI")) }
                GlassIconButton(Icons.Outlined.ContentCopy, tr("انسخ", "Copy"), onClick = onCopy)
                GlassIconButton(Icons.Outlined.Share, tr("شارك", "Share"), onClick = onShare)
                Box {
                    GlassIconButton(Icons.Outlined.MoreVert, tr("المزيد", "More")) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(if (pinned) tr("شيل التثبيت", "Unpin") else tr("ثبّت في الأول", "Pin to top")) }, onClick = { menu = false; onPin() })
                        DropdownMenuItem(text = { Text("Issue (Markdown)") }, onClick = { menu = false; onIssue() })
                        val mdCtx = LocalContext.current
                        DropdownMenuItem(text = { Text(tr("شارك كملف .md", "Share as .md file")) }, onClick = { menu = false; Sharing.markdownFile(mdCtx, f.kind + "-" + f.title, Redact.apply(f.markdown())) })
                        DropdownMenuItem(text = { Text(tr("بحث في Stack Overflow", "Search Stack Overflow")) }, onClick = { menu = false; onWeb() })
                        DocLinks.url(f)?.let { docUrl ->
                            DropdownMenuItem(text = { Text(tr("مرجع Android الرسمي", "Official Android docs")) }, onClick = {
                                menu = false
                                runCatching { mdCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(docUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            })
                        }
                        DropdownMenuItem(text = { Text(tr("ابعت لـ Webhook", "Send to Webhook")) }, onClick = { menu = false; onHook() })
                        DropdownMenuItem(text = { Text(tr("افتح GitHub Issue", "Open GitHub Issue")) }, onClick = { menu = false; onGithub() })
                        if (appPkg != null) {
                            DropdownMenuItem(text = { Text(tr("إعدادات التطبيق", "App settings")) }, onClick = { menu = false; onAppAction("settings") })
                            if (root) {
                                DropdownMenuItem(text = { Text(tr("إيقاف إجباري", "Force stop")) }, onClick = { menu = false; onAppAction("stop") })
                                DropdownMenuItem(text = { Text(tr("مسح الكاش", "Clear cache")) }, onClick = { menu = false; onAppAction("cache") })
                                DropdownMenuItem(
                                    text = { Text(tr("مسح بيانات التطبيق…", "Clear app data…"), color = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; onAppAction("clear") },
                                )
                            }
                        }
                    }
                }
            }
            }   // expanded
        }
    }
}
