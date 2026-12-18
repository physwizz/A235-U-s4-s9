package com.projectzest.launcher

import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch

/** سحب لتحت وإحنا فوق القايمة = يقفل الدروار. */
private class PullDownToClose(private val state: LazyGridState, private val onClose: () -> Unit) : NestedScrollConnection {
    private var pulled = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (available.y > 0f && !state.canScrollBackward) pulled += available.y
            else if (available.y < 0f) pulled = 0f
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val close = pulled > 220f
        pulled = 0f
        if (close) onClose()
        return Velocity.Zero
    }
}

/** كل التطبيقات: بحث فوري (أول حرف يكفي) + شبكة أيقونات. Enter يفتح أول نتيجة. */
@Composable
fun DrawerScreen(vm: LauncherViewModel) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    // الشاشات العريضة (تابلت/أفقي) بتاخد أعمدة أكتر
    val cols = if (LocalConfiguration.current.screenWidthDp >= 600) vm.columns + 3 else vm.columns
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val visible = remember(vm.allApps, vm.hidden, vm.focus, vm.focusActive) { vm.allApps.filter { it.key !in vm.hidden && !vm.blocked(it.key) } }
    val unlock = rememberUnlockHidden(vm)
    // المخفية بتظهر بس لو القفل مفعّل، وفيه بحث، والمستخدم أكّد قفل الشاشة
    val hiddenMatches = remember(vm.allApps, vm.hidden, vm.focus, vm.focusActive, vm.query, vm.lockHidden, vm.hiddenUnlocked) {
        if (!vm.lockHidden || !vm.hiddenUnlocked || vm.query.isBlank()) emptyList()
        else filterApps(vm.allApps.filter { it.key in vm.hidden && !vm.blocked(it.key) }, vm.query, vm.uses)
    }
    val results = remember(visible, vm.query, vm.uses, vm.sortByUse, hiddenMatches) {
        val found = filterApps(visible, vm.query, vm.uses)
        hiddenMatches + if (vm.sortByUse && vm.query.isBlank()) found.sortedByDescending { vm.uses[it.key] ?: 0 } else found
    }
    var contacts by remember { mutableStateOf<List<ContactHit>>(emptyList()) }
    LaunchedEffect(vm.query, vm.showContacts) {
        contacts = if (vm.showContacts && vm.query.trim().length >= 2) {
            delay(150)
            withContext(Dispatchers.IO) { searchContacts(ctx, vm.query) }
        } else emptyList()
    }
    // اقتراحات الويب (اختيارية): بس لما مفيش تطبيق مطابق ولا مخفي، ومش لإجابات الحساب/التحويل. التأخير بيمنع إرسال كل حرف.
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(vm.query, vm.webSuggest, results.isEmpty(), hiddenMatches.isEmpty()) {
        suggestions = emptyList()
        if (vm.webSuggest && WebSuggest.available(ctx) && results.isEmpty() && hiddenMatches.isEmpty() && WebSuggest.eligible(vm.query) &&
            calc(vm.query) == null && convertUnits(vm.query) == null
        ) {
            delay(450)
            suggestions = WebSuggest.fetch(vm.query)
        }
    }
    val close = { fm.clearFocus(); vm.closeDrawer() }
    // One UI كلاسيك: صفحات تتقلّب، البحث تحت، قايمة ⋮ فوق
    val oneUi = designById(vm.design)?.layout == LAYOUT_ONEUI
    var searchFocused by remember { mutableStateOf(false) }
    val nested = remember(gridState) { PullDownToClose(gridState) { close() } }

    // مهلة صغيرة عشان تكمّل كتابة قبل ما يفتح
    LaunchedEffect(vm.query, results) {
        val q = vm.query.trim()
        if (vm.autoLaunch && q.length >= 2 && results.size == 1 && calc(q) == null && findSettings(q).isEmpty()) {
            delay(500)
            val app = results.single()
            vm.recordLaunch(app.key); vm.closeAll(); launchApp(ctx, app.key)
        }
    }

    // كل ما الكتابة تتغير نرجع لأول النتايج
    LaunchedEffect(vm.query) { if (vm.query.isNotBlank()) gridState.scrollToItem(0) }

    LaunchedEffect(Unit) {
        if (vm.focusSearch) {
            delay(200)
            try { focus.requestFocus() } catch (e: Exception) { }
        }
    }

    Column(
        Modifier.fillMaxSize().then(if (oneUi && look.wallpaper) Modifier.background(Color.Black.copy(alpha = 0.40f)) else Modifier.drawerScrim(look))
            .windowInsetsPadding(WindowInsets.systemBars).imePadding().padding(horizontal = 16.dp),
    ) {
        val searchRow: @Composable () -> Unit = {
        Row(
            if (oneUi) Modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFF2C2C2E).copy(alpha = 0.92f)).padding(horizontal = 20.dp, vertical = 14.dp)
            else Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), 0.14f, 0.20f).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Search, null, tint = look.p.onVariant, modifier = Modifier.size(20.dp))
            BasicTextField(
                value = vm.query, onValueChange = { vm.query = it }, singleLine = true,
                textStyle = TextStyle(color = look.p.onBg, fontSize = 16.sp),
                cursorBrush = SolidColor(look.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    val app = results.firstOrNull()
                    if (app != null) { launchApp(ctx, app.key); vm.recordLaunch(app.key); vm.closeAll() }
                    else {
                        // مفيش تطبيق: لو فيه ناتج حساب أو تحويل ننسخه، وإلا نفتح أول إعداد مطابق
                        if (hiddenMatches.isEmpty()) vm.recordSearch(vm.query)
                        val answer = calc(vm.query) ?: convertUnits(vm.query)
                        if (answer != null) copyText(ctx, answer.toString())
                        else findSettings(vm.query).firstOrNull()?.let { openSetting(ctx, it.action); vm.closeAll() }
                    }
                }),
                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { searchFocused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (vm.query.isEmpty()) Text(if (oneUi) tr("بحث", "Search") else tr("ابحث عن تطبيق...", "Search apps..."), color = look.p.onVariant, fontSize = 16.sp)
                        inner()
                    }
                },
            )
            if (vm.query.isNotEmpty()) {
                Icon(
                    Icons.Outlined.Close, tr("مسح", "Clear"), tint = look.p.onVariant,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { vm.query = "" }.padding(8.dp),
                )
            }
        
            if (oneUi && vm.query.isEmpty()) {
                Icon(
                    Icons.Outlined.Mic, tr("بحث صوتي", "Voice search"), tint = look.p.onVariant,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { startVoiceSearch(ctx) }.padding(6.dp),
                )
            }
        }
        }
        if (oneUi) {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(
                    Icons.Outlined.MoreVert, tr("المزيد", "More"), tint = look.p.onBg,
                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable { menu = true }.padding(10.dp),
                )
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (vm.sortByUse) tr("ترتيب أبجدي", "Sort A–Z") else tr("ترتيب بالاستخدام", "Sort by use")) },
                        onClick = { menu = false; vm.chooseSortByUse(!vm.sortByUse) },
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(tr("الإعدادات", "Settings")) },
                        onClick = { menu = false; vm.settingsOpen = true },
                    )
                }
            }
        } else {
        Box(Modifier.fillMaxWidth().height(40.dp).clickable(onClickLabel = tr("إغلاق", "Close")) { close() }, contentAlignment = Alignment.Center) {
            Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(look.p.onVariant.copy(alpha = 0.45f)))
        }
            searchRow()
        }
        Spacer(Modifier.height(10.dp))
        val recentApps = remember(vm.recents, visible, cols) { vm.recents.mapNotNull { k -> visible.firstOrNull { it.key == k } }.take(cols) }
        val showRecents = vm.showRecents && vm.query.isBlank() && recentApps.isNotEmpty()
        val letters = remember(results) { letterIndexes(results) }
        val showHistory = vm.saveHistory && vm.query.isBlank() && vm.searchHistory.isNotEmpty()
        val gridOffset = (if (showRecents || vm.query.isNotBlank()) 1 else 0) + (if (showHistory) 1 else 0)
        val scope = rememberCoroutineScope()
        var barH by remember { mutableIntStateOf(1) }
        var bubble by remember { mutableStateOf<String?>(null) }
        var dragging by remember { mutableStateOf(false) }
        LaunchedEffect(bubble, dragging) {
            if (bubble != null && !dragging) { delay(500); bubble = null }
        }
        fun jump(y: Float) {
            if (letters.isEmpty()) return
            val i = ((y / barH) * letters.size).toInt().coerceIn(0, letters.lastIndex)
            if (letters[i].first != bubble) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            bubble = letters[i].first
            scope.launch { gridState.scrollToItem(gridOffset + letters[i].second) }
        }
        Box(Modifier.weight(1f)) {
            if (oneUi && vm.query.isBlank()) OneUiPages(vm, results, cols, close, Modifier.fillMaxSize()) else LazyVerticalGrid(
                columns = GridCells.Fixed(cols), state = gridState,
                modifier = Modifier.fillMaxSize().nestedScroll(nested),
                contentPadding = PaddingValues(bottom = 24.dp, end = if (vm.query.isBlank()) 20.dp else 0.dp),
            ) {
                if (showHistory) {
                    item(key = "__history", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tr("عمليات البحث الأخيرة", "Recent searches"), color = look.p.onVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    tr("مسح", "Clear"), color = look.accent, fontSize = 13.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.clearHistory() }.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                vm.searchHistory.forEach { h -> SearchChip(h) { vm.query = h } }
                            }
                        }
                    }
                }
                if (vm.query.isNotBlank()) {
                    // فوق التطبيقات: الإجابات المباشرة بس (حساب، تحويل، مؤقت، اتصال، رابط)
                    item(key = "__top", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            val typed = vm.query.trim()
                            calc(vm.query)?.let { r -> ResultRow("= $r  " + tr("(اضغط للنسخ)", "(tap to copy)")) { copyText(ctx, r) } }
                            convertUnits(vm.query)?.let { r -> ResultRow("= $r  " + tr("(اضغط للنسخ)", "(tap to copy)")) { copyText(ctx, r) } }
                            when (val qa = parseQuick(vm.query)) {
                                is Quick.Timer -> ResultRow(icon = Icons.Outlined.Timer, text = tr("مؤقت ", "Timer ") + timerLabel(qa.seconds, tr("س", "h"), tr("د", "m"), tr("ث", "s"))) { startTimer(ctx, qa.seconds); vm.closeAll() }
                                Quick.Torch -> ResultRow(tr("الكشاف", "Flashlight"), Icons.Outlined.FlashlightOn) { Torch.toggle(ctx); vm.closeAll() }
                                null -> Unit
                            }
                            if (isPhoneNumber(typed)) ResultRow(tr("اتصل بـ $typed", "Dial $typed")) { openUrl(ctx, "tel:", typed); vm.closeAll() }
                            if (isWebAddress(typed)) ResultRow(tr("افتح $typed", "Open $typed")) { openAddress(ctx, typed); vm.closeAll() }
                            if (results.isEmpty()) Text(tr("مفيش تطبيق بالاسم ده", "No app matches"), color = look.p.onVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }
                } else if (showRecents) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            Text(tr("الأخيرة", "Recent"), color = look.p.onVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
                            Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), 0.07f, 0f).padding(vertical = 4.dp)) {
                                recentApps.forEach { AppCell(it, vm, Modifier.weight(1f), onLaunched = { vm.closeAll() }) }
                                repeat(cols - recentApps.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                items(results, key = { it.key }) { app ->
                    // إطار على أول نتيجة: دي اللي زرار البحث في الكيبورد هيفتحها
                    val first = vm.query.isNotBlank() && app.key == results.firstOrNull()?.key
                    val mark = if (first) Modifier.glass(RoundedCornerShape(16.dp), 0.12f, 0.30f) else Modifier
                    AppCell(app, vm, Modifier.padding(vertical = 2.dp).then(mark), onLaunched = { vm.closeAll() })
                }
                // تحت التطبيقات: جهات الاتصال والإعدادات والمخفية، وبعدين البحث الخارجي
                if (vm.query.isNotBlank()) {
                    item(key = "__bottom", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(top = 8.dp)) {
                            val typed = vm.query.trim()
                            contacts.forEach { h -> ResultRow(h.name, Icons.Outlined.Person) { openContact(ctx, h.uri); vm.closeAll() } }
                            findSettings(vm.query).forEach { s ->
                                ResultRow(tr("إعدادات: ${s.ar}", "Settings: ${s.en}")) { openSetting(ctx, s.action); vm.closeAll() }
                            }
                            if (vm.lockHidden && !vm.hiddenUnlocked) ResultRow(tr("المخفية", "Hidden apps"), Icons.Outlined.Lock) { unlock() }
                            suggestions.forEach { sg -> ResultRow(sg, Icons.Outlined.Search) { vm.recordSearch(sg); webSearch(ctx, sg); vm.closeAll() } }
                            Text(tr("ابحث عن \"$typed\" في", "Search \"$typed\" on"), color = look.p.onVariant, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SearchChip(tr("الويب", "Web")) { if (hiddenMatches.isEmpty()) vm.recordSearch(typed); webSearch(ctx, typed); vm.closeAll() }
                                SearchChip("YouTube") { if (hiddenMatches.isEmpty()) vm.recordSearch(typed); openUrl(ctx, "https://www.youtube.com/results?search_query=", typed); vm.closeAll() }
                                SearchChip(tr("الخرائط", "Maps")) { if (hiddenMatches.isEmpty()) vm.recordSearch(typed); openUrl(ctx, "geo:0,0?q=", typed); vm.closeAll() }
                                SearchChip("Google Play") { if (hiddenMatches.isEmpty()) vm.recordSearch(typed); playSearch(ctx, typed); vm.closeAll() }
                            }
                        }
                    }
                }
            }
            // شريط الحروف: ضغطة أو سحب للقفز
            if (!oneUi && vm.query.isBlank() && !vm.sortByUse && letters.size > 3) {
                Column(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.8f).width(32.dp)
                        .onSizeChanged { barH = it.height.coerceAtLeast(1) }
                        .pointerInput(letters) { detectTapGestures { o -> jump(o.y) } }
                        .pointerInput(letters) {
                            detectVerticalDragGestures(
                                onDragStart = { dragging = true },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            ) { ch, _ -> jump(ch.position.y) }
                        },
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    letters.forEach { (l, _) -> Text(l, color = look.accent, fontSize = 11.sp) }
                }
            }
            val shownLetter = bubble
            if (shownLetter != null && vm.query.isBlank()) {
                Box(
                    Modifier.align(Alignment.Center).size(80.dp).clip(CircleShape).background(look.accent),
                    contentAlignment = Alignment.Center,
                ) { Text(shownLetter, color = Color.White, fontSize = 36.sp) }
            }
        }
        if (oneUi) {
            // آخر عمليات البحث: بتظهر فوق البحث لما الخانة فاضية ومفتوحة
            if (showHistory && searchFocused) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    vm.searchHistory.forEach { h -> SearchChip(h) { vm.query = h } }
                    Text(
                        tr("مسح", "Clear"), color = look.accent, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.clearHistory() }.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            searchRow()
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SearchChip(label: String, onClick: () -> Unit) {
    val look = LocalLook.current
    Text(
        label, color = look.p.onBg, fontSize = 14.sp, maxLines = 1,
        modifier = Modifier.glass(RoundedCornerShape(20.dp), 0.10f).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun ResultRow(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).glass(RoundedCornerShape(16.dp), 0.07f, 0f)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = look.accent, modifier = Modifier.size(20.dp))
        Text(text, color = look.p.onBg, fontSize = 14.sp)
    }
}
