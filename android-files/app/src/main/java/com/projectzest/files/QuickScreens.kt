@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.projectzest.files.QuickSys.RebootMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val quickDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

internal fun quickTitle(s: Sub): String = when (s) {
    Sub.REBOOT -> tr("Reboot menu", "قايمة إعادة التشغيل")
    Sub.PROPS -> tr("System properties", "خصائص النظام")
    Sub.ART -> tr("ART and cache", "ART والكاش")
    Sub.PROCS -> tr("Processes", "العمليات")
    Sub.KERNEL -> tr("Kernel", "الكيرنل")
    Sub.THERMAL -> tr("Temperatures", "درجات الحرارة")
    Sub.DISPLAY -> tr("Display tools", "أدوات الشاشة")
    Sub.SECURITY -> tr("Security and integrity", "الأمان وسلامة الجهاز")
    Sub.CRASHES -> tr("Crash logs", "سجلات الكراش")
    else -> ""
}

// ============================================================================ reboot menu

private fun rebootTitle(m: RebootMode): String = when (m) {
    RebootMode.REBOOT -> tr("Reboot", "ريستارت")
    RebootMode.SOFT -> tr("Soft reboot (Android only)", "سوفت ريبوت (أندرويد بس)")
    RebootMode.SYSTEMUI -> tr("Restart System UI", "إعادة تشغيل SystemUI")
    RebootMode.RECOVERY -> tr("Reboot to recovery", "ريستارت للريكفري")
    RebootMode.BOOTLOADER -> tr("Reboot to bootloader", "ريستارت للبوتلودر")
    RebootMode.DOWNLOAD -> tr("Reboot to Download mode", "ريستارت لوضع Download")
    RebootMode.POWEROFF -> tr("Power off", "إيقاف التشغيل")
}

private fun rebootHint(m: RebootMode): String = when (m) {
    RebootMode.REBOOT -> tr("Normal restart", "ريستارت عادي")
    RebootMode.SOFT -> tr("Restarts the Android framework, much faster than a full reboot", "بيعيد تشغيل إطار أندرويد، أسرع بكتير من ريستارت كامل")
    RebootMode.SYSTEMUI -> tr("Fixes a stuck status bar or lock screen", "بيصلّح شريط الحالة أو شاشة القفل لو علقت")
    RebootMode.RECOVERY -> tr("For flashing zips or wiping", "للفلاش أو مسح البيانات")
    RebootMode.BOOTLOADER -> tr("Fastboot mode", "وضع fastboot")
    RebootMode.DOWNLOAD -> tr("Samsung Odin mode", "وضع Odin بتاع سامسونج")
    RebootMode.POWEROFF -> tr("Turns the phone off", "بيقفل الموبايل")
}

private fun rebootIcon(m: RebootMode): ImageVector = when (m) {
    RebootMode.REBOOT -> Icons.Rounded.RestartAlt
    RebootMode.SOFT -> Icons.Rounded.Refresh
    RebootMode.SYSTEMUI -> Icons.Rounded.Smartphone
    RebootMode.RECOVERY -> Icons.Rounded.Build
    RebootMode.BOOTLOADER -> Icons.Rounded.Usb
    RebootMode.DOWNLOAD -> Icons.Rounded.Download
    RebootMode.POWEROFF -> Icons.Rounded.PowerSettingsNew
}

@Composable
internal fun RebootScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<RebootMode?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(RebootMode.entries.toList()) { m ->
            ListItem(
                headlineContent = { Text(rebootTitle(m)) },
                supportingContent = { Text(rebootHint(m), style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(rebootIcon(m), null) },
                modifier = Modifier.clickable { pending = m },
            )
        }
    }
    pending?.let { m ->
        Confirm(
            rebootTitle(m) + "?\n\n" + rebootHint(m),
            {
                pending = null
                toolOp(vm, scope, ctx, "reboot", m.name) {
                    Audit.add(ctx, true, "reboot-request", m.name, null)
                    QuickSys.reboot(m)
                }
            },
            { pending = null },
        )
    }
}

// ============================================================================ system properties

