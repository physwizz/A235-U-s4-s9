package com.projectzest.downloader

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun fmt(bytes: Long): String = FormatLogic.formatSize(bytes).ifEmpty { "0 B" }

@Composable
private fun UsageBar(fraction: Float) {
    val shape = RoundedCornerShape(4.dp)
    Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, shape)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).background(MaterialTheme.colorScheme.primary, shape))
    }
}

@Composable
private fun WeekChart(counts: List<Int>) {
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        counts.forEach { n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(if (n > 0) n.toString() else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height((40f * n / max).coerceAtLeast(2f).dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)))
            }
        }
    }
}

/** صفحة "المساحة" في الإعدادات: استهلاك التحميلات حسب النوع والقناة + تنضيف الملفات القديمة. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun StoragePage(vm: MainViewModel) {
    val items by Downloads.items.collectAsState()
    val s = remember(items) { StorageLogic.summarize(items) }
    val stat = remember { runCatching { StatFs(Environment.getExternalStorageDirectory().path) }.getOrNull() }
    val total = stat?.totalBytes ?: 0L
    val free = stat?.availableBytes ?: 0L
    GroupTitle(R.string.g_device)
    if (total > 0L) {
        Text(stringResource(R.string.storage_device, fmt(free), fmt(total)), style = MaterialTheme.typography.bodyMedium)
        UsageBar(StorageLogic.fraction(total - free, total))
    }
    GroupTitle(R.string.g_downloads_use)
    Text(stringResource(R.string.storage_summary, s.files, fmt(s.audioBytes), fmt(s.videoBytes)), style = MaterialTheme.typography.bodyMedium)
    if (s.channels.isNotEmpty()) {
        Text(stringResource(R.string.storage_top), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        val top = s.channels.first().second
        s.channels.forEach { (name, bytes) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(fmt(bytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                UsageBar(StorageLogic.fraction(bytes, top))
            }
        }
    }
    val biggest = remember(items) { StorageLogic.biggest(items) }
    var toDelete by remember { mutableStateOf<DownloadItem?>(null) }
    if (biggest.isNotEmpty()) {
        Text(stringResource(R.string.biggest_title), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        biggest.forEach { it ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(it.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text(fmt(it.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = { toDelete = it }) { Icon(Icons.Rounded.Delete, stringResource(R.string.file_clean_confirm)) }
            }
        }
    }
    val ctx = LocalContext.current
    toDelete?.let { victim ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.file_clean_title)) },
            text = { Text(stringResource(R.string.biggest_confirm, victim.title, fmt(victim.sizeBytes))) },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    Downloads.removeWithFile(victim.id) { ok -> if (!ok) vm.subMsg = ctx.getString(R.string.save_failed) }
                }) { Text(stringResource(R.string.file_clean_confirm)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.file_clean_cancel)) } },
        )
    }
    val prefs = remember { ctx.getSharedPreferences("app", 0) }
    var usageTick by remember { mutableStateOf(0) }
    val usage = remember(items, usageTick) { prefs.getLong("usageWifi", 0L) to prefs.getLong("usageMobile", 0L) }
    GroupTitle(R.string.g_usage)
    Text(stringResource(R.string.usage_line, fmt(usage.first), fmt(usage.second)), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.week_title), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    val week = remember(items) {
        val now = System.currentTimeMillis()
        WeeklyLogic.lastSevenDays(items, now, java.util.TimeZone.getDefault().getOffset(now).toLong())
    }
    WeekChart(week)
    GroupTitle(R.string.g_storage_cleanup)
    Text(stringResource(R.string.storage_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZestChip(false, { vm.checkFileClean(manual = true) }, { Text(stringResource(R.string.storage_clean_now)) })
        ZestChip(false, { vm.checkDuplicates() }, { Text(stringResource(R.string.dup_clean_now)) })
        ZestChip(false, { prefs.edit().remove("usageWifi").remove("usageMobile").apply(); usageTick++ }, { Text(stringResource(R.string.usage_reset)) })
        ZestChip(vm.fileCleanDays != 0, { vm.nextFileClean() }, {
            Text(if (vm.fileCleanDays == 0) stringResource(R.string.file_clean_off) else stringResource(R.string.file_clean_days, vm.fileCleanDays))
        })
    }
}

/** تأكيد حذف الملفات القديمة. مبنحذفش حاجة من غير ما المستخدم يضغط "احذف". */
@Composable
internal fun FileCleanDialog(vm: MainViewModel) {
    val list = vm.cleanCandidates
    AlertDialog(
        onDismissRequest = { vm.dismissFileClean() },
        title = { Text(stringResource(if (vm.cleanDaysShown == 0) R.string.dup_clean_title else R.string.file_clean_title)) },
        text = {
            Text(
                if (vm.cleanDaysShown == 0) stringResource(R.string.dup_clean_msg, list.size, fmt(FileCleanLogic.totalBytes(list)))
                else stringResource(R.string.file_clean_msg, list.size, fmt(FileCleanLogic.totalBytes(list)), vm.cleanDaysShown)
            )
        },
        confirmButton = { TextButton(onClick = { vm.confirmFileClean() }) { Text(stringResource(R.string.file_clean_confirm)) } },
        dismissButton = { TextButton(onClick = { vm.dismissFileClean() }) { Text(stringResource(R.string.file_clean_cancel)) } },
    )
}

/** اختيار صيغة تحويل ملف من الموبايل: MP3 أو M4A. */
@Composable
internal fun ConvertTargetDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.convert_pick_title)) },
        text = {
            Column {
                TextButton(onClick = { onPick("mp3") }) { Text(stringResource(R.string.convert_mp3)) }
                TextButton(onClick = { onPick("m4a") }) { Text(stringResource(R.string.convert_m4a)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.file_clean_cancel)) } },
    )
}
