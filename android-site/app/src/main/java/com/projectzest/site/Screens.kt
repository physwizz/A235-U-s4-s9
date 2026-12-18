package com.projectzest.site

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

// ------------------------------------------------------------------ Home (Aurora Glass design)
private const val HOME_SCALE = 0.88f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(go: (Dest) -> Unit, settings: Settings) {
    val ctx = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var site by remember { mutableStateOf<SiteInfo?>(Api.cachedSite(ctx)) }
    var latest by remember { mutableStateOf<Rom?>(null) }
    LaunchedEffect(Unit) {
        latest = newestFor(Api.cachedRoms(ctx), settings.device)
        // both requests at the same time (they used to run one after the other)
        coroutineScope {
            val s = async { Api.site(ctx) }
            val r = async { Api.roms(ctx) }
            val sr = s.await()
            if (sr is Res.Ok) site = sr.value
            val rr = r.await()
            if (rr is Res.Ok) latest = newestFor(rr.value, settings.device)
        }
    }
    // Home is drawn a bit smaller (about 10% lower dpi); change HOME_SCALE to taste
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * HOME_SCALE, d.fontScale)) {
        Page {
            site?.let { s ->
                if (s.maint) ZCard { Text(stringResource(R.string.maint_title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) }
                if (s.banner.isNotBlank()) ZCard { Text(s.banner) }
            }

            // Hero (glass)
            Surface(shape = RoundedCornerShape(28.dp), color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Pill(stringResource(R.string.home_badge))
                    Column {
                        Text(stringResource(R.string.home_h1a), fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                        Text(stringResource(R.string.home_h1b), fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, color = primary)
                    }
                    Text(stringResource(R.string.home_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { go(Dest.Download) }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp),
                        ) { Text(stringResource(R.string.home_explore), fontWeight = FontWeight.Bold, maxLines = 1) }
                        OutlinedButton(
                            onClick = { ctx.openUrl(Cfg.TG_GROUP) }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp),
                            border = glassBorder(),
                        ) { Text(stringResource(R.string.home_join_tg), fontWeight = FontWeight.Bold, maxLines = 1) }
                    }
                }
            }

            MockPhone()
            HomeStats()

            // Latest build
            latest?.let { r ->
                Surface(
                    onClick = { go(Dest.Download) }, shape = RoundedCornerShape(22.dp), color = primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Download, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.home_new_version), color = primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(r.name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                            if (r.info.isNotBlank()) Muted(r.info)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = primary)
                    }
                }
            }

            // Explore grid 2 x 3
            Column {
                Kicker(stringResource(R.string.home_explore_kicker))
                Text(stringResource(R.string.home_explore_title), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            val tiles = listOf(
                Dest.About to R.string.home_card_about, Dest.Features to R.string.home_card_features,
                Dest.RomSettings to R.string.home_card_settings, Dest.Shots to R.string.home_card_shots,
                Dest.Supported to R.string.home_card_supported, Dest.Download to R.string.home_card_download,
            )
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (d, desc) -> HomeTile(d, desc, go, Modifier.weight(1f).fillMaxHeight()) }
                }
            }

            // CTA
            Surface(shape = RoundedCornerShape(26.dp), color = Color.Transparent) {
                Column(
                    Modifier.background(Brush.linearGradient(listOf(Color(0xFF3B62D9), Color(0xFF6D45E0)))).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.home_cta_kicker), color = Color(0xFFDCE4FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(stringResource(R.string.home_cta_title), color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.home_cta_desc), color = Color(0xFFE3E9FF), fontSize = 13.5.sp, lineHeight = 20.sp)
                    Button(
                        onClick = { ctx.openUrl(Cfg.TG_MAIN) }, modifier = Modifier.height(46.dp), shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B2A66)),
                    ) { Text(stringResource(R.string.home_cta_tg), fontWeight = FontWeight.ExtraBold) }
                }
            }
            Footer()
        }
    }
}

fun newestFor(list: List<Rom>, dev: String): Rom? = list.filter { it.fits(dev) }.maxByOrNull { it.date }

