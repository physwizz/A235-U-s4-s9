package com.projectzest.log

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val LIVE_OWNER = "live-tab"
private const val MAX_ROWS = 2000

/** سطر جاهز للعرض: المستوى (للـ badge) + الـ tag + الرسالة. [raw] هو السطر الأصلي للنسخ. */
internal class LiveRow(val raw: String, val level: Char?, val tag: String, val msg: String)

private fun toRow(l: String): LiveRow {
    val p = LogFilter.parse(l) ?: return LiveRow(l, LogFilter.levelOf(l), "", l)
    return LiveRow(l, p.level, p.tag, p.msg)
}

/** لون نص الشارة فوق لون المستوى: غامق على الألوان الفاتحة وأبيض على الغامقة. */
private fun onBadge(c: Color): Color = if (c.luminance() > 0.35f) Color(0xFF1B1B1B) else Color.White

/** بيظلّل أجزاء السطر المطابقة للبحث (نص عادي أو regex لو سليم). */
private fun highlightMatches(base: AnnotatedString, q: String, regex: Boolean, bg: Color): AnnotatedString {
    val query = q.trim()
    if (query.isEmpty()) return base
    val text = base.text
    val re: Regex? = if (regex) runCatching { Regex(query, RegexOption.IGNORE_CASE) }.getOrNull() else null
    val ranges = ArrayList<IntRange>()
    if (re != null) re.findAll(text).take(50).forEach { if (!it.range.isEmpty()) ranges += it.range }
    else {
        var at = text.indexOf(query, 0, ignoreCase = true)
        while (at >= 0 && ranges.size < 50) { ranges += at until at + query.length; at = text.indexOf(query, at + query.length, ignoreCase = true) }
    }
    if (ranges.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        ranges.forEach { addStyle(SpanStyle(background = bg, fontWeight = FontWeight.ExtraBold), it.first, it.last + 1) }
    }
}

