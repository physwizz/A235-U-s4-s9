@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal fun easy8Title(s: Sub): String = when (s) {
    Sub.SATURATION -> tr("Display saturation", "تشبّع الشاشة")
    Sub.FLOATMON -> tr("Floating monitor", "المراقب العائم")
    else -> ""
}

// ============================================================================ 75 (rest): saturation
@Composable
internal fun SaturationScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var sat by remember { mutableStateOf(Saturation.NORMAL) }
    val boot by produceState<Float?>(null, tick) { value = withContext(Dispatchers.IO) { Saturation.readBoot() } }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            tr(
                "Changes the colour strength of the whole screen through SurfaceFlinger. It resets at reboot unless you save it for boot. Some ROMs ignore it.",
                "بيغيّر قوة ألوان الشاشة كلها عن طريق SurfaceFlinger. بيرجع لوضعه مع الريبوت إلا لو حفظته للإقلاع. بعض الرومات بتتجاهله.",
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(String.format(Locale.US, "%.2f", sat), style = MaterialTheme.typography.displaySmall)
        Slider(value = sat, onValueChange = { sat = Saturation.clamp(Math.round(it * 20f) / 20f) }, valueRange = Saturation.MIN..Saturation.MAX)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Saturation.presets.forEach { (name, v) -> AssistChip(onClick = { sat = v }, label = { Text(name) }) }
        }
        Button(onClick = { toolOp(vm, scope, ctx, "saturation", Saturation.fmt(sat), { tick++ }) { Saturation.apply(sat) } }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Apply now", "طبّق دلوقتي"))
        }
        OutlinedButton(
            onClick = { sat = Saturation.NORMAL; toolOp(vm, scope, ctx, "saturation-reset", "1.00", { tick++ }) { Saturation.apply(Saturation.NORMAL) } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Back to normal", "رجّعه عادي")) }
        HorizontalDivider()
        val b = boot
        if (b != null) {
            Text(tr("Applied at every boot: ${Saturation.fmt(b)}", "بيتطبّق مع كل إقلاع: ${Saturation.fmt(b)}"), color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { toolOp(vm, scope, ctx, "saturation-boot-off", Saturation.fmt(b), { tick++ }) { Saturation.removeBoot() } }) { Text(tr("Remove from boot", "شيله من الإقلاع")) }
        }
        OutlinedButton(
            onClick = { toolOp(vm, scope, ctx, "saturation-boot", Saturation.fmt(sat), { tick++ }) { Saturation.saveBoot(sat) ?: Saturation.apply(sat) } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Apply at every boot", "طبّقه مع كل إقلاع")) }
        Text(
            tr("The boot script is /data/adb/service.d/zest-saturation.sh. If colours look wrong after a reboot, remove it here or from recovery.", "سكربت الإقلاع هو /data/adb/service.d/zest-saturation.sh. لو الألوان بانت غلط بعد ريبوت شيله من هنا أو من الريكفري."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ============================================================================ 55: floating monitor
@Composable
internal fun FloatMonScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(FloatMon.PREFS, Context.MODE_PRIVATE) }
    var cpu by remember { mutableStateOf(prefs.getBoolean(FloatMon.K_CPU, true)) }
    var ram by remember { mutableStateOf(prefs.getBoolean(FloatMon.K_RAM, true)) }
    var temp by remember { mutableStateOf(prefs.getBoolean(FloatMon.K_TEMP, true)) }
    var fps by remember { mutableStateOf(prefs.getBoolean(FloatMon.K_FPS, false)) }
    var on by remember { mutableStateOf(FloatMonService.running) }
    var canDraw by remember { mutableStateOf(Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)) }
    // coming back from the system "Display over other apps" screen
    LaunchedEffect(on) { canDraw = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx) }

    fun save(k: String, v: Boolean) { prefs.edit().putBoolean(k, v).apply() }
    fun start() {
        if (!(Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx))) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            vm.message = tr("Allow \"Display over other apps\", then come back and turn it on", "اسمح بـ \"العرض فوق التطبيقات الأخرى\" وارجع شغّله")
            return
        }
        val i = Intent(ctx, FloatMonService::class.java)
            .putExtra(FloatMon.K_CPU, cpu).putExtra(FloatMon.K_RAM, ram).putExtra(FloatMon.K_TEMP, temp).putExtra(FloatMon.K_FPS, fps)
            .putExtra("root", vm.rootMode)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        on = true
    }
    fun stop() { ctx.stopService(Intent(ctx, FloatMonService::class.java)); on = false }

    @Composable
    fun Opt(label: String, v: Boolean, needRoot: Boolean, set: (Boolean) -> Unit) = ListItem(
        headlineContent = { Text(label) },
        supportingContent = if (needRoot) { { Text(tr("Needs root mode", "محتاج وضع الروت")) } } else null,
        trailingContent = { Switch(checked = v, onCheckedChange = set, enabled = !on) },
    )

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            tr(
                "A small box over every app. Drag it to move. Changing the options needs the monitor to be off.",
                "مربع صغير فوق كل التطبيقات. اسحبه عشان تحرّكه. تغيير الخيارات محتاج المراقب يكون مطفي.",
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Opt("RAM", ram, false) { ram = it; save(FloatMon.K_RAM, it) }
        Opt(tr("Temperature", "الحرارة"), temp, false) { temp = it; save(FloatMon.K_TEMP, it) }
        Opt("CPU", cpu, true) { cpu = it; save(FloatMon.K_CPU, it) }
        Opt("FPS", fps, true) { fps = it; save(FloatMon.K_FPS, it) }
        if (!vm.rootMode) {
            Text(
                tr("Root mode is off: only RAM and battery temperature will show.", "وضع الروت مطفي: هيظهر الرام وحرارة البطارية بس."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )
        }
        if (!canDraw) {
            Text(tr("Needs the \"Display over other apps\" permission. Turning it on opens that setting.", "محتاج صلاحية \"العرض فوق التطبيقات الأخرى\". التشغيل هيفتح الإعداد ده."), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (on) tr("Running", "شغّال") else tr("Stopped", "واقف"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (on) Button(onClick = { stop() }) { Text(tr("Turn off", "اطفي")) }
            else Button(onClick = { start() }, enabled = cpu || ram || temp || fps) { Text(tr("Turn on", "شغّل")) }
        }
        Text(
            tr(
                "FPS is measured from the layer of the app on screen and refreshes every few seconds; it can show - on some ROMs. On Android 13+ allow notifications so the Stop button is visible.",
                "الـ FPS بيتقاس من طبقة التطبيق اللي على الشاشة وبيتحدّث كل كام ثانية، وممكن يظهر - على بعض الرومات. على أندرويد 13+ اسمح بالإشعارات عشان زرار الإيقاف يبان.",
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