@Composable
private fun HomeTile(d: Dest, descRes: Int, go: (Dest) -> Unit, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(onClick = { go(d) }, modifier = modifier, shape = RoundedCornerShape(22.dp), color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(primary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(d.icon, null, tint = primary, modifier = Modifier.size(20.dp))
            }
            Text(stringResource(d.titleRes), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
            Text(stringResource(descRes), fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Footer() {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.made_by) + " Zest", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.copyright), fontSize = 11.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.not_affiliated), fontSize = 11.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ Features
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeaturesScreen() {
    val flagship = stringArrayResource(R.array.feat_flagship_items)
    val exclusive = stringArrayResource(R.array.feat_exclusive_items)
    var tab by remember { mutableIntStateOf(0) } // 0 all, 1 flagship, 2 exclusive
    val rows = buildList {
        if (tab != 2) flagship.forEachIndexed { i, t -> add(Triple(FEATURE_EMOJI_FLAGSHIP.getOrElse(i) { "•" }, t, false)) }
        if (tab != 1) exclusive.forEachIndexed { i, t -> add(Triple(FEATURE_EMOJI_EXCLUSIVE.getOrElse(i) { "•" }, t, true)) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Kicker(stringResource(R.string.feat_kicker))
            Title(stringResource(R.string.feat_title))
            Muted(stringResource(R.string.feat_desc))
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ZChip(tab == 0, { tab = 0 }, label = { Text(stringResource(R.string.feat_all)) })
                ZChip(tab == 1, { tab = 1 }, label = { Text(stringResource(R.string.feat_flagship)) })
                ZChip(tab == 2, { tab = 2 }, label = { Text(stringResource(R.string.feat_exclusive)) })
            }
        }
        // stable keys: switching the All / Flagship / Exclusive tab moves the rows instead of redrawing all of them
        items(rows, key = { (_, text, excl) -> (if (excl) "x|" else "f|") + text }) { (emoji, text, excl) ->
            ZCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(emoji, fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (excl) R.string.feat_tag_exclusive else R.string.feat_tag_flagship), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
                        Text(text, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item { Footer() }
    }
}

// ------------------------------------------------------------------ Screenshots
private val SHOTS = listOf(
    R.drawable.shot_home to R.string.shot_home, R.drawable.shot_lock to R.string.shot_lock, R.drawable.shot_apps to R.string.shot_apps,
    R.drawable.shot_settings to R.string.shot_settings, R.drawable.shot_intel to R.string.shot_intel,
    R.drawable.shot_about to R.string.shot_about, R.drawable.shot_software to R.string.shot_software,
)

@Composable
fun ShotsScreen() {
    var open by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    Page {
        Kicker(stringResource(R.string.shots_kicker))
        Title(stringResource(R.string.shots_title))
        Muted(stringResource(R.string.shots_sub))
        SHOTS.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { s ->
                    Column(Modifier.weight(1f).clickable { open = s }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Image(painterResource(s.first), stringResource(s.second), Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(glassBorder(), RoundedCornerShape(20.dp)), contentScale = ContentScale.FillWidth)
                        Text(stringResource(s.second), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    open?.let { s ->
        Dialog(onDismissRequest = { open = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable { open = null }, contentAlignment = Alignment.Center) {
                Image(painterResource(s.first), stringResource(s.second), Modifier.fillMaxWidth().padding(12.dp), contentScale = ContentScale.FillWidth)
            }
        }
    }
}

// ------------------------------------------------------------------ Supported phones
@Composable
fun SupportedScreen(go: (Dest) -> Unit) {
    Page {
        Kicker(stringResource(R.string.sup_kicker))
        Title(stringResource(R.string.sup_title))
        ZCard(onClick = { go(Dest.Download) }) {
            Image(painterResource(R.drawable.device_a23), stringResource(R.string.sup_name), Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit)
            Text(stringResource(R.string.sup_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Muted(stringResource(R.string.sup_model))
            Pill("👆 " + stringResource(R.string.dl_tap))
        }
        OutlinedButton(border = glassBorder(), shape = RoundedCornerShape(16.dp), onClick = { go(Dest.Install) }) { Text(stringResource(R.string.dl_how)) }
    }
}

// ------------------------------------------------------------------ Install & FAQ
@Composable
fun InstallScreen(go: (Dest) -> Unit) {
    val ctx = LocalContext.current
    Page {
        Kicker(stringResource(R.string.inst_kicker))
        Title(stringResource(R.string.inst_title))
        ZCard {
            Text(stringResource(R.string.inst_before), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.inst_warn1))
            Muted(stringResource(R.string.inst_warn2))
        }
        Step(1, stringResource(R.string.inst_s1), intro = stringResource(R.string.inst_s1p), items = stringArrayResource(R.array.inst_req_items).toList(), numbered = false)
        Step(2, stringResource(R.string.inst_s2), intro = stringResource(R.string.inst_s2p))
        Step(3, stringResource(R.string.inst_s3), items = stringArrayResource(R.array.inst_unlock_items).toList())
        Step(4, stringResource(R.string.inst_s4), items = stringArrayResource(R.array.inst_recovery_items).toList())
        Step(5, stringResource(R.string.inst_s5), items = stringArrayResource(R.array.inst_wipe_items).toList())
        Step(6, stringResource(R.string.inst_s6), items = stringArrayResource(R.array.inst_flash_items).toList())
        Step(7, stringResource(R.string.inst_s7), items = stringArrayResource(R.array.inst_after_items).toList())
        Step(8, stringResource(R.string.inst_s8), items = stringArrayResource(R.array.inst_trouble_items).toList(), numbered = false)
        Kicker(stringResource(R.string.faq_kicker))
        Text(stringResource(R.string.faq_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        val qs = stringArrayResource(R.array.faq_questions)
        val ans = stringArrayResource(R.array.faq_answers)
        qs.forEachIndexed { i, q ->
            var open by remember { mutableStateOf(false) }
            ZCard(onClick = { open = !open }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(q, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, stringResource(if (open) R.string.collapse else R.string.expand))
                }
                if (open) {
                    Text(ans.getOrElse(i) { "" })
                    if (i == 0) TextButton(onClick = { go(Dest.Supported) }) { Text(stringResource(R.string.nav_supported)) }
                    if (i == ans.size - 1 || i == 7) TextButton(onClick = { ctx.openUrl(Cfg.TG_MAIN) }) { Text(stringResource(R.string.telegram)) }
                }
            }
        }
        Footer()
    }
}

@Composable
private fun Step(n: Int, title: String, intro: String? = null, items: List<String> = emptyList(), numbered: Boolean = true) {
    ZCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text("$n", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (intro != null) Text(intro)
        items.forEachIndexed { i, t ->
            Row {
                Text(if (numbered) "${i + 1}." else "•", Modifier.width(24.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(t, Modifier.weight(1f))
            }
        }
    }
}

// ------------------------------------------------------------------ About
@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    Page {
        Kicker(stringResource(R.string.about_kicker))
        Title(stringResource(R.string.about_title))
        Person(R.drawable.av_zest, "Zest", R.string.role_dev, listOf(R.string.github to "https://github.com/blxyzY", R.string.telegram to "https://t.me/velytz"))
        Person(R.drawable.av_boda, "BODA", R.string.role_owner, listOf(R.string.telegram to "https://t.me/A_BODA_0"))
        Person(R.drawable.av_reepcx, "reepcx", R.string.role_core, listOf(R.string.telegram to "https://t.me/officalreepcx"))
        ZCard {
            Kicker(stringResource(R.string.about_rom_kicker))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.tag_oneui)); Pill(stringResource(R.string.tag_unica)); Pill(stringResource(R.string.tag_snap))
            }
            Text(stringResource(R.string.about_p1))
            Text(stringResource(R.string.about_p2))
        }
        Button(onClick = { ctx.openUrl(Cfg.TG_MAIN) }, shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.home_cta_tg)) }
        Footer()
    }
}

@Composable
private fun Person(img: Int, name: String, roleRes: Int, links: List<Pair<Int, String>>) {
    val ctx = LocalContext.current
    ZCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(img), name, Modifier.size(72.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Muted(stringResource(roleRes))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            links.forEach { (label, url) -> OutlinedButton(border = glassBorder(), shape = RoundedCornerShape(16.dp), onClick = { ctx.openUrl(url) }) { Text(stringResource(label)) } }
        }
    }
}

// ------------------------------------------------------------------ Credits
@Composable
fun CreditsScreen() {
    val ctx = LocalContext.current
    Page {
        Kicker(stringResource(R.string.credits_kicker))
        Title(stringResource(R.string.nav_credits))
        // Tapping the BODA card opens his Telegram profile.
        ZCard(onClick = { ctx.openUrl("https://t.me/A_BODA_0") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.av_boda), "BODA", Modifier.size(72.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("BODA", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Muted(stringResource(R.string.role_owner))
                    Text("@A_BODA_0", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.Filled.Send, stringResource(R.string.telegram), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Footer()
    }
}

// ------------------------------------------------------------------ Add-ons / Privacy
@Composable
fun AddonsScreen() {
    val ctx = LocalContext.current
    Page {
        Title(stringResource(R.string.addons_title))
        Muted(stringResource(R.string.addons_warn))
        listOf(
            Triple("Magisk", R.string.addon_magisk_d, "https://github.com/topjohnwu/Magisk/releases"),
            Triple("KernelSU", R.string.addon_ksu_d, "https://github.com/tiann/KernelSU/releases"),
            Triple("TWRP", R.string.addon_twrp_d, "https://twrp.me"),
        ).forEach { (name, d, url) ->
            ZCard {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Muted(stringResource(d))
                OutlinedButton(border = glassBorder(), shape = RoundedCornerShape(16.dp), onClick = { ctx.openUrl(url) }) { Text(stringResource(R.string.addons_source)) }
            }
        }
    }
}

@Composable
fun PrivacyScreen() {
    val items = listOf(R.array.priv_items0, R.array.priv_items1, R.array.priv_items2, R.array.priv_items3)
    val heads = listOf(R.string.priv_h0, R.string.priv_h1, R.string.priv_h2, R.string.priv_h3)
    Page {
        Title(stringResource(R.string.nav_privacy))
        heads.forEachIndexed { i, h ->
            ZCard {
                Text(stringResource(h), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                stringArrayResource(items[i]).forEach { Row { Text("•", Modifier.width(20.dp)); Text(it, Modifier.weight(1f)) } }
            }
        }
    }
}

// ------------------------------------------------------------------ ROM settings gallery (read only)
@Composable
fun RomSettingsScreen() {
    Page {
        Title(stringResource(R.string.romset_title))
        Muted(stringResource(R.string.romset_sub))
        HUB_PANELS.forEach { p ->
            var open by remember { mutableStateOf(false) }
            ZCard(onClick = { open = !open }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, stringResource(if (open) R.string.collapse else R.string.expand))
                }
                if (open) p.groups.forEach { g ->
                    if (g.header.isNotEmpty()) Text(g.header.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    g.rows.forEach { r ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(r.title, fontWeight = FontWeight.SemiBold)
                            if (r.desc.isNotEmpty()) Muted(r.desc)
                            if (r.value.isNotEmpty()) Text(r.value, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        Muted(stringResource(R.string.romset_note))
    }
}

// ------------------------------------------------------------------ Suggestions
@Composable
fun SuggestScreen() {
    var name by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    Page {
        Title(stringResource(R.string.sug_title))
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.sug_name)) }, singleLine = true)
        OutlinedTextField(text, { text = it.take(1000) }, Modifier.fillMaxWidth().heightIn(min = 140.dp), label = { Text(stringResource(R.string.sug_text)) })
        Button(
            shape = RoundedCornerShape(16.dp),
            enabled = !busy && text.trim().length >= 3,
            onClick = {
                busy = true; msg = null
                scope.launch {
                    val r = Api.suggest(name.trim(), text.trim())
                    busy = false
                    msg = when {
                        r is Res.Ok -> { text = ""; R.string.sug_sent }
                        r is Res.Err && r.code == 429 -> R.string.sug_many
                        else -> R.string.sug_fail
                    }
                }
            },
        ) { Text(stringResource(R.string.send)) }
        msg?.let { Text(stringResource(it), color = if (it == R.string.sug_sent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
    }
}

// ------------------------------------------------------------------ Settings
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: Settings) {
    val ctx = LocalContext.current
    var deviceText by remember { mutableStateOf(settings.device) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        settings.updateAlerts(granted)
        UpdateScheduler.sync(ctx, granted)
    }
    fun setAlerts(on: Boolean) {
        if (!on) { settings.updateAlerts(false); UpdateScheduler.sync(ctx, false); return }
        ensureChannels(ctx)
        if (Build.VERSION.SDK_INT >= 33 && !canNotify(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { settings.updateAlerts(true); UpdateScheduler.sync(ctx, true) }
    }
    Page {
        Text(stringResource(R.string.set_appearance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ZCard {
            Text(stringResource(R.string.set_theme), fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to R.string.set_auto, "dark" to R.string.set_dark, "light" to R.string.set_light, "amoled" to R.string.set_amoled).forEach { (k, l) ->
                    ZChip(settings.theme == k, { settings.updateTheme(k) }, label = { Text(stringResource(l)) })
                }
            }
            Text(stringResource(R.string.set_color), fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth()) {
                ACCENTS.forEach { (k, c) ->
                    Box(
                        Modifier.weight(1f).height(ZDim.Touch).clip(CircleShape).clickable { settings.updateAccent(k) }.semantics { contentDescription = k },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                            if (settings.accent == k) Icon(Icons.Filled.Check, null, tint = Color.White)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.set_fullscreen), fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.set_fullscreen_sub))
                }
                Switch(settings.fullscreen, { settings.updateFullscreen(it) })
            }
            if (Build.VERSION.SDK_INT >= 31) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_dynamic), fontWeight = FontWeight.SemiBold)
                        Muted(stringResource(R.string.set_dynamic_sub))
                    }
                    Switch(settings.dynamic, { settings.updateDynamic(it) })
                }
            }
            Text(stringResource(R.string.set_language), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to stringResource(R.string.set_lang_system), "ar" to "العربية", "en" to "English").forEach { (k, l) ->
                    ZChip(settings.lang == k, { settings.updateLang(k) }, label = { Text(l) })
                }
            }
        }
        ZCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.set_alerts), fontWeight = FontWeight.SemiBold)
                    Muted(stringResource(R.string.set_alerts_sub))
                }
                Switch(settings.alerts, { setAlerts(it) })
            }
            if (Build.VERSION.SDK_INT >= 33 && settings.alerts && !canNotify(ctx)) Text(stringResource(R.string.set_notif_denied), color = MaterialTheme.colorScheme.error)
            HorizontalDivider()
            Text(stringResource(R.string.set_device), fontWeight = FontWeight.SemiBold)
            Muted(stringResource(R.string.set_device_sub))
            OutlinedTextField(
                deviceText, { deviceText = it.uppercase().take(10); settings.updateDevice(deviceText) }, Modifier.fillMaxWidth(),
                singleLine = true, prefix = { Text("SM-") },
            )
        }
        ZCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.chat_sound), fontWeight = FontWeight.SemiBold) }
                Switch(settings.chatSound, { settings.updateChatSound(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.chat_alert_mentions), fontWeight = FontWeight.SemiBold) }
                Switch(settings.chatMentions, { settings.updateChatMentions(it) })
            }
        }
        OutlinedButton(border = glassBorder(), shape = RoundedCornerShape(16.dp), onClick = {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Project Zest — ${Cfg.SITE}")
            ctx.startActivity(Intent.createChooser(i, ctx.getString(R.string.share_app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.share_app)) }
        var crash by remember { mutableStateOf(CrashLog.last(ctx)) }
        if (crash != null) {
            ZCard {
                Muted(stringResource(R.string.crash_note))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { ctx.shareText(crash.orEmpty()) }, shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.crash_send)) }
                    TextButton(onClick = { CrashLog.clear(ctx); crash = null }) { Text(stringResource(R.string.crash_clear)) }
                }
            }
        }
        Muted(stringResource(R.string.set_version) + ": " + BuildConfig.VERSION_NAME)
    }
}


