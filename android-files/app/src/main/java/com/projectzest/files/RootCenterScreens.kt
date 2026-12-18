@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.content.Context
import android.net.Uri
import android.os.Process
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun easy9Title(s: Sub): String = when (s) {
    Sub.ROOTSTATUS -> tr("Root status", "حالة الروت")
    Sub.MODMGR -> tr("Module manager", "مدير الموديولات")
    Sub.SUMGR -> tr("Superuser manager", "مدير Superuser")
    Sub.DENYLIST -> tr("DenyList / hide root", "DenyList / إخفاء الروت")
    Sub.ROOTLOGS -> tr("Root logs", "سجلات الروت")
    Sub.PANIC -> tr("Emergency button", "زرار الطوارئ")
    Sub.SEPOLICY -> tr("Live SELinux rules", "قواعد SELinux المباشرة")
    else -> ""
}

// ---------------------------------------------------------------- shared bits

/** Package label, or the package name when the app is not installed for this user. */
private fun labelOf9(ctx: Context, pkg: String): String = try {
    val pm = ctx.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

@Composable
private fun Hint9(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Busy9(pad: PaddingValues) = LinearProgressIndicator(Modifier.fillMaxWidth().padding(pad))

/** One dialog that shows the result text of a command (install output, action.sh ...). */
@Composable
private fun OutputDialog9(title: String, text: String, onClose: () -> Unit) {
    val clip = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Box(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Mono(text.ifBlank { "(empty)" }, size = 11) } },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Close", "إغلاق")) } },
        dismissButton = { TextButton(onClick = { clip.setText(AnnotatedString(text)) }) { Text(tr("Copy", "نسخ")) } },
    )
}

/** Searchable list of installed apps: (package, label). */
@Composable
private fun AppPickerDialog9(apps: List<Pair<String, String>>, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = remember(q, apps) {
        val t = q.trim().lowercase()
        if (t.isEmpty()) apps else apps.filter { it.first.lowercase().contains(t) || it.second.lowercase().contains(t) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Pick an app", "اختار تطبيق")) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(tr("Search", "بحث")) }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown.take(300)) { (pkg, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            supportingContent = { Text(pkg, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.clickable { onPick(pkg) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "إلغاء")) } },
    )
}

private fun levelColor9(l: RootEnv.Level, cs: ColorScheme) = when (l) {
    RootEnv.Level.HIGH -> cs.error
    RootEnv.Level.WARN -> cs.tertiary
    RootEnv.Level.INFO -> cs.primary
}

// ============================================================================ root status
@Composable
internal fun RootStatusScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    class Snap(val s: RootEnv.Status, val mods: List<ModMgr.Mod>, val deny: List<DenyList.Entry>)

    val snap by produceState<Snap?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            val s = RootEnv.collect()
            val mods = ModMgr.list()
            val deny = if (s.kind == RootEnv.Kind.MAGISK) DenyList.list() else emptyList()
            Snap(s, mods, deny)
        }
    }
    val d = snap
    if (d == null) { Busy9(pad); return@NeedRoot }
    val s = d.s
    val issues = RootEnv.diagnose(s, d.mods, d.deny, ctx.packageName, ModMgr.companionInstalled(d.mods))

    fun yesNo(v: Boolean?) = when (v) { true -> tr("on", "شغّال"); false -> tr("off", "مطفي"); null -> tr("n/a", "مش متاح") }

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (s.kind == RootEnv.Kind.UNKNOWN) tr("Root manager: not recognised", "مدير الروت: مش متعرّف عليه")
                        else "${s.kind.label} ${s.version}".trim(),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (s.code.isNotBlank()) Text(tr("Version code: ${s.code}", "رقم الإصدار: ${s.code}"), style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("su: " + (s.suPath.ifBlank { tr("not found", "مش موجود") }) + (if (s.suVersion.isNotBlank()) "  (${s.suVersion})" else ""))
                    Text("SELinux: " + s.selinux.ifBlank { "?" })
                    Text("Zygisk: " + (if (s.kind == RootEnv.Kind.MAGISK) yesNo(s.zygisk) else tr("comes from a module", "بييجي من موديول")))
                    Text("DenyList: " + (if (s.kind == RootEnv.Kind.MAGISK) yesNo(s.denyEnforced) else tr("n/a", "مش متاح")))
                    Text(tr("Modules: ${d.mods.size} (${d.mods.count { it.disabled }} off)", "الموديولات: ${d.mods.size} (${d.mods.count { it.disabled }} معطّل)"))
                    Text("uid: " + s.uid.ifBlank { "?" })
                }
            }
        }
        item {
            Text(
                if (issues.isEmpty()) tr("Nothing wrong found.", "مفيش مشاكل ظاهرة.")
                else tr("What I found (${issues.size})", "اللي لقيته (${issues.size})"),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(issues) { i ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(i.title, color = levelColor9(i.level, MaterialTheme.colorScheme), style = MaterialTheme.typography.titleSmall)
                    Text(i.fix, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { tick++ }) { Text(tr("Check again", "افحص تاني")) }
                OutlinedButton(onClick = { vm.sub = Sub.MODMGR }) { Text(tr("Modules", "الموديولات")) }
                OutlinedButton(onClick = { vm.sub = Sub.DENYLIST }) { Text("DenyList") }
                OutlinedButton(onClick = { vm.sub = Sub.PANIC }) { Text(tr("Emergency", "الطوارئ")) }
            }
        }
    }
}

