package com.projectzest.launcher

import androidx.compose.material.icons.filled.Home
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** تخطيطات الرئيسية (بتتحدد من التصميم المختار). */
const val LAYOUT_GRID = 0
const val LAYOUT_TEXT = 1
const val LAYOUT_ORBIT = 2
const val LAYOUT_PRO = 3
const val LAYOUT_ISLAND = 4
const val LAYOUT_IOS = 5
const val LAYOUT_STACK = 6
const val LAYOUT_DAY = 7
const val LAYOUT_ONEUI = 17

/** مواضع [n] عنصر على دايرة نصف قطرها [radius]، بادئة من فوق وبتلف مع عقارب الساعة. (x, y) بالنسبة للمركز. */
fun orbitPoints(n: Int, radius: Float): List<Pair<Float, Float>> =
    List(n) { i ->
        val a = -PI / 2 + 2 * PI * i / n.coerceAtLeast(1)
        (radius * cos(a)).toFloat() to (radius * sin(a)).toFloat()
    }

/** رقم يوم الشهر. */
fun dayOfMonth(ms: Long): Int = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.DAY_OF_MONTH)

@Composable
internal fun rememberNow(): Long {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        now = System.currentTimeMillis()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { now = System.currentTimeMillis() }
        }
        val f = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }
    return now
}

/** Paper / Silk: تاريخ عملاق، والمفضلة كنصوص كبيرة (ضغطة = فتح). */
@Composable
fun TextHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    Spacer(Modifier.height(12.dp))
    if (vm.showClock) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = look.p.onBg)) { append(dayOfMonth(now).toString()) }
                withStyle(SpanStyle(color = look.accent)) { append(".") }
            },
            fontSize = 112.sp, fontWeight = FontWeight.Black, letterSpacing = (-5).sp, lineHeight = 108.sp,
            modifier = Modifier.clickable { openCalendar(ctx) },
        )
        Text(formatDate(now), color = look.p.onVariant, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onVariant, fontSize = 15.sp, modifier = Modifier.clickable { openAlarms(ctx) })
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("المفضلة", "Favorites"), color = look.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.weight(1f).height(1.dp).background(look.p.onBg.copy(alpha = 0.14f)))
    }
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    favApps.forEachIndexed { i, app ->
        AppCell(app, vm, Modifier.fillMaxWidth(), swipeMenu = false) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("%02d".format(i + 1), color = look.p.onVariant, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(22.dp))
                Text(app.label, color = look.p.onBg, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    HomeExtras(vm)
}

/** السطر اللي بعد التطبيقات في التخطيطات الجديدة: بحث، كارت Zest، فولدرات. */
@Composable
internal fun HomeExtras(vm: LauncherViewModel) {
    Spacer(Modifier.height(14.dp))
    if (vm.showSearch) { SearchPill { vm.openDrawer(true) }; Spacer(Modifier.height(14.dp)) }
    if (vm.zestCard) { ZestCard(vm); Spacer(Modifier.height(14.dp)) }
    FolderRows(vm, vm.homeCols)
}

/** Orbit / Wheel: الساعة في النص والمفضلة (لحد ٨) حواليها في دايرة. */
@Composable
fun OrbitHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val items = favApps.take(8)
    val iconSize = 46.dp
    val radius = 112f
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size((radius * 2).dp).border(1.5.dp, look.p.onBg.copy(alpha = 0.15f), CircleShape))
        if (vm.showClock) {
            Column(
                Modifier.size(104.dp).clip(CircleShape).background(look.surface()).clickable { openAlarms(ctx) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onBg, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(formatDate(now), color = look.p.onVariant, fontSize = 11.sp, maxLines = 1)
            }
        }
        orbitPoints(items.size, radius).forEachIndexed { i, (x, y) ->
            AppCell(items[i], vm, Modifier.offset(x.dp, y.dp).width(iconSize + 8.dp), iconSize = iconSize, showLabel = false)
        }
    }
    if (items.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    // أكتر من ٨: الباقي في شبكة تحت الدايرة
    val cols = vm.homeCols.coerceAtLeast(1)
    favApps.drop(8).chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    HomeExtras(vm)
}

/** Pro: شبكة قابلة للضبط (− / +) والبحث تحت (في HomeScreen). */
@Composable
fun ProHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val cols = vm.homeCols.coerceAtLeast(1)
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("التطبيقات", "Apps"), color = look.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("−", color = look.p.onBg, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable { if (vm.columns > 3) vm.updateColumns(vm.columns - 1) }.padding(horizontal = 14.dp, vertical = 4.dp))
        Text(vm.columns.toString(), color = look.p.onVariant, fontSize = 14.sp)
        Text("+", color = look.p.onBg, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable { if (vm.columns < 6) vm.updateColumns(vm.columns + 1) }.padding(horizontal = 14.dp, vertical = 4.dp))
    }
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    favApps.chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (vm.zestCard) { Spacer(Modifier.height(14.dp)); ZestCard(vm) }
    FolderRows(vm, cols)
}