@Composable
internal fun PropsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var q by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
    val props by produceState<List<Pair<String, String>>?>(null, tick) { value = withContext(Dispatchers.IO) { QuickSys.props(force = tick > 0) } }
    val list = props
    Column(Modifier.fillMaxSize().padding(pad)) {
        OutlinedTextField(
            q, { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            val shown = remember(list, q) {
                list.filter { q.isBlank() || it.first.contains(q, true) || it.second.contains(q, true) }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown) { (k, v) ->
                    ListItem(
                        headlineContent = { Text(k, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(v.ifBlank { "-" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) },
                        modifier = Modifier.clickable { editing = k to v },
                    )
                }
            }
        }
    }
    editing?.let { (k, v) ->
        var nv by remember(k) { mutableStateOf(v) }
        val readOnly = k.startsWith("ro.")
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(k, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) },
            text = {
                Column {
                    OutlinedTextField(nv, { nv = it }, enabled = !readOnly, modifier = Modifier.fillMaxWidth())
                    Text(
                        when {
                            readOnly -> tr("Read-only (ro.*): setprop can't change it.", "للقراءة بس (ro.*): setprop مش هيغيّرها.")
                            !vm.rootMode -> tr("Turn on root mode to change it.", "شغّل وضع الروت عشان تغيّرها.")
                            else -> tr("Lasts until reboot unless the name starts with persist.", "بتفضل لحد الريستارت إلا لو الاسم بيبدأ بـ persist.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = vm.rootMode && !readOnly && nv != v,
                    onClick = {
                        editing = null
                        toolOp(vm, scope, ctx, "setprop", "$k=$nv", { tick++ }) { QuickSys.setProp(k, nv) }
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { clip.setText(AnnotatedString(v)); vm.message = tr("Copied", "اتنسخ") }) { Text(stringResource(R.string.copy)) }
                    TextButton(onClick = { editing = null }) { Text(stringResource(R.string.close)) }
                }
            },
        )
    }
}

// ============================================================================ ART and caches

private fun artTitle(j: QuickSys.ArtJob): String = when (j) {
    QuickSys.ArtJob.COMPILE_PROFILE -> tr("Optimize all apps (speed-profile)", "تحسين كل التطبيقات (speed-profile)")
    QuickSys.ArtJob.COMPILE_SPEED -> tr("Optimize all apps (speed, slower)", "تحسين كل التطبيقات (speed، أبطأ)")
    QuickSys.ArtJob.RESET -> tr("Reset compiled code", "إعادة ضبط الكود المترجم")
    QuickSys.ArtJob.BG_DEXOPT -> tr("Run background dexopt now", "شغّل dexopt الخلفي دلوقتي")
    QuickSys.ArtJob.TRIM_CACHES -> tr("Clear all app caches", "مسح كاش كل التطبيقات")
}

private fun artHint(j: QuickSys.ArtJob): String = when (j) {
    QuickSys.ArtJob.COMPILE_PROFILE -> tr("Best balance. Can take several minutes.", "أفضل توازن. ممكن ياخد كام دقيقة.")
    QuickSys.ArtJob.COMPILE_SPEED -> tr("Faster apps, more storage, long run.", "تطبيقات أسرع ومساحة أكتر، ووقت أطول.")
    QuickSys.ArtJob.RESET -> tr("Undoes the optimization above", "بيلغي التحسين اللي فوق")
    QuickSys.ArtJob.BG_DEXOPT -> tr("What the phone does while charging overnight", "اللي الموبايل بيعمله وهو بيشحن بالليل")
    QuickSys.ArtJob.TRIM_CACHES -> tr("Frees space, apps rebuild their cache later", "بيفضّي مساحة والتطبيقات بتبني الكاش تاني بعدين")
}

@Composable
internal fun ArtScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<QuickSys.ArtJob?>(null) }
    var output by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<QuickSys.ArtJob?>(null) }

    fun start(job: QuickSys.ArtJob) {
        if (vm.dryRun) {
            vm.message = tr("Dry-run, nothing changed: ${job.cmd}", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: ${job.cmd}")
            return
        }
        running = job
        output = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                val res = QuickSys.runArt(job)
                Audit.add(ctx, true, "art", job.cmd, if (res.ok) null else "exit ${res.code}")
                res
            }
            output = r.out.ifBlank { r.err }.ifBlank { tr("(no output)", "(مفيش مخرجات)") }.trim()
            running = null
            vm.message = if (r.ok) tr("Done", "تمّ") else ctx.getString(R.string.failed, "exit ${r.code}")
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
        if (running != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = { Shell.cancel() }) { Text(stringResource(R.string.cancel_op)) }
        }
        QuickSys.ArtJob.entries.forEach { j ->
            ListItem(
                headlineContent = { Text(artTitle(j)) },
                supportingContent = { Text(artHint(j), style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(Icons.Rounded.Speed, null) },
                modifier = Modifier.clickable(enabled = running == null) { pending = j },
            )
        }
        if (output.isNotEmpty()) {
            HorizontalDivider()
            Mono(output, Modifier.padding(12.dp), 11)
        }
    }
    pending?.let { j ->
        Confirm(artTitle(j) + "?\n\n" + artHint(j), { pending = null; start(j) }, { pending = null })
    }
}

