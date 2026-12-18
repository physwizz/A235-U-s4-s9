@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun easyTitle(s: Sub): String = when (s) {
    Sub.FREEZE -> tr("App freeze groups", "مجموعات تجميد التطبيقات")
    Sub.FSCK -> tr("Filesystem check", "فحص نظام الملفات")
    else -> ""
}

// ============================================================================ 39: app freeze groups

@Composable
internal fun FreezeScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Pair<String?, List<String>>?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var confirmFreeze by remember { mutableStateOf<String?>(null) }
    val apps by produceState<List<AppRow>?>(null, tick) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val list = apps
    val groups = vm.freezeGroups

    Column(Modifier.fillMaxSize().padding(pad)) {
        Button(onClick = { editing = null to emptyList() }, modifier = Modifier.padding(12.dp)) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(tr("New group", "مجموعة جديدة"))
        }
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            groups.isEmpty() -> Text(
                tr("No groups yet. Make one for games, banking apps and so on, then freeze it with one tap.",
                    "لسه مفيش مجموعات. اعمل واحدة للألعاب أو تطبيقات البنوك وغيرها، وجمّدها بضغطة."),
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(groups.entries.toList(), key = { it.key }) { e ->
                    val name = e.key
                    val pkgs = e.value
                    val byPkg = list.associateBy { it.pkg }
                    val frozen = pkgs.count { byPkg[it]?.enabled == false }
                    val missing = pkgs.count { it !in byPkg }
                    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr("${pkgs.size} apps, $frozen frozen", "${pkgs.size} تطبيق، $frozen متجمّد") +
                                    if (missing > 0) tr(", $missing not installed", "، $missing مش متسطّب") else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                pkgs.joinToString(", ") { byPkg[it]?.label ?: it },
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { confirmFreeze = name }) { Text(tr("Freeze all", "جمّد الكل")) }
                                OutlinedButton(onClick = {
                                    toolOp(vm, scope, ctx, "unfreeze-group", "$name (${pkgs.size})", { tick++ }) { FreezeGroups.apply(pkgs, false) }
                                }) { Text(tr("Unfreeze all", "فكّ الكل")) }
                            }
                            Row {
                                TextButton(onClick = { editing = name to pkgs }) { Text(tr("Edit", "تعديل")) }
                                TextButton(onClick = { deleting = name }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { (orig, start) ->
        GroupEditor(
            apps = list ?: emptyList(), origName = orig, startPkgs = start,
            onSave = { n, p ->
                val g = LinkedHashMap(groups)
                if (orig != null && orig != n) g.remove(orig)
                g[n] = p
                vm.saveFreezeGroups(g.toSortedMap(String.CASE_INSENSITIVE_ORDER))
                editing = null
            },
            onClose = { editing = null },
        )
    }
    deleting?.let { n ->
        Confirm(
            tr("Delete the group \"$n\"? Apps stay as they are.", "تمسح المجموعة \"$n\"؟ التطبيقات هتفضل زي ما هي."),
            { vm.saveFreezeGroups(groups - n); deleting = null },
            { deleting = null },
        )
    }
    confirmFreeze?.let { n ->
        val pkgs = groups[n].orEmpty()
        Confirm(
            tr("Freeze ${pkgs.size} apps in \"$n\"? They stop running and vanish from the launcher until you unfreeze them. Critical system apps and this app are skipped.",
                "تجمّد ${pkgs.size} تطبيق في \"$n\"؟ هيوقفوا ويختفوا من اللانشر لحد ما تفكّهم. تطبيقات النظام الحرجة والتطبيق ده بيتخطّوا."),
            { confirmFreeze = null; toolOp(vm, scope, ctx, "freeze-group", "$n (${pkgs.size})", { tick++ }) { FreezeGroups.apply(pkgs, true) } },
            { confirmFreeze = null },
        )
    }
}

@Composable
private fun GroupEditor(apps: List<AppRow>, origName: String?, startPkgs: List<String>, onSave: (String, List<String>) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(origName ?: "") }
    var q by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<String>().apply { addAll(startPkgs) } }
    val shown = apps.filter {
        !FreezeGroups.isProtected(it.pkg) && (showSystem || !it.system || it.pkg in picked) &&
            (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true))
    }
    fun toggle(pkg: String) { if (pkg in picked) picked.remove(pkg) else picked.add(pkg) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (origName == null) tr("New group", "مجموعة جديدة") else tr("Edit group", "تعديل المجموعة")) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Group name", "اسم المجموعة")) }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text(stringResource(R.string.search)) })
                    FilterChip(selected = showSystem, onClick = { showSystem = !showSystem }, label = { Text(tr("System", "النظام")) }, modifier = Modifier.padding(start = 8.dp))
                }
                Text(tr("${picked.size} selected", "${picked.size} مختار"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                LazyColumn(Modifier.height(280.dp)) {
                    items(shown, key = { it.pkg }) { a ->
                        Row(Modifier.fillMaxWidth().clickable { toggle(a.pkg) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = a.pkg in picked, onCheckedChange = { toggle(a.pkg) })
                            Column {
                                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(a.pkg, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = FreezeGroups.validName(name) && picked.isNotEmpty(), onClick = { onSave(name.trim(), picked.toList()) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================================================================ 58: filesystem check and repair

@Composable
internal fun FsckScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var showAll by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<FsCheck.Part?>(null) }
    var repair by remember { mutableStateOf<FsCheck.Part?>(null) }
    val parts by produceState<List<FsCheck.Part>?>(null, tick) { value = withContext(Dispatchers.IO) { FsCheck.list() } }
    val list = parts
    val shown = list?.filter { showAll || FsCheck.isSupported(it.fs) }

    fun show(p: FsCheck.Part, mode: FsCheck.Mode, code: Int, text: String) {
        val head = FsCheck.exitMeaning(p.fs, code) + "\n" +
            (if (p.mounted && mode == FsCheck.Mode.CHECK)
                tr("Note: this partition is in use, so a read-only check can report false errors.\n", "ملحوظة: القسم ده مستخدم دلوقتي، فالفحص ممكن يطلّع أخطاء مش حقيقية.\n") else "") + "\n"
        vm.viewer = TextViewState("fsck ${p.name}", head + text.take(300_000))
    }

    fun runCheck(p: FsCheck.Part) {
        val cmd = FsCheck.command(p.fs, p.dev, FsCheck.Mode.CHECK)
        if (cmd == null) { vm.message = tr("Unsupported filesystem", "نظام ملفات مش مدعوم"); return }
        busy = p.name
        scope.launch {
            val r = withContext(Dispatchers.IO) { Shell.run(cmd, true).also { Audit.add(ctx, true, "fsck-check", "${p.dev} (${p.fs})", null) } }
            busy = null
            show(p, FsCheck.Mode.CHECK, r.code, r.out + r.err)
        }
    }

    fun runRepair(p: FsCheck.Part) {
        val cmd = FsCheck.command(p.fs, p.dev, FsCheck.Mode.REPAIR)
        if (cmd == null) { vm.message = tr("Repair is not supported for this filesystem", "الإصلاح مش مدعوم لنظام الملفات ده"); return }
        if (vm.dryRun) { vm.message = tr("Dry-run, nothing changed: $cmd", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: $cmd"); return }
        busy = p.name
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                if (FsCheck.freshMounted(p.name) != false) null
                else Shell.run(cmd, true).also { Audit.add(ctx, true, "fsck-repair", "${p.dev} (${p.fs})", if (it.code <= 2) null else "exit ${it.code}") }
            }
            busy = null
            if (r == null) vm.message = tr("Refused: the partition is mounted or in use", "اترفض: القسم متركّب أو مستخدم")
            else show(p, FsCheck.Mode.REPAIR, r.code, r.out + r.err)
            tick++
        }
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text(tr("Show all partitions", "اعرض كل الأقسام")) })
            Spacer(Modifier.weight(1f))
            busy?.let { TextButton(onClick = { Shell.cancel() }) { Text(tr("Cancel $it", "إلغاء $it")) } }
        }
        Text(
            tr("Checking is read-only. Repair only runs on partitions that are not in use (for example from a recovery shell).",
                "الفحص للقراءة بس. الإصلاح بيشتغل بس على أقسام مش مستخدمة (مثلًا من شل الريكفري)."),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (busy != null || shown == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (shown != null) {
            if (shown.isEmpty()) Note(tr("No partitions found", "مفيش أقسام"), PaddingValues(0.dp))
            else LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.dev }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                "${p.fs.ifEmpty { "?" }}  " + (if (p.mounted) tr("in use", "مستخدم") else tr("free", "فاضي")) + "\n${p.dev}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        modifier = Modifier.clickable(enabled = busy == null) { picked = p },
                    )
                }
            }
        }
    }

    picked?.let { p ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(p.name) },
            text = {
                Column {
                    Mono("${p.dev}\n${p.fs.ifEmpty { "?" }}  " + (if (p.mounted) tr("in use", "مستخدم") else tr("free", "فاضي")), size = 11)
                    if (p.opts.isNotBlank()) {
                        Text(tr("Mount options", "خيارات التركيب"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                        Mono(p.opts.replace(",", ",\n"), size = 11)
                    }
                    TextButton(enabled = FsCheck.isSupported(p.fs), onClick = { picked = null; runCheck(p) }) {
                        Text(tr("Check (read only)", "فحص (قراءة بس)"))
                    }
                    TextButton(enabled = !p.mounted && FsCheck.canRepair(p.fs), onClick = { picked = null; repair = p }) {
                        Text(tr("Repair...", "إصلاح..."), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    repair?.let { p ->
        Confirm(
            tr("Repair ${p.name} (${p.fs})? fsck changes the disk and can lose data when the filesystem is badly damaged. Back it up first if you can.",
                "تصلّح ${p.name} (${p.fs})؟ fsck بيغيّر في القرص وممكن يضيّع بيانات لو نظام الملفات متضرر جامد. خُد نسخة احتياطية الأول لو تقدر."),
            { repair = null; runRepair(p) },
            { repair = null },
        )
    }
}
