package com.projectzest.launcher

import android.app.AlarmManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/** التخطيطات الخاصة: Fold / Flip / Lock / Control / Live (شاشات) و Jar / Stars / Fanous / Aqua (فيزيا ورسم). */
const val LAYOUT_FOLD = 8
const val LAYOUT_FLIP = 9
const val LAYOUT_LOCK = 10
const val LAYOUT_CONTROL = 11
const val LAYOUT_LIVE = 12
const val LAYOUT_JAR = 13
const val LAYOUT_STARS = 14
const val LAYOUT_FANOUS = 15
const val LAYOUT_AQUA = 16

/** الساعة والدقايق كنصين (للتخطيطات اللي بتعرضهم فوق بعض). */
fun hourMinute(ms: Long, is24: Boolean): Pair<String, String> {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    var h = if (is24) c.get(Calendar.HOUR_OF_DAY) else c.get(Calendar.HOUR)
    if (!is24 && h == 0) h = 12
    return "%02d".format(h) to "%02d".format(c.get(Calendar.MINUTE))
}

@Composable
private fun Hint(vm: LauncherViewModel) {
    val look = LocalLook.current
    Text(tr("اسحب لفوق وثبّت تطبيقاتك المفضلة", "Swipe up and pin your favorite apps"), color = look.p.onVariant, fontSize = 14.sp, modifier = Modifier.clickable { vm.openDrawer(false) })
}

@Composable
private fun GridOf(vm: LauncherViewModel, apps: List<AppEntry>, cols: Int) {
    val c = cols.coerceAtLeast(1)
    apps.chunked(c).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { AppCell(it, vm, Modifier.weight(1f)) }
            repeat(c - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Fold: لوحتين جنب بعض بينهم مفصلة؛ شمال ساعة عمودية، يمين التطبيقات (عمودين). */
@Composable
fun FoldHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val (h, m) = hourMinute(now, android.text.format.DateFormat.is24HourFormat(ctx))
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(
            Modifier.weight(0.42f).fillMaxHeight().clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)).background(look.surface()).clickable { openAlarms(ctx) }.padding(16.dp),
        ) {
            if (vm.showClock) {
                Text(h, color = look.p.onBg, fontSize = 64.sp, fontWeight = FontWeight.Bold, lineHeight = 60.sp)
                Text(m, color = look.accent, fontSize = 64.sp, fontWeight = FontWeight.Bold, lineHeight = 60.sp)
                Spacer(Modifier.height(8.dp))
                Text(formatDate(now), color = look.p.onVariant, fontSize = 12.sp, modifier = Modifier.clickable { openCalendar(ctx) })
            }
        }
        Box(Modifier.width(2.dp).fillMaxHeight().background(look.p.onBg.copy(alpha = 0.12f)))
        Column(Modifier.weight(0.58f).fillMaxHeight().clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)).background(look.surfaceAlt()).padding(8.dp)) {
            if (favApps.isEmpty()) Hint(vm)
            GridOf(vm, favApps, 2)
        }
    }
    HomeExtras(vm)
}

/** Flip: صدفة؛ كارت الساعة فوق، مفصلة، وكارت التطبيقات تحت. */
@Composable
fun FlipHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val (h, m) = hourMinute(now, android.text.format.DateFormat.is24HourFormat(ctx))
    Spacer(Modifier.height(16.dp))
    if (vm.showClock) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(look.surface()).clickable { openAlarms(ctx) }.padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(h, color = look.p.onBg, fontSize = 72.sp, fontWeight = FontWeight.Black)
            Text(":", color = look.accent, fontSize = 72.sp, fontWeight = FontWeight.Black)
            Text(m, color = look.p.onBg, fontSize = 72.sp, fontWeight = FontWeight.Black)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(look.p.onBg.copy(alpha = 0.2f)))
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)).background(look.surfaceAlt()).padding(8.dp)) {
        if (favApps.isEmpty()) Hint(vm)
        GridOf(vm, favApps, vm.homeCols)
    }
    HomeExtras(vm)
}

/** Lock: ساعة عملاقة في النص، والمفضلة (أول ٥) كأزرار دايرية زي شاشة القفل. */
@Composable
fun LockHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val (h, m) = hourMinute(now, android.text.format.DateFormat.is24HourFormat(ctx))
    Spacer(Modifier.height(24.dp))
    if (vm.showClock) Column(Modifier.fillMaxWidth().clickable { openAlarms(ctx) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatDate(now), color = look.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(h, color = look.p.onBg, fontSize = 120.sp, fontWeight = FontWeight.Black, lineHeight = 108.sp)
        Text(m, color = look.p.onBg.copy(alpha = 0.85f), fontSize = 120.sp, fontWeight = FontWeight.Black, lineHeight = 108.sp)
    }
    Spacer(Modifier.height(24.dp))
    if (favApps.isEmpty()) Hint(vm)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        favApps.take(5).forEach { AppCell(it, vm, Modifier.width(60.dp).clip(CircleShape).background(look.surface()), iconSize = 36.dp, showLabel = false) }
    }
    if (favApps.size > 5) { Spacer(Modifier.height(16.dp)); GridOf(vm, favApps.drop(5), vm.homeCols) }
    HomeExtras(vm)
}