// ============================================================================ processes

@Composable
internal fun ProcsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<QuickSys.Proc?>(null) }
    val procs by produceState<List<QuickSys.Proc>?>(null, tick, vm.rootMode) {
        value = null
        value = withContext(Dispatchers.IO) { QuickSys.procs(vm.rootMode) }
    }
    val list = procs?.filter { q.isBlank() || it.name.contains(q, true) || it.user.contains(q, true) || it.pid.toString() == q.trim() }
    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text(stringResource(R.string.search)) })
            IconButton(onClick = { tick++ }) { Icon(Icons.Rounded.Refresh, tr("Refresh", "تحديث")) }
        }
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (list.isEmpty()) Note(tr("No processes to show", "مفيش عمليات للعرض"), PaddingValues())
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list) { p ->
                ListItem(
                    headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("PID ${p.pid}  ${p.user}", style = MaterialTheme.typography.bodySmall) },
                    trailingContent = { Text(Formatter.formatFileSize(ctx, p.rssKb * 1024)) },
                    modifier = Modifier.clickable { picked = p },
                )
            }
        }
    }
    picked?.let { p ->
        fun act(action: String, block: () -> String?) {
            picked = null
            toolOp(vm, scope, ctx, action, "${p.name} (${p.pid})", { tick++ }, block)
        }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(p.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) },
            text = {
                Column {
                    Mono("PID ${p.pid}\n${p.user}\n${Formatter.formatFileSize(ctx, p.rssKb * 1024)}")
                    if (!vm.rootMode) {
                        Text(tr("Turn on root mode to act on this process.", "شغّل وضع الروت عشان تتحكم في العملية دي."), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    TextButton(enabled = vm.rootMode, onClick = { act("kill") { QuickSys.kill(p.pid, false) } }) { Text(tr("Stop (SIGTERM)", "إيقاف (SIGTERM)")) }
                    TextButton(enabled = vm.rootMode, onClick = { act("kill-9") { QuickSys.kill(p.pid, true) } }) { Text(tr("Force stop (SIGKILL)", "إيقاف إجباري (SIGKILL)")) }
                    TextButton(enabled = vm.rootMode, onClick = { act("renice") { QuickSys.renice(p.pid, 10) } }) { Text(tr("Lower priority (+10)", "أولوية أقل (+10)")) }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

// ============================================================================ kernel

@Composable
internal fun KernelScreen(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val clip = LocalClipboardManager.current
    var tick by remember { mutableStateOf(0) }
    var mode by remember { mutableStateOf("dmesg") }
    var filter by remember { mutableStateOf("") }
    val version by produceState("") { value = withContext(Dispatchers.IO) { QuickSys.kernelVersion() } }
    val text by produceState<String?>(null, tick, mode, vm.rootMode) {
        value = null
        value = withContext(Dispatchers.IO) { if (mode == "dmesg") QuickSys.dmesg(vm.rootMode) else QuickSys.modules(vm.rootMode) }
    }
    ToolFrame(vm, snackbar, quickTitle(Sub.KERNEL), actions = {
        IconButton(onClick = { tick++ }) { Icon(Icons.Rounded.Refresh, tr("Refresh", "تحديث")) }
        IconButton(enabled = text != null, onClick = { clip.setText(AnnotatedString(text.orEmpty())); vm.message = tr("Copied", "اتنسخ") }) { Icon(Icons.Rounded.ContentCopy, tr("Copy", "نسخ")) }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (version.isNotBlank()) Mono(version, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), 10)
            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = mode == "dmesg", onClick = { mode = "dmesg" }, label = { Text("dmesg") }) }
                item { FilterChip(selected = mode == "modules", onClick = { mode = "modules" }, label = { Text(tr("Modules (lsmod)", "الموديولات (lsmod)")) }) }
            }
            OutlinedTextField(
                filter, { filter = it }, singleLine = true, placeholder = { Text(tr("Filter lines", "فلتر السطور")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            val t = text
            if (t == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                val lines = remember(t, filter) { t.lineSequence().filter { filter.isBlank() || it.contains(filter, true) }.toList().takeLast(1500) }
                if (lines.isEmpty()) Note(tr("Nothing to show (dmesg usually needs root)", "مفيش حاجة تتعرض (dmesg غالبًا بيحتاج روت)"), PaddingValues())
                else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) { items(lines) { Mono(it, Modifier.padding(vertical = 1.dp), 11) } }
            }
        }
    }
}

// ============================================================================ temperatures

@Composable
internal fun ThermalScreen(vm: FilesViewModel, pad: PaddingValues) {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3000); tick++ } }
    val temps by produceState<List<QuickSys.Temp>?>(null, tick, vm.rootMode) { value = withContext(Dispatchers.IO) { QuickSys.thermal(vm.rootMode) } }
    val list = temps
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
    if (list.isEmpty()) { Note(tr("No readable sensors. Try root mode.", "مفيش حساسات تتقرا. جرّب وضع الروت."), pad); return }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { t ->
            ListItem(
                headlineContent = { Text(t.name) },
                trailingContent = {
                    Text(
                        "%.1f °C".format(Locale.US, t.celsius),
                        color = if (t.celsius >= 45.0) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                },
            )
        }
    }
}