/**
 * شاشة اللوج الحي (زي LogFox): سطر واحد لكل لوج (badge للمستوى + Tag: الرسالة)، بتتابع آخر سطر لوحدها،
 * وبتقف المتابعة أول ما تسحب لفوق. بتقرا من نفس LiveLog (عملية logcat واحدة مشتركة) وبتتحدّث كل 300ms لما يوصل سطر جديد.
 * دوس على سطر يتفتح كامل، وضغطة طويلة تنسخه.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveScreen(needsPermission: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    DisposableEffect(Unit) {
        LiveLog.start(LIVE_OWNER)
        onDispose { LiveLog.stop(LIVE_OWNER) }
    }
    val running by LiveLog.running.collectAsState()

    var paused by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf('V') }
    var menu by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<LiveRow>()) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var follow by remember { mutableStateOf(true) }
    // عدد الأسطر اللي وصلت وإنت فوق (بيظهر على زرار "انزل للآخر")
    var markSize by remember { mutableIntStateOf(0) }
    LaunchedEffect(follow) { if (!follow) markSize = rows.size }
    val unseen = (rows.size - markSize).coerceAtLeast(0)
    val lc = rememberLogColors()
    val hlBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)

    LaunchedEffect(paused, query, useRegex, level) {
        var last = -1L
        while (!paused) {
            val s = LiveLog.seq()
            if (s != last) {
                last = s
                val q = query; val rg = useRegex; val lv = level
                rows = withContext(Dispatchers.Default) {
                    LogFilter.apply(LiveLog.tail(3000), q, rg, lv).takeLast(MAX_ROWS).map(::toRow)
                }
            }
            delay(300)
        }
    }

    val state = rememberLazyListState()
    val atBottom by remember {
        derivedStateOf {
            val li = state.layoutInfo
            val last = li.visibleItemsInfo.lastOrNull()
            last == null || last.index >= li.totalItemsCount - 2
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress to atBottom }.collect { (scrolling, bottom) ->
            if (scrolling && !bottom) follow = false else if (bottom) follow = true
        }
    }
    LaunchedEffect(rows, follow) { if (follow && rows.isNotEmpty()) state.scrollToItem(rows.lastIndex) }

    val fs = LogFont.sp
    val bottomPad = 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (paused) Pill(
                tr("متوقف مؤقتاً · ${ArText.digits(rows.size)} سطر", "Paused · ${ArText.digits(rows.size)} lines"),
                Modifier.padding(start = 8.dp), color = lc.w, icon = Icons.Filled.Pause,
            ) else Text(
                tr("${ArText.digits(rows.size)} سطر", "${ArText.digits(rows.size)} lines"),
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            IconButton({ paused = !paused }) {
                Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, tr(if (paused) "كمّل" else "وقّف مؤقتاً", if (paused) "Resume" else "Pause"))
            }
            IconButton({ searchOpen = !searchOpen; if (!searchOpen) query = "" }) {
                Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, tr("بحث", "Search"))
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, tr("المزيد", "More")) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(tr("تكبير الخط  A+", "Bigger font  A+")) }, { LogFont.change(ctx, +1) })
                    DropdownMenuItem({ Text(tr("تصغير الخط  A−", "Smaller font  A−")) }, { LogFont.change(ctx, -1) })
                    DropdownMenuItem({ Text(tr("انسخ الظاهر", "Copy visible")) }, {
                        menu = false
                        clip.setText(AnnotatedString(rows.joinToString("\n") { it.raw }))
                        Toast.makeText(ctx, tr("اتنسخ", "Copied"), Toast.LENGTH_SHORT).show()
                    })
                    DropdownMenuItem({ Text(tr("امسح الشاشة", "Clear screen"), color = MaterialTheme.colorScheme.error) }, {
                        menu = false
                        LiveLog.clear()
                        rows = emptyList()
                    })
                }
            }
        }
        // فلتر المستوى ظاهر دايماً (حد أدنى) + مفتاح regex
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            LogFilter.LEVELS.forEach { c ->
                ZChip(level == c, { level = c }, label = { Text(if (c == 'V') tr("الكل", "All") else "$c+") })
            }
            if (searchOpen) ZChip(useRegex, { useRegex = !useRegex }, label = { Text("regex") })
        }
        if (searchOpen) OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            label = { Text(tr("بحث في اللوج", "Search the log")) }, singleLine = true,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (rows.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyState(
                    Icons.Outlined.Subject,
                    when {
                        needsPermission && !running -> tr("محتاج صلاحية READ_LOGS أو وضع الروت عشان اللوج الحي يشتغل. هتلاقي الخطوات في الإعدادات.", "Live log needs the READ_LOGS permission or root mode. Steps are in Settings.")
                        else -> tr("مستني أسطر جديدة…", "Waiting for new lines…")
                    },
                )
            } else LtrBlock {
                LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad)) {
                    itemsIndexed(rows) { _, r ->
                        LiveLine(r, fs, lc, query, useRegex, hlBg, open = expanded == r.raw, onClick = { expanded = if (expanded == r.raw) null else r.raw }, onLong = {
                            clip.setText(AnnotatedString(r.raw))
                            Toast.makeText(ctx, tr("اتنسخ السطر", "Line copied"), Toast.LENGTH_SHORT).show()
                        })
                    }
                }
            }
            if (!follow && rows.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { follow = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottomPad),
                icon = { Icon(Icons.Filled.KeyboardArrowDown, tr("انزل للآخر", "Jump to latest")) },
                text = { Text(if (unseen > 0) tr("${ArText.digits(unseen)} جديد", "$unseen new") else tr("للآخر", "Latest")) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiveLine(r: LiveRow, fs: Int, lc: LogColors, query: String, useRegex: Boolean, hlBg: Color, open: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size((fs + 9).dp).clip(RoundedCornerShape(6.dp)).background(lc.badge(r.level)),
            contentAlignment = Alignment.Center,
        ) { Text((r.level ?: '·').toString(), fontSize = fs.sp, fontWeight = FontWeight.Bold, color = onBadge(lc.badge(r.level)), fontFamily = LogMono) }
        Spacer(Modifier.width(6.dp))
        val text = buildAnnotatedString {
            if (r.tag.isNotEmpty()) { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(r.tag) }; append(": ") }
            append(r.msg)
        }
        Text(
            highlightMatches(text, query, useRegex, hlBg), Modifier.weight(1f), fontFamily = LogMono, fontSize = fs.sp, lineHeight = (fs * 1.3f).sp,
            maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
