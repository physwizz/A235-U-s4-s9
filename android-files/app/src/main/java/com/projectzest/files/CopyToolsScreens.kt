@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

internal fun easy12Title(s: Sub): String = when (s) {
    Sub.QUEUE -> tr("Transfers", "النقل والنسخ")
    Sub.JUNK -> tr("Junk finder", "باحث الملفات التالفة")
    Sub.SHIZUKU -> tr("Shizuku (no root)", "Shizuku (من غير روت)")
    else -> ""
}

@Composable
private fun Hint12(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ============================================================================ transfers queue

@Composable
internal fun QueueScreen(vm: FilesViewModel, pad: PaddingValues) {
    val jobs = Transfers.jobs
    if (jobs.isEmpty()) {
        Note(tr("Nothing here yet. Copy, move or zip files and they show up here with their progress.",
            "مفيش حاجة لسه. انسخ أو انقل أو اضغط ملفات وهتظهر هنا بالتقدم بتاعها."), pad)
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Hint12(tr("Jobs run one after another, also with the app closed.", "المهام بتشتغل واحدة ورا التانية، حتى والتطبيق مقفول."))
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { Transfers.clearFinished() }, enabled = jobs.any { !it.active }) { Text(tr("Clear finished", "امسح اللي خلص")) }
            }
        }
        items(jobs.reversed(), key = { it.id }) { j -> JobCard(j) }
    }
}

