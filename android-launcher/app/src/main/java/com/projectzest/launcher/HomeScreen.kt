package com.projectzest.launcher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Alarm
import android.app.AlarmManager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * الشاشة الرئيسية (تصميم A · Aurora Pro): ساعة كبيرة، بحث، كارت Zest الزجاجي، المفضلة، ودوك عايم.
 * سحب لفوق = كل التطبيقات، سحب لتحت = الإشعارات، ضغطة طويلة على فراغ = الإعدادات.
 */
@Composable
fun HomeScreen(vm: LauncherViewModel) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    // تابلت/أفقي (عرض ٦٠٠dp+): عمودين زيادة
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    SideEffect { if (vm.wide != wide) vm.wide = wide }
    val cols = vm.columns + if (wide) 2 else 0
    val dockApps = vm.dock.mapNotNull { vm.byKey(it) }.take(DOCK_MAX)
    val favApps = vm.favorites.mapNotNull { vm.byKey(it) }.take(cols * vm.favRows)

    // بيتضبط لما صباعين ينزلوا، عشان سحب الصباعين ما يتحسبش كمان سحب بصباع واحد (فتح الدروار)
    val twoFingers = remember { booleanArrayOf(false) }
    val fxKind = designById(vm.design)?.fx ?: FX_NONE
    val fx = remember { FxState() }
    FxEffects(fxKind, fx)
    Column(
        Modifier.fillMaxSize().fxObserve(fx, fxKind).fxDraw(fxKind, fx, look)
            // سحب بصباعين لفوق/لتحت: بنراقب من غير ما نستهلك الأحداث (Initial pass)، فباقي الإيماءات ماشية زي ما هي
            .pointerInput(Unit) {
                val threshold = 72.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    twoFingers[0] = false
                    var startY = 0f
                    var lastY = 0f
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val down = ev.changes.filter { it.pressed }
                        if (down.size >= 2) {
                            val avg = down.map { it.position.y }.average().toFloat()
                            if (!twoFingers[0]) { twoFingers[0] = true; startY = avg }
                            lastY = avg
                        }
                    } while (ev.changes.any { it.pressed })
                    if (twoFingers[0]) {
                        when (twoFingerSwipe(startY, lastY, threshold)) {
                            -1 -> runGesture(vm, ctx, vm.twoSwipeUp)
                            1 -> runGesture(vm, ctx, vm.twoSwipeDown)
                        }
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures(
                onLongPress = { if (designById(vm.design)?.layout == LAYOUT_ONEUI) vm.editOpen = true else vm.settingsOpen = true },
                onDoubleTap = {
                    when (vm.doubleTap) {
                        1 -> vm.openDrawer(true)
                        2 -> expandShade(ctx)
                        3 -> lockScreenOrSetup(ctx)
                    }
                },
            ) }
            .pointerInput(Unit) {
                val up = -64.dp.toPx()
                val down = 120.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (!twoFingers[0]) {
                            if (total < up) vm.openDrawer(false) else if (total > down) { if (vm.swipeDown == 1) vm.openDrawer(true) else expandShade(ctx) }
                        }
                        total = 0f
                    },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            }
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 20.dp),
    ) {
        // المحتوى بيعمل scroll بس لو مش مكفي، فالإيماءات تفضل شغالة
        val scroll = rememberScrollState()
        val layout = designById(vm.design)?.layout ?: LAYOUT_GRID
        Column(Modifier.weight(1f).fxBlur(fxKind, fx).verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
        when (layout) {
            LAYOUT_TEXT -> TextHome(vm, favApps)
            LAYOUT_ORBIT -> OrbitHome(vm, favApps)
            LAYOUT_PRO -> ProHome(vm, favApps)
            LAYOUT_ISLAND -> IslandHome(vm, favApps)
            LAYOUT_IOS -> IosHome(vm, favApps)
            LAYOUT_STACK -> StackHome(vm, favApps)
            LAYOUT_DAY -> DayHome(vm, favApps)
            LAYOUT_FOLD -> FoldHome(vm, favApps)
            LAYOUT_FLIP -> FlipHome(vm, favApps)
            LAYOUT_LOCK -> LockHome(vm, favApps)
            LAYOUT_CONTROL -> ControlHome(vm, favApps)
            LAYOUT_LIVE -> LiveHome(vm, favApps)
            LAYOUT_JAR -> JarHome(vm, favApps)
            LAYOUT_STARS -> StarsHome(vm, favApps)
            LAYOUT_FANOUS -> FanousHome(vm, favApps)
            LAYOUT_AQUA -> AquaHome(vm, favApps)
            LAYOUT_ONEUI -> OneUiHome(vm, favApps)
            else -> {
        Spacer(Modifier.height(20.dp))
        ClockBlock(vm)
        Spacer(Modifier.height(16.dp))
        if (vm.showSearch) SearchPill { vm.openDrawer(true) }
        Spacer(Modifier.height(14.dp))
        if (vm.zestCard) {
            ZestCard(vm)
            Spacer(Modifier.height(14.dp))
        }
        PinsRow(vm)

        if (favApps.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), 0.06f, 0.20f).clickable { vm.openDrawer(false) }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(tr("ضيف تطبيقاتك المفضلة", "Add your favorite apps"), color = look.p.onBg, fontSize = 15.sp)
                Text(
                    tr("اضغط هنا، وبعدين اضغط مطوّلاً على تطبيق وثبّته", "Tap here, then long-press an app and pin it"),
                    color = look.p.onVariant, fontSize = 13.sp,
                )
            }
        } else {
            favApps.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { AppCell(it, vm, Modifier.weight(1f), swipeMenu = vm.iconSwipe) }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        FolderRows(vm, cols)
            }
        }
        }
        if (layout == LAYOUT_PRO && vm.showSearch) { Spacer(Modifier.height(8.dp)); SearchPill { vm.openDrawer(true) } }
        // السهم بيظهر بس لو الدوك مخفي (الدوك فيه زرار كل التطبيقات)
        if (layout == LAYOUT_ONEUI) {
            Spacer(Modifier.height(8.dp))
            OneUiDock(vm, if (vm.showDock) dockApps else emptyList())
        } else if (vm.showDock && layout != LAYOUT_ISLAND) {
            Spacer(Modifier.height(8.dp))
            Dock(vm, dockApps)
        } else {
            Icon(
                Icons.Outlined.KeyboardArrowUp, contentDescription = tr("كل التطبيقات", "All apps"), tint = look.p.onVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).size(48.dp).clip(CircleShape).clickable { vm.openDrawer(false) }.padding(12.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ClockBlock(vm: LauncherViewModel) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleStartEffect(Unit) {
        now = System.currentTimeMillis()
        vm.tick()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { now = System.currentTimeMillis(); vm.tick() }
        }
        val f = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        onStopOrDispose { ctx.unregisterReceiver(r) }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    if (!vm.showClock) return
    val hero = !look.wallpaper
    val heroBg = look.heroColor()
    val ink = look.heroInk()
    Column(
        if (hero) Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(heroBg).padding(horizontal = 26.dp, vertical = 22.dp)
        else Modifier,
    ) {
        if (vm.showGreeting) {
            val h = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
            Text(if (h in 5..11) tr("صباح الخير", "Good morning") else tr("مساء الخير", "Good evening"), color = if (hero) ink else look.accent, fontSize = 15.sp, fontWeight = if (hero) FontWeight.SemiBold else null)
        }
        Text(formatTime(now, is24), color = if (hero) ink else look.p.onBg, fontSize = if (hero) 80.sp else 64.sp, fontWeight = if (hero) FontWeight.ExtraBold else FontWeight.Light, letterSpacing = (-3).sp, modifier = Modifier.clickable { openAlarms(ctx) })
        Text(formatDate(now), color = if (hero) ink else look.p.onVariant, fontSize = 16.sp, fontWeight = if (hero) FontWeight.Medium else null, modifier = Modifier.clickable { openCalendar(ctx) })
        val alarm = remember(now) { ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime }
        // بنعرض المنبه لو خلال ٢٤ ساعة بس
        if (alarm != null && alarm - now < 86_400_000L) {
            IconText(Icons.Outlined.Alarm, formatTime(alarm, is24), if (hero) ink else look.accent, 13.sp, Modifier.clickable { openAlarms(ctx) })
        }
    }
}

@Composable
internal fun SearchPill(onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), 0.14f, 0.20f).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Search, null, tint = look.p.onVariant, modifier = Modifier.size(20.dp))
        Text(tr("ابحث عن تطبيق...", "Search apps..."), color = look.p.onVariant, fontSize = 15.sp)
    }
}