// ============================================================================ display tools

private class DisplayTrial(val kind: String, val previous: String?)

@Composable
internal fun DisplayScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val info by produceState<QuickSys.DisplayInfo?>(null, tick) { value = withContext(Dispatchers.IO) { QuickSys.display() } }
    val anim by produceState("1.0", tick) { value = withContext(Dispatchers.IO) { QuickSys.animScale() } }
    var dens by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("") }
    var trial by remember { mutableStateOf<DisplayTrial?>(null) }
    var left by remember { mutableStateOf(15) }
    val d = info
    if (d == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }

    fun tryChange(kind: String, previous: String?, label: String, block: () -> String?) {
        if (vm.dryRun) {
            vm.message = tr("Dry-run, nothing changed: $label", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: $label")
            return
        }
        scope.launch {
            val e = withContext(Dispatchers.IO) { block().also { Audit.add(ctx, true, "wm-$kind", label, it) } }
            if (e != null) vm.message = ctx.getString(R.string.failed, e)
            else { left = 15; trial = DisplayTrial(kind, previous); tick++ }
        }
    }

    fun tryDensity(dpi: Int) = tryChange("density", d.overrideDensity?.toString(), "$dpi dpi") { QuickSys.setDensity(dpi) }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
        ListItem(
            headlineContent = { Text("${d.density ?: "?"} dpi") },
            supportingContent = { Text(tr("Density. Default: ${d.physDensity ?: "?"} dpi", "الكثافة. الافتراضي: ${d.physDensity ?: "?"} dpi")) },
        )
        ListItem(
            headlineContent = { Text(d.size ?: "?") },
            supportingContent = { Text(tr("Resolution. Default: ${d.physSize ?: "?"}", "الدقة. الافتراضي: ${d.physSize ?: "?"}")) },
        )
        HorizontalDivider()
        val phys = d.physDensity
        if (phys != null) {
            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                items(listOf(0.8, 0.9, 1.1, 1.2)) { f ->
                    val v = (phys * f).roundToInt()
                    FilterChip(selected = d.density == v, onClick = { tryDensity(v) }, label = { Text("$v") })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(dens, { dens = it.filter(Char::isDigit) }, singleLine = true, modifier = Modifier.weight(1f), label = { Text(tr("Density (120-800)", "الكثافة (120-800)")) })
            Button(enabled = dens.toIntOrNull() != null, onClick = { dens.toIntOrNull()?.let { tryDensity(it) } }, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.apply)) }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(size, { size = it.trim() }, singleLine = true, modifier = Modifier.weight(1f), label = { Text(tr("Resolution, e.g. 1080x2340", "الدقة، مثلًا 1080x2340")) })
            Button(
                enabled = QuickSys.validSize(size),
                onClick = { tryChange("size", d.overrideSize, size) { QuickSys.setSize(size) } },
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(stringResource(R.string.apply)) }
        }
        Button(
            onClick = {
                toolOp(vm, scope, ctx, "wm-reset", "density + size", { tick++ }) {
                    QuickSys.resetDensity() ?: QuickSys.resetSize()
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(tr("Reset density and resolution", "رجّع الكثافة والدقة للافتراضي")) }
        HorizontalDivider(Modifier.padding(top = 12.dp))
        ListItem(
            headlineContent = { Text(tr("Animation speed", "سرعة الأنيميشن")) },
            supportingContent = { Text(tr("Current: ${anim}x. 0 turns animations off.", "الحالي: ${anim}x. صفر بيطفي الأنيميشن.")) },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            items(QuickSys.ANIM_VALUES) { v ->
                FilterChip(
                    selected = anim.toFloatOrNull() == v.toFloat(),
                    onClick = { toolOp(vm, scope, ctx, "anim-scale", v, { tick++ }) { QuickSys.setAnimScale(v) } },
                    label = { Text("${v}x") },
                )
            }
        }
    }

    trial?.let { t ->
        LaunchedEffect(t) {
            left = 15
            while (left > 0) { delay(1000); left-- }
            withContext(Dispatchers.IO) { QuickSys.revertDisplay(t.kind, t.previous) }
            trial = null
            tick++
        }
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Keep this setting?", "تخلّي الإعداد ده؟")) },
            text = { Text(tr("Going back to the old value in $left s if you do nothing.", "هيرجع للقيمة القديمة بعد $left ثانية لو ما عملتش حاجة.")) },
            confirmButton = { TextButton(onClick = { trial = null }) { Text(tr("Keep", "خليه")) } },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { QuickSys.revertDisplay(t.kind, t.previous) }
                        trial = null
                        tick++
                    }
                }) { Text(tr("Revert now", "رجّعه دلوقتي")) }
            },
        )
    }
}