// ============================================================================ module manager
@Composable
internal fun ModMgrScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var sel by remember { mutableStateOf<ModMgr.Mod?>(null) }
    var tab by remember { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf<ModMgr.Mod?>(null) }
    var output by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingZip by remember { mutableStateOf<Pair<File, ModMgr.ZipInfo>?>(null) }
    var working by remember { mutableStateOf(false) }

    val data by produceState<Pair<List<ModMgr.Mod>, RootEnv.Kind>?>(null, tick) {
        value = withContext(Dispatchers.IO) { ModMgr.list() to RootEnv.parseStatus(RootEnv.parseKv(Shell.run(RootEnv.SCRIPT, true).out)).kind }
    }

    BackHandler(sel != null) { sel = null }

    /** [bundled] = the zip that ships inside the APK (the APK signature already covers it). Any other zip that claims to be the companion must carry a valid signature. */
    fun stage(file: File, bundled: Boolean = false) {
        val info = ModMgr.readZip(file)
        if (info.error != null) { vm.message = info.error; return }
        if (!bundled && info.id == ModMgr.COMPANION_ID) {
            val why = UpdateVerify.verifyZip(file)
            if (why != null) {
                vm.message = UpdateVerify.explain(why).let { tr(it.first, it.second) }
                scope.launch(Dispatchers.IO) { Audit.add(ctx, false, "companion-zip-refused", why.name, null) }
                return
            }
        }
        pendingZip = file to info
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(ctx.cacheDir, "mod-install.zip")
                    ctx.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                    out
                }.getOrNull()
            }
            if (f == null) vm.message = tr("Could not read that file", "معرفتش أقرا الملف ده") else stage(f)
        }
    }

    fun stageCompanion() {
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(ctx.cacheDir, "mod-install.zip")
                    ctx.assets.open(ModMgr.COMPANION_ASSET).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                    out
                }.getOrNull()
            }
            if (f == null) vm.message = tr("The companion zip is missing from the app", "ملف الموديول المرافق مش موجود في التطبيق") else stage(f, bundled = true)
        }
    }

    val d = data
    if (d == null) { Busy9(pad); return@NeedRoot }
    val kind = d.second
    val mods = d.first

    pendingZip?.let { (file, info) ->
        Confirm(
            tr(
                "Install \"${info.name}\" ${info.version} (id ${info.id}) with ${kind.label}? Its install script runs as root. Install only modules you trust, and reboot after.",
                "تثبّت \"${info.name}\" ${info.version} (id ${info.id}) بـ ${kind.label}؟ سكربت التثبيت بيشتغل بصلاحية الروت. ثبّت موديولات بتثق فيها بس، وريبوت بعدها.",
            ),
            ok = tr("Install", "تثبيت"),
            undo = tr("Not guaranteed. Removing the module may not revert what its script changed.", "غير مضمون. حذف الموديول قد لا يعيد ما غيّره السكربت."),
            onYes = {
                pendingZip = null
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing installed", "تجربة بدون تنفيذ، مفيش حاجة اتثبّتت") } else {
                working = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { ModMgr.install(kind, file) }
                    val text = (r.out + (if (r.err.isNotBlank()) "\n" + r.err else "")).trim()
                    withContext(Dispatchers.IO) {
                        Audit.add(ctx, true, "module-install", "${info.id} ${info.version}", r.errText())
                        ModMgr.saveLog(vm.base, info.id, text)
                    }
                    working = false
                    tick++
                    output = (if (r.ok) tr("Installed: reboot to use it", "اتثبّت: اعمل ريبوت عشان يشتغل") else tr("Install failed", "التثبيت فشل")) to text
                }
                }
            },
            onNo = { pendingZip = null },
        )
    }
    confirmDelete?.let { m ->
        Confirm(
            tr(
                "Remove \"${m.name}\" at the next reboot? Its uninstall script runs and the folder is deleted then. You can undo this until you reboot.",
                "تشيل \"${m.name}\" في الريبوت الجاي؟ سكربت الإزالة بيشتغل والفولدر بيتمسح وقتها. تقدر تتراجع قبل الريبوت.",
            ),
            onYes = { confirmDelete = null; toolOp(vm, scope, ctx, "module-remove", m.id, { tick++ }) { ModMgr.markRemove(m.id, true) } },
            onNo = { confirmDelete = null },
        )
    }
    output?.let { (t, body) -> OutputDialog9(t, body) { output = null } }

    val cur = sel?.let { s -> mods.firstOrNull { it.id == s.id } }
    if (cur != null) {
        ModDetail9(vm, cur, tab, { tab = it }, { confirmDelete = cur }, { tick++ }, { t, b -> output = t to b })
        return@NeedRoot
    }

    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        item {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !working, onClick = { picker.launch(arrayOf("*/*")) }) { Text(tr("Install zip", "ثبّت zip")) }
                    OutlinedButton(enabled = !working, onClick = { stageCompanion() }) {
                        Text(if (ModMgr.companionInstalled(mods)) tr("Update Zile Companion", "حدّث موديول Zile المرافق") else tr("Install Zile Companion", "ثبّت موديول Zile المرافق"))
                    }
                }
                Hint9(tr("Installing uses ${kind.label}'s own installer, so customize.sh runs like in its app. Tap a module for its files and log.", "التثبيت بيستخدم مثبّت ${kind.label} نفسه، فـ customize.sh بيشتغل زي ما في تطبيقه. اضغط على موديول تشوف ملفاته وسجله."))
                if (kind == RootEnv.Kind.UNKNOWN) Text(tr("No root manager recognised: installing is off.", "مدير الروت مش متعرّف عليه: التثبيت مقفول."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
        if (mods.isEmpty()) item { Text(tr("No modules installed", "مفيش موديولات متثبّتة"), Modifier.padding(24.dp)) }
        items(mods) { m ->
            ListItem(
                headlineContent = { Text(m.name + (if (m.version.isNotBlank()) "  ${m.version}" else "")) },
                supportingContent = {
                    val flags = buildList {
                        if (m.remove) add(tr("removal at reboot", "هيتشال في الريبوت"))
                        else if (m.disabled) add(tr("disabled", "معطّل"))
                        if (m.zygisk) add("Zygisk")
                    }
                    Text((listOf(m.id) + flags).joinToString("  ·  "), style = MaterialTheme.typography.bodySmall)
                },
                trailingContent = {
                    Switch(checked = !m.disabled && !m.remove, enabled = !m.remove, onCheckedChange = { on ->
                        toolOp(vm, scope, ctx, "module", "${m.id} ${if (on) "enable" else "disable"}", { tick++ }) { ModMgr.setDisabled(m.id, !on) }
                    })
                },
                modifier = Modifier.clickable { sel = m; tab = 0 },
            )
        }
    }
}