/** كارت Zest الزجاجي: موديل الجهاز + RAM والتخزين والبطارية + اختصارات تطبيقات Zest المتثبتة. */
@Composable
internal fun ZestCard(vm: LauncherViewModel) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    var stats by remember { mutableStateOf(DeviceStats(0f, 0f, 0f)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) {
            stats = withContext(Dispatchers.Default) { readStats(ctx) }
            delay(20_000L)
        } }
    }
    val zestApps = ZEST_PACKAGES.mapNotNull { p -> vm.allApps.firstOrNull { it.pkg == p } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), 0.06f, 0.20f).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // السطر المختصر: ضغطة تفتح/تقفل التفاصيل
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Zest", color = look.p.onBg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildAnnotatedString {
                            val battery = batteryWarning(stats)
                            val storage = storageWarning(stats)
                            withStyle(SpanStyle(color = battery?.color ?: look.p.onVariant)) {
                                append(tr("البطارية ", "Battery ") + "${(stats.battery * 100).toInt()}%" + (if (battery != null) " (!)" else ""))
                            }
                            append(" · ")
                            withStyle(SpanStyle(color = storage?.color ?: look.p.onVariant)) {
                                append(tr("التخزين ", "Storage ") + "${(stats.storage * 100).toInt()}%" + (if (storage != null) " (!)" else ""))
                            }
                        },
                        color = look.p.onVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (stats.charging) Icon(Icons.Outlined.Bolt, tr("بيشحن", "Charging"), tint = look.accent, modifier = Modifier.size(14.dp))
                }
            }
            if (!expanded && zestApps.isNotEmpty()) Row {
                zestApps.forEach { a ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).clickable { launchApp(ctx, a.key) }.semantics { contentDescription = a.label },
                        contentAlignment = Alignment.Center,
                    ) { AppIcon(a.key, 28.dp) }
                }
            }
            Icon(
                if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = if (expanded) tr("إخفاء التفاصيل", "Hide details") else tr("عرض التفاصيل", "Show details"),
                tint = look.p.onVariant, modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) {
            Text("${Build.MODEL} · Android ${Build.VERSION.RELEASE}", color = look.accent, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Stat("RAM", stats.ram, Modifier.weight(1f).clickable { openSetting(ctx, "android.settings.APPLICATION_SETTINGS") })
                Stat(tr("التخزين", "Storage"), stats.storage, warning = storageWarning(stats), modifier = Modifier.weight(1f).clickable { openSetting(ctx, "android.settings.INTERNAL_STORAGE_SETTINGS") })
                Stat(tr("البطارية", "Battery"), stats.battery, warning = batteryWarning(stats), modifier = Modifier.weight(1f).clickable { openSetting(ctx, Intent.ACTION_POWER_USAGE_SUMMARY) })
            }
            if (vm.showUsage) {
                val usage = stats.usage
                if (usage == null) {
                    IconText(
                        Icons.Outlined.HourglassEmpty,
                        tr("فعّل إحصائيات الاستخدام لعرض وقت الشاشة", "Enable usage access to see screen time"),
                        color = look.accent, fontSize = 12.sp,
                        modifier = Modifier.clickable { openSetting(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                    )
                } else {
                    val hiddenKeys = vm.hidden.toSet()
                    val counted = vm.allApps.map { it.pkg }.toSet()
                    val shown = vm.allApps.filter { it.key !in hiddenKeys }.map { it.pkg }.toSet()
                    val (total, top) = screenTime(usage, counted, shown)
                    val topLabel = top?.let { p -> vm.allApps.firstOrNull { it.pkg == p }?.label }
                    IconText(
                        Icons.Outlined.HourglassEmpty,
                        formatDuration(total, tr("س", "h"), tr("د", "m")) + (topLabel?.let { " · $it" } ?: ""),
                        color = look.p.onVariant, fontSize = 12.sp,
                        modifier = Modifier.clickable { openSetting(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                    )
                }
            }
            if (zestApps.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    zestApps.forEach { a ->
                        Row(
                            Modifier.glass(RoundedCornerShape(16.dp), 0.08f, 0f).clickable { launchApp(ctx, a.key) }.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppIcon(a.key, 24.dp)
                            Text(a.label, color = look.p.onBg, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

private class Warning(val color: Color, val label: String)

// ألوان تحذير بتتقري كويس على الفاتح والغامق
private val AMBER = Color(0xFFD97706)
private val DANGER = Color(0xFFDC2626)

private fun batteryWarning(s: DeviceStats): Warning? {
    val pct = (s.battery * 100).toInt()
    // صفر = لسه القراءة مجتش
    if (s.charging || pct == 0 || pct > 30) return null
    return if (pct <= 15) Warning(DANGER, tr("البطارية ضعيفة", "Battery low")) else Warning(AMBER, tr("اشحن قريب", "Charge soon"))
}

private fun storageWarning(s: DeviceStats): Warning? {
    val pct = (s.storage * 100).toInt()
    if (pct < 80) return null
    return if (pct >= 90) Warning(DANGER, tr("التخزين شبه مليان", "Almost full")) else Warning(AMBER, tr("التخزين بيتملي", "Filling up"))
}

@Composable
private fun Stat(label: String, value: Float, modifier: Modifier, warning: Warning? = null) {
    val look = LocalLook.current
    if (!look.wallpaper) {
        // Zest Sky: عدّاد دائري بدل الشريط
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    progress = { value }, modifier = Modifier.fillMaxSize(),
                    color = warning?.color ?: look.ringColor(), trackColor = look.surfaceAlt(),
                    strokeWidth = 9.dp, strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                Text("${(value * 100).toInt()}", color = look.p.onBg, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(warning?.label ?: label, color = warning?.color ?: look.p.onVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${(value * 100).toInt()}%", color = look.p.onBg, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        LinearProgressIndicator(
            progress = { value },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = warning?.color ?: look.accent, trackColor = look.p.onBg.copy(alpha = 0.12f),
        )
        // النص بيتغير مع اللون عشان التحذير ميعتمدش على اللون لوحده
        Text(warning?.label ?: label, color = warning?.color ?: look.p.onVariant, fontSize = 12.sp)
    }
}

/** دوك زجاجي عايم: لحد ٤ تطبيقات + زرار كل التطبيقات. */
@Composable
internal fun Dock(vm: LauncherViewModel, apps: List<AppEntry>) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(30.dp), 0.14f, 0.20f).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        apps.forEach { AppCell(it, vm, Modifier.weight(1f), iconSize = 50.dp, showLabel = false, swipeMenu = vm.iconSwipe) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(50.dp).glass(RoundedCornerShape(50.dp * iconCorner(look.iconShape)), 0.16f).clickable { vm.openDrawer(false) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Apps, tr("كل التطبيقات", "All apps"), tint = look.p.onBg) }
        }
    }
}

/** اختصارات التطبيقات المثبّتة (من قايمة الضغطة الطويلة). ضغطة = فتح، ضغطة طويلة = قايمة فيها الإزالة. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinsRow(vm: LauncherViewModel) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val items = vm.pins.mapNotNull { pin ->
        val app = vm.allApps.firstOrNull { it.pkg == pin.pkg && it.key !in vm.hidden }?.let { vm.byKey(it.key) }
        if (app == null) null else pin to app
    }
    if (items.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (pin, app) ->
            var menu by remember(pin.pkg, pin.id) { mutableStateOf(false) }
            Box {
                Row(
                    Modifier.glass(RoundedCornerShape(16.dp), 0.08f, 0.20f)
                        .combinedClickable(onClick = { launchPin(ctx, pin) }, onLongClick = { if (!vm.locked) menu = true })
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(app.key, 22.dp)
                    Text(pin.label, color = look.p.onBg, fontSize = 12.sp, maxLines = 1)
                }
                // الإزالة بقت من قايمة، عشان ضغطة طويلة بالغلط متشيلش الاختصار
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("شيل من الرئيسية", "Remove from home")) },
                        onClick = { menu = false; vm.togglePin(pin) },
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
}

/** بينفّذ إيماءة من الإعدادات (G_SEARCH/G_SHADE/G_LOCK/G_SETTINGS). */
private fun runGesture(vm: LauncherViewModel, ctx: Context, code: Int) {
    when (code) {
        G_SEARCH -> vm.openDrawer(true)
        G_SHADE -> expandShade(ctx)
        G_LOCK -> lockScreenOrSetup(ctx)
        G_SETTINGS -> vm.settingsOpen = true
    }
}