// ============================================================================ security status

@Composable
internal fun SecurityScreen(vm: FilesViewModel, pad: PaddingValues) {
    val clip = LocalClipboardManager.current
    val rows by produceState<List<QuickSys.SecRow>?>(null) { value = withContext(Dispatchers.IO) { Integrity.rows() } }
    val list = rows
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
    if (list.isEmpty()) { Note(tr("Could not read the security properties", "مقدرتش أقرا خصائص الأمان"), pad); return }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { r ->
            val color = when (r.level) {
                QuickSys.Level.OK -> MaterialTheme.colorScheme.primary
                QuickSys.Level.WARN -> MaterialTheme.colorScheme.error
                QuickSys.Level.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val icon = when (r.level) {
                QuickSys.Level.OK -> Icons.Rounded.CheckCircle
                QuickSys.Level.WARN -> Icons.Rounded.Warning
                QuickSys.Level.INFO -> Icons.Rounded.Info
            }
            ListItem(
                headlineContent = { Text(r.value) },
                supportingContent = { Text(r.label, style = MaterialTheme.typography.bodySmall) },
                leadingContent = { Icon(icon, null, tint = color) },
                modifier = Modifier.clickable { clip.setText(AnnotatedString(r.value)); vm.message = tr("Copied", "اتنسخ") },
            )
        }
    }
}

// ============================================================================ crash logs

@Composable
internal fun CrashScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by produceState<List<QuickSys.CrashFile>?>(null) { value = withContext(Dispatchers.IO) { QuickSys.crashFiles() } }
    val list = files
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    if (list.isEmpty()) { Note(tr("No crash or ANR files found", "مفيش ملفات كراش أو ANR"), pad); return@NeedRoot }
    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        items(list) { f ->
            val name = f.path.substringAfterLast('/')
            ListItem(
                headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text("${f.kind}  ${quickDate.format(Date(f.modifiedMs))}  ${Formatter.formatFileSize(ctx, f.size)}", style = MaterialTheme.typography.bodySmall)
                },
                leadingContent = { Icon(Icons.Rounded.Warning, null) },
                modifier = Modifier.clickable {
                    scope.launch {
                        val text = withContext(Dispatchers.IO) { QuickSys.readCrash(f.path) }
                        val sum = QuickSys.summarizeCrash(text)
                        val head = if (sum.isEmpty()) "" else tr("== Summary ==", "== ملخص ==") + "\n" + sum.joinToString("\n") + "\n\n== Full ==\n"
                        vm.viewer = TextViewState(name, head + text)
                    }
                },
            )
        }
    }
}
