package com.projectzest.files

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

/** One storage volume shown as a tile: the internal storage, an SD card or a USB OTG drive. */
data class PanelVol(val label: String, val root: String, val statPath: String, val primary: Boolean, val total: Long, val used: Long)

object PanelVolumes {
    /** Internal storage first, then every mounted removable volume. Needs no root. */
    fun list(ctx: Context, base: String): List<PanelVol> {
        val found = ArrayList<Triple<String, String, String>>() // label, root, statPath
        val seen = HashSet<String>().apply { add(base) }
        val sm = ctx.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        if (Build.VERSION.SDK_INT >= 30 && sm != null) runCatching {
            sm.storageVolumes.filter { !it.isPrimary && it.state == Environment.MEDIA_MOUNTED }.forEach { v ->
                val p = v.directory?.absolutePath ?: return@forEach
                if (seen.add(p)) found.add(Triple(v.getDescription(ctx) ?: "SD", p, p))
            }
        }
        // older Android, and drives the call above did not report
        runCatching {
            ctx.getExternalFilesDirs(null).filterNotNull().forEach { d ->
                val root = d.absolutePath.substringBefore("/Android/")
                if (root.isNotEmpty() && seen.add(root)) {
                    val label = if (Build.VERSION.SDK_INT >= 24) sm?.getStorageVolume(d)?.getDescription(ctx) else null
                    found.add(Triple(label ?: tr("SD card / USB", "كارت SD / USB"), root, d.absolutePath))
                }
            }
        }
        val out = ArrayList<PanelVol>()
        stat(base)?.let { out.add(PanelVol(tr("Internal storage", "التخزين الداخلي"), base, base, true, it.first, it.second)) }
        found.forEach { (label, root, sp) -> stat(sp)?.let { out.add(PanelVol(label, root, sp, false, it.first, it.second)) } }
        return out
    }

    private fun stat(p: String): Pair<Long, Long>? = runCatching {
        val s = StatFs(p)
        s.totalBytes to (s.totalBytes - s.availableBytes)
    }.getOrNull()?.takeIf { it.first > 0 }

    /** Index of the volume the current folder lives in (0 = internal when it is not inside a removable one). */
    fun activeIndex(vols: List<PanelVol>, path: String): Int =
        vols.indexOfFirst { !it.primary && (path == it.root || path.startsWith(it.root + "/")) }.let { if (it < 0) vols.indexOfFirst { v -> v.primary } else it }
}

internal fun fmtVol(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 10) String.format(Locale.US, "%.0f GB", gb) else String.format(Locale.US, "%.1f GB", gb)
}

/**
 * Storage panel above the list. With only the internal storage it is the single card the app always had;
 * when an SD card or USB OTG drive is mounted the card splits into one tile per volume. The tile of the volume
 * you are browsing is highlighted (and wider), so the space shown is the space of the drive you are in.
 */
@Composable
fun StoragePanel(vm: FilesViewModel, bento: Boolean, modifier: Modifier = Modifier, custom: Int = 0) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(ctx) {
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { tick++ } }
        val f = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL).forEach { addAction(it) }
            addDataScheme("file")
        }
        runCatching { ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_EXPORTED) }
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    val vols = remember(tick, vm.path, vm.unpinStorage) { PanelVolumes.list(ctx, vm.base).filter { !(vm.unpinStorage && it.primary) } }
    if (vols.isEmpty()) return
    val active = PanelVolumes.activeIndex(vols, vm.path)

    fun open(i: Int) {
        // a tile just opens that drive's root folder (it no longer opens the storage analysis screen)
        vm.sub = null
        vm.navigate(vols[i].root)
    }

    if (vols.size == 1) {
        StorageTile(vols[0], active == 0, bento, custom, multi = false, modifier = modifier.fillMaxWidth(), style = StorageStyle.of(vm.storageStyle), onClick = { open(0) })
        return
    }
    val scroll = vols.size > 3
    Row(
        (if (scroll) modifier.horizontalScroll(rememberScrollState()) else modifier.fillMaxWidth()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        vols.forEachIndexed { i, v ->
            val isActive = i == active
            val m = if (scroll) Modifier.width(if (isActive) 190.dp else 150.dp) else Modifier.weight(if (isActive) 1.35f else 1f)
            StorageTile(v, isActive, bento, custom, multi = true, modifier = m, style = StorageStyle.of(vm.storageStyle), onClick = { open(i) })
        }
    }
}

@Composable
internal fun StorageTile(v: PanelVol, active: Boolean, bento: Boolean, custom: Int, multi: Boolean, modifier: Modifier, style: StorageStyle = StorageStyle.CLASSIC, onClick: () -> Unit) {
    if (style != StorageStyle.CLASSIC) { StyledStorageTile(style, v, active, custom, multi, modifier, onClick); return }
    val cs = MaterialTheme.colorScheme
    val frac = (v.used.toFloat() / v.total.toFloat()).coerceIn(0f, 1f)
    val accent = if (custom != 0) Color(custom) else cs.primary
    val bg: Color
    val fg: Color
    val bar: Color
    val border: BorderStroke?
    if (bento && active) { bg = accent; fg = if (custom != 0) onBarColor(accent) else cs.onPrimary; bar = fg; border = null }
    else if (bento) { bg = cs.surfaceContainerHighest; fg = cs.onSurface; bar = cs.primary; border = null }
    else if (active) { bg = if (custom != 0) accent else cs.surfaceContainerLowest; fg = if (custom != 0) onBarColor(accent) else cs.onSurface; bar = if (custom != 0) fg else cs.primary; border = BorderStroke(2.dp, if (custom != 0) accent else cs.primary) }
    else { bg = cs.surfaceContainerLowest; fg = cs.onSurface; bar = cs.primary; border = BorderStroke(1.dp, cs.outlineVariant) }
    val track = if (bento && active || (!bento && active && custom != 0)) fg.copy(alpha = 0.25f) else cs.surfaceContainerHighest.takeIf { !bento } ?: cs.outlineVariant.copy(alpha = 0.5f)
    Surface(
        modifier = modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp), color = bg, contentColor = fg, border = border,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (multi) 12.dp else 16.dp)) {
            Text(v.label, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (multi) {
                // "56 GB of 109 GB" on one line, so the tile is shorter
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, color = fg)) { append(fmtVol(v.used)) }
                        withStyle(SpanStyle(fontSize = 12.sp, color = fg.copy(alpha = 0.8f))) { append(" " + tr("of ", "من ") + fmtVol(v.total)) }
                    },
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(fmtVol(v.used), fontSize = 24.sp, fontWeight = FontWeight.Medium, color = fg)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("of ", "من ") + fmtVol(v.total), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(if (multi) 6.dp else 8.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)) {
                Box(Modifier.fillMaxWidth(frac).height(6.dp).background(bar))
            }
        }
    }
}
