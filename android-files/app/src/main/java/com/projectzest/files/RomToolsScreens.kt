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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun easy3Title(s: Sub): String = when (s) {
    Sub.HASHCHECK -> tr("System integrity check", "فحص سلامة النظام")
    Sub.ROMAUDIT -> tr("ROM security auditor", "مدقق أمان الروم")
    Sub.ZIPBUILD -> tr("Flashable zip and Magisk module", "منشئ zip قابل للتفليش ووحدة Magisk")
    Sub.WRITERS -> tr("Top storage writers", "أكثر التطبيقات كتابة على التخزين")
    else -> ""
}

@Composable
internal fun PathList(title: String, items: List<String>, bad: Boolean) {
    if (items.isEmpty()) return
    Text(
        title, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall,
        color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
    items.forEach { Mono(it, Modifier.padding(horizontal = 16.dp, vertical = 2.dp), size = 11) }
}

// ============================================================================ 24: system integrity check

@Composable
internal fun SysHashScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var busy by remember { mutableStateOf(false) }
    var diff by remember { mutableStateOf<SysHash.Diff?>(null) }
    var confirmSave by remember { mutableStateOf(false) }
    var newPath by remember { mutableStateOf("") }
    val paths = SysHash.allPaths(vm.hashFiles)
    val baseline = SysHash.parseSums(vm.hashBase)

    fun saveBaseline() {
        busy = true
        scope.launch {
            val sums = withContext(Dispatchers.IO) { SysHash.check(paths, vm.rootMode) }
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            vm.saveHashBase(SysHash.serialize(sums), time)
            withContext(Dispatchers.IO) { Audit.add(ctx, vm.rootMode, "hash-baseline", "${sums.size} files", null) }
            diff = null
            busy = false
            vm.message = tr("Baseline saved (${sums.size} files)", "اتحفظ خط الأساس (${sums.size} ملف)")
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
        Text(
            if (baseline.isEmpty()) tr("No baseline yet. Save one while the phone is in a state you trust.", "لسه مفيش خط أساس. احفظ واحد والجهاز في حالة بتثق فيها.")
            else tr("Baseline from ${vm.hashBaseTime}: ${baseline.size} files", "خط الأساس من ${vm.hashBaseTime}: ${baseline.size} ملف"),
            Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = { if (baseline.isEmpty()) saveBaseline() else confirmSave = true }) {
                Text(tr("Save baseline", "احفظ خط الأساس"))
            }
            Button(enabled = !busy && baseline.isNotEmpty(), onClick = {
                busy = true
                scope.launch {
                    val now = withContext(Dispatchers.IO) { SysHash.check(paths, vm.rootMode) }
                    diff = SysHash.compare(baseline, now)
                    busy = false
                }
            }) { Text(tr("Check now", "افحص دلوقتي")) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        if (!vm.rootMode) {
            Text(
                tr("Without root mode some files may not be readable and will show as missing.", "من غير وضع الروت ممكن ملفات متتقرأش وتظهر كأنها مفقودة."),
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        diff?.let { d ->
            Text(
                if (d.clean) tr("Nothing changed (${d.same} files match)", "مفيش حاجة اتغيّرت (${d.same} ملف مطابق)")
                else tr("Something changed", "في حاجة اتغيّرت"),
                Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium,
                color = if (d.clean) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            PathList(tr("Changed", "اتغيّر"), d.changed, true)
            PathList(tr("New since the baseline", "جديد من بعد خط الأساس"), d.added, true)
            PathList(tr("Missing now", "مفقود دلوقتي"), d.missing, true)
            if (!d.clean) {
                TextButton(onClick = { clip.setText(AnnotatedString(SysHash.report(d))); vm.message = tr("Report copied", "التقرير اتنسخ") }, Modifier.padding(horizontal = 8.dp)) {
                    Text(tr("Copy report", "انسخ التقرير"))
                }
            }
        }
        Text(tr("Watched files", "الملفات المراقبة"), Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(newPath, { newPath = it }, singleLine = true, modifier = Modifier.weight(1f), label = { Text(tr("Add a path", "ضيف مسار")) })
            Button(enabled = SysHash.validPath(newPath) && newPath.trim() !in paths, onClick = {
                vm.saveHashFiles(vm.hashFiles + newPath.trim()); newPath = ""
            }) { Text(tr("Add", "ضيف")) }
        }
        vm.hashFiles.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Mono(p, Modifier.weight(1f), size = 11)
                TextButton(onClick = { vm.saveHashFiles(vm.hashFiles - p) }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
        SysHash.DEFAULT_FILES.forEach { Mono(it, Modifier.padding(horizontal = 16.dp, vertical = 2.dp), size = 11) }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmSave) {
        Confirm(
            tr("Replace the saved baseline with the current state? Only do this when you trust the phone right now.", "تستبدل خط الأساس المحفوظ بالحالة الحالية؟ اعمل كده بس لو واثق في الجهاز دلوقتي."),
            { confirmSave = false; saveBaseline() },
            { confirmSave = false },
        )
    }
}

// ============================================================================ 34: ROM security auditor

@Composable
internal fun RomAuditScreen(vm: FilesViewModel, pad: PaddingValues) {
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var findings by remember { mutableStateOf<List<RomAudit.Finding>?>(null) }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    findings = withContext(Dispatchers.IO) { RomAudit.scan(vm.rootMode) }
                    busy = false
                }
            }) { Text(tr("Scan", "افحص")) }
            findings?.takeIf { it.isNotEmpty() }?.let { f ->
                OutlinedButton(onClick = { clip.setText(AnnotatedString(RomAudit.report(f))); vm.message = tr("Report copied", "التقرير اتنسخ") }) {
                    Text(tr("Copy report", "انسخ التقرير"))
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val list = findings
        when {
            list == null -> if (!busy) Note(
                tr("Looks for setuid files, world-writable files and risky system settings. It can take a minute.", "بيدوّر على ملفات setuid والملفات القابلة للكتابة من الجميع وإعدادات نظام خطرة. ممكن ياخد دقيقة."),
                PaddingValues(0.dp),
            )
            list.isEmpty() -> Note(tr("Nothing suspicious found", "ملقيتش حاجة مشبوهة"), PaddingValues(0.dp))
            else -> {
                val (h, w, i) = RomAudit.counts(list)
                Text(
                    tr("$h high, $w warnings, $i info", "$h خطر، $w تحذير، $i معلومة"),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.titleSmall,
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list) { f ->
                        ListItem(
                            headlineContent = { Mono(f.detail, size = 11) },
                            supportingContent = { Text(f.kind) },
                            overlineContent = {
                                Text(
                                    when (f.level) { RomAudit.Level.HIGH -> tr("High", "خطر"); RomAudit.Level.WARN -> tr("Warning", "تحذير"); RomAudit.Level.INFO -> tr("Info", "معلومة") },
                                    color = when (f.level) {
                                        RomAudit.Level.HIGH -> MaterialTheme.colorScheme.error
                                        RomAudit.Level.WARN -> MaterialTheme.colorScheme.tertiary
                                        RomAudit.Level.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================ 50 + 22: flashable zip and Magisk module

@Composable
internal fun ZipBuilderScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(ZipBuild.Kind.MAGISK) }
    var id by remember { mutableStateOf("my-mod") }
    var name by remember { mutableStateOf("My mod") }
    var version by remember { mutableStateOf("1.0") }
    var code by remember { mutableStateOf("1") }
    var author by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var files by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val meta = ZipBuild.Meta(id.trim(), name.trim(), version.trim(), code.toIntOrNull() ?: 0, author.trim(), desc.trim())
    val entries = ZipBuild.parseEntries(files)
    val problems = if (files.isBlank()) emptyList() else ZipBuild.validate(kind, meta, entries)

    fun build() {
        if (vm.dryRun) { vm.message = tr("Dry-run, nothing created", "تجربة بدون تنفيذ، مفيش حاجة اتعملت"); return }
        busy = true
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                val tmps = ArrayList<File>()
                val out = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, ZipBuild.fileName(kind, meta))
                val open: (String) -> InputStream? = { p ->
                    val f = File(p)
                    if (f.isFile && f.canRead()) f.inputStream()
                    else if (vm.rootMode) {
                        val tmp = File(ctx.cacheDir, "zipsrc_${System.nanoTime()}")
                        tmps.add(tmp)
                        val r = Shell.run("cp -f ${Shell.q(p)} ${Shell.q(tmp.absolutePath)} && chmod 644 ${Shell.q(tmp.absolutePath)}", true)
                        if (r.ok) tmp.inputStream() else null
                    } else null
                }
                val problemsNow = try {
                    out.outputStream().use { ZipBuild.build(kind, meta, entries, open, it) }
                } catch (e: Exception) {
                    listOf(e.message ?: "error")
                }
                tmps.forEach { it.delete() }
                if (problemsNow.isNotEmpty()) out.delete()
                Audit.add(ctx, vm.rootMode, "zip-build", out.name, problemsNow.firstOrNull())
                if (problemsNow.isEmpty()) tr("Created ${out.absolutePath}", "اتعمل ${out.absolutePath}") else ctx.getString(R.string.failed, problemsNow.first())
            }
            busy = false
            vm.message = msg
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(kind == ZipBuild.Kind.MAGISK, { kind = ZipBuild.Kind.MAGISK }, label = { Text(tr("Magisk module", "وحدة Magisk")) })
            FilterChip(kind == ZipBuild.Kind.RECOVERY, { kind = ZipBuild.Kind.RECOVERY }, label = { Text(tr("Recovery zip", "zip للريكفري")) })
        }
        Text(
            if (kind == ZipBuild.Kind.MAGISK) tr("Systemless: the files are layered over the system by Magisk, nothing is written to /system. Install it from the Magisk app.", "بدون تعديل /system: Magisk بيحط الملفات فوق النظام. ثبّته من تطبيق Magisk.")
            else tr("Flash from a custom recovery. The files are copied into the system partitions, so make a backup first.", "تتفلش من ريكفري معدّل. الملفات بتتنسخ لأقسام النظام، فاعمل نسخة احتياطية الأول."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(id, { id = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("ID") })
        OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Name", "الاسم")) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(version, { version = it }, singleLine = true, modifier = Modifier.weight(1f), label = { Text(tr("Version", "الإصدار")) })
            OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(9) }, singleLine = true, modifier = Modifier.weight(1f), label = { Text(tr("Version code", "رقم الإصدار")) })
        }
        OutlinedTextField(author, { author = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Author (optional)", "المطوّر (اختياري)")) })
        OutlinedTextField(desc, { desc = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Description (optional)", "الوصف (اختياري)")) })
        OutlinedTextField(
            files, { files = it }, minLines = 4, modifier = Modifier.fillMaxWidth(),
            label = { Text(tr("Files, one per line", "الملفات، واحد في كل سطر")) },
            supportingText = { Text(tr("/system/etc/hosts  or  /sdcard/my_hosts -> /system/etc/hosts", "/system/etc/hosts  أو  /sdcard/my_hosts -> /system/etc/hosts")) },
        )
        problems.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled = !busy && files.isNotBlank() && problems.isEmpty(), onClick = { build() }) {
            Text(tr("Create zip", "اعمل zip"))
        }
        Text(
            tr("The zip is saved in ZestFiles on your storage.", "الـ zip بيتحفظ في مجلد ZestFiles على التخزين."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ============================================================================ 42: top storage writers

@Composable
internal fun WritersScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Pair<String, Long>>?>(null) }
    var seconds by remember { mutableStateOf(0) }   // 0 = totals since each process started
    var left by remember { mutableStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    val busy = job?.isActive == true

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !busy, onClick = {
                job = scope.launch {
                    val s = withContext(Dispatchers.IO) { WriteStats.sample() }
                    seconds = 0
                    rows = WriteStats.top(s)
                }
            }) { Text(tr("Since start", "من بداية العملية")) }
            Button(enabled = !busy, onClick = {
                job = scope.launch {
                    val window = 60
                    val a = withContext(Dispatchers.IO) { WriteStats.sample() }
                    for (t in window downTo 1) { left = t; delay(1000) }
                    left = 0
                    val b = withContext(Dispatchers.IO) { WriteStats.sample() }
                    seconds = window
                    rows = WriteStats.top(WriteStats.delta(a, b))
                }
            }) { Text(tr("Measure 60 s", "قيس 60 ثانية")) }
            if (busy) TextButton(onClick = { job?.cancel(); left = 0 }) { Text(stringResource(R.string.cancel)) }
        }
        if (busy && left > 0) {
            Text(tr("Measuring... $left s left. Use the phone normally.", "بقيس... فاضل $left ثانية. استخدم الجهاز عادي."), Modifier.padding(horizontal = 16.dp))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        val list = rows
        when {
            list == null -> if (!busy) Note(
                tr("Finds the apps that write the most to storage, which wears the flash memory. Use \"Measure\" to see what writes right now.", "بيكشف التطبيقات اللي بتكتب أكتر على التخزين وده بيستهلك عمر الذاكرة. استخدم \"قيس\" عشان تشوف مين بيكتب دلوقتي."),
                PaddingValues(0.dp),
            )
            list.isEmpty() -> Note(tr("No writes recorded", "مفيش كتابة اتسجلت"), PaddingValues(0.dp))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(list) { (n, bytes) ->
                    ListItem(
                        headlineContent = { Text(n, maxLines = 1) },
                        supportingContent = {
                            if (seconds > 0) Text(tr("about ${Formatter.formatShortFileSize(ctx, WriteStats.perDay(bytes, seconds))} per day at this speed", "حوالي ${Formatter.formatShortFileSize(ctx, WriteStats.perDay(bytes, seconds))} في اليوم بالسرعة دي"))
                        },
                        trailingContent = { Text(Formatter.formatShortFileSize(ctx, bytes)) },
                    )
                }
            }
        }
    }
}
