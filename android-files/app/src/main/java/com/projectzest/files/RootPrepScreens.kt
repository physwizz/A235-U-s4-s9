@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun easy10Title(s: Sub): String = when (s) {
    Sub.ROOTPREP -> tr("Root prep: device check", "تجهيز الروت: فحص الجهاز")
    Sub.BOOTPATCH -> tr("Patch boot.img (Magisk)", "تعديل boot.img (Magisk)")
    else -> ""
}

@Composable
private fun Hint10(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Err10(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

@Composable
private fun IssueCard10(i: RootEnv.Issue) {
    val cs = MaterialTheme.colorScheme
    val c = when (i.level) {
        RootEnv.Level.HIGH -> cs.error
        RootEnv.Level.WARN -> cs.tertiary
        RootEnv.Level.INFO -> cs.onSurface
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(i.title, style = MaterialTheme.typography.titleSmall, color = c)
            Text(i.fix, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Switch10(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(headlineContent = { Text(label) }, trailingContent = { Switch(checked = checked, onCheckedChange = onChange) })
}

private fun outDir(vm: FilesViewModel) = File(File(vm.base, "ZestFiles"), "rootprep")

// ============================================================================ 3: device check + backup

@Composable
internal fun RootPrepScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var tick by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var src by remember { mutableStateOf("") }
    var done by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val facts by produceState<RootPrep.Facts?>(null, tick, vm.rootMode) {
        value = null
        value = withContext(Dispatchers.IO) { RootPrep.collect(vm.rootMode) }
    }
    val f = facts
    if (f == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))
        return
    }
    val t = RootPrep.target(f)
    val items = RootPrep.advise(f)
    val steps = RootPrep.flashSteps(f, t.name, "magisk_patched.img", if (f.samsung) "magisk_patched.tar" else null)
    LaunchedEffect(f) { if (src.isBlank()) src = RootPrep.devicePath(f, t.name) ?: "${vm.base}/Download/${t.name}.img" }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint10(tr("Read only. Nothing is flashed from Zile. Turn on root mode to see the partitions.", "للقراءة بس. Zile مبيفلاشش حاجة. شغّل وضع الروت عشان تشوف الأقسام."))
        Mono("${f.brand} ${f.model}\nAndroid ${f.release} (SDK ${f.sdk})  patch ${f.secPatch}\nkernel ${f.kernel}\nA/B ${f.ab}  slot ${f.slot}\nabi ${f.abis.joinToString(",")}" + (if (f.parts.isNotEmpty()) "\n" + f.parts.entries.joinToString("  ") { "${it.key} ${it.value / 1048576}MB" } else ""), size = 11)
        items.forEach { IssueCard10(it) }

        Text(tr("Backup the stock image first", "اعمل نسخة احتياطية من الصورة الأصلية الأول"), style = MaterialTheme.typography.titleSmall)
        Hint10(tr("A partition (root) or a file. The copy is checked against the source with SHA-256. Saved in ZestFiles/rootprep.", "قسم (بالروت) أو ملف. النسخة بتتقارن بالأصل بـ SHA-256. بتتحفظ في ZestFiles/rootprep."))
        OutlinedTextField(src, { src = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Source", "المصدر")) })
        Button(enabled = !busy && src.isNotBlank(), onClick = {
            busy = true; done = null; err = null
            scope.launch {
                val dest = File(File(outDir(vm), "backups"), RootPrep.backupName(f, t.name, RootPrep.stamp()))
                val r = withContext(Dispatchers.IO) { RootPrep.backup(src.trim(), dest, vm.rootMode, ctx.cacheDir) }
                busy = false
                r.onSuccess { done = "${dest.absolutePath}\n${it.size} B\nSHA-256 ${it.sha256}" + (if (it.deviceSha != null) "\n" + tr("matches the partition", "مطابق للقسم") else "") }
                    .onFailure { err = it.message }
                Audit.add(ctx, vm.rootMode, "rootprep-backup", src, err)
            }
        }) { Text(tr("Backup", "نسخة احتياطية")) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        done?.let { Mono(it, size = 10) }
        err?.let { Err10(it) }

        Text(tr("How to flash the patched image", "إزاي تفلاش الصورة المعدّلة"), style = MaterialTheme.typography.titleSmall)
        steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }
        Row {
            TextButton(onClick = { clip.setText(AnnotatedString(RootPrep.report(f, items, steps))); vm.message = tr("Copied", "اتنسخ") }) { Text(tr("Copy report", "انسخ التقرير")) }
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "تحديث")) }
        }
    }
}

// ============================================================================ 1: patch with Magisk's own script

