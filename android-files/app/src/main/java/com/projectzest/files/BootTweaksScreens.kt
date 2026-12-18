@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

internal fun easy7Title(s: Sub): String = when (s) {
    Sub.PERF -> tr("Performance profiles", "بروفايلات الأداء")
    Sub.BOOTIMG -> tr("boot.img viewer", "عارض boot.img")
    Sub.SYSAPP -> tr("App to system app", "تحويل تطبيق لتطبيق نظام")
    Sub.BOOTANIM -> tr("Boot animation and fonts", "boot animation والخطوط")
    Sub.APPDATA -> tr("App data browser", "متصفح بيانات التطبيقات")
    else -> ""
}

@Composable
private fun H7(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Err7(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

@Composable
private fun AppPicker7(apps: List<AppRow>, system: Boolean, onPick: (AppRow) -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = remember(apps, q) { apps.filter { (system || !it.system) && (q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true)) } }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(tr("Search apps", "ابحث في التطبيقات")) }, modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.pkg }) { a ->
                ListItem(headlineContent = { Text(a.label) }, supportingContent = { Mono(a.pkg, size = 10) }, modifier = Modifier.clickable { onPick(a) })
            }
        }
    }
}

// ============================================================================ 4: performance profiles

@Composable
internal fun PerfScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val file = remember { File(ctx.filesDir, "perf_profiles.txt") }
    var saved by remember { mutableStateOf(runCatching { PerfProfile.parseProfiles(file.readText()) }.getOrDefault(emptyList())) }
    var newName by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Pair<PerfProfile.Profile, Boolean>?>(null) }   // profile, at boot
    val st by produceState<Pair<PerfProfile.State, String?>?>(null, tick) {
        value = withContext(Dispatchers.IO) { PerfProfile.readState() to PerfProfile.bootName() }
    }
    fun persist(l: List<PerfProfile.Profile>) { saved = l; runCatching { file.writeText(PerfProfile.serialize(l)) } }

    val cur = st
    if (cur == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
    val (state, bootName) = cur
    val all = PerfProfile.presets(state) + saved

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        H7(tr("Values are checked against the lists this kernel offers before anything is written. A profile can also be applied at every boot.", "القيم بتتفحص على القوايم اللي الكيرنل بيقدمها قبل أي كتابة. والبروفايل ممكن يتطبّق مع كل إقلاع."))
        Text(tr("Now", "دلوقتي"), style = MaterialTheme.typography.titleSmall)
        state.cpus.forEach { Mono("${it.policy}: ${it.governor}  ${it.min / 1000}-${it.max / 1000} MHz", size = 11) }
        Mono("swappiness ${state.swappiness ?: "?"}  cache_pressure ${state.cachePressure ?: "?"}", size = 11)
        state.io.entries.take(3).forEach { Mono("${it.key}: ${it.value.current}", size = 11) }
        state.zramSize?.let { Mono("zram ${it / 1048576} MB  ${state.zramAlgo ?: ""}", size = 11) }
        H7(tr("ZRAM size is shown only: changing it needs swapoff and is not safe to automate.", "حجم ZRAM للعرض بس: تغييره محتاج swapoff ومش آمن يتعمل أوتوماتيك."))
        bootName?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Applied at boot: $it", "بيتطبّق مع الإقلاع: $it"), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = { toolOp(vm, scope, ctx, "perf-boot-off", it, { tick++ }) { PerfProfile.removeBoot() } }) { Text(tr("Remove", "شيل")) }
            }
        }
        Text(tr("Profiles", "البروفايلات"), style = MaterialTheme.typography.titleSmall)
        all.forEach { p ->
            val bad = PerfProfile.validate(p, state)
            val mine = p in saved
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall)
                    p.cpu.forEach { (k, c) -> Mono("$k ${c.governor} ${c.min / 1000}-${c.max / 1000}", size = 10) }
                    Mono("swap ${p.swappiness ?: "-"}  cache ${p.cachePressure ?: "-"}  io ${p.io ?: "-"}", size = 10)
                    bad.forEach { Err7(it) }
                    Row {
                        TextButton(enabled = bad.isEmpty(), onClick = { pending = p to false }) { Text(tr("Apply now", "طبّق دلوقتي")) }
                        TextButton(enabled = bad.isEmpty(), onClick = { pending = p to true }) { Text(tr("Apply at boot", "طبّق مع الإقلاع")) }
                        if (mine) TextButton(onClick = { persist(saved - p) }) { Text(androidx.compose.ui.res.stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        OutlinedTextField(newName, { newName = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Save the current values as...", "احفظ القيم الحالية باسم...")) })
        Button(enabled = newName.isNotBlank() && saved.size < PerfProfile.MAX_PROFILES, onClick = {
            val p = PerfProfile.fromState(newName.trim(), state)
            if (PerfProfile.validate(p, state).isEmpty()) { persist(saved.filter { it.name != p.name } + p); newName = "" }
            else vm.message = tr("Bad name", "اسم غلط")
        }) { Text(tr("Save", "احفظ")) }
    }
    pending?.let { (p, boot) ->
        Confirm(
            tr("${if (boot) "Apply at every boot" else "Apply now"}: ${p.name}? A very low maximum frequency can make the phone feel stuck. A reboot undoes a non-boot change.", "${if (boot) "تطبيق مع كل إقلاع" else "تطبيق دلوقتي"}: ${p.name}؟ تردد أقصى واطي أوي ممكن يبطّأ الجهاز. الريبوت بيرجّع التغيير لو مش مع الإقلاع."),
            {
                pending = null
                toolOp(vm, scope, ctx, if (boot) "perf-boot" else "perf-apply", p.name, { tick++ }) {
                    if (boot) PerfProfile.saveBoot(p, state, ctx.cacheDir).also { if (it == null) PerfProfile.apply(p, state) }
                    else PerfProfile.apply(p, state).firstOrNull()
                }
            },
            { pending = null },
        )
    }
}

// ============================================================================ 64: boot.img viewer

@Composable
internal fun BootImgScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf("${vm.base}/Download/boot.img") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var img by remember { mutableStateOf<BootImg.Loaded?>(null) }
    var open by remember { mutableStateOf<BootImg.Entry?>(null) }
    var filter by remember { mutableStateOf("") }
    val l = img

    if (open != null && l != null) {
        val e = open!!
        BackHandler { open = null }
        Column(Modifier.fillMaxSize().padding(pad).padding(12.dp)) {
            Text(e.name, style = MaterialTheme.typography.titleSmall)
            Mono("${e.perm}  ${e.size} B", size = 11)
            Row {
                TextButton(onClick = { open = null }) { Text(androidx.compose.ui.res.stringResource(R.string.back)) }
                TextButton(enabled = e.isFile, onClick = {
                    val dir = File(File(vm.base, "ZestFiles"), "bootimg").also { it.mkdirs() }
                    val out = File(dir, BootImg.saveName(e.name))
                    runCatching { out.writeBytes(l.cpio.copyOfRange(e.dataOff, e.dataOff + e.size)) }
                        .onSuccess { vm.message = tr("Saved ${out.absolutePath}", "اتحفظ ${out.absolutePath}") }
                        .onFailure { vm.message = it.message }
                }) { Text(tr("Save copy (for compare)", "احفظ نسخة (للمقارنة)")) }
            }
            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Mono(BootImg.content(l.cpio, e), size = 11) }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        H7(tr("Read only. Give a boot.img file, or a partition like /dev/block/by-name/boot (root).", "للقراءة بس. اكتب مسار ملف boot.img أو قسم زي /dev/block/by-name/boot (بالروت)."))
        OutlinedTextField(path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Path", "المسار")) })
        Button(enabled = !busy && path.isNotBlank(), onClick = {
            busy = true; err = null; img = null
            scope.launch {
                val r = withContext(Dispatchers.IO) { BootImg.load(path.trim(), vm.rootMode, ctx.cacheDir) }
                busy = false
                r.onSuccess { img = it }.onFailure { err = it.message }
            }
        }) { Text(tr("Open", "افتح")) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        err?.let { Err7(it) }
        if (l != null) {
            val i = l.info
            Mono("header v${i.version}  page ${i.pageSize}  kernel ${i.kernelSize}  ramdisk ${i.ramdiskSize}" + (if (i.dtbSize > 0) "  dtb ${i.dtbSize}" else ""), size = 10)
            if (i.osVersion.isNotEmpty()) Mono("Android ${i.osVersion}  patch ${i.osPatch}", size = 10)
            if (i.cmdline.isNotBlank()) Mono("cmdline: ${i.cmdline}", size = 10)
            OutlinedTextField(filter, { filter = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Filter ${l.entries.size} entries", "فلتر ${l.entries.size} عنصر")) })
            val shown = BootImg.sortedEntries(l.entries).filter { filter.isBlank() || it.name.contains(filter, true) }
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.name + it.dataOff }) { e ->
                    ListItem(headlineContent = { Text(e.name) }, supportingContent = { Mono("${e.perm}  ${e.size} B${if (e.isLink) "  link" else ""}", size = 10) }, modifier = Modifier.clickable { open = e })
                }
            }
        }
    }
}

// ============================================================================ 48: app to system app

@Composable
internal fun SysAppScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var app by remember { mutableStateOf<AppRow?>(null) }
    var priv by remember { mutableStateOf(true) }
    var withXml by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val apps by produceState<List<AppRow>?>(null) { value = withContext(Dispatchers.IO) { Sys.apps(ctx) } }
    val a = app
    if (a == null) {
        val list = apps
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))
        else Column(Modifier.fillMaxSize().padding(pad)) { AppPicker7(list, false) { app = it } }
        return
    }
    BackHandler { app = null }
    val info by produceState<Pair<List<String>, List<String>>?>(null, a.pkg) {
        value = withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            val pi = runCatching { ctx.packageManager.getPackageInfo(a.pkg, android.content.pm.PackageManager.GET_PERMISSIONS) }.getOrNull()
            val ai = pi?.applicationInfo
            val apks = listOfNotNull(ai?.sourceDir) + ai?.splitSourceDirs.orEmpty().toList()
            apks to SysApp.platformPerms(pi?.requestedPermissions?.toList().orEmpty())
        }
    }
    val (apks, perms) = info ?: (emptyList<String>() to emptyList())
    val warns = SysApp.warnings(a.pkg, a.system, apks.size > 1, priv, Build.VERSION.SDK_INT, perms.size)

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(a.label, style = MaterialTheme.typography.titleMedium)
        Mono(a.pkg, size = 11)
        H7(tr("Builds a systemless Magisk module: nothing is written to /system. Install the zip from the Magisk app.", "بيعمل وحدة Magisk بدون تعديل /system. ثبّت الـ zip من تطبيق Magisk."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(priv, { priv = true }, label = { Text("priv-app") })
            FilterChip(!priv, { priv = false }, label = { Text("app") })
        }
        if (priv) Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(withXml, { withXml = it })
            Spacer(Modifier.width(8.dp))
            Text(tr("Add privapp-permissions file (${perms.size} permissions)", "ضيف ملف privapp-permissions (${perms.size} صلاحية)"), style = MaterialTheme.typography.bodySmall)
        }
        warns.forEach { H7("• $it") }
        if (priv && !withXml && Build.VERSION.SDK_INT >= 28 && perms.isNotEmpty()) Err7(tr("Without the permissions file this can stop the phone from booting.", "من غير ملف الصلاحيات ممكن الجهاز مايقومش."))
        apks.forEach { Mono(it.substringAfterLast('/'), size = 10) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled = !busy && apks.isNotEmpty() && (!priv || withXml || perms.isEmpty() || Build.VERSION.SDK_INT < 28), onClick = {
            if (vm.dryRun) { vm.message = tr("Dry-run, nothing created", "تجربة بدون تنفيذ"); return@Button }
            busy = true
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    val tmps = ArrayList<File>()
                    val out = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, "${SysApp.moduleId(a.pkg)}-module.zip")
                    val open: (String) -> java.io.InputStream? = { p ->
                        val f = File(p)
                        if (f.isFile && f.canRead()) f.inputStream()
                        else if (vm.rootMode) {
                            val tmp = File(ctx.cacheDir, "sysapp_${System.nanoTime()}").also { tmps.add(it) }
                            if (Shell.run("cp -f ${Shell.q(p)} ${Shell.q(tmp.absolutePath)} && chmod 644 ${Shell.q(tmp.absolutePath)}", true).ok) tmp.inputStream() else null
                        } else null
                    }
                    val problems = try { out.outputStream().use { SysApp.build(a.pkg, a.label, apks, priv, if (withXml) perms else emptyList(), open, it) } } catch (e: Exception) { listOf(e.message ?: "error") }
                    tmps.forEach { it.delete() }
                    if (problems.isNotEmpty()) out.delete()
                    Audit.add(ctx, vm.rootMode, "sysapp-module", a.pkg, problems.firstOrNull())
                    if (problems.isEmpty()) tr("Created ${out.absolutePath}", "اتعمل ${out.absolutePath}") else ctx.getString(R.string.failed, problems.first())
                }
                busy = false
                vm.message = msg
            }
        }) { Text(tr("Create module zip", "اعمل zip للوحدة")) }
        TextButton(onClick = { app = null }) { Text(tr("Other app", "تطبيق تاني")) }
    }
}

