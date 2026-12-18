@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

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
import java.io.File

internal fun easy5Title(s: Sub): String = when (s) {
    Sub.GAMESAVES -> tr("Game saves", "حفظ الألعاب")
    Sub.HOSTS -> tr("Hosts and ad blocking", "محرر hosts وحظر الإعلانات")
    Sub.APPOPS -> tr("AppOps and permissions", "مدير الصلاحيات (AppOps)")
    Sub.BINDS -> tr("Bind mounts", "مدير bind mounts")
    Sub.APKTOOLS -> tr("APK tools", "أدوات APK")
    else -> ""
}

/** Searchable app list. Third-party apps first. */
@Composable
private fun AppPicker(apps: List<AppRow>, showSystem: Boolean, onPick: (AppRow) -> Unit) {
    var q by remember { mutableStateOf("") }
    var system by remember { mutableStateOf(showSystem) }
    val shown = remember(apps, q, system) {
        apps.filter { (system || !it.system) && (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true)) }
            .sortedBy { it.label.lowercase() }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            q, { q = it }, singleLine = true, label = { Text(tr("Search apps", "ابحث في التطبيقات")) },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp),
        )
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = system, onCheckedChange = { system = it })
            Spacer(Modifier.width(8.dp))
            Text(tr("Show system apps", "اعرض تطبيقات النظام"), style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.pkg }) { a ->
                ListItem(
                    headlineContent = { Text(a.label) },
                    supportingContent = { Mono(a.pkg, size = 10) },
                    modifier = Modifier.clickable { onPick(a) },
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ============================================================================ 20: game saves

@Composable
internal fun GameSavesScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pkg by remember { mutableStateOf<AppRow?>(null) }
    var tick by remember { mutableStateOf(0) }
    var restoreName by remember { mutableStateOf<String?>(null) }
    val apps by produceState<List<AppRow>?>(null) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val app = pkg

    if (app == null) {
        val list = apps
        if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
        Column(Modifier.fillMaxSize().padding(pad)) {
            Hint(tr("Pick a game or app. Each save is a copy of its data folder, kept in ZestFiles/GameSaves.", "اختار لعبة أو تطبيق. كل حفظة نسخة من مجلد بياناته، بتتخزن في ZestFiles/GameSaves."))
            AppPicker(list, false) { pkg = it }
        }
        return@NeedRoot
    }

    BackHandlerOnce { pkg = null }
    val saves by produceState<List<String>?>(null, app.pkg, tick) { value = withContext(Dispatchers.IO) { GameSaves.saves(vm.base, app.pkg) } }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(app.label, style = MaterialTheme.typography.titleMedium)
        Mono(app.pkg, size = 11)
        Hint(
            tr("Only /data/data of the app is saved. Some games keep progress in Android/data too, which is not included. To move a save to another device, copy ${GameSaves.dir(vm.base, app.pkg)} there.",
                "بيتحفظ /data/data للتطبيق بس. فيه ألعاب بتخزن التقدم في Android/data كمان وده مش متضمن. عشان تنقل حفظة لجهاز تاني انسخ ${GameSaves.dir(vm.base, app.pkg)} هناك."),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                toolOp(vm, scope, ctx, "game-save", app.pkg, { tick++ }) { GameSaves.save(vm.base, app.pkg) }
            }) { Text(tr("Save now", "احفظ دلوقتي")) }
            TextButton(onClick = { pkg = null }) { Text(tr("Other app", "تطبيق تاني")) }
        }
        val l = saves
        if (l == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (l.isEmpty()) Text(tr("No saves yet", "لسه مفيش حفظات"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        l?.forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(GameSaves.label(n), Modifier.weight(1f), size = 12)
                TextButton(onClick = { restoreName = n }) { Text(tr("Restore", "استرجع")) }
                TextButton(onClick = {
                    toolOp(vm, scope, ctx, "game-save-delete", "${app.pkg}/$n", { tick++ }) { GameSaves.delete(vm.base, app.pkg, n) }
                }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    restoreName?.let { n ->
        Confirm(
            tr("Restore ${GameSaves.label(n)}? The app is stopped and its current data is overwritten. Save now first if you want to keep it.",
                "تسترجع ${GameSaves.label(n)}؟ التطبيق هيتقفل وبياناته الحالية هتتكتب فوقها. احفظ الأول لو عايز تحتفظ بيها."),
            {
                restoreName = null
                toolOp(vm, scope, ctx, "game-restore", "${app.pkg}/$n", { tick++ }) { GameSaves.restore(vm.base, app.pkg, n) }
            },
            { restoreName = null },
        )
    }
}

/** Back from a sub-view to the picker without leaving the tool. */
@Composable
private fun BackHandlerOnce(onBack: () -> Unit) = androidx.activity.compose.BackHandler(onBack = onBack)

// ============================================================================ 2: hosts editor and ad blocking

@Composable
internal fun HostsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var path by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var allowNew by remember { mutableStateOf("") }
    var confirmApply by remember { mutableStateOf(false) }
    val dir = remember { File(ctx.filesDir, "hosts").also { it.mkdirs() } }
    val lists by produceState<List<Pair<String, Int>>>(emptyList(), tick) {
        value = withContext(Dispatchers.IO) {
            dir.listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedBy { it.name }.map { it.name to countLines(it) }
        }
    }
    val status by produceState<Pair<Boolean, Int>?>(null, tick) {
        value = withContext(Dispatchers.IO) { HostsTool.isMounted() to HostsTool.countBlocked(Shell.run("cat ${HostsTool.TARGET}", true).out) }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(
            tr("Systemless: your hosts file is kept in /data/adb/zest and bind-mounted over ${HostsTool.TARGET} at every boot, so /system is never written.",
                "من غير ما نلمس النظام: ملف الـ hosts بيتخزن في /data/adb/zest وبيتركّب فوق ${HostsTool.TARGET} عند كل إقلاع، فـ /system ما بيتكتبش."),
        )
        val st = status
        if (st == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else Text(
            if (st.first) tr("Active: ${st.second} blocked domains", "شغّال: ${st.second} دومين محظور") else tr("Not active", "مش شغّال"),
            style = MaterialTheme.typography.titleMedium,
            color = if (st.first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )

        Text(tr("Block lists", "قوائم الحظر"), style = MaterialTheme.typography.titleSmall)
        if (lists.isEmpty()) Text(tr("No lists yet. Import one below.", "مفيش قوائم. استورد واحدة من تحت."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        lists.forEach { (file, count) ->
            val on = file !in vm.hostsOff
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = on, onCheckedChange = { vm.saveHostsOff(if (it) vm.hostsOff - file else (vm.hostsOff + file).distinct()) })
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(file.removeSuffix(".txt"))
                    Text("$count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = {
                    scope.launch { withContext(Dispatchers.IO) { File(dir, file).delete() }; vm.saveHostsOff(vm.hostsOff - file); tick++ }
                }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }

        Text(tr("Import a list", "استورد قائمة"), style = MaterialTheme.typography.titleSmall)
        Hint(tr("Hosts files, plain domain lists and adblock-style (||domain^) lists all work. Download the list first, then give its path.", "ملفات hosts وقوائم الدومينات العادية وقوائم adblock (||domain^) كلها شغّالة. نزّل القائمة الأول وبعدين اكتب مسارها."))
        OutlinedTextField(path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("File path", "مسار الملف")) })
        OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("List name", "اسم القائمة")) })
        Button(enabled = path.isNotBlank() && name.isNotBlank() && safePath(path.trim()), onClick = {
            val p = path.trim()
            scope.launch {
                val err = withContext(Dispatchers.IO) {
                    runCatching {
                        val f = File(p)
                        val text = if (f.canRead()) { if (f.length() > 60_000_000) return@runCatching tr("File is too big", "الملف كبير أوي"); f.readText() }
                        else Shell.run("cat ${Shell.q(p)}", true).also { if (!it.ok) return@runCatching it.err.trim() }.out
                        val domains = HostsTool.parseList(text)
                        if (domains.isEmpty()) return@runCatching tr("No domains found in that file", "مفيش دومينات في الملف ده")
                        File(dir, HostsTool.listFileName(name)).writeText(domains.joinToString("\n"))
                        null
                    }.getOrElse { it.message ?: "error" }
                }
                vm.message = err ?: tr("List imported", "القائمة اتضافت")
                if (err == null) { path = ""; name = "" }
                tick++
            }
        }) { Text(tr("Import", "استورد")) }

        Text(tr("Always allow", "السماح دايمًا"), style = MaterialTheme.typography.titleSmall)
        Hint(tr("These domains are never blocked, even if a list contains them.", "الدومينات دي عمرها ما بتتحظر حتى لو القائمة فيها."))
        vm.hostsAllow.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(d, Modifier.weight(1f), size = 12)
                TextButton(onClick = { vm.saveHostsAllow(vm.hostsAllow - d) }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(allowNew, { allowNew = it }, singleLine = true, modifier = Modifier.weight(1f), label = { Text("example.com") })
            TextButton(enabled = HostsTool.validDomain(allowNew.trim().lowercase()), onClick = {
                vm.saveHostsAllow((vm.hostsAllow + allowNew.trim().lowercase()).distinct()); allowNew = ""
            }) { Text(tr("Add", "أضف")) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = lists.any { it.first !in vm.hostsOff }, onClick = { confirmApply = true }) { Text(tr("Apply", "طبّق")) }
            OutlinedButton(onClick = {
                toolOp(vm, scope, ctx, "hosts-remove", HostsTool.TARGET, { tick++ }) { HostsTool.remove() }
            }) { Text(tr("Turn off and remove", "أوقف وامسح")) }
        }
    }
    if (confirmApply) {
        Confirm(
            tr("Mount the combined list over ${HostsTool.TARGET} now and at every boot? Turn off and remove undoes it.",
                "تركّب القائمة المجمّعة فوق ${HostsTool.TARGET} دلوقتي وعند كل إقلاع؟ زر أوقف وامسح بيلغيها."),
            {
                confirmApply = false
                val off = vm.hostsOff.toSet()
                val allow = vm.hostsAllow.toSet()
                toolOp(vm, scope, ctx, "hosts-apply", "${lists.count { it.first !in off }} lists", { tick++ }) {
                    val all = LinkedHashSet<String>()
                    dir.listFiles { f -> f.name.endsWith(".txt") && f.name !in off }.orEmpty().forEach { f ->
                        f.useLines { seq -> seq.forEach { if (all.size < HostsTool.MAX_DOMAINS) all.add(it) } }
                    }
                    HostsTool.apply(ctx.cacheDir, HostsTool.build(all, allow))
                }
            },
            { confirmApply = false },
        )
    }
}