@Composable
private fun ModDetail9(
    vm: FilesViewModel, m: ModMgr.Mod, tab: Int, setTab: (Int) -> Unit,
    askDelete: () -> Unit, refresh: () -> Unit, show: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by produceState<List<ModMgr.FileRow>?>(null, m.id, tab) { if (tab == 0) value = withContext(Dispatchers.IO) { ModMgr.files(m.id) } }
    val log by produceState<String?>(null, m.id, tab) { if (tab == 1) value = withContext(Dispatchers.IO) { ModMgr.log(m.id) } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleLarge)
            Text("${m.id}  ${m.version}  ${m.author}".trim(), style = MaterialTheme.typography.bodySmall)
            if (m.desc.isNotBlank()) Text(m.desc, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m.remove) {
                    OutlinedButton(onClick = { toolOp(vm, scope, ctx, "module-remove-undo", m.id, refresh) { ModMgr.markRemove(m.id, false) } }) { Text(tr("Undo removal", "الغي الإزالة")) }
                } else {
                    OutlinedButton(onClick = askDelete) { Text(tr("Delete", "احذف")) }
                }
                if (m.hasAction && !m.disabled) {
                    OutlinedButton(onClick = {
                        val c = ModMgr.actionCommand(m.id)
                        if (c == null) vm.message = "bad module id"
                        else if (vm.dryRun) vm.message = tr("Dry-run, nothing ran", "تجربة بدون تنفيذ، مفيش حاجة اشتغلت")
                        else scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                val x = Shell.run(c, true)
                                Audit.add(ctx, true, "module-action", m.id, x.errText())
                                x
                            }
                            show("Action: ${m.name}", (r.out + r.err).trim())
                        }
                    }) { Text("Action") }
                }
            }
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { setTab(0) }, text = { Text(tr("Files", "الملفات")) })
            Tab(selected = tab == 1, onClick = { setTab(1) }, text = { Text(tr("Log", "السجل")) })
        }
        if (tab == 0) {
            val f = files
            if (f == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(Modifier.fillMaxSize()) {
                items(f) { row ->
                    ListItem(
                        headlineContent = { Mono(row.rel + if (row.isDir) "/" else "", size = 12) },
                        leadingContent = { Icon(if (row.isDir) Icons.Rounded.Folder else Icons.Rounded.Description, null) },
                        modifier = Modifier.clickable(enabled = !row.isDir) {
                            val path = ModMgr.filePath(m.id, row.rel) ?: return@clickable
                            val name = File(path).name
                            if (Fs.isTextLike(name)) vm.openEditor(FileItem(name, path, false, 0, 0))
                            else vm.message = tr("Not a text file", "مش ملف نصي")
                        },
                    )
                }
            }
        } else {
            val t = log
            if (t == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) { Mono(t.ifBlank { "(empty)" }, size = 11) }
        }
    }
}