// ============================================================================ 21: boot animation and fonts

@Composable
internal fun BootAnimScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf("${vm.base}/Download/bootanimation.zip") }
    var fontPath by remember { mutableStateOf("${vm.base}/Download/font.ttf") }
    var fontTarget by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    var preview by remember { mutableStateOf(false) }
    val samsung = Build.MANUFACTURER.equals("samsung", true)
    val installed by produceState(emptyList<String>()) { value = withContext(Dispatchers.IO) { Shell.run("ls -1 /system/fonts", vm.rootMode).out.lines().map { it.trim() }.filter { it.isNotEmpty() } } }
    val productHas by produceState(false) { value = withContext(Dispatchers.IO) { Shell.run("[ -f /product/media/bootanimation.zip ] && echo y", vm.rootMode).out.contains("y") } }
    val rep by produceState<Triple<File, BootAnim.Report, BootAnim.Desc?>?>(null, path, tick) {
        value = withContext(Dispatchers.IO) {
            val f = File(path.trim())
            runCatching {
                if (!f.isFile || f.length() > BootAnim.MAX_ZIP) null else {
                    val d = BootAnim.readDesc(f)
                    Triple(f, BootAnim.check(BootAnim.list(f), d), runCatching { BootAnim.parseDesc(d ?: "") }.getOrNull())
                }
            }.getOrNull()
        }
    }
    val cands = remember(installed) { FontMod.candidates(installed) }
    LaunchedEffect(cands) { if (fontTarget.isEmpty() && cands.isNotEmpty()) fontTarget = cands.first() }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Boot animation", "boot animation"), style = MaterialTheme.typography.titleSmall)
        if (samsung) Err7(tr("Samsung devices usually play their own boot animation (qmg files), so bootanimation.zip may have no effect.", "أجهزة سامسونج غالبًا بتشغّل أنيميشن خاص بيها (ملفات qmg) فـ bootanimation.zip ممكن مايأثرش."))
        OutlinedTextField(path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("bootanimation.zip") })
        val r = rep
        if (r == null) H7(tr("No zip at that path", "مفيش zip في المسار ده"))
        else {
            r.second.problems.forEach { Err7(it) }
            r.second.warnings.forEach { H7(it) }
            r.third?.let { Mono("${it.width}x${it.height} @${it.fps}fps  ${it.parts.size} parts", size = 11) }
            Row {
                TextButton(enabled = r.third != null, onClick = { preview = !preview }) { Text(if (preview) tr("Stop preview", "وقّف المعاينة") else tr("Preview", "معاينة")) }
                if (r.second.problems.any { it.contains("compress") || it.contains("ضغط") }) TextButton(onClick = {
                    scope.launch {
                        val out = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, "bootanimation-stored.zip")
                        val e = withContext(Dispatchers.IO) { runCatching { BootAnim.repackStored(r.first, out) }.exceptionOrNull() }
                        vm.message = if (e == null) tr("Saved ${out.absolutePath}", "اتحفظ ${out.absolutePath}") else e.message
                        if (e == null) path = out.absolutePath
                        tick++
                    }
                }) { Text(tr("Fix compression", "صلّح الضغط")) }
            }
            if (preview && r.third != null) AnimPreview(r.first, r.third!!)
            val target = BootAnim.target(productHas)
            Button(enabled = r.second.problems.isEmpty(), onClick = {
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing created", "تجربة بدون تنفيذ"); return@Button }
                scope.launch {
                    val out = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, "zest-bootanim-module.zip")
                    val p = withContext(Dispatchers.IO) { runCatching { out.outputStream().use { BootAnim.buildModule(r.first, target, it) } }.getOrElse { listOf(it.message ?: "error") } }
                    if (p.isNotEmpty()) out.delete()
                    Audit.add(ctx, vm.rootMode, "bootanim-module", target, p.firstOrNull())
                    vm.message = if (p.isEmpty()) tr("Created ${out.absolutePath} (installs to $target)", "اتعمل ${out.absolutePath} (بيتثبّت في $target)") else ctx.getString(R.string.failed, p.first())
                }
            }) { Text(tr("Create Magisk module", "اعمل وحدة Magisk")) }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(tr("Font", "الخط"), style = MaterialTheme.typography.titleSmall)
        if (samsung) Err7(tr("One UI uses FlipFont for custom fonts; replacing a system font file here can break text. Prefer Samsung's own font setting.", "One UI بيستخدم FlipFont للخطوط المخصصة؛ استبدال ملف خط النظام هنا ممكن يبوّظ النصوص. الأفضل إعداد الخطوط بتاع سامسونج."))
        H7(tr("Replaces one installed font file systemlessly. Roboto-Regular is the usual UI font.", "بيستبدل ملف خط واحد من اللي على الجهاز بدون تعديل النظام. Roboto-Regular هو خط الواجهة المعتاد."))
        OutlinedTextField(fontPath, { fontPath = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(".ttf / .otf") })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cands.forEach { FilterChip(fontTarget == it, { fontTarget = it }, label = { Text(it) }) }
        }
        if (cands.isEmpty()) H7(tr("No Roboto / GoogleSans font found in /system/fonts", "مفيش خط Roboto / GoogleSans في /system/fonts"))
        Button(enabled = cands.isNotEmpty() && fontTarget.isNotEmpty() && File(fontPath.trim()).isFile, onClick = {
            if (vm.dryRun) { vm.message = tr("Dry-run, nothing created", "تجربة بدون تنفيذ"); return@Button }
            scope.launch {
                val out = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, "zest-font-module.zip")
                val p = withContext(Dispatchers.IO) { runCatching { out.outputStream().use { FontMod.buildModule(File(fontPath.trim()), fontTarget, installed, it) } }.getOrElse { listOf(it.message ?: "error") } }
                if (p.isNotEmpty()) out.delete()
                Audit.add(ctx, vm.rootMode, "font-module", fontTarget, p.firstOrNull())
                vm.message = if (p.isEmpty()) tr("Created ${out.absolutePath}", "اتعمل ${out.absolutePath}") else ctx.getString(R.string.failed, p.first())
            }
        }) { Text(tr("Create font module", "اعمل وحدة الخط")) }
        H7(tr("Modules are saved in ZestFiles. Keep a way to disable a module from recovery in case boot fails.", "الوحدات بتتحفظ في ZestFiles. خلّي عندك طريقة تعطّل الوحدة من الريكفري لو الإقلاع فشل."))
    }
}