private fun countLines(file: File): Int = file.useLines { s -> s.count { it.isNotBlank() } }

// ============================================================================ 5: AppOps and Doze

@Composable
internal fun AppOpsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pkg by remember { mutableStateOf<AppRow?>(null) }
    var tick by remember { mutableStateOf(0) }
    val apps by produceState<List<AppRow>?>(null) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val app = pkg

    if (app == null) {
        val list = apps
        if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
        Column(Modifier.fillMaxSize().padding(pad)) { AppPicker(list, false) { pkg = it } }
        return@NeedRoot
    }

    BackHandlerOnce { pkg = null }
    val ops by produceState<Map<String, String>?>(null, app.pkg, tick) { value = withContext(Dispatchers.IO) { AppOpsTool.get(app.pkg) } }
    val doze by produceState<Set<String>?>(null, app.pkg, tick) { value = withContext(Dispatchers.IO) { AppOpsTool.dozeExempt() } }
    var menuFor by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(app.label, style = MaterialTheme.typography.titleMedium)
        Mono(app.pkg, size = 11)
        if (FreezeGroups.isProtected(app.pkg)) {
            Text(tr("Protected app: shown for reading only.", "تطبيق محمي: للعرض بس."), color = MaterialTheme.colorScheme.error)
        }
        val d = doze
        if (d != null) {
            val exempt = app.pkg in d
            ListItem(
                headlineContent = { Text(tr("Exempt from Doze", "استثناء من Doze")) },
                supportingContent = { Text(tr("Battery optimisation is off for this app", "تحسين البطارية مقفول للتطبيق ده")) },
                trailingContent = {
                    Switch(checked = exempt, onCheckedChange = { on ->
                        toolOp(vm, scope, ctx, "doze-exempt", "${app.pkg} $on", { tick++ }) { AppOpsTool.setDoze(app.pkg, on) }
                    })
                },
            )
        }
        val m = ops
        if (m == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            Hint(tr("Tap an operation to change it. \"default\" means the system decides.", "اضغط على أي عملية لتغييرها. \"default\" معناها النظام هو اللي يقرر."))
            AppOpsTool.OPS.forEach { op ->
                val mode = AppOpsTool.modeOf(m, op)
                Box {
                    ListItem(
                        headlineContent = { Mono(op, size = 12) },
                        trailingContent = {
                            Text(mode, color = if (mode == "ignore" || mode == "deny") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier.clickable { menuFor = op },
                    )
                    DropdownMenu(expanded = menuFor == op, onDismissRequest = { menuFor = null }) {
                        AppOpsTool.MODES.forEach { md ->
                            DropdownMenuItem(text = { Text(md) }, onClick = {
                                menuFor = null
                                toolOp(vm, scope, ctx, "appops", "${app.pkg} $op $md", { tick++ }) { AppOpsTool.set(app.pkg, op, md) }
                            })
                        }
                    }
                }
            }
        }
        TextButton(onClick = { pkg = null }) { Text(tr("Other app", "تطبيق تاني")) }
    }
}

