@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun easy6Title(s: Sub): String = when (s) {
    Sub.CLEAN -> tr("Deep cleaner", "منظّف عميق")
    Sub.WIZARD -> tr("Pre / post flash wizard", "معالج ما قبل وبعد الفلاش")
    Sub.BOOTGUARD -> tr("Bootloop protection", "حماية bootloop")
    Sub.TILES -> tr("Quick Settings tiles", "أزرار Quick Settings")
    else -> ""
}

@Composable
private fun Hint6(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ============================================================================ 28: deep cleaner

@Composable
internal fun CleanScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var off by remember { mutableStateOf(setOf<String>()) }   // paths the person unticked
    var trim by remember { mutableStateOf(vm.rootMode) }
    var confirm by remember { mutableStateOf(false) }
    val found by produceState<List<DeepClean.Item>?>(null, tick, vm.rootMode) {
        value = null
        value = withContext(Dispatchers.IO) { DeepClean.scan(vm.rootMode) }
    }
    val list = found
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
    val shown = list.filter { !DeepClean.excluded(it.path, vm.cleanKeep) }
    val chosen = shown.filter { it.path !in off }

    fun size(kb: Long) = Formatter.formatFileSize(ctx, kb * 1024)

    Column(Modifier.fillMaxSize().padding(pad)) {
        ScheduleCard(vm)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("${size(DeepClean.total(chosen))} selected of ${size(DeepClean.total(shown))}", "${size(DeepClean.total(chosen))} محدد من ${size(DeepClean.total(shown))}"), style = MaterialTheme.typography.titleMedium)
            if (!vm.rootMode) Hint6(tr("Without root only shared-storage caches are found. Turn on root mode for every app's cache, /data/local/tmp and crash logs.", "من غير روت بيلاقي كاش التخزين المشترك بس. شغّل وضع الروت لكاش كل التطبيقات و/data/local/tmp وسجلات الكراش."))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = trim, enabled = vm.rootMode, onCheckedChange = { trim = it })
                Spacer(Modifier.width(8.dp))
                Text(tr("Run fstrim afterwards", "شغّل fstrim بعدها"), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (shown.isEmpty()) Note(tr("Nothing to clean", "مفيش حاجة تتنضف"), PaddingValues())
        LazyColumn(Modifier.weight(1f)) {
            for (kind in DeepClean.Kind.entries) {
                val rows = shown.filter { it.kind == kind }
                if (rows.isEmpty()) continue
                item {
                    Text(
                        when (kind) {
                            DeepClean.Kind.CACHE -> tr("App caches", "كاش التطبيقات")
                            DeepClean.Kind.TMP -> tr("Leftovers in /data/local/tmp", "بقايا في /data/local/tmp")
                            DeepClean.Kind.THUMBS -> tr("Thumbnails", "الصور المصغّرة")
                            DeepClean.Kind.CRASH -> tr("Crash and ANR logs", "سجلات الكراش وANR")
                        } + "  ·  " + size(DeepClean.total(rows)),
                        Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(rows, key = { it.path }) { it0 ->
                    ListItem(
                        headlineContent = { Mono(DeepClean.keepKey(it0.path), size = 12) },
                        supportingContent = { Text(size(it0.kb), style = MaterialTheme.typography.bodySmall) },
                        leadingContent = {
                            Checkbox(checked = it0.path !in off, onCheckedChange = { on -> off = if (on) off - it0.path else off + it0.path })
                        },
                        trailingContent = {
                            TextButton(onClick = { vm.saveCleanKeep((vm.cleanKeep + DeepClean.keepKey(it0.path)).distinct()) }) { Text(tr("Keep", "استثناء")) }
                        },
                    )
                }
            }
            if (vm.cleanKeep.isNotEmpty()) {
                item { Text(tr("Never cleaned", "مش بتتنضف أبدًا"), Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp), style = MaterialTheme.typography.titleSmall) }
                items(vm.cleanKeep, key = { "k$it" }) { k ->
                    ListItem(
                        headlineContent = { Mono(k, size = 12) },
                        trailingContent = { TextButton(onClick = { vm.saveCleanKeep(vm.cleanKeep - k) }) { Text(tr("Remove", "شيل")) } },
                    )
                }
            }
            item {
                TextButton(onClick = { vm.sub = Sub.STORAGE }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(tr("Big files and duplicates: open storage analysis", "ملفات كبيرة ومكررة: افتح تحليل التخزين"))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { tick++ }) { Text(tr("Scan again", "افحص تاني")) }
            Button(enabled = chosen.isNotEmpty(), onClick = { confirm = true }, modifier = Modifier.weight(1f)) {
                Text(tr("Clean ${size(DeepClean.total(chosen))}", "نضّف ${size(DeepClean.total(chosen))}"))
            }
        }
    }
    if (confirm) {
        Confirm(
            tr("Delete the contents of ${chosen.size} items? Apps rebuild their caches, but crash logs and /data/local/tmp files are gone for good.",
                "تمسح محتوى ${chosen.size} عنصر؟ التطبيقات بتعيد بناء الكاش، بس سجلات الكراش وملفات /data/local/tmp بتروح نهائي."),
            {
                confirm = false
                val items = chosen
                val doTrim = trim && vm.rootMode
                if (vm.rootMode) {
                    toolOp(vm, scope, ctx, "deep-clean", "${items.size} items", { tick++ }) { DeepClean.clean(items, doTrim) }
                } else {
                    scope.launch {
                        val cmd = DeepClean.command(items, false)
                        withContext(Dispatchers.IO) { if (cmd != null) Shell.run(cmd, false); Audit.add(ctx, false, "deep-clean", "${items.size} items", null) }
                        vm.message = tr("Done", "تمّ")
                        tick++
                    }
                }
            },
            { confirm = false },
        )
    }
}

// ============================================================================ 72: pre / post flash wizard

@Composable
internal fun WizardScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val phase = FlashWizard.phaseOf(vm.wizardPhase)
    val (done, total) = FlashWizard.progress(vm.wizardDone, phase)
    val next = FlashWizard.nextStep(vm.wizardDone, phase)
    var confirmRedisable by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = phase == FlashWizard.Phase.PRE, onClick = { vm.saveWizardPhase("PRE") }, label = { Text(tr("Before flashing", "قبل الفلاش")) })
            FilterChip(selected = phase == FlashWizard.Phase.POST, onClick = { vm.saveWizardPhase("POST") }, label = { Text(tr("After flashing", "بعد الفلاش")) })
        }
        Text(tr("$done of $total steps done", "$done من $total خطوة خلصت"), style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        Hint6(tr("Each step opens the tool that does it. Tick it when finished. Ticks are remembered until you reset.", "كل خطوة بتفتح الأداة اللي بتعملها. علّم عليها لما تخلص. العلامات بتتحفظ لحد ما تعمل إعادة ضبط."))

        FlashWizard.steps(phase).forEach { s ->
            val checked = s.id in vm.wizardDone
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = checked, onCheckedChange = { vm.saveWizardDone(FlashWizard.toggle(vm.wizardDone, s.id)) })
                    Column(Modifier.weight(1f)) {
                        Text(tr(s.en, s.ar), style = MaterialTheme.typography.bodyMedium)
                        if (s == next) Text(tr("Next", "الجاي"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    when {
                        s.id == "pre-disabled" -> TextButton(onClick = {
                            toolOp(vm, scope, ctx, "wizard-save-disabled", "list") {
                                FlashWizard.saveDisabled(vm.base).second
                            }
                        }) { Text(tr("Save list", "احفظ القائمة")) }
                        s.id == "post-disabled" -> TextButton(onClick = { confirmRedisable = true }) { Text(tr("Disable again", "عطّل تاني")) }
                        s.tool != null -> TextButton(onClick = { vm.sub = s.tool }) { Text(tr("Open", "افتح")) }
                    }
                }
            }
        }
        TextButton(onClick = { vm.saveWizardDone(vm.wizardDone.filter { id -> FlashWizard.STEPS.firstOrNull { it.id == id }?.phase != phase }) }) {
            Text(tr("Reset this list", "صفّر القائمة دي"))
        }
    }
    if (confirmRedisable) {
        Confirm(
            tr("Disable the apps from the saved list again?", "تعطّل التطبيقات من القائمة المحفوظة تاني؟"),
            {
                confirmRedisable = false
                toolOp(vm, scope, ctx, "wizard-redisable", "saved list") {
                    FlashWizard.reapplyDisabled(vm.base).second
                }
            },
            { confirmRedisable = false },
        )
    }
}