/** Control: بلاطات كبيرة زي مركز التحكم، عمودين. */
@Composable
fun ControlHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    Spacer(Modifier.height(16.dp))
    if (vm.showClock) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(look.accent).clickable { openAlarms(ctx) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(now, android.text.format.DateFormat.is24HourFormat(ctx)), color = look.heroInk(), fontSize = 38.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(formatDate(now), color = look.heroInk(), fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
    }
    if (favApps.isEmpty()) Hint(vm)
    favApps.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { app ->
                AppCell(app, vm, Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(look.surface())) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppIcon(app.key, 36.dp)
                        Text(app.label, color = look.p.onBg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    HomeExtras(vm)
}

/** Live: كبسولة Live Activity فوق (الساعة + المنبه الجاي) وتحتها شبكة. */
@Composable
fun LiveHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val now = rememberNow()
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val alarm = remember(now) { ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime }
    Spacer(Modifier.height(12.dp))
    if (vm.showClock) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Row(
            Modifier.fillMaxWidth(0.8f).clip(CircleShape).background(Color.Black).clickable { openAlarms(ctx) }.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(look.accent))
            Text(formatTime(now, is24), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (alarm != null && alarm - now < 86_400_000L) Text("⏰ " + formatTime(alarm, is24), color = look.accent, fontSize = 14.sp)
            else Text(formatDate(now), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
        } }
    }
    Spacer(Modifier.height(16.dp))
    if (vm.showSearch) { SearchPill { vm.openDrawer(true) }; Spacer(Modifier.height(14.dp)) }
    if (vm.zestCard) { ZestCard(vm); Spacer(Modifier.height(14.dp)) }
    if (favApps.isEmpty()) Hint(vm)
    GridOf(vm, favApps, vm.homeCols)
    FolderRows(vm, vm.homeCols)
}

/** Jar: برطمان مرسوم، والتطبيقات (لحد ١٢) بتقع جواه بنطّة زنبركية وتستقر متكدسة ومايلة شوية. */
@Composable
fun JarHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val items = favApps.take(12)
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { landed = true }
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.BottomCenter) {
        val stroke = look.p.onBg.copy(alpha = 0.35f)
        val lid = look.accent
        Canvas(Modifier.width(250.dp).fillMaxHeight()) {
            drawRoundRect(stroke, Offset(0f, 36f), Size(size.width, size.height - 36f), CornerRadius(64f, 64f), style = Stroke(5f))
            drawRoundRect(lid, Offset(size.width * 0.12f, 0f), Size(size.width * 0.76f, 32f), CornerRadius(12f, 12f))
        }
        Box(Modifier.width(232.dp).fillMaxHeight().padding(bottom = 10.dp), contentAlignment = Alignment.BottomStart) {
            items.forEachIndexed { i, app ->
                JarItem(app, vm, landed, i, x = (8 + (i % 3) * 72 + ((i / 3) % 2) * 10).dp, y = ((i / 3) * 62).dp)
            }
        }
    }
    if (items.isEmpty()) Hint(vm)
    HomeExtras(vm)
}

@Composable
private fun JarItem(app: AppEntry, vm: LauncherViewModel, landed: Boolean, i: Int, x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(landed) { if (landed) { delay(i * 70L); go = true } }
    val lift by animateDpAsState(if (go) y else y + 420.dp, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "jar")
    val tilt = ((i * 37) % 21 - 10).toFloat()
    Box(Modifier.offset(x, -lift).graphicsLayer { rotationZ = tilt }) {
        AppCell(app, vm, Modifier.width(66.dp), iconSize = 44.dp, showLabel = false)
    }
}

