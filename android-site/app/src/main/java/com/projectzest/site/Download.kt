package com.projectzest.site

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

private const val NEW_DAYS = 14L

internal fun romMillis(r: Rom): Long = if (r.date in 1..99_999_999_999L) r.date * 1000 else r.date

internal fun isNew(r: Rom): Boolean {
    val t = romMillis(r)
    return t > 0 && System.currentTimeMillis() - t < NEW_DAYS * 24 * 3600 * 1000
}

internal sealed class CLine {
    data class Head(val text: String) : CLine()
    data class Bullet(val text: String) : CLine()
    data class Plain(val text: String) : CLine()
}

/** "- x" is a bullet, a short line that ends with ":" is a heading, anything else is plain text. */
internal fun parseChangelog(text: String): List<CLine> =
    text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { l ->
        when {
            l.startsWith("- ") -> CLine.Bullet(l.removePrefix("- ").trim())
            l.startsWith("-") && l.length > 1 -> CLine.Bullet(l.removePrefix("-").trim())
            l.endsWith(":") && l.length <= 60 -> CLine.Head(l.removeSuffix(":").trim())
            else -> CLine.Plain(l)
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadScreen(settings: Settings) {
    val ctx = LocalContext.current
    var roms by remember { mutableStateOf(Api.cachedRoms(ctx)) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var offline by remember { mutableStateOf(false) }
    var dev by rememberSaveable { mutableStateOf(settings.device) }

    LaunchedEffect(reload) {
        loading = true
        when (val r = Api.roms(ctx)) {
            is Res.Ok -> { roms = r.value; failed = false; offline = false }
            is Res.Err -> { failed = roms.isEmpty(); offline = roms.isNotEmpty() }
        }
        loading = false
    }

    val models = remember(roms) { roms.flatMap { it.models }.distinct().sorted() }
    val shown = remember(roms, dev) { roms.filter { it.fits(dev) }.sortedByDescending { it.date } }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val timeFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(stringResource(R.string.nav_download))
                Text(stringResource(R.string.dl_title), fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                Muted(stringResource(R.string.dl_changelog_sub))
                if (models.isNotEmpty()) {
                    GlassCard {
                        Text(stringResource(R.string.dl_device), fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ZChip(selected = dev.isEmpty(), onClick = { dev = "" }, shape = RoundedCornerShape(50), label = { Text(stringResource(R.string.dl_all_devices)) })
                            models.forEach { m ->
                                ZChip(selected = dev == m, onClick = { dev = m }, shape = RoundedCornerShape(50), label = { Text("SM-$m") })
                            }
                        }
                    }
                }
                // the phone's model is not in any build's list: say so, and let the person see every build
                if (dev.isNotEmpty() && models.isNotEmpty() && dev !in models) {
                    GlassCard {
                        Text(stringResource(R.string.dl_unsupported, dev))
                        OutlinedButton(onClick = { dev = "" }, border = glassBorder(), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.dl_all_devices)) }
                    }
                }
                if (offline && !loading && Api.romsTime(ctx) > 0L) {
                    Muted(stringResource(R.string.dl_offline, timeFmt.format(Date(Api.romsTime(ctx)))))
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
            }
        }
        if (failed) {
            item {
                GlassCard {
                    Text(stringResource(R.string.dl_fail), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { reload++ }, border = glassBorder(), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.try_again)) }
                }
            }
        } else if (!loading && shown.isEmpty()) {
            item { Muted(stringResource(R.string.dl_none)) }
        }
        itemsIndexed(shown, key = { _, it -> it.id.ifEmpty { it.name } }) { i, rom ->
            RomCard(rom, dev, dateFmt, latest = i == 0)
        }
        item { Spacer(Modifier.height(8.dp)); Footer() }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RomCard(rom: Rom, dev: String, dateFmt: DateFormat, latest: Boolean) {
    val ctx = LocalContext.current
    var open by rememberSaveable(rom.id) { mutableStateOf(false) }
    val shaCopied = stringResource(R.string.dl_sha_copied)
    val lines = remember(rom.changelog) { parseChangelog(rom.changelog) }
    val meta = buildList {
        if (rom.sizeText.isNotEmpty()) add(rom.sizeText)
        if (romMillis(rom) > 0) add(dateFmt.format(Date(romMillis(rom))))
        if (rom.dl > 0) add("${rom.dl} ${stringResource(R.string.dl_downloads)}")
    }.joinToString("  ·  ")

    GlassCard(highlight = latest) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (isNew(rom)) Pill(stringResource(R.string.dl_new))
            if (rom.isBeta) Pill("Beta")
        }
        Text(rom.name, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
        if (rom.info.isNotBlank()) Muted(rom.info)
        if (meta.isNotEmpty()) Muted(meta)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { ctx.openUrl(rom.downloadUrl) }, // opens the download link in the browser
                modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.dl_download), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { ctx.copyText("link", rom.downloadUrl) }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(16.dp), border = glassBorder()) {
                Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.copy_link), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        var fav by remember(rom.id) { mutableStateOf(rom.id in Favs.all(ctx)) }
        var qr by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { fav = Favs.toggle(ctx, rom.id) }) {
                Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, stringResource(if (fav) R.string.fav_remove else R.string.fav_add),
                    tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { qr = true }) { Icon(Icons.Filled.QrCode, stringResource(R.string.qr_show)) }
        }
        if (qr) QrDialog(rom.name, rom.downloadUrl) { qr = false }

        if (rom.sha256.isNotBlank()) {
            Text("SHA256", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Surface(
                onClick = { ctx.copyText("SHA256", rom.sha256); android.widget.Toast.makeText(ctx, shaCopied, android.widget.Toast.LENGTH_SHORT).show() },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            ) {
                Text(rom.sha256, Modifier.padding(10.dp), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            Muted(stringResource(R.string.dl_hint_verify))
        }

        if (lines.isNotEmpty()) {
            TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.dl_whats_new), fontWeight = FontWeight.SemiBold)
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, stringResource(if (open) R.string.collapse else R.string.expand))
            }
            if (open) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEach { l ->
                        when (l) {
                            is CLine.Head -> Text(l.text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                            is CLine.Bullet -> Row {
                                Text("•  ", color = MaterialTheme.colorScheme.primary)
                                Text(l.text, style = MaterialTheme.typography.bodyMedium)
                            }
                            is CLine.Plain -> Text(l.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        val phone = if (dev.isNotEmpty()) dev else rom.models.firstOrNull().orEmpty()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            TextButton(
                onClick = {
                    val msg = buildString {
                        append(rom.name); append('\n'); append(rom.downloadUrl)
                        if (rom.sha256.isNotBlank()) { append("\nSHA256: "); append(rom.sha256) }
                    }
                    ctx.shareText(msg)
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                Icon(Icons.Filled.Share, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.dl_share))
            }
            TextButton(
                onClick = {
                    ctx.copyText("report", "Problem with ${rom.name}\nPhone model: SM-$phone\n\n")
                    ctx.openUrl(Cfg.TG_MAIN)
                },
                contentPadding = PaddingValues(0.dp),
            ) { Text(stringResource(R.string.dl_report)) }
        }
    }
}