// ============================================================================ superuser manager
@Composable
internal fun SuMgrScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var grant by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val own = remember { Process.myUid() }

    class Data(val kind: RootEnv.Kind, val pol: List<SuMgr.Policy>, val pkgs: List<Pair<String, Int>>)

    val data by produceState<Data?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            val k = RootEnv.parseStatus(RootEnv.parseKv(Shell.run(RootEnv.SCRIPT, true).out)).kind
            Data(k, if (k == RootEnv.Kind.MAGISK) SuMgr.list() else emptyList(), SuMgr.packages())
        }
    }
    val d = data
    if (d == null) { Busy9(pad); return@NeedRoot }
    if (d.kind != RootEnv.Kind.MAGISK) {
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("${d.kind.label} keeps its root list inside the kernel", "${d.kind.label} بيحتفظ بقائمة الروت جوه الكيرنل"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(
                    "Only the ${d.kind.label} manager app can read and change it, through a kernel interface that a shell command cannot reach. Use its own Superuser tab. Zile edits the list only on Magisk, where it is an ordinary database.",
                    "تطبيق مدير ${d.kind.label} بس هو اللي يقدر يقراها ويعدّلها، عن طريق واجهة في الكيرنل مش بتتوصّل بأمر شل. استخدم تبويب Superuser بتاعه. Zile بيعدّل القائمة على Magisk بس، لأنها هناك قاعدة بيانات عادية.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return@NeedRoot
    }
    val byUid = d.pkgs.groupBy({ it.second }, { it.first })

    grant?.let { (uid, name) ->
        Confirm(
            tr("Give root to \"$name\"? It will be able to do anything on this phone.", "تدّي الروت لـ \"$name\"؟ هيقدر يعمل أي حاجة في الموبايل."),
            onYes = { grant = null; toolOp(vm, scope, ctx, "su-grant", "uid $uid $name", { tick++ }) { SuMgr.set(uid, true) } },
            onNo = { grant = null },
            ok = tr("Grant root", "منح الروت"),
            undo = tr("You can revoke root later, but not what the app already did.", "يمكنك سحب الروت لاحقًا، لكن لا يمكن التراجع عما نفّذه التطبيق."),
        )
    }
    if (picking) {
        val apps = remember(d) {
            d.pkgs.filter { it.second != own && it.second >= 10000 && d.pol.none { p -> p.uid == it.second } }
                .map { it.first to labelOf9(ctx, it.first) }.sortedBy { it.second.lowercase() }
        }
        AppPickerDialog9(apps, { pkg ->
            picking = false
            val uid = d.pkgs.firstOrNull { it.first == pkg }?.second
            if (uid != null) grant = uid to labelOf9(ctx, pkg)
        }, { picking = false })
    }

    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        item {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { picking = true }) { Text(tr("Give root to an app", "ادّي الروت لتطبيق")) }
                Hint9(tr("Reads and writes Magisk's database. The switch is allow / deny; the bin removes the entry so the app asks again. Zile's own entry is locked.", "بيقرا ويكتب في قاعدة بيانات Magisk. المفتاح مسموح / مرفوض؛ السلة بتشيل السطر فالتطبيق يسأل تاني. سطر Zile نفسه مقفول."))
            }
            HorizontalDivider()
        }
        if (d.pol.isEmpty()) item { Text(tr("No app has asked for root yet", "مفيش تطبيق طلب روت لسه"), Modifier.padding(24.dp)) }
        items(d.pol) { p ->
            val pk = byUid[p.uid].orEmpty()
            val name = if (pk.isEmpty()) "uid ${p.uid}" else labelOf9(ctx, pk.first())
            val locked = !SuMgr.canChange(p.uid, own)
            ListItem(
                headlineContent = { Text(name) },
                supportingContent = { Text((if (pk.isEmpty()) tr("not installed", "مش متثبّت") else pk.joinToString(", ")) + "  ·  uid ${p.uid}", style = MaterialTheme.typography.bodySmall) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(enabled = !locked, onClick = { toolOp(vm, scope, ctx, "su-forget", "uid ${p.uid} $name", { tick++ }) { SuMgr.forget(p.uid) } }) {
                            Icon(Icons.Rounded.Delete, tr("Forget", "انسى"))
                        }
                        Switch(checked = p.allowed, enabled = !locked, onCheckedChange = { on ->
                            if (on) grant = p.uid to name
                            else toolOp(vm, scope, ctx, "su-deny", "uid ${p.uid} $name", { tick++ }) { SuMgr.set(p.uid, false) }
                        })
                    }
                },
            )
        }
    }
}