@Composable
private fun AnimPreview(zip: File, d: BootAnim.Desc) {
    var frame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(zip, d) {
        withContext(Dispatchers.IO) {
            ZipFile(zip).use { z ->
                val names = z.entries().asSequence().map { BootAnim.ZEntry(it.name, true, it.size) }.toList()
                while (true) {
                    for (part in d.parts) {
                        val fr = BootAnim.frames(names, part.folder)
                        repeat(if (part.count == 0) 1 else minOf(part.count, 2)) {
                            for (n in fr) {
                                val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, d.width / 300) }
                                val bmp = z.getEntry(n)?.let { e -> z.getInputStream(e).use { BitmapFactory.decodeStream(it, null, opts) } }
                                if (bmp != null) frame = bmp.asImageBitmap()
                                delay(1000L / d.fps)
                            }
                        }
                        delay(part.pause * 1000L / d.fps)
                    }
                }
            }
        }
    }
    frame?.let { Image(it, null, Modifier.height(260.dp)) }
}

// ============================================================================ 17: app data browser

@Composable
internal fun AppDataScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pkg by remember { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<DbSession?>(null) }
    var table by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }
    var edit by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }   // row, column, text
    var confirmBack by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val pkgs by produceState<List<String>?>(null) { value = withContext(Dispatchers.IO) { AppData.packages() } }
    val p = pkg

    fun closeSession() { session?.close(); session = null; table = null; offset = 0 }
    DisposableEffect(Unit) { onDispose { session?.close() } }

    // ---- 1. pick a package
    if (p == null) {
        val l = pkgs
        if (l == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad)); return@NeedRoot }
        if (l.isEmpty()) {
            val diag by produceState("") { value = withContext(Dispatchers.IO) { AppData.diagnose() } }
            Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
                Text(tr("No app folders found in /data/data.", "مفيش مجلدات تطبيقات ظهرت في /data/data."))
                Spacer(Modifier.height(8.dp))
                Text(tr("This is what root answered:", "ده اللي الروت رد بيه:"), style = MaterialTheme.typography.labelMedium)
                Mono(diag)
            }
            return@NeedRoot
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(tr("Search packages", "ابحث في الباكدجات")) }, modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(l.filter { q.isBlank() || it.contains(q, true) }, key = { it }) { n -> ListItem(headlineContent = { Mono(n) }, modifier = Modifier.clickable { pkg = n }) }
            }
        }
        return@NeedRoot
    }

    // ---- 3. one table
    val s = session
    val t = table
    if (s != null && t != null) {
        BackHandler { table = null; offset = 0 }
        val page by produceState<DbSession.Page?>(null, t, offset, tick) { value = withContext(Dispatchers.IO) { runCatching { s.page(t, offset) }.getOrNull() } }
        val pg = page
        Column(Modifier.fillMaxSize().padding(pad).padding(8.dp)) {
            Text(t, style = MaterialTheme.typography.titleSmall)
            Mono(s.schema(t).take(400), size = 9)
            if (pg == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                if (pg.rowids == null) H7(tr("Read only (view or table without rowid)", "للقراءة بس (view أو جدول بدون rowid)"))
                Row {
                    TextButton(enabled = offset > 0, onClick = { offset = maxOf(0, offset - 100) }) { Text("◀") }
                    Text("${offset + 1}-${offset + pg.rows.size}", Modifier.align(Alignment.CenterVertically))
                    TextButton(enabled = pg.rows.size == 100, onClick = { offset += 100 }) { Text("▶") }
                    Spacer(Modifier.weight(1f))
                    if (s.dirty) Button(onClick = { confirmBack = true }) { Text(tr("Write back", "رجّع للتطبيق")) }
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(pg.rows.size) { r ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Column(Modifier.padding(8.dp)) {
                                pg.columns.forEachIndexed { c, name ->
                                    Row(Modifier.fillMaxWidth().clickable(enabled = pg.rowids != null) { edit = Triple(r, c, pg.rows[r][c]) }) {
                                        Mono(name + ": ", Modifier.weight(0.35f), size = 10)
                                        Mono(pg.rows[r][c], Modifier.weight(0.65f), size = 10)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val e = edit
        val ids = pg?.rowids
        if (e != null && pg != null && ids != null) {
            var text by remember(e) { mutableStateOf(e.third) }
            var asNull by remember(e) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { edit = null },
                title = { Text(pg.columns[e.second]) },
                text = {
                    Column {
                        OutlinedTextField(text, { text = it }, enabled = !asNull, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(asNull, { asNull = it }); Text("NULL") }
                        H7(tr("Changes stay in a copy until you press Write back.", "التغييرات بتفضل في نسخة لحد ما تدوس رجّع للتطبيق."))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val err = s.update(t, pg.columns[e.second], ids[e.first], text, pg.raw[e.first][e.second], asNull)
                        edit = null
                        if (err != null) vm.message = err else tick++
                    }) { Text(androidx.compose.ui.res.stringResource(R.string.ok)) }
                },
                dismissButton = { TextButton(onClick = { edit = null }) { Text(androidx.compose.ui.res.stringResource(R.string.cancel)) } },
            )
        }
        if (confirmBack) Confirm(
            tr("Stop $p, back up the original database to ZestFiles/AppDataBackups, and replace it with your edited copy?", "أوقف $p، وآخد نسخة من القاعدة الأصلية في ZestFiles/AppDataBackups، وأستبدلها بنسختك المعدّلة؟"),
            {
                confirmBack = false
                toolOp(vm, scope, ctx, "appdata-write", "$p/${s.name}", { tick++ }) { s.writeBack(vm.base, true) }
            },
            { confirmBack = false },
        )
        return@NeedRoot
    }

    // ---- 2. one package
    BackHandler { if (s != null) closeSession() else pkg = null }
    val dbs by produceState<List<String>?>(null, p) { value = withContext(Dispatchers.IO) { AppData.parseDbs(AppData.ls(p, "databases")) } }
    val prefs by produceState<List<String>?>(null, p) { value = withContext(Dispatchers.IO) { AppData.parseFiles(AppData.ls(p, "shared_prefs")) } }
    if (s != null) {
        Column(Modifier.fillMaxSize().padding(pad)) {
            Text(s.name, Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall)
            val tables = remember(s) { s.tables() }
            LazyColumn { items(tables, key = { it }) { n -> ListItem(headlineContent = { Text(n) }, modifier = Modifier.clickable { table = n; offset = 0 }) } }
        }
        return@NeedRoot
    }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Mono(p, size = 12)
        H7(tr("Databases open from a copy. Edit a running app's data only after stopping it: Write back does that for you.", "القواعد بتتفتح من نسخة. عدّل بيانات تطبيق شغال بعد ما توقفه: رجّع للتطبيق بيعمل كده."))
        Text("databases", style = MaterialTheme.typography.titleSmall)
        if (dbs == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        dbs?.forEach { n ->
            TextButton(onClick = {
                scope.launch {
                    val r = withContext(Dispatchers.IO) { DbSession.open(ctx.cacheDir, p, n) }
                    r.onSuccess { session = it }.onFailure { vm.message = it.message }
                }
            }) { Text(n) }
        }
        if (dbs?.isEmpty() == true) H7("-")
        Text("shared_prefs", style = MaterialTheme.typography.titleSmall)
        prefs?.forEach { n -> TextButton(onClick = { vm.openEditor(FileItem(n, "${AppData.ROOT}/$p/shared_prefs/$n", false, 0, 0)) }) { Text(n) } }
        if (prefs?.isEmpty() == true) H7("-")
        TextButton(onClick = { vm.sub = null; vm.navigate("${AppData.ROOT}/$p") }) { Text(tr("Open folder in the file browser", "افتح المجلد في مدير الملفات")) }
    }
}