@Composable
internal fun BootPatchScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val facts by produceState<RootPrep.Facts?>(null, vm.rootMode) { value = withContext(Dispatchers.IO) { RootPrep.collect(vm.rootMode) } }
    val f = facts
    var stock by remember { mutableStateOf("${vm.base}/Download/boot.img") }
    var apk by remember { mutableStateOf("${vm.base}/Download/Magisk.apk") }
    var keepVerity by remember { mutableStateOf(true) }
    var keepEnc by remember { mutableStateOf(true) }
    var vbmeta by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var issues by remember { mutableStateOf<List<RootEnv.Issue>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    var out by remember { mutableStateOf<String?>(null) }
    var flash by remember { mutableStateOf<List<String>>(emptyList()) }
    val opts = MagiskPatch.Options(keepVerity, keepEnc, vbmeta, recovery)

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint10(tr("Zile runs Magisk's own boot_patch.sh with the magiskboot from the Magisk APK you give it (nothing of Magisk is inside Zile). The Magisk app does not need to be installed. Make a backup first (Root prep).", "Zile بيشغّل boot_patch.sh بتاع Magisk نفسه مع magiskboot من Magisk APK اللي انت بتديه (مفيش حاجة من Magisk جوه Zile). مش لازم تطبيق Magisk يكون متثبّت. اعمل نسخة احتياطية الأول (تجهيز الروت)."))
        OutlinedTextField(stock, { stock = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Stock boot.img / init_boot.img (file, or partition with root)", "boot.img / init_boot.img الأصلي (ملف، أو قسم بالروت)")) })
        if (f != null) {
            val t = RootPrep.target(f)
            val dev = RootPrep.devicePath(f, t.name)
            if (dev != null) TextButton(onClick = { stock = dev }) { Text(tr("Use my ${t.name} partition", "استخدم قسم ${t.name} بتاعي")) }
        }
        OutlinedTextField(apk, { apk = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Magisk APK (official)", "Magisk APK (الرسمي)")) })
        Switch10(tr("Keep dm-verity / AVB", "سيب dm-verity / AVB"), keepVerity) { keepVerity = it }
        Switch10(tr("Keep force encryption", "سيب التشفير الإجباري"), keepEnc) { keepEnc = it }
        Switch10(tr("Patch vbmeta flag", "عدّل علامة vbmeta"), vbmeta) { vbmeta = it }
        Switch10(tr("Recovery mode (only for recovery.img of A-only phones)", "Recovery mode (لـ recovery.img في أجهزة A-only بس)"), recovery) { recovery = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy, onClick = {
                err = null; out = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        runCatching {
                            val head = BootImg.readRange(stock.trim(), 0, 4096, vm.rootMode, ctx.cacheDir) ?: throw IllegalArgumentException(tr("Cannot read $stock", "مقدرتش أقرا $stock"))
                            val len = File(stock.trim()).let { if (it.isFile) it.length() else -1L }
                            RootPrep.checkImage(BootImg.parse(head), f, len)
                        }
                    }
                    r.onSuccess { issues = it; if (it.isEmpty()) out = tr("The image looks fine.", "الصورة شكلها سليم.") }.onFailure { issues = emptyList(); err = it.message }
                }
            }) { Text(tr("Check image", "افحص الصورة")) }
            Button(enabled = !busy && stock.isNotBlank() && apk.isNotBlank(), onClick = { asking = true }) { Text(tr("Patch", "عدّل")) }
        }
        OutlinedButton(enabled = !busy, onClick = {
            busy = true; err = null; out = null
            scope.launch {
                val r = withContext(Dispatchers.IO) { MagiskPatch.kit(stock.trim(), File(apk.trim()), Build.SUPPORTED_ABIS.toList(), opts, outDir(vm), vm.rootMode, ctx.cacheDir) }
                busy = false
                r.onSuccess { out = tr("Kit saved: ${it.absolutePath}\nRun README.txt from a PC with adb.", "الحزمة اتحفظت: ${it.absolutePath}\nشغّل README.txt من كمبيوتر بـ adb.") }.onFailure { err = it.message }
            }
        }) { Text(tr("Export kit (no root, run from a PC)", "صدّر حزمة (من غير روت، من كمبيوتر)")) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        issues.forEach { IssueCard10(it) }
        err?.let { Err10(it) }
        out?.let { Mono(it, size = 10) }
        if (flash.isNotEmpty()) {
            Text(tr("Flash it", "الفلاش"), style = MaterialTheme.typography.titleSmall)
            flash.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = { clip.setText(AnnotatedString(flash.joinToString("\n"))) }) { Text(tr("Copy", "نسخ")) }
        }
    }

    if (asking) {
        Confirm(
            tr("Patch ${File(stock.trim()).name} with the Magisk APK you chose? The original is not changed. Nothing is flashed.", "تعديل ${File(stock.trim()).name} بالـ Magisk APK اللي اخترته؟ الأصلي مش بيتغيّر. ومفيش حاجة بتتفلاش."),
            {
                asking = false
                busy = true; err = null; out = null; flash = emptyList()
                scope.launch {
                    val abis = Build.SUPPORTED_ABIS.toList()
                    val r = withContext(Dispatchers.IO) {
                        val ver = ctx.packageManager.getPackageArchiveInfo(apk.trim(), 0)?.versionName ?: "x"
                        val part = f?.let { RootPrep.target(it).name } ?: "boot"
                        MagiskPatch.patch(stock.trim(), File(apk.trim()), abis, opts, ver, part, f?.samsung == true, File(outDir(vm), "out"), ctx.cacheDir, vm.rootMode)
                    }
                    busy = false
                    r.onSuccess {
                        out = "${it.img.absolutePath}\n${it.tar?.absolutePath ?: ""}\n${it.size} B  SHA-256 ${it.sha256}\n\n${it.log}"
                        if (f != null) flash = RootPrep.flashSteps(f, RootPrep.target(f).name, it.img.absolutePath, it.tar?.absolutePath)
                    }.onFailure { err = it.message }
                    Audit.add(ctx, vm.rootMode, "boot-patch", stock, err)
                }
            },
            { asking = false },
        )
    }
}