/** Stars: كوكبة؛ التطبيقات نجوم متوصلة بخطوط، وخلفية نجوم بتلمع. */
@Composable
fun StarsHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val items = favApps.take(9)
    val pts = listOf(0.14f to 0.12f, 0.42f to 0.06f, 0.72f to 0.18f, 0.86f to 0.45f, 0.62f to 0.55f, 0.34f to 0.42f, 0.14f to 0.7f, 0.42f to 0.86f, 0.78f to 0.84f)
    val t = rememberInfiniteTransition(label = "stars")
    val twinkle by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "tw")
    Spacer(Modifier.height(16.dp))
    BoxWithConstraints(Modifier.fillMaxWidth().height(400.dp)) {
        val w = maxWidth; val hh = maxHeight
        val line = look.accent.copy(alpha = 0.45f); val dot = look.p.onBg
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            for (k in 0 until 40) {
                val fx = ((k * 53) % 100) / 100f; val fy = ((k * 37 + 11) % 100) / 100f
                val a = if (k % 2 == 0) twinkle else 1.25f - twinkle
                drawCircle(dot.copy(alpha = (a * 0.6f).coerceIn(0.1f, 0.9f)), radius = if (k % 5 == 0) 3f else 1.8f, center = Offset(size.width * fx, size.height * fy))
            }
            for (k in 0 until items.size - 1) {
                drawLine(line, Offset(size.width * pts[k].first, size.height * pts[k].second), Offset(size.width * pts[k + 1].first, size.height * pts[k + 1].second), strokeWidth = 2f)
            }
        }
        items.forEachIndexed { i, app ->
            AppCell(app, vm, Modifier.offset(w * pts[i].first - 30.dp, hh * pts[i].second - 30.dp).width(60.dp), iconSize = 40.dp, showLabel = false)
        }
    }
    if (items.isEmpty()) Hint(vm)
    GridOf(vm, favApps.drop(9), vm.homeCols)
    HomeExtras(vm)
}

/** Fanous: فوانيس متعلقة بخيوط بأطوال مختلفة وبتتأرجح، وجوه كل فانوس تطبيق. */
@Composable
fun FanousHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val items = favApps.take(9)
    Spacer(Modifier.height(8.dp))
    if (items.isEmpty()) Hint(vm)
    items.chunked(3).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            row.forEachIndexed { c, app ->
                val i = r * 3 + c
                val t = rememberInfiniteTransition(label = "fan$i")
                val swing by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(1800 + i * 260, easing = LinearEasing), RepeatMode.Reverse), label = "sw")
                Column(Modifier.weight(1f).graphicsLayer { rotationZ = swing; transformOrigin = TransformOrigin(0.5f, 0f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(2.dp).height((14 + (i % 3) * 16).dp).background(look.accent.copy(alpha = 0.7f)))
                    Box(Modifier.width(28.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(look.accent))
                    AppCell(
                        app, vm,
                        Modifier.width(78.dp).clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(look.accent.copy(alpha = 0.35f), look.accent.copy(alpha = 0.08f)))).border(1.5.dp, look.accent.copy(alpha = 0.7f), RoundedCornerShape(22.dp)),
                    )
                    Box(Modifier.width(18.dp).height(8.dp).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)).background(look.accent))
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(6.dp))
    }
    GridOf(vm, favApps.drop(9), vm.homeCols)
    HomeExtras(vm)
}

/** Aqua: أكواريوم؛ التطبيقات (لحد ٨) سمك بيسبح رايح جاي، وفقاعات طالعة. */
@Composable
fun AquaHome(vm: LauncherViewModel, favApps: List<AppEntry>) {
    val look = LocalLook.current
    val items = favApps.take(8)
    val t = rememberInfiniteTransition(label = "aqua")
    val rise by t.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart), label = "rise")
    Spacer(Modifier.height(16.dp))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(look.accent.copy(alpha = 0.30f), look.accent.copy(alpha = 0.05f)))),
    ) {
        val span = maxWidth - 62.dp
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            for (k in 0 until 10) {
                val p = (rise + k * 0.1f) % 1f
                val x = size.width * (((k * 29) % 90) / 100f + 0.05f) + 8f * sin((p * 2 * PI).toFloat())
                drawCircle(look.p.onBg.copy(alpha = 0.22f * (1f - p)), radius = 4f + (k % 3) * 3f, center = Offset(x, size.height * (1f - p)), style = Stroke(2f))
            }
        }
        items.forEachIndexed { i, app ->
            val sw by t.animateFloat(0f, 1f, infiniteRepeatable(tween(6000 + i * 1100, easing = LinearEasing), RepeatMode.Reverse), label = "fish$i")
            val base = 8 + (i * 46) % 300
            AppCell(
                app, vm,
                Modifier.offset { IntOffset((sw * span.toPx()).toInt(), (base + 14 * sin((sw * 6f).toDouble()).toFloat()).dp.roundToPx()) }.width(62.dp),
                iconSize = 42.dp, showLabel = false,
            )
        }
    }
    if (items.isEmpty()) Hint(vm)
    GridOf(vm, favApps.drop(8), vm.homeCols)
    HomeExtras(vm)
}