@Composable
private fun JobCard(j: Transfers.Job) {
    val cs = MaterialTheme.colorScheme
    var askCancel by remember(j.id) { mutableStateOf(false) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(when (j.kind) {
                    Transfers.Kind.COPY -> Icons.Rounded.ContentCopy
                    Transfers.Kind.MOVE -> Icons.Rounded.DriveFileMove
                    Transfers.Kind.ZIP -> Icons.Rounded.FolderZip
                }, null, tint = cs.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(j.title(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text("→ " + j.dest, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                if (j.how != Elevation.NONE) AssistChip(onClick = {}, label = { Text(if (j.how == Elevation.ROOT) "root" else "Shizuku") })
            }
            when (j.state) {
                Transfers.State.WAITING -> Hint12(tr("Waiting…", "مستني دوره…"))
                Transfers.State.RUNNING, Transfers.State.PAUSED -> {
                    if (j.total > 0) LinearProgressIndicator(progress = { JobText.percent(j.done, j.total) / 100f }, Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (j.state == Transfers.State.PAUSED) tr("Paused", "متوقف مؤقتًا") else j.line, style = MaterialTheme.typography.bodySmall)
                    if (j.current.isNotEmpty()) Mono(j.current, size = 11)
                }
                Transfers.State.DONE -> Text("✓ " + j.line, color = cs.primary, style = MaterialTheme.typography.bodySmall)
                Transfers.State.CANCELLED -> Text(tr("Cancelled", "اتلغى"), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Transfers.State.FAILED -> {
                    Text("⚠ " + j.line, color = cs.error, style = MaterialTheme.typography.bodySmall)
                    j.result?.let { Mono(it.take(2000), size = 11) }
                }
            }
            if (j.active) Row {
                if (j.state == Transfers.State.RUNNING) TextButton(onClick = { Transfers.pause(j) }) { Text(tr("Pause", "إيقاف مؤقت")) }
                if (j.state == Transfers.State.PAUSED) TextButton(onClick = { Transfers.resume(j) }) { Text(tr("Resume", "كمّل")) }
                TextButton(onClick = { if (bigCancel(j)) askCancel = true else Transfers.cancel(j) }) { Text(tr("Cancel", "إلغاء")) }
            }
        }
    }
    if (askCancel) {
        val pct = JobText.percent(j.done, j.total)
        Confirm(tr("This job is already $pct% done. Cancel it anyway? What was copied so far is removed.",
            "المهمة دي خلصت $pct% بالفعل. تلغيها برضه؟ اللي اتنسخ لحد دلوقتي هيتمسح."),
            onYes = { askCancel = false; Transfers.cancel(j) }, onNo = { askCancel = false })
    }
}

/** Ask before cancelling a job that is half done or more (the notification button still cancels at once). */
private fun bigCancel(j: Transfers.Job): Boolean =
    (j.state == Transfers.State.RUNNING || j.state == Transfers.State.PAUSED) && j.total > 0 && JobText.percent(j.done, j.total) >= 50

// ============================================================================ name clash dialog

/** [tick] forces a redraw after each answer (the chooser itself is not Compose state). */
class ConflictState(val chooser: ConflictPlan.Chooser, val total: Int, val onDone: (Map<String, Resolution>) -> Unit) {
    var tick by mutableIntStateOf(0)
}

private val clashDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

private fun resLabel(r: Resolution) = when (r) {
    Resolution.REPLACE -> tr("Replace", "استبدل")
    Resolution.SKIP -> tr("Skip", "تخطَّ")
    Resolution.KEEP_BOTH -> tr("Keep both", "احتفظ بالاتنين")
    Resolution.MERGE -> tr("Merge folders", "ادمج الفولدرات")
    Resolution.NEWER -> tr("Keep newer", "خلي الأحدث")
}

@Composable
internal fun ConflictDialog(vm: FilesViewModel, st: ConflictState) {
    st.tick   // read so the dialog recomposes after each choice
    val c = st.chooser.current
    if (c == null) {
        LaunchedEffect(st) { vm.conflict = null; if (st.chooser.done) st.onDone(st.chooser.decisions) }
        return
    }
    var all by remember(c.src) { mutableStateOf(false) }
    fun side(label: String, isDir: Boolean, size: Long, time: Long) =
        "$label: " + (if (isDir) tr("folder", "فولدر") else Sizes.human(size)) + if (time > 0) "  ·  " + clashDate.format(Date(time)) else ""
    AlertDialog(
        onDismissRequest = {},
        title = { Text(tr("Already there", "موجود بالفعل")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Hint12(side(tr("New", "الجديد"), c.srcIsDir, c.srcSize, c.srcTime))
                Hint12(side(tr("Existing", "الموجود"), c.dstIsDir, c.dstSize, c.dstTime))
                Spacer(Modifier.height(4.dp))
                ConflictPlan.choices(c).forEach { r ->
                    OutlinedButton(onClick = { st.chooser.choose(r, all); st.tick++ }, modifier = Modifier.fillMaxWidth()) { Text(resLabel(r)) }
                }
                if (st.chooser.remaining > 1) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { all = !all }) {
                    Checkbox(all, { all = it })
                    Text(tr("Apply to all (${st.chooser.remaining} left)", "طبّق على الكل (فاضل ${st.chooser.remaining})"))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { st.chooser.abort(); vm.conflict = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

// ============================================================================ junk finder

@Composable
internal fun JunkScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var root by remember { mutableStateOf(vm.path) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<JunkFinder.Junk>?>(null) }
    var pick by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ask by remember { mutableStateOf(false) }
    val how = when { vm.rootMode -> Elevation.ROOT; ShizukuBridge.ready() -> Elevation.SHIZUKU; else -> Elevation.NONE }

    fun scan() = scope.launch {
        busy = true; found = null; pick = emptySet()
        found = withContext(Dispatchers.IO) {
            val base = JunkFinder.parse(elevatedRun(JunkFinder.script(root), how).out, root)
            // leftovers of removed apps under <storage>/Android/{data,obb,media}
            val installed = runCatching {
                @Suppress("DEPRECATION") ctx.packageManager.getInstalledPackages(0).map { it.packageName }.toSet()
            }.getOrDefault(emptySet())
            val left = ArrayList<JunkFinder.Junk>()
            if (installed.isNotEmpty()) for (sub in listOf("data", "obb", "media")) {
                val parent = "${vm.base}/Android/$sub"
                val names = File(parent).list()?.toList()?.takeIf { it.isNotEmpty() }
                    ?: if (how != Elevation.NONE) elevatedRun("ls -1A ${ShQuote.q(parent)} 2>/dev/null", how).out.lines().filter { it.isNotBlank() } else emptyList()
                left.addAll(JunkFinder.leftovers(parent, names, installed))
            }
            val sized = if (left.isEmpty()) left else JunkFinder.withSizes(left, JunkFinder.parseDu(elevatedRun(JunkFinder.duScript(left.map { it.path }), how).out))
            base + sized
        }
        busy = false
    }

    Column(Modifier.fillMaxSize().padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(root, { root = it }, label = { Text(tr("Folder to scan", "الفولدر اللي هيتفحص")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Hint12(tr("Finds empty folders, broken links, zero-byte files and folders of apps that were removed. Nothing is deleted without asking.",
            "بيدوّر على فولدرات فاضية وروابط مكسورة وملفات صفر بايت وبقايا تطبيقات اتمسحت. مفيش حاجة بتتمسح من غير ما يسألك."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scan() }, enabled = !busy && root.isNotBlank()) { Text(tr("Scan", "افحص")) }
            val list = found
            if (list != null && list.isNotEmpty()) {
                OutlinedButton(onClick = { pick = if (pick.size == list.size) emptySet() else list.map { it.path }.toSet() }) {
                    Text(if (pick.size == list.size) tr("None", "ولا حاجة") else tr("All", "الكل"))
                }
                Button(onClick = { ask = true }, enabled = pick.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text(tr("Delete (${pick.size})", "امسح (${pick.size})"))
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val list = found
        when {
            list == null -> Unit
            list.isEmpty() -> Text(tr("Nothing found 🎉", "مفيش حاجة 🎉"))
            else -> {
                Hint12(tr("${list.size} items · ${Sizes.human(JunkFinder.totalSize(list))}", "${list.size} عنصر · ${Sizes.human(JunkFinder.totalSize(list))}"))
                LazyColumn(Modifier.weight(1f)) {
                    items(list, key = { it.kind.name + it.path }) { j ->
                        val label = when (j.kind) {
                            JunkFinder.Kind.EMPTY_DIR -> tr("Empty folder", "فولدر فاضي")
                            JunkFinder.Kind.BROKEN_LINK -> tr("Broken link", "رابط مكسور")
                            JunkFinder.Kind.ZERO_FILE -> tr("Zero-byte file", "ملف صفر بايت")
                            JunkFinder.Kind.LEFTOVER -> tr("Removed app leftovers", "بقايا تطبيق اتمسح") + "  ·  " + Sizes.human(j.size)
                        }
                        val on = j.path in pick
                        ListItem(
                            headlineContent = { Text(j.path.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Column { Text(label); Mono(j.path, size = 10) } },
                            leadingContent = { Checkbox(on, { pick = if (on) pick - j.path else pick + j.path }) },
                            modifier = Modifier.clickable { pick = if (on) pick - j.path else pick + j.path },
                        )
                    }
                }
            }
        }
    }
    if (ask) {
        val chosen = found.orEmpty().filter { it.path in pick }
        Confirm(tr("Delete ${chosen.size} items (${Sizes.human(JunkFinder.totalSize(chosen))}) for good? This does not go to the trash.",
            "تمسح ${chosen.size} عنصر (${Sizes.human(JunkFinder.totalSize(chosen))}) نهائي؟ مش هيروحوا السلة."),
            onYes = {
                ask = false
                if (vm.dryRun) { vm.message = tr("Dry-run, nothing changed", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت"); return@Confirm }
                scope.launch {
                    busy = true
                    val err = withContext(Dispatchers.IO) {
                        val cmd = chosen.joinToString(" ; ") { "rm -rf ${ShQuote.q(it.path)}" } + " ; true"
                        val r = elevatedRun(cmd, how)
                        val e = r.err.trim().ifEmpty { null }
                        Audit.add(ctx, how != Elevation.NONE, "junk", "${chosen.size} items", e)
                        e
                    }
                    busy = false
                    vm.message = if (err == null) tr("Deleted", "اتمسحوا") else err.take(300)
                    found = found?.filter { it.path !in pick }; pick = emptySet()
                }
            },
            onNo = { ask = false })
    }
}

// ============================================================================ Shizuku page (+ small browser for Android/data)

@Composable
internal fun ShizukuScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(ShizukuBridge.status(ctx)) }
    var uid by remember { mutableStateOf<Int?>(null) }
    var cwd by remember { mutableStateOf("${vm.base}/Android/data") }
    var entries by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    fun refresh() { status = ShizukuBridge.status(ctx); uid = if (status == ShizukuStatus.READY) ShizukuBridge.uid() else null }
    fun list() = scope.launch {
        val r = withContext(Dispatchers.IO) { ShizukuBridge.run("ls -1Ap ${ShQuote.q(cwd)}") }
        if (r.ok) { entries = r.out.lines().filter { it.isNotBlank() }.sortedWith(compareBy({ !it.endsWith("/") }, { it.lowercase() })); err = null }
        else { entries = emptyList(); err = r.err.trim().ifEmpty { "exit ${r.code}" } }
    }

    DisposableEffect(Unit) {
        val l = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }
        val b = Shizuku.OnBinderReceivedListener { refresh() }
        val d = Shizuku.OnBinderDeadListener { refresh() }
        runCatching { Shizuku.addRequestPermissionResultListener(l); Shizuku.addBinderReceivedListenerSticky(b); Shizuku.addBinderDeadListener(d) }
        refresh()
        onDispose { runCatching { Shizuku.removeRequestPermissionResultListener(l); Shizuku.removeBinderReceivedListener(b); Shizuku.removeBinderDeadListener(d) } }
    }
    LaunchedEffect(status, cwd) { if (status == ShizukuStatus.READY) list() }

    Column(Modifier.fillMaxSize().padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val (t, d) = when (status) {
                    ShizukuStatus.NOT_INSTALLED -> tr("Shizuku is not installed", "Shizuku مش متسطّب") to
                        tr("Shizuku lets Zile open Android/data and Android/obb without root.", "Shizuku بيخلي Zile يفتح Android/data و Android/obb من غير روت.")
                    ShizukuStatus.NOT_RUNNING -> tr("Shizuku is not running", "Shizuku مش شغّال") to
                        tr("Open Shizuku and start it with wireless debugging (it stops after a reboot).", "افتح Shizuku وشغّله بالـ wireless debugging (بيقف بعد الريستارت).")
                    ShizukuStatus.TOO_OLD -> tr("Shizuku is too old", "Shizuku قديم") to tr("Update Shizuku to v11 or newer.", "حدّث Shizuku لـ v11 أو أحدث.")
                    ShizukuStatus.NEED_PERMISSION -> tr("Zile is not allowed yet", "Zile لسه مش مسموح له") to tr("Tap Allow and confirm in the Shizuku popup.", "اضغط اسمح وأكّد في رسالة Shizuku.")
                    ShizukuStatus.READY -> tr("Shizuku is ready ✓", "Shizuku جاهز ✓") to
                        (tr("Runs as ", "شغّال كـ ") + ShizukuLogic.uidLabel(uid) +
                            if (ShizukuLogic.canReachAppData(uid)) "" else tr(" · /data/data of other apps needs root", " · /data/data بتاع التطبيقات التانية محتاج روت"))
                }
                Text(t, style = MaterialTheme.typography.titleMedium)
                Hint12(d)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (status) {
                        ShizukuStatus.NOT_INSTALLED -> Button(onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text(tr("Get Shizuku", "نزّل Shizuku")) }
                        ShizukuStatus.NOT_RUNNING, ShizukuStatus.TOO_OLD -> Button(onClick = { ShizukuBridge.openApp(ctx) }) { Text(tr("Open Shizuku", "افتح Shizuku")) }
                        ShizukuStatus.NEED_PERMISSION -> Button(onClick = { ShizukuBridge.request() }) { Text(tr("Allow", "اسمح")) }
                        ShizukuStatus.READY -> Unit
                    }
                    OutlinedButton(onClick = { refresh() }) { Text(tr("Check again", "افحص تاني")) }
                }
            }
        }
        if (Build.VERSION.SDK_INT < 30) Hint12(tr("On Android 10 and older Android/data is open without Shizuku.", "في أندرويد 10 وأقدم Android/data مفتوح من غير Shizuku."))
        if (status != ShizukuStatus.READY) return@Column

        Hint12(tr("When Shizuku is ready, paste into Android/data or obb goes through it automatically.", "لما Shizuku يبقى جاهز، اللصق جوه Android/data أو obb بيعدّي من خلاله تلقائي."))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { cwd.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.let { cwd = it } }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back", "رجوع")) }
            Mono(cwd, Modifier.weight(1f), size = 11)
            if (vm.clipboard.isNotEmpty()) TextButton(onClick = { vm.pasteInto(cwd, Elevation.SHIZUKU) }) { Text(tr("Paste (${vm.clipboard.size})", "الصق (${vm.clipboard.size})")) }
        }
        err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        LazyColumn(Modifier.weight(1f)) {
            items(entries, key = { it }) { e ->
                val dir = e.endsWith("/")
                val name = e.trimEnd('/')
                val full = Fs.join(cwd, name)
                ListItem(
                    headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(if (dir) Icons.Rounded.Folder else Icons.Rounded.Description, null) },
                    trailingContent = {
                        IconButton(onClick = {
                            val dl = "${vm.base}/Download/Zile"
                            File(dl).mkdirs()
                            vm.queueCopy(listOf(full), dl, Elevation.SHIZUKU)
                        }) { Icon(Icons.Rounded.Download, tr("Copy to Download/Zile", "انسخ لـ Download/Zile")) }
                    },
                    modifier = Modifier.clickable { if (dir) cwd = full else vm.queueCopy(listOf(full), "${vm.base}/Download/Zile".also { File(it).mkdirs() }, Elevation.SHIZUKU) },
                )
            }
        }
    }
}

// ============================================================================ transfers badge + hash switch

/** Shown next to the menu in every top bar while jobs are running: tap opens Transfers. */
@Composable
internal fun TransfersBadge(vm: FilesViewModel) {
    val n = Transfers.jobs.count { it.active }
    if (n == 0) return
    IconButton(onClick = { vm.sub = Sub.QUEUE }) {
        BadgedBox(badge = { Badge { Text(if (n > 99) "99+" else "$n") } }) {
            Icon(Icons.Rounded.SwapVert, tr("Transfers", "النقل والنسخ"))
        }
    }
}

@Composable
internal fun VerifyHashSettings() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(TransferPrefs.verify(ctx)) }
    fun set(v: Boolean) { on = v; TransferPrefs.setVerify(ctx, v) }
    ListItem(
        headlineContent = { Text(tr("Check copies with a hash", "افحص النسخ بالـ hash")) },
        supportingContent = { Hint12(tr("Compares files of 8 MB and more after copy / move. Off = faster, but a bad copy is not caught.",
            "بيقارن الملفات من 8 ميجا وطالع بعد النسخ / النقل. لو قفلته النقل أسرع، بس النسخة البايظة مش هتتكشف.")) },
        trailingContent = { Switch(checked = on, onCheckedChange = { set(it) }) },
        modifier = Modifier.clickable { set(!on) },
    )
}

// ============================================================================ viewers: CBZ, PDF, fonts

/** Page count, current page and "go to page" requests shared by the viewer bar and the page views. */
private class ReaderNav {
    var count by mutableIntStateOf(0)
    var current by mutableIntStateOf(0)
    var jump by mutableStateOf<Int?>(null)
}

private object LastPage {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("reader", android.content.Context.MODE_PRIVATE)
    fun get(ctx: android.content.Context, key: String): Int = prefs(ctx).getInt(key, 0)
    fun put(ctx: android.content.Context, key: String, page: Int) { prefs(ctx).edit().putInt(key, page).apply() }
}

private tailrec fun android.content.Context.activity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
internal fun ReaderOverlay(vm: FilesViewModel, file: File) {
    val ctx = LocalContext.current
    val kind = Reader.kindOf(vm.readerName.ifEmpty { file.name })
    val key = "page:" + vm.readerPath.ifEmpty { file.absolutePath }
    val nav = remember(key) { ReaderNav() }
    var askPage by remember { mutableStateOf(false) }
    // rotation lock: keeps the screen as it is now; given back when the viewer closes
    val act = remember { ctx.activity() }
    val before = remember { act?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    var locked by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { act?.requestedOrientation = before } }
    LaunchedEffect(locked) {
        act?.requestedOrientation = if (locked) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED else before
    }
    val close = { vm.readerFile = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = if (kind == Reader.Kind.FONT) MaterialTheme.colorScheme.surface else Color.Black) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(vm.readerName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (kind != Reader.Kind.FONT && nav.count > 0) TextButton(onClick = { askPage = true }) { Text("${nav.current + 1} / ${nav.count}") }
                    IconButton(onClick = { locked = !locked }) {
                        Icon(if (locked) Icons.Rounded.ScreenLockRotation else Icons.Rounded.ScreenRotation,
                            if (locked) tr("Unlock rotation", "فك قفل التدوير") else tr("Lock rotation", "اقفل التدوير"),
                            tint = if (locked) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (kind) {
                        Reader.Kind.COMIC -> ComicPages(file, key, nav)
                        Reader.Kind.PDF -> PdfPages(file, key, nav)
                        Reader.Kind.FONT -> FontPreview(file)
                        null -> Note(tr("Cannot show this file", "مش قادر أعرض الملف ده"), PaddingValues(0.dp))
                    }
                }
            }
        }
    }
    if (askPage) GoToPageDialog(nav.count, onGo = { nav.jump = it; askPage = false }, onNo = { askPage = false })
}

@Composable
private fun GoToPageDialog(count: Int, onGo: (Int) -> Unit, onNo: () -> Unit) {
    var v by remember { mutableStateOf("") }
    val n = v.toIntOrNull()
    val ok = n != null && n in 1..count
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(tr("Go to page", "روح لصفحة")) },
        text = {
            OutlinedTextField(v, { t -> v = t.filter { it.isDigit() }.take(6) }, singleLine = true,
                label = { Text("1 – $count") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        },
        confirmButton = { TextButton(enabled = ok, onClick = { onGo(n!! - 1) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PageMsg(text: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = Color.White) }

@Composable
private fun ComicPages(file: File, key: String, nav: ReaderNav) {
    val ctx = LocalContext.current
    val zip = remember(file) { runCatching { ZipFile(file) }.getOrNull() }
    DisposableEffect(zip) { onDispose { runCatching { zip?.close() } } }
    if (zip == null) { PageMsg(tr("Not a valid CBZ", "الملف مش CBZ سليم")); return }
    val pages = remember(zip) { Reader.pages(zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()) }
    if (pages.isEmpty()) { PageMsg(tr("No pages inside", "مفيش صفحات جوّه")); return }
    val conf = LocalConfiguration.current
    val dens = LocalDensity.current
    val tw = with(dens) { conf.screenWidthDp.dp.roundToPx() }
    val th = with(dens) { conf.screenHeightDp.dp.roundToPx() }
    val pager = rememberPagerState(initialPage = LastPage.get(ctx, key).coerceIn(0, pages.size - 1)) { pages.size }
    LaunchedEffect(pages.size) { nav.count = pages.size }
    LaunchedEffect(pager.currentPage) { nav.current = pager.currentPage; LastPage.put(ctx, key, pager.currentPage) }
    LaunchedEffect(nav.jump) { nav.jump?.let { pager.scrollToPage(it.coerceIn(0, pages.size - 1)); nav.jump = null } }
    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
        val bmp by produceState<Bitmap?>(null, i) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val e = zip.getEntry(pages[i])
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    zip.getInputStream(e).use { BitmapFactory.decodeStream(it, null, o) }
                    val opts = BitmapFactory.Options().apply { inSampleSize = Reader.sampleSize(o.outWidth, o.outHeight, tw * 2, th * 2) }
                    zip.getInputStream(e).use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
            }
        }
        val b = bmp
        val zoom = remember(i) { ZoomState() }
        if (b == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else Image(b.asImageBitmap(), null, Modifier.fillMaxSize().zoomable(zoom), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun PdfPages(file: File, key: String, nav: ReaderNav) {
    val ctx = LocalContext.current
    val pfd = remember(file) { runCatching { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull() }
    val renderer = remember(pfd) { pfd?.let { runCatching { PdfRenderer(it) }.getOrNull() } }
    DisposableEffect(renderer) { onDispose { runCatching { renderer?.close() }; runCatching { pfd?.close() } } }
    if (renderer == null) { PageMsg(tr("Cannot open this PDF (protected or damaged)", "مش قادر أفتح الـ PDF ده (محمي أو بايظ)")); return }
    val count = renderer.pageCount
    val tw = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = LastPage.get(ctx, key).coerceIn(0, (count - 1).coerceAtLeast(0)))
    val first by remember { derivedStateOf { list.firstVisibleItemIndex } }
    LaunchedEffect(count) { nav.count = count }
    LaunchedEffect(first) { nav.current = first; LastPage.put(ctx, key, first) }
    LaunchedEffect(nav.jump) { nav.jump?.let { list.scrollToItem(it.coerceIn(0, (count - 1).coerceAtLeast(0))); nav.jump = null } }
    // pinch / double tap to zoom; while zoomed the vertical drag still scrolls the pages
    val zoom = remember(file) { ZoomState() }
    val scrollBy = remember(list) { { d: Float -> list.dispatchRawDelta(d); Unit } }
    LazyColumn(Modifier.fillMaxSize().zoomable(zoom, scrollBy), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(count) { i ->
            val bmp by produceState<Bitmap?>(null, i, tw, zoom.level) {
                value = withContext(Dispatchers.IO) {
                    // PdfRenderer allows only one open page at a time
                    synchronized(renderer) {
                        runCatching {
                            renderer.openPage(i).use { p ->
                                // sharper after zooming in (zoom.level 1..3), within a safe memory limit
                                val w = (tw * zoom.level).coerceIn(1, 2400)
                                val h = (w.toLong() * p.height / p.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                    it.eraseColor(android.graphics.Color.WHITE)
                                    p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        }.getOrNull()
                    }
                }
            }
            val b = bmp
            if (b == null) Box(Modifier.fillMaxWidth().height(400.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else Image(b.asImageBitmap(), tr("Page ${i + 1}", "صفحة ${i + 1}"), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        }
    }
}

@Composable
private fun FontPreview(file: File) {
    val info = remember(file) { FontInfo.parse(file) }
    val family = remember(file) { runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrNull() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (info == null && family == null) { Text(tr("Not a font Zile can read", "ده مش خط Zile يقدر يقراه")); return@Column }
        info?.let {
            Text(it.fullName.ifEmpty { it.family }, style = MaterialTheme.typography.titleLarge)
            Hint12(listOf(it.family, it.style, it.version, if (it.cff) "OpenType (CFF)" else "TrueType", tr("${it.glyphs} glyphs", "${it.glyphs} حرف"))
                .filter { s -> s.isNotBlank() }.joinToString("  ·  "))
            if (it.copyright.isNotBlank()) Hint12(it.copyright)
        }
        HorizontalDivider()
        if (family != null) {
            listOf(14, 20, 28, 40).forEach { size ->
                Text("The quick brown fox jumps over the lazy dog 0123456789", fontFamily = family, fontSize = size.sp)
            }
            Text("أبجد هوز حطي كلمن سعفص قرشت ثخذ ضظغ", fontFamily = family, fontSize = 26.sp)
            Text("ABCDEFGHIJKLMNOPQRSTUVWXYZ\nabcdefghijklmnopqrstuvwxyz\n!@#$%^&*()[]{}<>?", fontFamily = family, fontSize = 18.sp)
        }
    }
}
