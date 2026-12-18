@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun easy4Title(s: Sub): String = when (s) {
    Sub.ROMCMP -> tr("ROM version compare", "مقارنة نسخ الروم")
    Sub.VAULT -> tr("Encrypted vault", "خزنة مشفرة")
    Sub.BOOTTIME -> tr("Boot time analyzer", "محلل وقت الإقلاع")
    Sub.DEBLOAT -> tr("Samsung debloater", "إزالة تطبيقات سامسونج الزائدة")
    Sub.CHARGEMON -> tr("Charging monitor", "مراقب الشحن")
    else -> ""
}

private fun now() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

// ============================================================================ 23: ROM version compare

@Composable
internal fun RomCompareScreen(vm: FilesViewModel, pad: PaddingValues) {
    val scope = rememberCoroutineScope()
    var dir by remember { mutableStateOf("/system") }
    var label by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var older by remember { mutableStateOf<File?>(null) }
    var newer by remember { mutableStateOf<File?>(null) }
    var diff by remember { mutableStateOf<SysHash.Diff?>(null) }
    val clip = LocalClipboardManager.current
    val files = remember(tick) { RomCompare.manifests(vm.base) }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("1. Make a manifest (list of file hashes) of /system on this ROM, and of an unpacked folder of the other ROM. 2. Pick an older and a newer manifest and compare.",
                "1. اعمل manifest (قائمة hash للملفات) لـ /system على الروم دي، ولمجلد مفكوك من الروم التانية. 2. اختار manifest أقدم وأحدث وقارن."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(dir, { dir = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Folder", "المجلد")) })
        OutlinedTextField(label, { label = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Name, e.g. rom-v1", "الاسم، مثلًا rom-v1")) })
        Button(enabled = !busy && label.isNotBlank() && safePath(dir.trim()), onClick = {
            busy = true
            scope.launch {
                val e = withContext(Dispatchers.IO) { RomCompare.create(dir.trim(), label, vm.base, vm.rootMode) }
                busy = false
                tick++
                vm.message = e ?: tr("Manifest saved", "اتحفظ الـ manifest")
            }
        }) { Text(tr("Create manifest", "اعمل manifest")) }
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(tr("Hashing files, this can take a few minutes...", "بحسب hash للملفات، ممكن ياخد كام دقيقة..."), style = MaterialTheme.typography.bodySmall)
        }
        Text(tr("Saved manifests", "الـ manifests المحفوظة"), style = MaterialTheme.typography.titleSmall)
        if (files.isEmpty()) Text(tr("None yet", "لسه مفيش"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        files.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(f.name.removeSuffix(".txt"), Modifier.weight(1f), size = 12)
                TextButton(onClick = { older = f; diff = null }) { Text(if (older == f) tr("older ✓", "الأقدم ✓") else tr("older", "الأقدم")) }
                TextButton(onClick = { newer = f; diff = null }) { Text(if (newer == f) tr("newer ✓", "الأحدث ✓") else tr("newer", "الأحدث")) }
                TextButton(onClick = {
                    scope.launch { withContext(Dispatchers.IO) { f.delete() }; if (older == f) older = null; if (newer == f) newer = null; tick++ }
                }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
        Button(enabled = !busy && older != null && newer != null && older != newer, onClick = {
            busy = true
            scope.launch {
                diff = withContext(Dispatchers.IO) {
                    RomCompare.compare(RomCompare.parse(older!!.readText()), RomCompare.parse(newer!!.readText()))
                }
                busy = false
            }
        }) { Text(tr("Compare", "قارن")) }
        diff?.let { d ->
            Text(RomCompare.summary(d), style = MaterialTheme.typography.titleSmall)
            PathList(tr("Changed", "اتغيّر"), d.changed.take(200), true)
            PathList(tr("Added in the newer one", "اتضاف في الأحدث"), d.added.take(200), false)
            PathList(tr("Removed from the newer one", "اتشال من الأحدث"), d.missing.take(200), true)
            TextButton(onClick = { clip.setText(AnnotatedString(RomCompare.report(d))); vm.message = tr("Report copied", "التقرير اتنسخ") }) {
                Text(tr("Copy full report", "انسخ التقرير كامل"))
            }
        }
    }
}

// ============================================================================ 70: encrypted vault

@Composable
internal fun VaultScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf(vm.path) }
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(encrypt: Boolean) {
        val src = File(path.trim())
        val chars = pw.toCharArray()
        busy = true
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                val e = if (encrypt) Vault.encryptPath(src, chars, File(ctx.cacheDir, "vault")) else Vault.decryptPath(src, chars)
                chars.fill('\u0000')
                Audit.add(ctx, false, if (encrypt) "vault-encrypt" else "vault-decrypt", src.name, e)
                e
            }
            busy = false
            vm.message = err ?: if (encrypt) tr("Encrypted: ${Vault.encryptedName(src).name}", "اتشفّر: ${Vault.encryptedName(src).name}")
            else tr("Decrypted: ${Vault.decryptedName(src).name}", "اتفك: ${Vault.decryptedName(src).name}")
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("AES-256-GCM with a key made from your password (PBKDF2). The password is never saved, so a lost password cannot be recovered. The original file is not deleted. A folder is zipped first.",
                "تشفير AES-256-GCM بمفتاح مشتق من كلمة المرور (PBKDF2). الكلمة مش بتتخزن، فلو ضاعت مفيش استرجاع. الملف الأصلي مش بيتمسح. المجلد بيتضغط الأول."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("File or folder path", "مسار ملف أو مجلد")) })
        OutlinedTextField(
            pw, { pw = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
            label = { Text(tr("Password (8+ characters)", "كلمة المرور (8 حروف+)")) },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && path.isNotBlank() && pw.length >= 8, onClick = { run(true) }) { Text(tr("Encrypt", "شفّر")) }
            OutlinedButton(enabled = !busy && path.endsWith(".zvt") && pw.isNotEmpty(), onClick = { run(false) }) { Text(tr("Decrypt (.zvt)", "فك التشفير (.zvt)")) }
        }
    }
}

// ============================================================================ 33: boot time analyzer

@Composable
internal fun BootTimeScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<BootTime.Report?>(null) }
    val before = vm.bootRuns.firstNotNullOfOrNull { BootTime.parseRun(it) }
    val change = report?.let { r -> before?.let { b -> BootTime.compare(b, BootTime.parseRun(BootTime.serializeRun("now", r))!!) } }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch { report = withContext(Dispatchers.IO) { BootTime.analyze(true) }; busy = false }
            }) { Text(tr("Analyze this boot", "حلّل الإقلاع ده")) }
            OutlinedButton(enabled = report != null, onClick = {
                report?.let { vm.saveBootRuns((listOf(BootTime.serializeRun(now(), it)) + vm.bootRuns).take(10)); vm.message = tr("Saved for comparison", "اتحفظ للمقارنة") }
            }) { Text(tr("Save for comparison", "احفظ للمقارنة")) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val r = report
        if (r == null) {
            if (!busy) Text(
                tr("Reads the init lines from the kernel log: when boot finished and which init commands were slow. Save a run, change something, reboot, analyze again and compare.",
                    "بيقرا سطور init من سجل الكيرنل: امتى خلص الإقلاع وأي أوامر init كانت بطيئة. احفظ نتيجة، غيّر حاجة، اعمل ريستارت، حلّل تاني وقارن."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val done = r.bootCompleted
            if (done == null && r.slow.isEmpty() && r.services.isEmpty()) {
                Text(tr("No init lines found. The kernel log may have rotated since boot.", "مفيش سطور init. ممكن سجل الكيرنل اتمسح من بعد الإقلاع."))
            }
            if (done != null) Text(tr("Boot completed at %.1f s".format(Locale.US, done), "الإقلاع خلص عند %.1f ثانية".format(Locale.US, done)), style = MaterialTheme.typography.titleMedium)
            change?.let { c ->
                c.bootDelta?.let { d ->
                    Text(
                        tr("Against the saved run: %+.1f s".format(Locale.US, d), "مقارنة بالمحفوظ: %+.1f ثانية".format(Locale.US, d)),
                        color = if (d > 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                c.cmdDeltas.take(8).forEach { (n, d) -> Mono(String.format(Locale.US, "%+d ms  %s", d, n), size = 11) }
            }
            if (r.slow.isNotEmpty()) {
                Text(tr("Slowest init commands", "أبطأ أوامر init"), style = MaterialTheme.typography.titleSmall)
                r.slow.take(15).forEach { (n, ms) -> Mono("$ms ms  $n", size = 11) }
            }
            if (r.services.isNotEmpty()) {
                Text(tr("${r.services.size} services started; last ones:", "${r.services.size} خدمة اشتغلت؛ آخرهم:"), style = MaterialTheme.typography.titleSmall)
                r.services.takeLast(10).forEach { (n, t) -> Mono(String.format(Locale.US, "%.1f s  %s", t, n), size = 11) }
            }
        }
    }
}

// ============================================================================ 1: Samsung debloater

@Composable
internal fun DebloatScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    val apps by produceState<List<AppRow>?>(null, tick) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val list = apps
    if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    val byPkg = list.associateBy { it.pkg }
    val shown = Debloat.LIST.filter { it.pkg in byPkg }

    Column(Modifier.fillMaxSize().padding(pad)) {
        if (shown.isEmpty()) Note(tr("None of the known Samsung packages are installed here.", "مفيش أي من حزم سامسونج المعروفة متسطّب هنا."), PaddingValues(0.dp))
        LazyColumn(Modifier.weight(1f)) {
            for (risk in Debloat.Risk.entries) {
                val rows = shown.filter { it.risk == risk }
                if (rows.isEmpty()) continue
                item {
                    Text(
                        when (risk) {
                            Debloat.Risk.SAFE -> tr("Safe to disable", "آمن للتعطيل")
                            Debloat.Risk.CAUTION -> tr("Caution: some features stop working", "حذر: بعض المزايا هتقف")
                            Debloat.Risk.KEEP -> tr("Do not touch", "لا تلمسه")
                        },
                        Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), style = MaterialTheme.typography.titleSmall,
                        color = if (risk == Debloat.Risk.KEEP) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                items(rows, key = { it.pkg }) { e ->
                    val app = byPkg[e.pkg]!!
                    ListItem(
                        headlineContent = { Text(tr(e.en, e.ar)) },
                        supportingContent = { Mono(e.pkg + if (!app.enabled) "  (off)" else "", size = 10) },
                        leadingContent = {
                            if (Debloat.canDisable(e.pkg) && app.enabled) {
                                Checkbox(checked = e.pkg in sel, onCheckedChange = { sel = if (it) sel + e.pkg else sel - e.pkg })
                            }
                        },
                        trailingContent = {
                            if (!app.enabled) TextButton(onClick = {
                                toolOp(vm, scope, ctx, "debloat-restore", e.pkg, { tick++ }) { Debloat.restore(listOf(e.pkg)) }
                            }) { Text(tr("Restore", "استرجع")) }
                        },
                    )
                }
            }
        }
        Button(enabled = sel.isNotEmpty(), onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(tr("Disable selected (${sel.size})", "عطّل المحدد (${sel.size})"))
        }
    }
    if (confirm) {
        val cautious = sel.any { Debloat.entry(it)?.risk == Debloat.Risk.CAUTION }
        Confirm(
            tr("Disable ${sel.size} apps? You can restore each one from this screen." + if (cautious) " Some of them are marked caution." else "",
                "تعطّل ${sel.size} تطبيق؟ تقدر تسترجع كل واحد من الشاشة دي." + if (cautious) " بعضهم عليه علامة حذر." else ""),
            {
                confirm = false
                val pkgs = sel.toList()
                sel = emptySet()
                toolOp(vm, scope, ctx, "debloat", "${pkgs.size} apps", { tick++ }) {
                    runCatching {
                        val dir = File(vm.base, "ZestFiles").also { it.mkdirs() }
                        File(dir, "debloat-" + now().replace(' ', '_').replace(':', '-') + ".txt").writeText(Debloat.undoNote(pkgs, now()))
                    }
                    Debloat.disable(pkgs)
                }
            },
            { confirm = false },
        )
    }
}

// ============================================================================ 75: charging current monitor

@Composable
internal fun ChargeMonScreen(vm: FilesViewModel, pad: PaddingValues) {
    var reading by remember { mutableStateOf<ChargeMon.Reading?>(null) }
    var history by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(vm.rootMode) {
        while (true) {
            val r = ChargeMon.reading(withContext(Dispatchers.IO) { BatteryInfo.read(vm.rootMode) })
            reading = r
            r.mA?.let { history = ChargeMon.push(history, it) }
            delay(1000)
        }
    }
    val r = reading
    Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (r == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
        if (r.mA == null && r.mV == null) {
            Text(tr("Could not read the battery. Try root mode.", "مقدرتش أقرا البطارية. جرّب وضع الروت."))
            return@Column
        }
        Text(r.status ?: "", style = MaterialTheme.typography.titleMedium)
        Text(r.mA?.let { "${kotlin.math.abs(it)} mA" } ?: "-", style = MaterialTheme.typography.displayMedium)
        Text(r.mV?.let { "%.2f V".format(Locale.US, it / 1000.0) } ?: "-", style = MaterialTheme.typography.titleLarge)
        r.watts?.let { Text("%.1f W".format(Locale.US, it), style = MaterialTheme.typography.titleLarge) }
        val peak = ChargeMon.peak(history)
        if (peak > 0) LinearProgressIndicator(progress = { ((r.mA?.let { kotlin.math.abs(it) } ?: 0L).toFloat() / peak).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        Text(
            tr("Peak $peak mA, average ${ChargeMon.average(history)} mA over the last ${history.size} s", "الأعلى $peak mA، المتوسط ${ChargeMon.average(history)} mA في آخر ${history.size} ثانية"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { history = emptyList() }) { Text(tr("Reset peak", "صفّر الأعلى")) }
    }
}
