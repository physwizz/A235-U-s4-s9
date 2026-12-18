package com.projectzest.site

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

/** All builds with their changes, newest first. Search covers name, info and the change text. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChangelogScreen(settings: Settings) {
    val ctx = LocalContext.current
    var roms by remember { mutableStateOf(Api.cachedRoms(ctx)) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var mine by rememberSaveable { mutableStateOf(true) }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var favs by remember { mutableStateOf(Favs.all(ctx)) }
    LaunchedEffect(attempt) {
        loading = true
        val r = Api.roms(ctx)
        if (r is Res.Ok) { roms = r.value; failed = false } else failed = true
        loading = false
        refreshing = false
    }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val q = query.trim()
    val shown = roms
        .filter { (!mine || it.fits(settings.device)) && (!favOnly || it.id in favs) }
        .filter { q.isEmpty() || "${it.name} ${it.info} ${it.changelog}".contains(q, ignoreCase = true) }
        .sortedByDescending { romMillis(it) }
    var limit by remember(query, mine, favOnly) { mutableIntStateOf(10) }

    Page(refreshing = refreshing, onRefresh = { refreshing = true; attempt++ }) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(stringResource(R.string.cl_search)) },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZChip(mine, { mine = !mine }, label = { Text(stringResource(R.string.cl_my_device)) })
            ZChip(favOnly, { favOnly = !favOnly }, label = { Text(stringResource(R.string.cl_favs)) })
        }
        if (loading && roms.isEmpty()) SkeletonCards()
        else if (shown.isEmpty()) {
            if (failed && roms.isEmpty()) ZErrorRetry(stringResource(R.string.cl_error), stringResource(R.string.community_retry)) { attempt++ }
            else ZEmpty(stringResource(R.string.cl_empty))
        } else if (failed) Muted(stringResource(R.string.community_offline))
        shown.take(limit).forEach { rom ->
            val lines = parseChangelog(rom.changelog)
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isNew(rom)) Pill(stringResource(R.string.dl_new))
                            if (rom.isBeta) Pill("Beta")
                        }
                        Text(rom.name, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold)
                        if (romMillis(rom) > 0) Muted(dateFmt.format(Date(romMillis(rom))))
                    }
                    val isFav = rom.id in favs
                    IconButton(onClick = { Favs.toggle(ctx, rom.id); favs = Favs.all(ctx) }) {
                        Icon(
                            if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            stringResource(if (isFav) R.string.fav_remove else R.string.fav_add),
                            tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (rom.info.isNotBlank()) Muted(rom.info)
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
        LoadMore(minOf(limit, shown.size), shown.size, stringResource(R.string.load_more)) { limit += 10 }
    }
}