// ============================================================================ DenyList
@Composable
internal fun DenyListScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }

    class Data(val kind: RootEnv.Kind, val list: List<DenyList.Entry>, val on: Boolean?, val zy: Boolean?, val pkgs: List<Pair<String, Int>>)

    val data by produceState<Data?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            val st = RootEnv.collect()
            Data(st.kind, if (st.kind == RootEnv.Kind.MAGISK) DenyList.list() else emptyList(), st.denyEnforced, st.zygisk, SuMgr.packages())
        }
    }
    val d = data
    if (d == null) { Busy9(pad); return@NeedRoot }
    if (d.kind != RootEnv.Kind.MAGISK) {
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Hiding root on ${d.kind.label}", "إخفاء الروت على ${d.kind.label}"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr(
                    "Magisk's DenyList is a Magisk command. On ${d.kind.label} the same job is the per-app \"umount modules\" switch in the manager app (Superuser tab), plus a Zygisk module such as Zygisk Next with its own denylist. A shell command cannot set it from here.",
                    "الـ DenyList أمر خاص بـ Magisk. على ${d.kind.label} نفس الشغل بيتعمل بمفتاح \"umount modules\" لكل تطبيق في تطبيق المدير (تبويب Superuser)، مع موديول Zygisk زي Zygisk Next وله denylist خاص بيه. أمر شل مش هيقدر يظبطه من هنا.",
                ),
            )
        }
        return@NeedRoot
    }
    val groups = DenyList.group(d.list)
    val zile = d.list.any { it.pkg == ctx.packageName }

    if (picking) {
        val apps = remember(d) {
            d.pkgs.map { it.first }.filter { p -> d.list.none { it.pkg == p } }.distinct()
                .map { it to labelOf9(ctx, it) }.sortedBy { it.second.lowercase() }
        }
        AppPickerDialog9(apps, { pkg ->
            picking = false
            toolOp(vm, scope, ctx, "denylist-add", pkg, { tick++ }) { DenyList.run(DenyList.addCommand(pkg)) }
        }, { picking = false })
    }

    LazyColumn(Modifier.fillMaxSize().padding(pad)) {
        item {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListItem(
                    headlineContent = { Text(tr("DenyList enforced", "تفعيل الـ DenyList")) },
                    supportingContent = {
                        Text(
                            if (d.zy == false) tr("Zygisk is off: the list does nothing until Zygisk is on.", "Zygisk مطفي: القائمة مبتعملش حاجة لحد ما تشغّله.")
                            else tr("Apps in this list do not see root or modules.", "التطبيقات في القائمة دي مبتشوفش الروت ولا الموديولات."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        Switch(checked = d.on == true, onCheckedChange = { on ->
                            toolOp(vm, scope, ctx, "denylist-enforce", if (on) "on" else "off", { tick++ }) { DenyList.run(DenyList.enforceCommand(on)) }
                        })
                    },
                )
                if (zile) Text(tr("Zile itself is in the list: root is hidden from Zile. Remove it below.", "Zile نفسه في القائمة: الروت مخفي عنه. شيله من تحت."), color = MaterialTheme.colorScheme.error)
                Button(onClick = { picking = true }) { Text(tr("Hide root from an app", "اخفي الروت عن تطبيق")) }
            }
            HorizontalDivider()
        }
        if (groups.isEmpty()) item { Text(tr("The list is empty", "القائمة فاضية"), Modifier.padding(24.dp)) }
        items(groups) { (pkg, n) ->
            ListItem(
                headlineContent = { Text(labelOf9(ctx, pkg)) },
                supportingContent = { Text("$pkg  ·  " + tr("$n process(es)", "$n عملية"), style = MaterialTheme.typography.bodySmall) },
                trailingContent = {
                    IconButton(onClick = {
                        val entries = d.list.filter { it.pkg == pkg }
                        toolOp(vm, scope, ctx, "denylist-remove", pkg, { tick++ }) {
                            entries.firstNotNullOfOrNull { DenyList.run(DenyList.removeCommand(it)) }
                        }
                    }) { Icon(Icons.Rounded.Delete, tr("Remove", "شيل")) }
                },
            )
        }
    }
}