// ============================================================================ 9: bootloop protection

@Composable
internal fun BootGuardScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var limit by remember { mutableStateOf(3) }
    var confirm by remember { mutableStateOf(false) }
    val st by produceState<BootGuard.Status?>(null, tick) { value = withContext(Dispatchers.IO) { BootGuard.status() } }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint6(
            tr("Counts every boot that did not finish. After the chosen number in a row, the newest Magisk module is switched off, and so are the Zest hosts and bind-mount boot scripts. The counter goes back to 0 once the system has run for about 30 seconds.",
                "بيعدّ كل إقلاع ما خلصش. بعد العدد المختار ورا بعض، بيقفل أحدث وحدة Magisk وسكربتات hosts وbind mounts بتاعة Zest. العدّاد بيرجع 0 لما النظام يشتغل حوالي 30 ثانية."),
        )
        Hint6(tr("It cannot help when the phone fails before Magisk loads (the logo loops before any module). Keep a recovery and a boot.img backup.", "ما ينفعش لو الموبايل بيفشل قبل ما Magisk يشتغل (اللوجو بيلف قبل أي وحدة). خلّي ريكفري ونسخة boot.img."))
        val s = st
        if (s == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            Text(
                if (s.installed) tr("Active. Unfinished boots now: ${s.count}", "شغّال. إقلاعات ما خلصتش دلوقتي: ${s.count}") else tr("Not installed", "مش متسطّب"),
                style = MaterialTheme.typography.titleMedium,
                color = if (s.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(tr("Disable after how many failed boots", "عطّل بعد كام إقلاع فاشل"), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BootGuard.LIMITS.forEach { n -> FilterChip(selected = limit == n, onClick = { limit = n }, label = { Text("$n") }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { confirm = true }) { Text(if (s.installed) tr("Update", "حدّث") else tr("Install", "سطّب")) }
                OutlinedButton(enabled = s.installed, onClick = { toolOp(vm, scope, ctx, "bootguard-remove", "", { tick++ }) { BootGuard.remove() } }) { Text(tr("Remove", "شيل")) }
                TextButton(enabled = s.installed, onClick = { toolOp(vm, scope, ctx, "bootguard-reset", "", { tick++ }) { BootGuard.resetCounter() } }) { Text(tr("Reset counter", "صفّر العدّاد")) }
            }
            if (s.log.isNotEmpty()) {
                Text(tr("Modules it disabled", "الوحدات اللي قفلها"), style = MaterialTheme.typography.titleSmall)
                s.log.forEach { Mono(it, size = 11) }
                Hint6(tr("To use a module again, enable it in the Modules tool.", "لو عايز تستخدم وحدة تاني فعّلها من أداة الموديولات."))
            }
        }
    }
    if (confirm) {
        Confirm(
            tr("Install the boot guard with a limit of $limit? Test it carefully: if something is wrong with the script, remove it from recovery (/data/adb/post-fs-data.d/zest-bootguard.sh).",
                "تسطّب الحماية بحد $limit؟ جرّبها بحذر: لو فيه مشكلة في السكربت امسحه من الريكفري (/data/adb/post-fs-data.d/zest-bootguard.sh)."),
            { confirm = false; toolOp(vm, scope, ctx, "bootguard-install", "limit $limit", { tick++ }) { BootGuard.install(limit, ctx.cacheDir) } },
            { confirm = false },
        )
    }
}

// ============================================================================ 27: quick settings tiles

@Composable
internal fun TilesScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint6(
            tr("Each tile runs one root command when tapped. Add them from the quick settings panel: edit, then drag Zest 1, 2 or 3 in. A risky command asks for confirmation first.",
                "كل زر بينفّذ أمر روت واحد لما تضغط عليه. ضيفهم من لوحة الإعدادات السريعة: تعديل، وبعدين اسحب Zest 1 أو 2 أو 3. الأمر الخطر بيطلب تأكيد الأول."),
        )
        repeat(QuickTiles.SLOTS) { i ->
            val saved = QuickTiles.parse(vm.tiles.getOrNull(i))
            var label by remember(vm.tiles.getOrNull(i)) { mutableStateOf(saved?.label ?: "") }
            var cmd by remember(vm.tiles.getOrNull(i)) { mutableStateOf(saved?.command ?: "") }
            val tile = QuickTiles.Tile(label.trim(), cmd.trim())
            val problem = if (label.isBlank() && cmd.isBlank()) null else QuickTiles.problem(tile)
            val risk = if (cmd.isBlank()) null else CommandGuard.assess(cmd)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Zest ${i + 1}", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(label, { label = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Name on the tile", "الاسم على الزر")) })
                    OutlinedTextField(cmd, { cmd = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Root command", "أمر الروت")) })
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    risk?.let { Text(tr(it.en, it.ar), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = label.isNotBlank() && cmd.isNotBlank() && problem == null, onClick = {
                            vm.saveTile(i, QuickTiles.serialize(tile)); vm.message = tr("Saved", "اتحفظ")
                        }) { Text(tr("Save", "احفظ")) }
                        OutlinedButton(enabled = problem == null && cmd.isNotBlank() && risk == null, onClick = {
                            toolOp(vm, scope, ctx, "tile-test", tile.label) { Shell.run(tile.command, true).errText() }
                        }) { Text(tr("Test", "جرّب")) }
                        TextButton(enabled = saved != null, onClick = { vm.saveTile(i, "") }) { Text(tr("Clear", "امسح")) }
                    }
                }
            }
        }
    }
}
