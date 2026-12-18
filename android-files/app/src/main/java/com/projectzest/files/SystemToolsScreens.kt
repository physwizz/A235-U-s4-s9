@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.concurrent.thread

internal fun easy11Title(s: Sub): String = when (s) {
    Sub.GAMEMODE -> tr("Game mode", "وضع اللعب")
    Sub.NETUSAGE -> tr("Data usage per app", "استهلاك الإنترنت لكل تطبيق")
    Sub.WAKELOCKS -> tr("Battery drain in background", "مين بيسحب البطارية في الخلفية")
    Sub.PRIVDNS -> tr("Private DNS", "الـ DNS الخاص")
    Sub.FIREWALL -> tr("App firewall", "جدار حماية التطبيقات")
    Sub.HIDDENSET -> tr("Hidden settings editor", "محرر الإعدادات المخفية")
    Sub.MIGRATE -> tr("Move to a new phone", "ترحيل الإعدادات لموبايل جديد")
    Sub.EXTSTORAGE -> tr("USB OTG and SD cards", "USB OTG وكروت SD")
    Sub.LOGTAIL -> tr("Follow a file live", "متابعة ملف حي")
    Sub.PRIVACYPAGE -> tr("Privacy", "الخصوصية")
    else -> ""
}

/** An installed app as the pickers show it. */
internal data class InstalledApp(val pkg: String, val label: String, val uid: Int, val system: Boolean)

internal fun loadApps(ctx: Context): List<InstalledApp> {
    val pm = ctx.packageManager
    @Suppress("DEPRECATION")
    return pm.getInstalledApplications(0).map {
        InstalledApp(it.packageName, runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault(it.packageName), it.uid,
            (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0)
    }.sortedBy { it.label.lowercase() }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun prefsOf(ctx: Context) = Watch.prefs(ctx)

// ============================================================================ game mode
@Composable
internal fun GameModeScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { prefsOf(ctx) }
    var cfg by remember { mutableStateOf(GameMode.cfgFromJson(prefs.getString(GameMode.K_CFG, null))) }
    var saved by remember { mutableStateOf(GameMode.savedFromJson(prefs.getString(GameMode.K_SAVED, null))) }
    var busy by remember { mutableStateOf(false) }
    val profileFile = remember { File(ctx.filesDir, "perf_profiles.txt") }
    val profiles = remember { runCatching { PerfProfile.parseProfiles(profileFile.readText()) }.getOrDefault(emptyList()) }
    val groups = vm.freezeGroups

    fun store(c: GameMode.Cfg) { cfg = c; prefs.edit().putString(GameMode.K_CFG, GameMode.cfgToJson(c)).apply() }

    fun start() {
        if (vm.dryRun) { vm.message = tr("Dry-run, nothing changed", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت"); return }
        busy = true
        scope.launch {
            val warnings = withContext(Dispatchers.IO) { startGame(ctx.applicationContext, cfg, groups, profiles, prefs) }
            saved = GameMode.savedFromJson(prefs.getString(GameMode.K_SAVED, null))
            busy = false
            vm.message = if (warnings.isEmpty()) tr("Game mode is on", "وضع اللعب شغّال") else warnings.joinToString("\n")
        }
    }

    fun stop() {
        val s = saved ?: return
        busy = true
        scope.launch {
            val warnings = withContext(Dispatchers.IO) { stopGame(s, prefs) }
            saved = null
            busy = false
            vm.message = if (warnings.isEmpty()) tr("Everything is back as it was", "كل حاجة رجعت زي ما كانت") else warnings.joinToString("\n")
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint(tr(
            "One tap freezes a group of apps, applies a performance profile, makes animations faster and silences notifications. One tap back restores exactly what was changed.",
            "ضغطة واحدة بتجمّد مجموعة تطبيقات وبتفعّل ملف أداء وبتسرّع الأنيميشن وبتطفّي الإشعارات. ضغطة تانية بترجّع بالظبط اللي اتغيّر.",
        ))
        val s = saved
        if (s != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Game mode is ON", "وضع اللعب شغّال"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Hint(tr(
                        "Will restore: ${s.frozen.size} frozen apps, ${if (s.perf != null) "performance profile, " else ""}animations, notification mode.",
                        "هيرجّع: ${s.frozen.size} تطبيق مجمّد، ${if (s.perf != null) "ملف الأداء، " else ""}الأنيميشن، وضع الإشعارات.",
                    ))
                    Button(onClick = { stop() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Finish and restore everything", "خلّصت اللعب ورجّع كل حاجة")) }
                }
            }
        } else {
            Text(tr("What to change", "إيه اللي يتغيّر"), style = MaterialTheme.typography.titleSmall)
            Text(tr("Freeze group", "مجموعة التجميد"), style = MaterialTheme.typography.labelLarge)
            if (groups.isEmpty()) Hint(tr("No freeze groups yet. Create one in App freeze groups.", "مفيش مجموعات تجميد لسه. اعمل واحدة من مجموعات تجميد التطبيقات."))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = cfg.freezeGroup == null, onClick = { store(cfg.copy(freezeGroup = null)) }, label = { Text(tr("None", "بدون")) })
                groups.keys.forEach { g -> FilterChip(selected = cfg.freezeGroup == g, onClick = { store(cfg.copy(freezeGroup = g)) }, label = { Text("$g (${groups[g]?.size ?: 0})") }) }
            }
            Text(tr("Performance profile", "ملف الأداء"), style = MaterialTheme.typography.labelLarge)
            if (profiles.isEmpty()) Hint(tr("No saved profiles yet. Save one in Performance profiles.", "مفيش ملفات محفوظة لسه. احفظ واحد من ملفات الأداء."))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = cfg.perfProfile == null, onClick = { store(cfg.copy(perfProfile = null)) }, label = { Text(tr("None", "بدون")) })
                profiles.forEach { p -> FilterChip(selected = cfg.perfProfile == p.name, onClick = { store(cfg.copy(perfProfile = p.name)) }, label = { Text(p.name) }) }
            }
            ListItem(
                headlineContent = { Text(tr("Fastest animations (0.5x)", "أسرع أنيميشن (0.5x)")) },
                trailingContent = { Switch(checked = cfg.fastAnim, onCheckedChange = { store(cfg.copy(fastAnim = it)) }) },
                modifier = Modifier.clickable { store(cfg.copy(fastAnim = !cfg.fastAnim)) },
            )
            ListItem(
                headlineContent = { Text(tr("Silence notifications (alarms still ring)", "اطفي الإشعارات (المنبهات بترن)")) },
                trailingContent = { Switch(checked = cfg.muteNotif, onCheckedChange = { store(cfg.copy(muteNotif = it)) }) },
                modifier = Modifier.clickable { store(cfg.copy(muteNotif = !cfg.muteNotif)) },
            )
            val what = GameMode.describe(cfg)
            if (what.isNotEmpty()) Hint(what)
            Button(onClick = { start() }, enabled = !busy && what.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text(tr("Start game mode", "ابدأ وضع اللعب")) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Hint(tr(
            "Only apps this session froze are unfrozen again; apps you had disabled before stay disabled. If the phone restarts during a game, open this screen and finish to restore.",
            "اللي اتجمّد في الجلسة دي بس هو اللي بيتفك. التطبيقات اللي كنت معطّلها قبل كده هتفضل معطّلة. لو الجهاز عمل ريستارت وانت بتلعب افتح الشاشة دي وخلّص عشان يرجّع.",
        ))
    }
}

