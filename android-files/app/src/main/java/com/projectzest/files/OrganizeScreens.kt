@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun easy2Title(s: Sub): String = when (s) {
    Sub.ORGANIZE -> tr("Auto-organize rules", "قواعد التنظيم التلقائي")
    Sub.PRIVACY -> tr("Privacy audit", "تدقيق الخصوصية")
    Sub.SELINUX -> tr("SELinux viewer", "عارض SELinux")
    Sub.BATTERY -> tr("Battery health", "صحة البطارية")
    Sub.BATCH -> tr("Batch app backup", "نسخ احتياطي دفعي")
    else -> ""
}

// ============================================================================ 69: auto-organize rules

@Composable
internal fun OrganizeScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<Organize.Rule, List<FileItem>>?>(null) }
    val rules = vm.organizeRules.mapNotNull { l -> Organize.parse(l)?.let { l to it } }

    Column(Modifier.fillMaxSize().padding(pad)) {
        ScheduleCard(vm)
        Button(onClick = { adding = true }, modifier = Modifier.padding(12.dp)) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(tr("New rule", "قاعدة جديدة"))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (rules.isEmpty()) {
            Text(
                tr("No rules yet. Example: every pdf and docx in Download moves to Documents.", "لسه مفيش قواعد. مثال: كل ملفات pdf وdocx في Download تروح Documents."),
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rules, key = { it.first }) { (line, r) ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(r.exts.joinToString(", ") { ".$it" }, style = MaterialTheme.typography.titleMedium)
                        Mono("${r.src}\n-> ${r.dest}", size = 11)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy, onClick = {
                                busy = true
                                scope.launch {
                                    val items = withContext(Dispatchers.IO) { Organize.preview(r, vm.rootMode) }
                                    busy = false
                                    preview = r to items
                                }
                            }) { Text(tr("Preview and run", "عاين ونفّذ")) }
                            TextButton(onClick = { vm.saveOrganize(vm.organizeRules - line) }) {
                                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        var src by remember { mutableStateOf(File(vm.base, "Download").absolutePath) }
        var exts by remember { mutableStateOf("pdf, docx") }
        var dest by remember { mutableStateOf(File(vm.base, "Documents").absolutePath) }
        val rule = Organize.Rule(Organize.normalize(src), Organize.parseExts(exts), Organize.normalize(dest))
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr("New rule", "قاعدة جديدة")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(src, { src = it }, singleLine = true, label = { Text(tr("From folder", "من مجلد")) })
                    OutlinedTextField(exts, { exts = it }, singleLine = true, label = { Text(tr("Extensions (pdf, docx)", "الامتدادات (pdf, docx)")) })
                    OutlinedTextField(dest, { dest = it }, singleLine = true, label = { Text(tr("Move to folder", "انقل إلى مجلد")) })
                }
            },
            confirmButton = {
                TextButton(enabled = Organize.valid(rule), onClick = { vm.saveOrganize(vm.organizeRules + Organize.toLine(rule)); adding = false }) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    preview?.let { (r, files) ->
        if (files.isEmpty()) {
            AlertDialog(
                onDismissRequest = { preview = null },
                text = { Text(tr("Nothing matches this rule right now.", "مفيش حاجة مطابقة للقاعدة دي دلوقتي.")) },
                confirmButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.ok)) } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { preview = null },
                title = { Text(tr("${files.size} files will move", "${files.size} ملف هيتنقل")) },
                text = { Mono(files.take(8).joinToString("\n") { it.name } + if (files.size > 8) "\n..." else "", size = 11) },
                confirmButton = {
                    TextButton(onClick = {
                        preview = null
                        if (vm.dryRun) { vm.message = tr("Dry-run, nothing moved", "تجربة بدون تنفيذ، مفيش حاجة اتنقلت"); return@TextButton }
                        busy = true
                        scope.launch {
                            val (moved, errors) = withContext(Dispatchers.IO) {
                                Organize.run(r, vm.rootMode).also { Audit.add(ctx, vm.rootMode, "organize", "${r.src} -> ${r.dest}", it.second.firstOrNull()) }
                            }
                            busy = false
                            vm.message = if (errors.isEmpty()) tr("Moved $moved files", "اتنقل $moved ملف") else tr("Moved $moved, failed ${errors.size}: ${errors.first()}", "اتنقل $moved، فشل ${errors.size}: ${errors.first()}")
                        }
                    }) { Text(tr("Move", "انقل")) }
                },
                dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

// ============================================================================ 71: privacy audit

@Composable
internal fun PrivacyScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var showSystem by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    val result by produceState<List<Privacy.AppRisk>?>(null, tick) {
        value = withContext(Dispatchers.IO) { Privacy.scan(ctx, Sys.apps(ctx)) }
    }
    val all = result
    val shown = all?.filter { showSystem || !it.system }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = showSystem, onClick = { showSystem = !showSystem }, label = { Text(tr("System apps", "تطبيقات النظام")) })
            Text(tr("  ${shown?.size ?: 0} apps with sensitive permissions", "  ${shown?.size ?: 0} تطبيق بصلاحيات حساسة"), style = MaterialTheme.typography.bodySmall)
        }
        if (shown == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.pkg }) { a ->
                ListItem(
                    headlineContent = { Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(a.perms.joinToString(", ") { Privacy.label(it) }, maxLines = 2, style = MaterialTheme.typography.bodySmall) },
                    trailingContent = {
                        Text(
                            a.score.toString(),
                            color = if (a.score >= 6) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    modifier = Modifier.clickable { picked = a.pkg },
                )
            }
        }
    }

    picked?.let { pkg ->
        val app = all?.firstOrNull { it.pkg == pkg }
        if (app == null) { picked = null; return@let }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    Mono(app.pkg, size = 11)
                    app.perms.forEach { p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(Privacy.label(p), Modifier.weight(1f))
                            TextButton(onClick = {
                                toolOp(vm, scope, ctx, "revoke-permission", "$pkg $p", { tick++ }) { Privacy.revoke(pkg, p) }
                            }) { Text(tr("Revoke", "اسحب"), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Text(tr("Revoking needs root. The app may ask for the permission again.", "السحب محتاج روت. التطبيق ممكن يطلب الصلاحية تاني."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

// ============================================================================ 11: SELinux viewer

@Composable
internal fun SelinuxScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var tick by remember { mutableStateOf(0) }
    var confirmPermissive by remember { mutableStateOf(false) }
    val mode by produceState("", tick) { value = withContext(Dispatchers.IO) { Selinux.mode() } }
    val groups by produceState<List<Selinux.Group>?>(null, tick) { value = withContext(Dispatchers.IO) { Selinux.parse(Selinux.denials()) } }
    val list = groups
    val enforcing = mode.equals("Enforcing", true)

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("SELinux: ${mode.ifEmpty { "?" }}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                color = if (enforcing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "تحديث")) }
            OutlinedButton(onClick = {
                if (enforcing) confirmPermissive = true
                else toolOp(vm, scope, ctx, "selinux-mode", "enforcing", { tick++ }) { Selinux.setMode(true) }
            }) { Text(if (enforcing) tr("Set permissive", "خلّيه permissive") else tr("Set enforcing", "خلّيه enforcing")) }
        }
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (list.isEmpty()) Note(tr("No avc denials found in the logs", "مفيش رفض avc في السجلات"), PaddingValues(0.dp))
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list) { g ->
                ListItem(
                    headlineContent = { Text(Selinux.explain(g), style = MaterialTheme.typography.bodyMedium) },
                    supportingContent = { Mono("x${g.count}  " + Selinux.rule(g), size = 10) },
                    modifier = Modifier.clickable { clip.setText(AnnotatedString(Selinux.rule(g))); vm.message = tr("Rule copied", "القاعدة اتنسخت") },
                )
            }
        }
    }
    if (confirmPermissive) {
        Confirm(
            tr("Switch SELinux to permissive until the next reboot? Security is weaker while it is on.", "تحوّل SELinux لـ permissive لحد الريستارت؟ الأمان بيضعف طول ما هو شغال."),
            { confirmPermissive = false; toolOp(vm, scope, ctx, "selinux-mode", "permissive", { tick++ }) { Selinux.setMode(false) } },
            { confirmPermissive = false },
        )
    }
}

// ============================================================================ 19: battery health and charge limit

@Composable
internal fun BatteryScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var limit by remember { mutableStateOf("80") }
    val info by produceState<Map<String, String>?>(null, tick, vm.rootMode) { value = withContext(Dispatchers.IO) { BatteryInfo.read(vm.rootMode) } }
    val m = info
    if (m == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
    val rows = BatteryInfo.rows(m)
    val node = BatteryInfo.limitNode(m)
    Column(Modifier.fillMaxSize().padding(pad)) {
        if (rows.isEmpty()) Note(tr("Could not read the battery. Try root mode.", "مقدرتش أقرا البطارية. جرّب وضع الروت."), PaddingValues(0.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(rows) { (k, v) -> ListItem(headlineContent = { Text(v) }, supportingContent = { Text(k, style = MaterialTheme.typography.bodySmall) }) }
        }
        TextButton(onClick = { tick++ }, Modifier.padding(horizontal = 8.dp)) { Text(tr("Refresh", "تحديث")) }
        if (node != null) {
            Column(Modifier.padding(16.dp)) {
                Text(tr("Charge limit (${m[node]} % now)", "حد الشحن (${m[node]} % دلوقتي)"), style = MaterialTheme.typography.titleSmall)
                Text(
                    tr("Needs root. Not every kernel honours it, and it usually resets after a reboot.", "محتاج روت. مش كل كيرنل بيحترمه، وغالبًا بيرجع بعد الريستارت."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(limit, { limit = it.filter { c -> c.isDigit() }.take(3) }, singleLine = true, modifier = Modifier.width(100.dp))
                    Button(enabled = (limit.toIntOrNull() ?: 0) in 50..100, onClick = {
                        toolOp(vm, scope, ctx, "charge-limit", "$node=$limit", { tick++ }) { BatteryInfo.setLimit(node, limit.toInt()) }
                    }) { Text(tr("Set", "تطبيق")) }
                }
            }
        } else {
            Text(
                tr("No charge-limit setting was found on this kernel.", "مفيش إعداد لحد الشحن في الكيرنل ده."),
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ============================================================================ 12: batch app backup

@Composable
internal fun BatchScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var q by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<String?>(null) }
    var restoreSet by remember { mutableStateOf<String?>(null) }
    val picked = remember { mutableStateListOf<String>() }
    val apps by produceState<List<AppRow>?>(null) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val sets by produceState<List<String>>(emptyList(), tick) { value = withContext(Dispatchers.IO) { BatchBackup.sets(vm.base) } }
    val list = apps
    val shown = list?.filter { (showSystem || !it.system) && (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true)) }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text(stringResource(R.string.search)) })
            FilterChip(selected = showSystem, onClick = { showSystem = !showSystem }, label = { Text(tr("System", "النظام")) }, modifier = Modifier.padding(start = 8.dp))
        }
        progress?.let { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (shown == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f)) {
            items(shown ?: emptyList(), key = { it.pkg }) { a ->
                val toggle = { if (a.pkg in picked) picked.remove(a.pkg) else picked.add(a.pkg); Unit }
                Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = a.pkg in picked, onCheckedChange = { toggle() })
                    Column {
                        Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.pkg, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Button(
            enabled = picked.isNotEmpty() && progress == null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            onClick = {
                val chosen = (list ?: emptyList()).filter { it.pkg in picked && !FreezeGroups.isProtected(it.pkg) }
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing backed up", "تجربة بدون تنفيذ، مفيش نسخ اتعمل"); return@Button }
                scope.launch {
                    val (dir, failed) = withContext(Dispatchers.IO) {
                        BatchBackup.backup(vm.base, chosen) { i, name -> progress = "$i/${chosen.size}  $name" }
                            .also { Audit.add(ctx, true, "batch-backup", "${chosen.size} apps -> ${it.first}", it.second.firstOrNull()) }
                    }
                    progress = null
                    picked.clear()
                    tick++
                    vm.message = if (failed.isEmpty()) tr("Saved to $dir", "اتحفظ في $dir") else tr("Saved with ${failed.size} failures: ${failed.first()}", "اتحفظ مع ${failed.size} فشل: ${failed.first()}")
                }
            },
        ) { Text(tr("Back up ${picked.size} apps", "نسخ احتياطي لـ ${picked.size} تطبيق")) }
        if (sets.isNotEmpty()) {
            Text(tr("Saved backups (tap to restore)", "النسخ المحفوظة (اضغط للاسترجاع)"), Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall)
            LazyColumn(Modifier.heightIn(max = 140.dp)) {
                items(sets, key = { it }) { s ->
                    ListItem(headlineContent = { Text(s) }, modifier = Modifier.clickable(enabled = progress == null) { restoreSet = s })
                }
            }
        }
    }

    restoreSet?.let { s ->
        Confirm(
            tr("Restore the data of every app in $s that is still installed? Current app data is overwritten.", "تسترجع بيانات كل تطبيق في $s لسه متسطّب؟ بيانات التطبيقات الحالية هتتكتب فوقها."),
            {
                restoreSet = null
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing restored", "تجربة بدون تنفيذ، مفيش استرجاع"); return@Confirm }
                scope.launch {
                    val installed = (list ?: emptyList()).map { it.pkg }.toSet()
                    val (ok, failed) = withContext(Dispatchers.IO) {
                        BatchBackup.restore(vm.base, s, installed) { i, name -> progress = "$i  $name" }
                            .also { Audit.add(ctx, true, "batch-restore", s, it.second.firstOrNull()) }
                    }
                    progress = null
                    vm.message = if (failed.isEmpty()) tr("Restored $ok apps", "اتسترجع $ok تطبيق") else tr("Restored $ok, failed ${failed.size}: ${failed.first()}", "اتسترجع $ok، فشل ${failed.size}: ${failed.first()}")
                }
            },
            { restoreSet = null },
        )
    }
}