// ------------------------------------------------------------------ Home: website-style phone preview + stats
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockPhone() {
    val primary = MaterialTheme.colorScheme.primary
    Surface(shape = RoundedCornerShape(36.dp), color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
        Column(Modifier.padding(14.dp)) {
            Surface(shape = RoundedCornerShape(28.dp), color = primary.copy(alpha = 0.12f), contentColor = MaterialTheme.colorScheme.onSurface, border = BorderStroke(1.dp, primary.copy(alpha = 0.35f))) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.mock_live))
                    Text(stringResource(R.string.mock_title), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Muted(stringResource(R.string.mock_sub))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(R.string.mock_chip1, R.string.mock_chip2, R.string.mock_chip3).forEach {
                            Surface(shape = RoundedCornerShape(50), color = glassColor(), contentColor = MaterialTheme.colorScheme.onSurface, border = glassBorder()) {
                                Text(stringResource(it), Modifier.padding(horizontal = 12.dp, vertical = 7.dp), fontSize = 13.sp)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.mock_smooth), Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("100%", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                    listOf(R.string.mock_ok1, R.string.mock_ok2, R.string.mock_ok3).forEach {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✓", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(it), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStats() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("90Hz" to R.string.home_chip1, "50+" to R.string.home_chip2, "100%" to R.string.home_chip3).forEach { (n, l) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(n, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(l), fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