/** Root work for "start". Returns warnings; the saved state is written only after the first change, so a crash in the middle can still be undone. */
private fun startGame(ctx: Context, cfg: GameMode.Cfg, groups: Map<String, List<String>>, profiles: List<PerfProfile.Profile>, prefs: android.content.SharedPreferences): List<String> {
    val warn = ArrayList<String>()
    val probe = FloatMon.sections(Shell.run(GameMode.PROBE, true).out)
    val disabled = GameMode.parseDisabled(probe["DIS"].orEmpty())
    val anim = GameMode.cleanGet(probe["ANIM"].orEmpty())
    val zen = GameMode.cleanGet(probe["ZEN"].orEmpty()) ?: "0"
    val toFreeze = cfg.freezeGroup?.let { GameMode.toFreeze(groups[it].orEmpty(), disabled) } ?: emptyList()
    var perfSaved: String? = null
    val perfTarget = cfg.perfProfile?.let { n -> profiles.firstOrNull { it.name == n } }
    val perfState = if (perfTarget != null) PerfProfile.readState() else null
    if (perfTarget != null && perfState != null && perfState.cpus.isNotEmpty()) {
        perfSaved = PerfProfile.serialize(listOf(PerfProfile.fromState("before-game", perfState)))
    }
    // write the undo record first
    val rec = GameMode.Saved(toFreeze, perfSaved, if (cfg.fastAnim) (anim ?: "1.0") else null, if (cfg.muteNotif) zen else null, System.currentTimeMillis())
    prefs.edit().putString(GameMode.K_SAVED, GameMode.savedToJson(rec)).apply()
    if (toFreeze.isNotEmpty()) FreezeGroups.apply(toFreeze, true)?.let { warn.add(it) }
    if (perfTarget != null && perfState != null) {
        val failed = PerfProfile.apply(perfTarget, perfState)
        if (failed.isNotEmpty()) warn.add(tr("Profile: ${failed.size} values refused", "ملف الأداء: ${failed.size} قيمة اترفضت"))
    }
    if (cfg.fastAnim) GameMode.animCommand("0.5")?.let { c -> Shell.run(c, true).errText()?.let { warn.add(it) } }
    if (cfg.muteNotif) GameMode.zenCommand(GameMode.ZEN_PLAY)?.let { c -> Shell.run(c, true).errText()?.let { warn.add(it) } }
    Audit.add(ctx, true, "game-mode", "start ${GameMode.describe(cfg)}", warn.firstOrNull())
    return warn
}

private fun stopGame(s: GameMode.Saved, prefs: android.content.SharedPreferences): List<String> {
    val warn = ArrayList<String>()
    if (s.frozen.isNotEmpty()) FreezeGroups.apply(s.frozen, false)?.let { warn.add(it) }
    s.perf?.let { text ->
        val prev = PerfProfile.parseProfiles(text).firstOrNull()
        val state = PerfProfile.readState()
        if (prev != null && state.cpus.isNotEmpty()) {
            val failed = PerfProfile.apply(prev, state)
            if (failed.isNotEmpty()) warn.add(tr("Profile: ${failed.size} values could not be restored", "ملف الأداء: ${failed.size} قيمة ماترجعتش"))
        }
    }
    s.anim?.let { v -> GameMode.animCommand(v)?.let { c -> Shell.run(c, true).errText()?.let { warn.add(it) } } }
    s.zen?.let { v -> GameMode.zenCommand(v)?.let { c -> Shell.run(c, true).errText()?.let { warn.add(it) } } }
    prefs.edit().remove(GameMode.K_SAVED).apply()
    return warn
}

// ============================================================================ data usage per app
@Composable
internal fun NetUsageScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { prefsOf(ctx) }
    var tick by remember { mutableStateOf(0) }
    var monthly by remember { mutableStateOf(false) }
    var access by remember { mutableStateOf(NetStats.hasAccess(ctx)) }
    var limits by remember { mutableStateOf(NetUsage.parseLimits(prefs.getString(NetUsage.K_LIMITS, null))) }
    var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(tick) { access = NetStats.hasAccess(ctx) }

    data class Row(val pkg: String, val label: String, val t: NetStats.Traffic)

    val rows by produceState<List<Row>?>(null, tick, monthly, access) {
        value = if (!access) emptyList() else withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val from = if (monthly) NetUsage.monthStart(now) else NetUsage.dayStart(now)
            val use = NetStats.query(ctx, from, now)
            val apps = loadApps(ctx).groupBy { it.uid }
            use.mapNotNull { (uid, t) ->
                if (t.total <= 0) return@mapNotNull null
                val a = apps[uid]?.firstOrNull() ?: return@mapNotNull null
                Row(a.pkg, a.label, t)
            }.sortedByDescending { it.t.total }
        }
    }

    fun saveLimits(m: Map<String, NetUsage.Limit>) {
        limits = m
        prefs.edit().putString(NetUsage.K_LIMITS, NetUsage.serializeLimits(m)).apply()
        Watch.schedule(ctx)
    }

    editing?.let { (pkg, label) ->
        val cur = limits[pkg]
        var d by remember { mutableStateOf((cur?.dailyMb ?: 0L).takeIf { it > 0 }?.toString() ?: "") }
        var m by remember { mutableStateOf((cur?.monthlyMb ?: 0L).takeIf { it > 0 }?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint(tr("Limits count mobile data, in MB. Leave a field empty for no limit.", "الحدود بتحسب بيانات الموبايل بالميجابايت. سيب الخانة فاضية لو مفيش حد."))
                    OutlinedTextField(d, { d = it.filter(Char::isDigit).take(7) }, singleLine = true, label = { Text(tr("Daily MB", "ميجا يوميًا")) })
                    OutlinedTextField(m, { m = it.filter(Char::isDigit).take(7) }, singleLine = true, label = { Text(tr("Monthly MB", "ميجا شهريًا")) })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val dl = d.toLongOrNull() ?: 0L
                    val ml = m.toLongOrNull() ?: 0L
                    saveLimits(if (dl == 0L && ml == 0L) limits - pkg else limits + (pkg to NetUsage.Limit(pkg, dl, ml)))
                    editing = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        if (!access) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Needs \"Usage access\" for Zile.", "محتاج صلاحية \"الوصول لبيانات الاستخدام\" لـ Zile."))
                Hint(tr("The Zile Companion module grants it at boot. Or allow it by hand in system settings.", "موديول Zile Companion بيديها مع الإقلاع. أو اسمح بيها يدويًا من إعدادات النظام."))
                Button(onClick = {
                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(tr("Open usage access settings", "افتح إعدادات الوصول لبيانات الاستخدام")) }
                TextButton(onClick = { tick++ }) { Text(tr("Check again", "افحص تاني")) }
            }
            return@Column
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !monthly, onClick = { monthly = false }, label = { Text(tr("Today", "النهارده")) })
            FilterChip(selected = monthly, onClick = { monthly = true }, label = { Text(tr("This month", "الشهر ده")) })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "حدّث")) }
        }
        Hint(tr("Tap an app to set a daily or monthly mobile-data limit. An alert appears when it is passed (checked about every 15 minutes).", "اضغط على تطبيق عشان تحط حد يومي أو شهري لبيانات الموبايل. هيجيلك تنبيه لما يتخطّاه (الفحص كل 15 دقيقة تقريبًا)."))
        val list = rows
        if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        else if (list.isEmpty()) Note(tr("No data used in this period.", "مفيش استهلاك في الفترة دي."), PaddingValues(0.dp))
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(list, key = { it.pkg }) { r ->
                val l = limits[r.pkg]
                ListItem(
                    headlineContent = { Text(r.label, maxLines = 1) },
                    supportingContent = {
                        Text("Wi-Fi ${NetUsage.fmt(r.t.wifi)}  ·  ${tr("Mobile", "موبايل")} ${NetUsage.fmt(r.t.mobile)}" +
                            (if (l != null) "\n" + tr("Limit", "الحد") + ": " + listOfNotNull(l.dailyMb.takeIf { it > 0 }?.let { "$it MB/" + tr("day", "يوم") }, l.monthlyMb.takeIf { it > 0 }?.let { "$it MB/" + tr("month", "شهر") }).joinToString("  ") else ""))
                    },
                    trailingContent = { Text(NetUsage.fmt(r.t.total), style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.clickable { editing = r.pkg to r.label },
                )
            }
        }
    }
}