// ============================================================================ root logs
@Composable
internal fun RootLogsScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val clip = LocalClipboardManager.current
    var tab by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }

    class Data(val kind: RootEnv.Kind, val su: List<RootLogs.SuLog>, val mgr: String)

    val data by produceState<Data?>(null, tick, tab) {
        value = withContext(Dispatchers.IO) {
            val k = RootEnv.parseStatus(RootEnv.parseKv(Shell.run(RootEnv.SCRIPT, true).out)).kind
            Data(k, if (tab == 0 && k == RootEnv.Kind.MAGISK) RootLogs.suLogs() else emptyList(), if (tab == 1) RootLogs.managerLog(k) else "")
        }
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(tr("su log", "سجل su")) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(tr("Manager log", "سجل المدير")) })
        }
        val d = data
        if (d == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "حدّث")) }
            if (tab == 1) TextButton(onClick = { clip.setText(AnnotatedString(d.mgr)) }) { Text(tr("Copy", "نسخ")) }
        }
        if (tab == 0) {
            when {
                d.kind != RootEnv.Kind.MAGISK -> Hint9(tr("The su log is stored by Magisk. For ${d.kind.label} see the Manager log tab and the manager app.", "سجل su بيتخزّن في Magisk. لـ ${d.kind.label} شوف تبويب سجل المدير وتطبيق المدير."))
                d.su.isEmpty() -> Text(tr("No su requests logged", "مفيش طلبات su متسجّلة"), Modifier.padding(24.dp))
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(d.su) { l ->
                        ListItem(
                            overlineContent = { Text(RootLogs.fmtTime(l.time), style = MaterialTheme.typography.labelSmall) },
                            headlineContent = { Text(l.pkg.ifBlank { "uid ${l.uid}" }) },
                            supportingContent = { Mono(l.cmd.ifBlank { "-" }, size = 11) },
                            trailingContent = {
                                Text(
                                    RootLogs.actionText(l.action),
                                    color = if (l.action == SuMgr.ALLOW) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) { Mono(d.mgr, size = 11) }
        }
    }
}

// ============================================================================ emergency button
@Composable
internal fun PanicScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var withScripts by remember { mutableStateOf(true) }
    var confirmPanic by remember { mutableStateOf(false) }
    var confirmReboot by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }

    class Data(val mods: List<ModMgr.Mod>, val state: Panic.Counts)

    val data by produceState<Data?>(null, tick) { value = withContext(Dispatchers.IO) { Data(ModMgr.list(), Panic.readState()) } }
    val d = data
    if (d == null) { Busy9(pad); return@NeedRoot }
    val on = d.mods.count { !it.disabled }
    val hasState = d.state.modules + d.state.scripts > 0

    /** Writes the rescue script next to the other Zile files and into /data/adb. Returns the places it reached. */
    fun writeRescue(): String {
        val body = Panic.rescueScript()
        val where = ArrayList<String>()
        val f = File(File(vm.base, "ZestFiles").also { it.mkdirs() }, Panic.FILE_NAME)
        if (runCatching { f.writeText(body); true }.getOrDefault(false)) where.add(f.absolutePath)
        val q = Shell.q(body)
        if (Shell.run("printf '%s' $q > ${Panic.ROOT_COPY} && chmod 755 ${Panic.ROOT_COPY}", true).ok) where.add(Panic.ROOT_COPY)
        return where.joinToString("\n")
    }

    if (confirmPanic) {
        Confirm(
            tr(
                "Turn off $on module(s)" + (if (withScripts) " and the boot scripts" else "") + " now? Nothing is deleted. Reboot afterwards. You can turn exactly these back on with Restore.",
                "تطفي $on موديول" + (if (withScripts) " وسكربتات الإقلاع" else "") + " دلوقتي؟ مفيش حاجة بتتمسح. اعمل ريبوت بعدها. تقدر ترجّع نفس دول بزرار الاستعادة.",
            ),
            onYes = {
                confirmPanic = false
                toolOp(vm, scope, ctx, "panic", "modules=$on scripts=$withScripts", { tick++ }) {
                    val r = Shell.run(Panic.disableAllScript(withScripts), true)
                    if (!r.ok) r.errText() else {
                        val c = Panic.parseCounts(r.out)
                        saved = writeRescue()
                        report = tr(
                            "Turned off ${c.modules} module(s) and ${c.scripts} boot script(s).",
                            "اتطفّى ${c.modules} موديول و${c.scripts} سكربت إقلاع.",
                        )
                        null
                    }
                }
            },
            onNo = { confirmPanic = false },
        )
    }
    if (confirmReboot) {
        Confirm(
            tr("Reboot the phone now?", "تعيد تشغيل الموبايل دلوقتي؟"),
            onYes = { confirmReboot = false; toolOp(vm, scope, ctx, "reboot", "after panic") { Shell.run(Panic.rebootCommand(), true).errText() } },
            onNo = { confirmReboot = false },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint9(tr(
            "For a bootloop or a module that broke something. One press turns every module off (an empty file called disable in its folder), optionally the boot scripts too, and writes a rescue script you can run from recovery if the phone will not start.",
            "لو الموبايل عامل bootloop أو موديول بوّظ حاجة. ضغطة واحدة بتطفي كل الموديولات (ملف فاضي اسمه disable في فولدره)، وسكربتات الإقلاع لو عايز، وبتكتب سكربت إنقاذ تشغّله من الريكفري لو الموبايل مش بيشتغل.",
        ))
        ListItem(
            headlineContent = { Text(tr("Also turn off boot scripts", "اطفي سكربتات الإقلاع كمان")) },
            supportingContent = { Text("/data/adb/service.d  ·  post-fs-data.d", style = MaterialTheme.typography.bodySmall) },
            trailingContent = { Switch(checked = withScripts, onCheckedChange = { withScripts = it }) },
        )
        Button(
            onClick = { confirmPanic = true },
            enabled = on > 0 || withScripts,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) { Text(tr("Turn everything off ($on module(s) on)", "اطفي كل حاجة ($on موديول شغّال)"), style = MaterialTheme.typography.titleMedium) }

        report?.let {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(it, style = MaterialTheme.typography.titleSmall)
                    saved?.takeIf { s -> s.isNotBlank() }?.let { s ->
                        Text(tr("Rescue script saved to:", "سكربت الإنقاذ اتحفظ في:"), style = MaterialTheme.typography.bodySmall)
                        Mono(s, size = 11)
                    }
                    Button(onClick = { confirmReboot = true }) { Text(tr("Reboot now", "ريبوت دلوقتي")) }
                }
            }
        }

        if (hasState) {
            HorizontalDivider()
            Text(
                tr("Saved: ${d.state.modules} module(s) and ${d.state.scripts} script(s) were on before.", "محفوظ: ${d.state.modules} موديول و${d.state.scripts} سكربت كانوا شغّالين قبل كده."),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = {
                    toolOp(vm, scope, ctx, "panic-restore", "modules=${d.state.modules} scripts=${d.state.scripts}", { tick++; report = null }) {
                        Shell.run(Panic.restoreScript(), true).errText()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Restore exactly those", "رجّع نفس دول بالظبط")) }
            Hint9(tr("Restore turns them back on. Reboot to use them. If the phone looped because of one of them, restore one by one in Module manager instead.", "الاستعادة بتشغّلهم تاني. اعمل ريبوت. لو اللوب كان بسبب واحد منهم، رجّعهم واحد واحد من مدير الموديولات."))
        }

        HorizontalDivider()
        Text(tr("Rescue script", "سكربت الإنقاذ"), style = MaterialTheme.typography.titleSmall)
        Hint9(tr(
            "Write it now, while the phone still works. From recovery or adb: sh /data/adb/zile-rescue.sh (add the word hard as a last resort).",
            "اكتبه دلوقتي والموبايل شغّال. من الريكفري أو adb: sh /data/adb/zile-rescue.sh (ضيف كلمة hard كحل أخير).",
        ))
        OutlinedButton(
            onClick = { toolOp(vm, scope, ctx, "rescue-script", Panic.ROOT_COPY) { val w = writeRescue(); saved = w; if (w.isBlank()) "could not write" else null }; report = tr("Rescue script written.", "سكربت الإنقاذ اتكتب.") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Write the rescue script", "اكتب سكربت الإنقاذ")) }
    }
}

// ============================================================================ live SELinux rules
@Composable
internal fun SePolicyScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var seconds by remember { mutableStateOf(60) }
    var confirm by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = remember(text) { SePolicy.parse(text) }

    // is a rollback timer already running (screen reopened, or Zile restarted)?
    LaunchedEffect(Unit) { left = withContext(Dispatchers.IO) { SePolicy.pending() } }
    // count down on screen; the real timer lives in root's shell
    LaunchedEffect(left != null) {
        while (left != null) {
            delay(1000)
            val l = left ?: break
            if (l <= 1) { left = withContext(Dispatchers.IO) { SePolicy.pending() }; if (left == 0) left = null } else left = l - 1
        }
    }

    if (confirm) {
        val scary = SePolicy.scary(parsed.rules)
        Confirm(
            tr(
                "Apply to the running kernel policy now?\n\n" + parsed.rules.joinToString("\n") +
                    "\n\nIt is undone automatically after $seconds s unless you press Keep. A wrong rule can weaken security or break apps." +
                    (if (scary.isNotEmpty()) "\n\nPowerful permission: ${scary.joinToString()}" else ""),
                "تطبّق على سياسة الكيرنل الشغّالة دلوقتي؟\n\n" + parsed.rules.joinToString("\n") +
                    "\n\nبتترجّع لوحدها بعد $seconds ثانية إلا لو ضغطت إبقِ. قاعدة غلط ممكن تضعّف الأمان أو توقّف تطبيقات." +
                    (if (scary.isNotEmpty()) "\n\nصلاحية قوية: ${scary.joinToString()}" else ""),
            ),
            onYes = {
                confirm = false
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing applied", "تجربة بدون تنفيذ، مفيش حاجة اتطبّقت") } else {
                busy = true; error = null
                val rules = parsed.rules
                val secs = seconds
                scope.launch {
                    val e = withContext(Dispatchers.IO) {
                        val r = SePolicy.run(SePolicy.applyScript(rules, secs))
                        Audit.add(ctx, true, "sepolicy-live", rules.joinToString("; "), r)
                        r
                    }
                    busy = false
                    if (e != null) error = e else left = withContext(Dispatchers.IO) { SePolicy.pending() } ?: secs
                }
                }
            },
            onNo = { confirm = false },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Text(
                tr(
                    "Dangerous. This edits the SELinux policy that is running right now (magiskpolicy --live). One wrong rule can open a hole or stop an app or the system. Zile takes a snapshot first and loads it back by itself after the time you pick, unless you press Keep. Changes never survive a reboot.",
                    "خطر. ده بيعدّل سياسة SELinux الشغّالة دلوقتي (magiskpolicy --live). قاعدة غلط واحدة ممكن تفتح ثغرة أو توقّف تطبيق أو النظام. Zile بياخد لقطة الأول وبيرجّعها لوحده بعد الوقت اللي تختاره إلا لو ضغطت إبقِ. التغييرات مبتفضلش بعد الريبوت.",
                ),
                Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            )
        }

        val l = left
        if (l != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("A change is active. Undoing itself in $l s", "في تغيير شغّال. هيترجّع لوحده بعد $l ثانية"), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            toolOp(vm, scope, ctx, "sepolicy-keep", "until reboot", { left = null }) { SePolicy.run(SePolicy.keepScript()) }
                        }) { Text(tr("Keep", "إبقِ")) }
                        OutlinedButton(onClick = {
                            toolOp(vm, scope, ctx, "sepolicy-revert", "now", { left = null }) { SePolicy.run(SePolicy.revertScript()) }
                        }) { Text(tr("Undo now", "ارجّع دلوقتي")) }
                    }
                }
            }
        }

        OutlinedTextField(
            text, { text = it; error = null }, label = { Text(tr("Rule", "القاعدة")) }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("allow untrusted_app some_file:file { read open };") },
            supportingText = {
                Text(
                    parsed.error?.takeIf { text.isNotBlank() }
                        ?: tr("Paste a line from the SELinux viewer, or type: allow source target class permission", "الصق سطر من عارض SELinux أو اكتب: allow source target class permission"),
                )
            },
            isError = text.isNotBlank() && parsed.error != null,
        )
        if (parsed.error == null && parsed.rules.isNotEmpty()) {
            Mono(parsed.rules.joinToString("\n"), size = 11)
        }
        Text(tr("Undo automatically after", "ارجّع لوحده بعد"), style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SePolicy.TIMEOUTS.forEach { t -> FilterChip(selected = seconds == t, onClick = { seconds = t }, label = { Text("$t s") }) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = { confirm = true },
            enabled = !busy && left == null && parsed.error == null && parsed.rules.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Apply with automatic undo", "طبّق مع رجوع تلقائي")) }
        Hint9(tr(
            "Needs magiskpolicy (Magisk, KernelSU and APatch all ship it). Wildcards (*) are refused on purpose. If a rule is rejected nothing stays applied.",
            "محتاج magiskpolicy (Magisk وKernelSU وAPatch كلهم بيجيبوه). الـ * مرفوضة قصدًا. لو القاعدة اترفضت مفيش حاجة بتفضل متطبّقة.",
        ))
    }
}