// ============================================================================ 44: bind mounts

@Composable
internal fun BindsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var src by remember { mutableStateOf("") }
    var dest by remember { mutableStateOf("") }
    val binds = vm.binds.mapNotNull { BindMounts.parse(it) }
    val active by produceState<Set<String>?>(null, tick) { value = withContext(Dispatchers.IO) { BindMounts.active() } }
    val problem = if (src.isBlank() || dest.isBlank()) null else BindMounts.validate(src.trim(), dest.trim(), binds)

    fun saveAll(list: List<BindMounts.Bind>) {
        vm.saveBinds(list.map { BindMounts.toLine(it) })
        toolOp(vm, scope, ctx, "bind-script", "${list.size} binds", { tick++ }) { BindMounts.saveBootScript(list, ctx.cacheDir) }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(
            tr("Makes the target folder show the contents of the source folder, so you can keep an app's data or OBB on the SD card without the app noticing. Every saved bind is remounted at boot. Both folders must exist.",
                "بيخلي مجلد الوجهة يعرض محتوى المصدر، فتقدر تخلي بيانات تطبيق أو OBB على كارت SD من غير ما التطبيق يحس. كل bind محفوظ بيتركّب تاني عند الإقلاع. المجلدان لازم يكونوا موجودين."),
        )
        if (binds.isEmpty()) Text(tr("No bind mounts yet", "مفيش bind mounts"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        binds.forEach { b ->
            val on = active?.contains(b.dest) == true
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Mono(b.src, size = 11)
                    Mono("→ ${b.dest}", size = 11)
                    Text(
                        if (on) tr("Mounted", "متركّب") else tr("Not mounted", "مش متركّب"),
                        style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        if (on) TextButton(onClick = { toolOp(vm, scope, ctx, "bind-umount", b.dest, { tick++ }) { BindMounts.unmount(b) } }) { Text(tr("Unmount", "فك")) }
                        else TextButton(onClick = { toolOp(vm, scope, ctx, "bind-mount", b.dest, { tick++ }) { BindMounts.mount(b) } }) { Text(tr("Mount", "ركّب")) }
                        TextButton(onClick = {
                            if (on) toolOp(vm, scope, ctx, "bind-umount", b.dest) { BindMounts.unmount(b) }
                            saveAll(binds - b)
                        }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Text(tr("Add a bind mount", "أضف bind mount"), style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(src, { src = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Source (real data)", "المصدر (البيانات الفعلية)")) })
        OutlinedTextField(dest, { dest = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Target (where the app looks)", "الوجهة (المكان اللي التطبيق بيقرا منه)")) })
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(enabled = src.isNotBlank() && dest.isNotBlank() && problem == null, onClick = {
            val b = BindMounts.Bind(src.trim(), dest.trim())
            saveAll(binds + b)
            toolOp(vm, scope, ctx, "bind-mount", b.dest, { tick++ }) { BindMounts.mount(b) }
            src = ""; dest = ""
        }) { Text(tr("Save and mount", "احفظ وركّب")) }
    }
}

// ============================================================================ 53: APK tools

@Composable
internal fun ApkToolsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pkg by remember { mutableStateOf<AppRow?>(null) }
    var other by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    val apps by produceState<List<AppRow>?>(null) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val app = pkg

    if (app == null) {
        val list = apps
        if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return }
        Column(Modifier.fillMaxSize().padding(pad)) { AppPicker(list, true) { pkg = it; result = null } }
        return
    }

    BackHandlerOnce { pkg = null }
    val paths by produceState<List<String>?>(null, app.pkg) { value = withContext(Dispatchers.IO) { ApkTools.splits(app.pkg) } }
    val certs by produceState<Set<String>?>(null, app.pkg) { value = withContext(Dispatchers.IO) { ApkTools.installedCerts(ctx, app.pkg) } }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(app.label, style = MaterialTheme.typography.titleMedium)
        Mono(app.pkg, size = 11)

        Text(tr("APK files", "ملفات APK"), style = MaterialTheme.typography.titleSmall)
        val p = paths
        if (p == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (p.isEmpty()) Text(tr("Could not read the APK paths", "مقدرتش أقرا مسارات الـ APK"))
        p?.forEach { Mono(it, size = 10) }
        if (p != null && p.size > 1) Hint(tr("${p.size} files: a base APK plus splits. They are also packed as one .apks file.", "${p.size} ملفات: APK أساسي مع splits. بتتحزم كمان في ملف .apks واحد."))
        Button(enabled = !p.isNullOrEmpty(), onClick = {
            scope.launch {
                val (dir, err) = withContext(Dispatchers.IO) { ApkTools.extract(vm.base, app.pkg, vm.rootMode) }
                result = err?.let { ctx.getString(R.string.failed, it) } ?: tr("Saved to $dir", "اتحفظ في $dir")
            }
        }) { Text(tr("Extract to ZestFiles/apk", "استخرج إلى ZestFiles/apk")) }
        result?.let { Mono(it, size = 11) }

        Text(tr("Signing certificate", "شهادة التوقيع"), style = MaterialTheme.typography.titleSmall)
        val c = certs
        if (c == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (c.isEmpty()) Text(tr("No certificate found", "مفيش شهادة"))
        c?.forEach { Mono("SHA-256 " + ApkTools.shortHash(it), size = 11) }

        Text(tr("Compare signer with", "قارن التوقيع مع"), style = MaterialTheme.typography.titleSmall)
        Hint(tr("A package name of another installed app, or the path of an .apk file.", "اسم باكدج تطبيق تاني متسطّب، أو مسار ملف .apk."))
        OutlinedTextField(other, { other = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("com.example.app / /sdcard/x.apk") })
        var verdict by remember(app.pkg) { mutableStateOf<String?>(null) }
        Button(enabled = other.isNotBlank() && !c.isNullOrEmpty(), onClick = {
            val o = other.trim()
            scope.launch {
                val theirs = withContext(Dispatchers.IO) {
                    if (o.endsWith(".apk", true)) ApkTools.archiveCerts(ctx, o) else ApkTools.installedCerts(ctx, o)
                }
                verdict = when {
                    theirs.isEmpty() -> tr("Could not read a certificate from that", "مقدرتش أقرا شهادة منه")
                    ApkTools.sameSigner(c.orEmpty(), theirs) -> tr("Same signer: an update will install over the app", "نفس الموقّع: التحديث هيتسطب فوق التطبيق")
                    else -> tr("Different signer: installing it over this app will fail", "موقّع مختلف: التسطيب فوق التطبيق ده هيفشل")
                }
            }
        }) { Text(tr("Compare", "قارن")) }
        verdict?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
        TextButton(onClick = { pkg = null }) { Text(tr("Other app", "تطبيق تاني")) }
    }
}