// ============================================================================ wake locks
@Composable
internal fun WakeLocksScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    data class Out(val stats: List<WakeLocks.Lock>, val held: List<WakeLocks.Held>, val uids: Map<Int, String>)
    val data by produceState<Out?>(null, tick) {
        value = withContext(Dispatchers.IO) {
            val s = FloatMon.sections(Shell.run(WakeLocks.STATS_SCRIPT, true).out)
            Out(WakeLocks.parseStats(s["STATS"].orEmpty()), WakeLocks.parseHeld(s["POWER"].orEmpty()), WakeLocks.parseUidMap(s["UIDS"].orEmpty()))
        }
    }
    val labels = remember { loadApps(ctx).associate { it.pkg to it.label } }
    fun name(uid: Int, uids: Map<Int, String>): String { val p = uids[uid] ?: return "uid $uid"; return labels[p] ?: p }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(tr("Apps that keep the phone awake. Read from batterystats since the last full charge; the text differs between Android versions, so a row may be missing.", "تطبيقات بتمنع الجهاز ينام. مقروءة من batterystats من آخر شحن كامل. صيغة النص بتختلف بين الإصدارات فممكن صف ينقص."))
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "حدّث")) }
        }
        val d = data
        if (d == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (d.held.isNotEmpty()) {
                item { Text(tr("Held right now", "ماسكها دلوقتي"), Modifier.padding(start = 16.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                items(d.held) { h ->
                    ListItem(headlineContent = { Text(name(h.uid, d.uids)) }, supportingContent = { Mono(h.tag.take(90) + "\n" + h.type) })
                }
            }
            item { Text(tr("Total time awake (since last charge)", "إجمالي وقت منع النوم (من آخر شحن)"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            if (d.stats.isEmpty()) item { Hint(tr("Nothing found in batterystats.", "مفيش حاجة لقيناها في batterystats.")) }
            items(d.stats.take(60)) { l ->
                ListItem(
                    headlineContent = { Text(name(l.uid, d.uids)) },
                    supportingContent = { Mono(l.tag.take(90) + if (l.times > 0) "  (${l.times}x)" else "") },
                    trailingContent = { Text(WakeLocks.fmtMs(l.ms), style = MaterialTheme.typography.titleSmall) },
                )
            }
        }
    }
}

// ============================================================================ private DNS
@Composable
internal fun PrivateDnsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(if (PrivateDnsIo.supported()) PrivateDnsIo.read(ctx) else PrivateDns.State(PrivateDns.OFF, null)) }
    var custom by remember { mutableStateOf("") }

    fun set(s: PrivateDns.State) {
        scope.launch {
            val e = withContext(Dispatchers.IO) { PrivateDnsIo.write(ctx, s) }
            vm.message = e ?: tr("Done", "تمّ")
            if (e == null) state = PrivateDnsIo.read(ctx)
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!PrivateDnsIo.supported()) { Text(tr("Private DNS needs Android 9 or newer.", "الـ Private DNS محتاج أندرويد 9 أو أحدث.")); return@Column }
        Text(tr("Now: ", "دلوقتي: ") + PrivateDns.label(state), style = MaterialTheme.typography.titleMedium)
        Hint(tr("Works without root when the Zile Companion module has granted WRITE_SECURE_SETTINGS. Add the \"Private DNS\" tile to Quick Settings to cycle through the list with one tap.", "بيشتغل من غير روت لو موديول Zile Companion اداله WRITE_SECURE_SETTINGS. ضيف تايل \"Private DNS\" في الإعدادات السريعة عشان تتنقل بين القايمة بضغطة."))
        ListItem(headlineContent = { Text(tr("Off", "مطفي")) }, trailingContent = { RadioButton(state.mode == PrivateDns.OFF, onClick = null) }, modifier = Modifier.clickable { set(PrivateDns.State(PrivateDns.OFF, null)) })
        ListItem(headlineContent = { Text(tr("Automatic", "تلقائي")) }, trailingContent = { RadioButton(state.mode == PrivateDns.AUTO, onClick = null) }, modifier = Modifier.clickable { set(PrivateDns.State(PrivateDns.AUTO, null)) })
        PrivateDns.presets.forEach { p ->
            ListItem(
                headlineContent = { Text(p.name) }, supportingContent = { Mono(p.host) },
                trailingContent = { RadioButton(state.mode == PrivateDns.HOSTNAME && state.host == p.host, onClick = null) },
                modifier = Modifier.clickable { set(PrivateDns.State(PrivateDns.HOSTNAME, p.host)) },
            )
        }
        HorizontalDivider()
        OutlinedTextField(custom, { custom = it.trim() }, singleLine = true, label = { Text(tr("Custom host name", "اسم مضيف مخصص")) }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { set(PrivateDns.State(PrivateDns.HOSTNAME, custom)) }, enabled = PrivateDns.validHost(custom), modifier = Modifier.fillMaxWidth()) { Text(tr("Use this host", "استخدم الاسم ده")) }
    }
}

// ============================================================================ firewall
@Composable
internal fun FirewallScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { prefsOf(ctx) }
    var rules by remember { mutableStateOf(Firewall.parse(prefs.getString(Firewall.K_RULES, null))) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf<Pair<InstalledApp, Firewall.Rule>?>(null) }
    var live by remember { mutableStateOf<Int?>(null) }
    var tick by remember { mutableStateOf(0) }
    val apps by produceState<List<InstalledApp>>(emptyList()) { value = withContext(Dispatchers.IO) { loadApps(ctx) } }
    val bootOn by produceState(false, tick) { value = withContext(Dispatchers.IO) { Shell.run("[ -f ${Firewall.BOOT_SCRIPT} ]", true).ok } }
    LaunchedEffect(tick) { live = withContext(Dispatchers.IO) { Shell.run("iptables -S ${Firewall.CHAIN} 2>/dev/null", true).let { if (it.ok) Firewall.countRejects(it.out) else 0 } } }

    fun commit(list: List<Firewall.Rule>, detail: String) {
        toolOp(vm, scope, ctx, "firewall", detail, { tick++ }) {
            val e = Shell.run(Firewall.script(list), true).errText()
            if (e == null) {
                rules = list
                prefs.edit().putString(Firewall.K_RULES, Firewall.serialize(list)).apply()
                if (bootOn) Shell.run("printf '%s' ${Shell.q(Firewall.bootScript(list))} > ${Firewall.BOOT_SCRIPT} && chmod 755 ${Firewall.BOOT_SCRIPT}", true)
            }
            e
        }
    }

    fun change(a: InstalledApp, wifi: Boolean, data: Boolean) {
        val r = Firewall.Rule(a.pkg, a.uid, wifi, data)
        if (r.active && Firewall.needsWarning(a.pkg, a.system)) { warn = a to r; return }
        commit(Firewall.upsert(rules, r), "${a.pkg} wifi=$wifi data=$data")
    }

    warn?.let { (a, r) ->
        AlertDialog(
            onDismissRequest = { warn = null },
            title = { Text(a.label) },
            text = { Text(tr("This is a pre-installed or Google / Samsung app. Blocking it may stop updates, sync, push messages or system features. Block anyway?", "ده تطبيق نظام أو من جوجل / سامسونج. حجبه ممكن يوقف تحديثات أو مزامنة أو إشعارات أو مميزات نظام. تحجبه برضه؟")) },
            confirmButton = { TextButton(onClick = { commit(Firewall.upsert(rules, r), "${a.pkg} wifi=${r.wifi} data=${r.data}"); warn = null }) { Text(tr("Block", "احجب"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { warn = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Hint(tr(
            "Blocks one app from Wi-Fi, mobile data, or both, with iptables. Rules disappear at reboot unless \"Apply at boot\" is on. Calls, system services and Zile itself cannot be blocked.",
            "بيمنع تطبيق من الواي فاي أو بيانات الموبايل أو الاتنين عن طريق iptables. القواعد بتروح مع الريبوت إلا لو \"طبّق مع الإقلاع\" شغّال. المكالمات وخدمات النظام وZile نفسه مش بيتحجبوا.",
        ), )
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Active rules in the kernel: ${live ?: "-"}", "قواعد شغّالة في الكيرنل: ${live ?: "-"}"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { commit(emptyList(), "clear") }, enabled = rules.isNotEmpty() || (live ?: 0) > 0) { Text(tr("Clear all", "امسح الكل")) }
        }
        ListItem(
            headlineContent = { Text(tr("Apply at boot", "طبّق مع الإقلاع")) },
            supportingContent = { Mono(Firewall.BOOT_SCRIPT, size = 10) },
            trailingContent = {
                Switch(checked = bootOn, onCheckedChange = { on ->
                    toolOp(vm, scope, ctx, "firewall-boot", if (on) "on" else "off", { tick++ }) {
                        if (on) Shell.run("mkdir -p /data/adb/service.d && printf '%s' ${Shell.q(Firewall.bootScript(rules))} > ${Firewall.BOOT_SCRIPT} && chmod 755 ${Firewall.BOOT_SCRIPT}", true).errText()
                        else Shell.run("rm -f ${Firewall.BOOT_SCRIPT}", true).errText()
                    }
                })
            },
        )
        OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(tr("Search apps", "ابحث في التطبيقات")) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(showSystem, { showSystem = it })
            Text(tr("Show system apps", "اعرض تطبيقات النظام"))
        }
        val q = query.trim().lowercase()
        val shown = apps.filter { (showSystem || !it.system || rules.any { r -> r.pkg == it.pkg }) && !Firewall.isCritical(it.pkg, it.uid) && (q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q)) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(shown, key = { it.pkg }) { a ->
                val r = rules.firstOrNull { it.pkg == a.pkg }
                val wifi = r?.wifi == true
                val data = r?.data == true
                ListItem(
                    headlineContent = { Text(a.label, maxLines = 1) },
                    supportingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = wifi, onClick = { change(a, !wifi, data) }, label = { Text("Wi-Fi") })
                            FilterChip(selected = data, onClick = { change(a, wifi, !data) }, label = { Text(tr("Mobile", "موبايل")) })
                        }
                    },
                )
            }
        }
    }
}

// ============================================================================ adaptive columns (landscape, tablets, foldables)
/** Column count for a hub grid: [phone] columns on a narrow screen, more when the screen is wider (landscape, tablet). */
@Composable
internal fun hubCols(phone: Int): Int = Adaptive.hubColumns(LocalConfiguration.current.screenWidthDp, phone)

// ============================================================================ low-space alert switch (Settings)
@Composable
internal fun LowSpaceSettings() {
    val ctx = LocalContext.current
    val prefs = remember { prefsOf(ctx) }
    var on by remember { mutableStateOf(prefs.getBoolean(LowSpace.K_ON, false)) }
    var mb by remember { mutableStateOf(prefs.getLong(LowSpace.K_MB, LowSpace.DEFAULT_MB)) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun rearm() { val app = ctx.applicationContext; thread { Watch.schedule(app) } }

    fun setOn(v: Boolean) {
        on = v
        prefs.edit().putBoolean(LowSpace.K_ON, v).remove(LowSpace.K_LAST).apply()
        if (v && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        rearm()
    }

    ListItem(
        headlineContent = { Text(tr("Low storage alert", "تنبيه المساحة القليلة")) },
        supportingContent = { Hint(tr("A notification when free space drops below the limit (checked about every 15 minutes).", "إشعار لما المساحة الفاضية تقل عن الحد (الفحص كل 15 دقيقة تقريبًا).")) },
        trailingContent = { Switch(checked = on, onCheckedChange = { setOn(it) }) },
        modifier = Modifier.clickable { setOn(!on) },
    )
    if (on) {
        Row(Modifier.padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(512L, 1024L, 2048L, 5120L).forEach { v ->
                FilterChip(
                    selected = mb == v,
                    onClick = { mb = v; prefs.edit().putLong(LowSpace.K_MB, v).remove(LowSpace.K_LAST).apply() },
                    label = { Text(if (v >= 1024) "${v / 1024} GB" else "$v MB") },
                )
            }
        }
    }
}

// ============================================================================ hidden settings editor
private data class SettingEdit(val key: String, val value: String, val isNew: Boolean)

@Composable
internal fun HiddenSettingsScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { prefsOf(ctx) }
    var ns by remember { mutableStateOf(HiddenSettings.Ns.GLOBAL) }
    var query by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<SettingEdit?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val root = vm.rootMode

    data class Loaded(val rows: List<Pair<String, String>>, val err: String?)

    val loaded by produceState<Loaded?>(null, ns, tick, root) {
        value = null
        value = withContext(Dispatchers.IO) {
            val r = Shell.run(HiddenSettings.listCommand(ns), root)
            Loaded(HiddenSettings.parseList(r.out), if (!r.ok && r.out.isBlank()) (r.err.ifBlank { "exit ${r.code}" }.trim()) else null)
        }
    }

    /** Runs one settings command. The value before the change is remembered once, so "Restore original" works later. */
    fun change(action: String, key: String, cmd: String?, detail: String, afterOk: () -> Unit = {}) {
        if (cmd == null) { vm.message = tr("Invalid key or value", "المفتاح أو القيمة مش صالحة"); return }
        if (vm.dryRun) { vm.message = tr("Dry-run, nothing changed: $cmd", "تجربة بدون تنفيذ، مفيش حاجة اتغيّرت: $cmd"); return }
        val space = ns
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                val old = GameMode.cleanGet(Shell.run("settings get ${space.key} ${Shell.q(key)}", root).out)
                val e = Shell.run(cmd, root).errText()
                if (e == null && action != "settings-restore") {
                    prefs.edit().putString(HiddenSettings.K_ORIG, HiddenSettings.rememberOriginal(prefs.getString(HiddenSettings.K_ORIG, null), space, key, old)).apply()
                }
                Audit.add(ctx, root, action, detail, e)
                e
            }
            if (err == null) { afterOk(); vm.message = tr("Done", "تمّ") }
            else vm.message = tr("Failed: ", "فشل: ") + err.lineSequence().first().take(140) +
                (if (!root) "\n" + tr("Grant WRITE_SECURE_SETTINGS (Zile Companion) or turn on root.", "اديه WRITE_SECURE_SETTINGS (من Zile Companion) أو شغّل الروت.") else "")
            tick++
        }
    }

    fun guarded(key: String, what: () -> Unit) {
        if (HiddenSettings.isRisky(key)) confirm = tr(
            "\"$key\" can lock you out, break the lock screen or stop the phone from booting properly. Continue?",
            "\"$key\" ممكن يقفلك برا الجهاز أو يبوّظ شاشة القفل أو يمنع الجهاز يقلع صح. تكمّل؟",
        ) to what else what()
    }

    fun save(e: SettingEdit, value: String) = guarded(e.key) {
        change("settings-put", e.key, HiddenSettings.putCommand(ns, e.key, value), "${ns.key} ${e.key}")
    }

    fun delete(key: String) = guarded(key) {
        change("settings-delete", key, HiddenSettings.deleteCommand(ns, key), "${ns.key} $key")
    }

    fun restore(key: String) {
        val o = HiddenSettings.original(prefs.getString(HiddenSettings.K_ORIG, null), ns, key) ?: return
        val cmd = if (o.first && o.second != null) HiddenSettings.putCommand(ns, key, o.second!!) else HiddenSettings.deleteCommand(ns, key)
        val space = ns
        change("settings-restore", key, cmd, "${space.key} $key") {
            prefs.edit().putString(HiddenSettings.K_ORIG, HiddenSettings.forget(prefs.getString(HiddenSettings.K_ORIG, null), space, key)).apply()
        }
    }

    confirm?.let { (text, yes) -> Confirm(text, { confirm = null; yes() }, { confirm = null }) }

    editing?.let { e ->
        var key by remember(e) { mutableStateOf(e.key) }
        var value by remember(e) { mutableStateOf(e.value) }
        val hasOrig = !e.isNew && HiddenSettings.original(prefs.getString(HiddenSettings.K_ORIG, null), ns, e.key) != null
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (e.isNew) tr("New setting in ${ns.key}", "إعداد جديد في ${ns.key}") else e.key, maxLines = 2) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (e.isNew) OutlinedTextField(key, { key = it.trim() }, singleLine = true, label = { Text(tr("Key", "المفتاح")) })
                    OutlinedTextField(value, { value = it }, label = { Text(tr("Value", "القيمة")) }, minLines = 2, maxLines = 8)
                    if (HiddenSettings.isRisky(key)) Hint(tr("This key is on the risky list: you will be asked to confirm.", "المفتاح ده في قايمة الخطر: هنطلب منك تأكيد."))
                    if (hasOrig) {
                        TextButton(onClick = { editing = null; restore(e.key) }) { Text(tr("Restore the original value", "رجّع القيمة الأصلية")) }
                    }
                    if (!e.isNew) {
                        TextButton(onClick = { editing = null; delete(e.key) }) { Text(tr("Delete this key", "امسح المفتاح"), color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = HiddenSettings.validKey(key) && HiddenSettings.validValue(value),
                    onClick = { editing = null; save(SettingEdit(key, value, e.isNew), value) },
                ) { Text(tr("Save", "حفظ")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HiddenSettings.Ns.entries.forEach { n ->
                FilterChip(selected = ns == n, onClick = { ns = n }, label = { Text(n.key) })
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { editing = SettingEdit("", "", true) }) { Text(tr("+ New", "+ جديد")) }
        }
        OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(tr("Search keys and values", "ابحث في المفاتيح والقيم")) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        Hint(tr(
            "Android's hidden settings (what the \"settings\" command shows). Needs root or the WRITE_SECURE_SETTINGS grant. The first value is remembered so you can restore it.",
            "إعدادات أندرويد المخفية (اللي بيعرضها أمر settings). محتاج روت أو صلاحية WRITE_SECURE_SETTINGS. أول قيمة بتتحفظ عشان ترجّعها.",
        ))
        val l = loaded
        if (l == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)); return@Column }
        val rows = HiddenSettings.filter(l.rows, query)
        if (l.err != null) Note(tr("Could not read the settings: ", "مقدرتش أقرا الإعدادات: ") + l.err.take(160), PaddingValues(0.dp))
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(rows, key = { it.first }) { (k, v) ->
                ListItem(
                    headlineContent = { Mono(k) },
                    supportingContent = { Text(v.take(120), maxLines = 2, style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.clickable { editing = SettingEdit(k, v, false) },
                )
            }
        }
    }
}

// ============================================================================ move to a new phone (file + QR)
private fun migrationExtras(ctx: Context, vm: FilesViewModel): Map<String, String> {
    val p = prefsOf(ctx)
    val perf = runCatching { File(ctx.filesDir, "perf_profiles.txt").readText() }.getOrDefault("")
    val dns = if (PrivateDnsIo.supported()) runCatching { PrivateDnsIo.read(ctx) }.getOrNull() else null
    return mapOf(
        "organize" to vm.organizeRules.joinToString("\n"),
        "perf" to perf,
        "gamemode" to (p.getString(GameMode.K_CFG, null) ?: ""),
        "netlimits" to (p.getString(NetUsage.K_LIMITS, null) ?: ""),
        "firewall" to Firewall.serialize(Firewall.parse(p.getString(Firewall.K_RULES, null))),
        "privdns" to (dns?.let { MigrationPack.dnsText(it) } ?: ""),
    )
}

/** Applies an imported pack. Runs off the main thread (Private DNS may need root). Returns an error text or null. */
internal fun applyMigration(ctx: Context, vm: FilesViewModel, p: MigrationPack.Parsed, merge: Boolean): String? {
    vm.applyConfig(p.config, merge)
    val prefs = prefsOf(ctx)
    val ex = MigrationPack.cleanExtras(p.extras)
    var err: String? = null
    ex["organize"]?.let { t ->
        val inc = t.lines().filter { it.isNotBlank() }
        vm.saveOrganize(if (merge) vm.organizeRules.filter { it !in inc } + inc else inc)
    }
    ex["perf"]?.let { t ->
        val f = File(ctx.filesDir, "perf_profiles.txt")
        val incoming = PerfProfile.parseProfiles(t)
        val old = if (merge) runCatching { PerfProfile.parseProfiles(f.readText()) }.getOrDefault(emptyList()) else emptyList()
        runCatching { f.writeText(PerfProfile.serialize(old.filter { o -> incoming.none { it.name == o.name } } + incoming)) }
    }
    ex["gamemode"]?.let { prefs.edit().putString(GameMode.K_CFG, it).apply() }
    ex["netlimits"]?.let { t ->
        val base = if (merge) NetUsage.parseLimits(prefs.getString(NetUsage.K_LIMITS, null)) else emptyMap()
        prefs.edit().putString(NetUsage.K_LIMITS, NetUsage.serializeLimits(base + NetUsage.parseLimits(t))).apply()
        Watch.schedule(ctx)
    }
    ex["firewall"]?.let { t ->
        // app ids differ between phones: match by package name on this phone and drop apps that are not installed here
        val uids = loadApps(ctx).associate { it.pkg to it.uid }
        val incoming = Firewall.parse(t).mapNotNull { r -> uids[r.pkg]?.let { u -> r.copy(uid = u) } }.filter { !Firewall.isCritical(it.pkg, it.uid) }
        val base = if (merge) Firewall.parse(prefs.getString(Firewall.K_RULES, null)) else emptyList()
        prefs.edit().putString(Firewall.K_RULES, Firewall.serialize(incoming.fold(base) { acc, r -> Firewall.upsert(acc, r) })).apply()
    }
    ex["privdns"]?.let { t -> MigrationPack.dnsFrom(t)?.let { err = PrivateDnsIo.write(ctx, it) } }
    Audit.add(ctx, vm.rootMode, "migration-import", "${ex.size} extra parts, merge=$merge", err)
    return err
}

@Composable
internal fun MigrationScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<MigrationPack.Parsed?>(null) }
    var tick by remember { mutableStateOf(0) }
    val json = remember(tick) { MigrationPack.build(vm.configText(), migrationExtras(ctx, vm)) }
    val payload = remember(json) { MigrationPack.encode(json) }
    val qr = remember(payload) { if (MigrationPack.fits(payload)) QrCode.bitmap(payload, 720) else null }

    fun importText(text: String) {
        val p = MigrationPack.parse(text)
        if (p == null) vm.message = tr("Not a Zile pack", "ده مش ملف ترحيل Zile") else pending = p
    }

    pending?.let { p ->
        val parts = MigrationPack.summary(MigrationPack.cleanExtras(p.extras))
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(tr("Import from another phone", "استيراد من موبايل تاني")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${p.config.aliases.size} alias  ·  ${p.config.snippets.size} " + tr("scripts", "سكربت") + "  ·  ${p.config.groups.size} " + tr("freeze groups", "مجموعة تجميد"))
                    parts.forEach { Text("•  $it") }
                    Hint(tr(
                        "Only import a pack you made yourself or trust. Scripts are only saved, never run. Merge keeps what you have; Replace overwrites these lists.",
                        "استورد حزمة انت عملتها أو واثق فيها بس. السكربتات بتتحفظ ومابتتنفّذش. الدمج بيحافظ على اللي عندك، والاستبدال بيمسح القوايم دي.",
                    ))
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { val x = p; pending = null; scope.launch { val e = withContext(Dispatchers.IO) { applyMigration(ctx, vm, x, true) }; vm.message = e ?: tr("Imported", "اتستورد"); tick++ } }) { Text(tr("Merge", "دمج")) }
                    TextButton(onClick = { val x = p; pending = null; scope.launch { val e = withContext(Dispatchers.IO) { applyMigration(ctx, vm, x, false) }; vm.message = e ?: tr("Imported", "اتستورد"); tick++ } }) { Text(tr("Replace", "استبدال"), color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    fun dlFile() = File(File(vm.base, "Download"), MigrationPack.FILE_NAME)

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(tr(
            "Takes your Zile settings to a new phone: aliases, scripts, freeze groups, organize rules, performance profiles, game mode, data limits, firewall rules and Private DNS. No files and no app data are included, and nothing leaves the phone unless you share it.",
            "بيودّي إعدادات Zile لموبايل جديد: aliases والسكربتات ومجموعات التجميد وقواعد التنظيم وملفات الأداء ووضع اللعب وحدود الإنترنت وقواعد الجدار والـ DNS الخاص. مفيش ملفات ولا بيانات تطبيقات، ومفيش حاجة بتخرج من الجهاز إلا لو انت شاركتها.",
        ))
        Text(tr("Export", "تصدير"), style = MaterialTheme.typography.titleSmall)
        if (qr != null) {
            Image(qr.asImageBitmap(), tr("QR code of your settings", "كود QR لإعداداتك"), Modifier.size(260.dp).align(Alignment.CenterHorizontally), contentScale = ContentScale.Fit)
            Hint(tr("On the new phone: scan this with any QR scanner, copy the text it shows, then tap \"Paste\" below.", "في الموبايل الجديد: امسح الكود بأي تطبيق مسح، انسخ النص اللي بيظهر، وبعدها اضغط \"لصق\" تحت."))
        } else {
            Hint(tr("This pack is too big for one QR code. Use the file or the copied text instead.", "الحزمة كبيرة على كود QR واحد. استخدم الملف أو النص المنسوخ."))
        }
        Hint(tr("Size: ${json.length} characters (${payload.length} as a short code)", "الحجم: ${json.length} حرف (${payload.length} ككود مختصر)"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                try {
                    val f = File(ctx.cacheDir, MigrationPack.FILE_NAME); f.writeText(json); vm.toShare = f
                } catch (e: Exception) { vm.message = tr("Failed: ", "فشل: ") + (e.message ?: "") }
            }) { Text(tr("Share file", "شارك ملف")) }
            OutlinedButton(onClick = {
                try {
                    val f = dlFile(); f.parentFile?.mkdirs(); f.writeText(json)
                    vm.message = tr("Saved to Download/${MigrationPack.FILE_NAME}", "اتحفظ في Download/${MigrationPack.FILE_NAME}")
                } catch (e: Exception) { vm.message = tr("Failed: ", "فشل: ") + (e.message ?: "") }
            }) { Text(tr("Save to Download", "احفظ في Download")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { clip.setText(AnnotatedString(json)); vm.message = tr("Copied", "اتنسخ") }) { Text(tr("Copy text", "انسخ النص")) }
            OutlinedButton(onClick = { clip.setText(AnnotatedString(payload)); vm.message = tr("Copied", "اتنسخ") }) { Text(tr("Copy short code", "انسخ الكود المختصر")) }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text(tr("Import", "استيراد"), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { importText(clip.getText()?.text.orEmpty()) }) { Text(tr("Paste", "لصق")) }
            OutlinedButton(onClick = { importText(runCatching { dlFile().readText() }.getOrNull() ?: vm.readConfigFromDownload().orEmpty()) }) {
                Text(tr("From Download", "من Download"))
            }
        }
        Hint(tr("Accepts the file, the full text, the short code (ZILE1:...) and the older \"Share config\" file.", "بيقبل الملف والنص الكامل والكود المختصر (ZILE1:...) وملف \"مشاركة الإعدادات\" القديم."))
    }
}

// ============================================================================ USB OTG and SD cards
@Composable
internal fun ExtStorageScreen(vm: FilesViewModel, pad: PaddingValues) = NeedRoot(vm, pad) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var eject by remember { mutableStateOf<ExtStorage.Vol?>(null) }
    val vols by produceState<List<ExtStorage.Vol>?>(null, tick) {
        value = withContext(Dispatchers.IO) { ExtStorage.build(Shell.run(ExtStorage.PROBE, true).out) }
    }

    eject?.let { v ->
        Confirm(
            tr("Safely remove ${v.uuid.ifEmpty { v.id }}? Pending writes are flushed first.", "تفصل ${v.uuid.ifEmpty { v.id }} بأمان؟ الكتابة المعلّقة هتخلص الأول."),
            {
                eject = null
                val cmd = ExtStorage.ejectCommand(v.id)
                if (cmd == null) vm.message = tr("Invalid volume", "وحدة التخزين مش صالحة")
                else toolOp(vm, scope, ctx, "eject", v.id, { tick++ }) { Shell.run(cmd, true).errText() }
            },
            { eject = null },
        )
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hint(tr("Removable drives (SD card, USB OTG). Remove a drive here before you pull it out.", "وحدات التخزين المتنقلة (كارت SD وUSB OTG). افصلها من هنا قبل ما تشدها."))
            TextButton(onClick = { tick++ }) { Text(tr("Refresh", "حدّث")) }
        }
        val list = vols
        if (list == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
        if (list.isEmpty()) Hint(tr("No USB drive or SD card found. Plug one in and tap Refresh.", "مفيش USB ولا كارت SD. وصّل واحد واضغط حدّث."))
        list.forEach { v ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(v.uuid.ifEmpty { v.id }, style = MaterialTheme.typography.titleMedium)
                    Hint(listOfNotNull(v.state, v.fs, v.mount).joinToString("  ·  "))
                    if (v.totalKb > 0) {
                        LinearProgressIndicator(progress = { (v.usedKb.toFloat() / v.totalKb.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Hint(NetUsage.fmt(v.usedKb * 1024) + " / " + NetUsage.fmt(v.totalKb * 1024))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val mp = v.mount
                        if (v.state == "mounted" && mp != null) {
                            Button(onClick = { vm.sub = null; vm.navigate(mp) }) { Text(tr("Open", "افتح")) }
                            OutlinedButton(onClick = { eject = v }) { Text(tr("Safely remove", "افصل بأمان")) }
                        } else {
                            val cmd = ExtStorage.mountCommand(v.id)
                            OutlinedButton(enabled = cmd != null, onClick = { if (cmd != null) toolOp(vm, scope, ctx, "mount", v.id, { tick++ }) { Shell.run(cmd, true).errText() } }) { Text(tr("Mount", "ركّب")) }
                        }
                    }
                }
            }
        }
        Hint(tr(
            "Formatting is not offered here on purpose. exFAT and FAT32 cards are read and written normally; NTFS depends on your ROM.",
            "الفورمات مش موجود هنا عن قصد. كروت exFAT وFAT32 بتتقرا وتتكتب عادي؛ وNTFS بيتوقف على الروم.",
        ))
    }
}

// ============================================================================ follow a file live
private const val TAIL_MAX_LINES = 2000

@Composable
internal fun LogTailScreen(vm: FilesViewModel, pad: PaddingValues) {
    val clip = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme
    val startPath = remember { vm.tailPath }
    LaunchedEffect(Unit) { vm.tailPath = null }
    var path by remember { mutableStateOf(startPath.orEmpty()) }
    var active by remember { mutableStateOf(startPath != null) }
    var paused by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(true) }
    var level by remember { mutableStateOf<LogTail.Level?>(null) }
    var query by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var partial by remember { mutableStateOf("") }
    var offset by remember { mutableStateOf(-1L) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val root = vm.rootMode

    LaunchedEffect(active, paused, root) {
        if (!active || paused) return@LaunchedEffect
        var fails = 0
        while (true) {
            val ch = withContext(Dispatchers.IO) { LogTail.read(path, offset, root) }
            if (ch == null) {
                fails++
                if (fails >= 3) {
                    error = tr("Cannot read this file", "مش قادر أقرا الملف ده") + if (!root) tr(" (try root mode)", " (جرّب وضع الروت)") else ""
                    active = false
                    break
                }
            } else {
                fails = 0
                error = null
                if (offset < 0 && !LogTail.looksText(ch.text)) {
                    error = tr("This looks like a binary file", "الملف ده شكله ثنائي (binary)")
                    active = false
                    break
                }
                if (ch.reset) { lines = emptyList(); partial = "" }
                offset = ch.offset
                if (ch.text.isNotEmpty()) {
                    val (l, p) = LogTail.merge(lines, partial, ch.text, TAIL_MAX_LINES)
                    lines = l
                    partial = p
                }
            }
            delay(1000)
        }
    }

    val shown = LogTail.filter(lines, level, query)
    LaunchedEffect(shown.size, follow) { if (follow && shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex) }

    fun start() {
        lines = emptyList(); partial = ""; offset = -1L; error = null; paused = false
        path = path.trim()
        active = path.startsWith("/") && !path.contains('\n')
        if (!active) error = tr("Enter a full path that starts with /", "اكتب مسار كامل بيبدأ بـ /")
    }

    Column(Modifier.fillMaxSize().padding(pad)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(path, { path = it }, singleLine = true, enabled = !active, label = { Text(tr("File path", "مسار الملف")) }, modifier = Modifier.weight(1f))
            if (active) Button(onClick = { active = false }) { Text(tr("Stop", "إيقاف")) }
            else Button(onClick = { start() }) { Text(tr("Follow", "تابع")) }
        }
        error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = cs.error, style = MaterialTheme.typography.bodySmall) }
        Row(Modifier.padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = level == null, onClick = { level = null }, label = { Text(tr("All", "الكل")) })
            FilterChip(selected = level == LogTail.Level.ERROR, onClick = { level = LogTail.Level.ERROR }, label = { Text(tr("Errors", "أخطاء")) })
            FilterChip(selected = level == LogTail.Level.WARN, onClick = { level = LogTail.Level.WARN }, label = { Text(tr("Warnings", "تحذيرات")) })
            FilterChip(selected = level == LogTail.Level.INFO, onClick = { level = LogTail.Level.INFO }, label = { Text("Info") })
            FilterChip(selected = paused, onClick = { paused = !paused }, enabled = active || paused, label = { Text(tr("Pause", "إيقاف مؤقت")) })
            FilterChip(selected = follow, onClick = { follow = !follow }, label = { Text(tr("Auto-scroll", "تمرير تلقائي")) })
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(tr("Filter text", "فلتر النص")) }, modifier = Modifier.weight(1f))
            TextButton(onClick = { lines = emptyList(); partial = "" }) { Text(tr("Clear", "امسح")) }
            TextButton(onClick = { clip.setText(AnnotatedString(shown.joinToString("\n"))); vm.message = tr("Copied", "اتنسخ") }, enabled = shown.isNotEmpty()) { Text(tr("Copy", "انسخ")) }
        }
        Hint(
            if (active) (if (paused) tr("Paused", "متوقف مؤقتًا") else tr("Following, checked every second", "بتابع، بفحص كل ثانية")) + "  ·  ${shown.size}/${lines.size} " + tr("lines", "سطر")
            else tr("Shows new lines as they are written, like tail -f. Keeps the last $TAIL_MAX_LINES lines.", "بيعرض السطور الجديدة وقت ما تتكتب، زي tail -f. بيحتفظ بآخر $TAIL_MAX_LINES سطر."),
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(shown.size) { i ->
                val l = shown[i]
                val color = when (LogTail.levelOf(l)) {
                    LogTail.Level.ERROR -> cs.error
                    LogTail.Level.WARN -> cs.tertiary
                    else -> cs.onSurface
                }
                Text(l, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = color)
            }
        }
    }
}