/** Island: الدوك فوق (كبسولة)، وتحته الساعة والشبكة. */
@Composable
fun IslandHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val dockApps = vm.dock.mapNotNull { vm.byKey(it) }.take(DOCK_MAX)
    val cols = vm.homeCols.coerceAtLeast(1)
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).background(look.surface()).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        dockApps.forEach { AppCell(it, vm, Modifier.weight(1f), showLabel = false) }
        Text("⌃", color = look.p.onVariant, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { vm.openDrawer(false) }.padding(12.dp))
    }
    if (vm.showClock) {
        Spacer(Modifier.height(18.dp))
        Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onBg, fontSize = 64.sp, fontWeight = FontWeight.Light, modifier = Modifier.clickable { openAlarms(ctx) })
        Text(formatDate(now), color = look.accent, fontSize = 15.sp, modifier = Modifier.clickable { openCalendar(ctx) })
    }
    Spacer(Modifier.height(16.dp))
    if (vm.showSearch) { SearchPill { vm.openDrawer(true) }; Spacer(Modifier.height(14.dp)) }
    if (vm.zestCard) { ZestCard(vm); Spacer(Modifier.height(14.dp)) }
    favApps.chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    FolderRows(vm, cols)
}

/** iOS: ودجتات (ساعة + كارت Zest) فوق، وبعدها شبكة التطبيقات. */
@Composable
fun IosHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val cols = vm.homeCols.coerceAtLeast(1)
    Spacer(Modifier.height(16.dp))
    if (vm.showClock) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(look.surface()).clickable { openAlarms(ctx) }.padding(16.dp),
            ) {
                Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onBg, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(formatDate(now), color = look.p.onVariant, fontSize = 12.sp, maxLines = 1)
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(look.accent).clickable { openCalendar(ctx) }.padding(16.dp),
            ) {
                Text(dayOfMonth(now).toString(), color = look.heroInk(), fontSize = 44.sp, fontWeight = FontWeight.Black, lineHeight = 46.sp)
                Text(tr("النهارده", "Today"), color = look.heroInk(), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (vm.zestCard) { ZestCard(vm); Spacer(Modifier.height(14.dp)) }
    if (vm.showSearch) { SearchPill { vm.openDrawer(true) }; Spacer(Modifier.height(14.dp)) }
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    favApps.chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    FolderRows(vm, cols)
}

/** Stack: المفضلة كروت متكدسة فوق بعض (كل كارت بيغطي جزء من اللي قبله). */
@Composable
fun StackHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    Spacer(Modifier.height(16.dp))
    if (vm.showClock) {
        Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onBg, fontSize = 48.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { openAlarms(ctx) })
        Text(formatDate(now), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { openCalendar(ctx) })
        Spacer(Modifier.height(16.dp))
    }
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    Column(verticalArrangement = Arrangement.spacedBy((-16).dp)) {
        favApps.take(7).forEachIndexed { i, app ->
            val shade = if (i % 2 == 0) look.surface() else look.surfaceAlt()
            AppCell(app, vm, Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(shade).border(1.dp, look.p.onBg.copy(alpha = 0.08f), RoundedCornerShape(24.dp))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppIcon(app.key, 34.dp)
                    Text(app.label, color = look.p.onBg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
    HomeExtras(vm)
}

/** Day: خط زمني للنهار؛ المفضلة متقسمة على صباح/ضهر/مساء/ليل. */
@Composable
fun DayHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val cols = vm.homeCols.coerceAtLeast(1)
    Spacer(Modifier.height(16.dp))
    if (vm.showClock) {
        Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.p.onBg, fontSize = 56.sp, fontWeight = FontWeight.Light, modifier = Modifier.clickable { openAlarms(ctx) })
        Text(formatDate(now), color = look.accent, fontSize = 14.sp, modifier = Modifier.clickable { openCalendar(ctx) })
        Spacer(Modifier.height(16.dp))
    }
    val labels = listOf(tr("الصبح", "Morning"), tr("الضهر", "Noon"), tr("المغرب", "Evening"), tr("الليل", "Night"))
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val current = when (hour) { in 5..11 -> 0; in 12..16 -> 1; in 17..20 -> 2; else -> 3 }
    val per = ((favApps.size + 3) / 4).coerceAtLeast(1)
    favApps.chunked(per).forEachIndexed { slot, group ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxHeight().width(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(if (slot == current) 14.dp else 10.dp).clip(CircleShape).background(if (slot == current) look.accent else look.p.onVariant))
                Box(Modifier.weight(1f).width(2.dp).background(look.p.onBg.copy(alpha = 0.15f)))
            }
            Column(Modifier.weight(1f).padding(bottom = 10.dp)) {
                Text(labels.getOrElse(slot) { "" }, color = if (slot == current) look.accent else look.p.onVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                group.chunked(cols).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    }
    HomeExtras(vm)
}

/** One UI كلاسيك: شبكة أيقونات من فوق على خلفية الجهاز، من غير ساعة أو بحث أو كروت. المؤشر والدوك في [OneUiDock]. */
@Composable
fun OneUiHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val cols = vm.homeCols.coerceAtLeast(1)
    Spacer(Modifier.height(12.dp))
    if (favApps.isEmpty()) {
        Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onBg, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
    } else {
        favApps.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { AppCell(it, vm, Modifier.weight(1f), swipeMenu = vm.iconSwipe) }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    FolderRows(vm, cols)
}

/** دوك One UI: أيقونات من غير أسماء ولا خلفية، وفوقها مؤشر الصفحة (بيت). السحب لفوق بيفتح كل التطبيقات. */
@Composable
fun OneUiDock(vm: LauncherViewModel, apps: List<AppEntry>) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Home, null, tint = look.p.onBg, modifier = Modifier.size(14.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        apps.forEach { AppCell(it, vm, Modifier.weight(1f), iconSize = 56.dp, showLabel = false, swipeMenu = vm.iconSwipe) }
    }
}