// ============================================================================ privacy page
@Composable
internal fun PrivacyPageScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    data class Perm(val name: String, val granted: Boolean)
    val perms = remember {
        runCatching {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
            val req = pi.requestedPermissions ?: emptyArray()
            val flags = pi.requestedPermissionsFlags ?: IntArray(0)
            req.mapIndexed { i, n -> Perm(n, (flags.getOrElse(i) { 0 } and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) }
        }.getOrDefault(emptyList())
    }
    val known = perms.filter { PrivacyInfo.reason(it.name) != null }
    val other = perms.filter { PrivacyInfo.reason(it.name) == null }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (PrivacyInfo.sendsNothing(perms.map { it.name })) {
                    Text(tr("Zile has no internet access", "Zile معندوش صلاحية إنترنت"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Hint(tr(
                        "The app does not declare the INTERNET permission, so Android itself stops it from sending anything over the network. Your files, settings and logs stay on this phone.",
                        "التطبيق مش معلن صلاحية INTERNET، فأندرويد نفسه بيمنعه يبعت أي حاجة على الشبكة. ملفاتك وإعداداتك وسجلاتك بتفضل على الجهاز ده.",
                    ))
                } else {
                    Text(tr("This build can use the internet", "النسخة دي ممكن تستخدم الإنترنت"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Hint(tr("The INTERNET permission is declared in this build. Check where it is used before you trust it with private data.", "صلاحية INTERNET معلنة في النسخة دي. اتأكد هي بتتستخدم فين قبل ما تأتمنها على بيانات خاصة."))
                }
            }
        }
        Text(tr("Why each permission is there", "ليه كل صلاحية موجودة"), style = MaterialTheme.typography.titleSmall)
        known.forEach { p ->
            val r = PrivacyInfo.reason(p.name)!!
            ListItem(
                headlineContent = { Text(tr(r.first, r.second)) },
                supportingContent = { Mono(PrivacyInfo.shortName(p.name), size = 11) },
                trailingContent = { Text(if (p.granted) tr("granted", "ممنوحة") else tr("not granted", "مش ممنوحة"), style = MaterialTheme.typography.labelMedium, color = if (p.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
            )
        }
        if (other.isNotEmpty()) {
            Text(tr("Other", "أخرى"), style = MaterialTheme.typography.titleSmall)
            other.forEach { p -> ListItem(headlineContent = { Mono(PrivacyInfo.shortName(p.name), size = 11) }) }
        }
        HorizontalDivider()
        Text(tr("Where Zile keeps data", "Zile بيحفظ بياناته فين"), style = MaterialTheme.typography.titleSmall)
        Hint(tr(
            "Settings, favourites, the audit log and the trash index live in the app's private storage. Files you export (settings, packs, backups) go to Download or to the share sheet only when you tap the button.",
            "الإعدادات والمفضلة وسجل العمليات وفهرس السلة في مخزن التطبيق الخاص. الملفات اللي بتصدّرها (إعدادات وحزم ونسخ احتياطية) بتروح Download أو قايمة المشاركة لما انت بس تدوس الزرار.",
        ))
        OutlinedButton(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text(tr("Open Android app settings", "افتح إعدادات التطبيق في أندرويد")) }
    }
}
