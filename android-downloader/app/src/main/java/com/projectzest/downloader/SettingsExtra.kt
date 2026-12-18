package com.projectzest.downloader

import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsSection(vm: MainViewModel) {
    val subs by SubscriptionStore.items.collectAsState()
    val ctxSubs = LocalContext.current
    Text(stringResource(R.string.section_subs), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    if (subs.isEmpty()) {
        Text(stringResource(R.string.subs_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    subs.forEach { s ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                val checked = if (s.lastCheck == 0L) stringResource(R.string.sub_never)
                else DateUtils.getRelativeTimeSpanString(s.lastCheck, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
                Text(
                    stringResource(R.string.sub_line, stringResource(if (s.kind == Kind.AUDIO) R.string.audio else R.string.video), checked),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = s.enabled, onCheckedChange = { vm.setSubEnabled(s.id, it) })
            IconButton({ vm.removeSub(s.id) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.sub_remove)) }
        }
        var editWord by remember(s.id) { mutableStateOf(false) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZestChip(false, {
                val (k, q) = SubFormatLogic.next(s.kind, s.quality)
                SubscriptionStore.setFormat(s.id, k, q)
            }, { Text(SubFormatLogic.label(s.kind, s.quality)) })
            ZestChip(s.keyword.isNotEmpty(), { editWord = true }, {
                Text(if (s.keyword.isEmpty()) stringResource(R.string.sub_filter_off) else stringResource(R.string.sub_filter, s.keyword))
            })
            ZestChip(s.hours != 0, {
                SubscriptionStore.setHours(s.id, SubDueLogic.next(s.hours))
                SubscriptionScheduler.schedule(ctxSubs)
            }, { Text(if (s.hours == 0) stringResource(R.string.sub_every_default) else stringResource(R.string.sub_interval, s.hours)) })
            ZestChip(s.notifyOnly, { SubscriptionStore.setNotifyOnly(s.id, !s.notifyOnly) }, { Text(stringResource(R.string.sub_notify_only)) })
            if (!s.notifyOnly) ZestChip(s.keepLast != 0, { SubscriptionStore.setKeepLast(s.id, KeepLastLogic.next(s.keepLast)) }, {
                Text(if (s.keepLast == 0) stringResource(R.string.sub_keep_all) else stringResource(R.string.sub_keep, s.keepLast))
            })
        }
        if (editWord) {
            var word by remember { mutableStateOf(s.keyword) }
            AlertDialog(
                onDismissRequest = { editWord = false },
                title = { Text(stringResource(R.string.sub_filter_off)) },
                text = {
                    OutlinedTextField(word, { word = it }, singleLine = true, placeholder = { Text(stringResource(R.string.sub_filter_hint)) })
                },
                confirmButton = { TextButton({ SubscriptionStore.setKeyword(s.id, word); editWord = false }) { Text(stringResource(R.string.proxy_save)) } },
                dismissButton = { TextButton({ editWord = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
    val subFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importSubscriptions(uri)
    }
    GroupTitle(R.string.g_subs_tools)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZestChip(false, { subFile.launch(arrayOf("text/*", "application/xml", "application/octet-stream")) }, { Text(stringResource(R.string.subs_import)) })
        ZestChip(vm.subHours != SubscriptionLogic.DEFAULT_HOURS, { vm.nextSubHours() }, { Text(stringResource(R.string.sub_interval, vm.subHours)) })
        ZestChip(false, { vm.checkSubscriptionsNow() }, {
            Text(stringResource(if (vm.subBusy) R.string.sub_checking else R.string.sub_check_now))
        }, enabled = !vm.subBusy && subs.any { it.enabled })
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PrivacySection(vm: MainViewModel) {
    val ctx = LocalContext.current
    var showSet by remember { mutableStateOf(false) }
    var showOff by remember { mutableStateOf(false) }
    val bioOk = remember { BiometricHelper.available(ctx) }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) Toast.makeText(ctx, if (vm.exportBackup(uri)) R.string.backup_saved else R.string.backup_failed, Toast.LENGTH_SHORT).show()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val n = vm.restoreBackup(uri)
            if (n < 0) Toast.makeText(ctx, R.string.backup_invalid, Toast.LENGTH_SHORT).show()
            else {
                Toast.makeText(ctx, ctx.getString(R.string.backup_restored, n), Toast.LENGTH_LONG).show()
                // الإعدادات بتتقرا وقت فتح التطبيق، فنقفله ويتفتح من جديد بالقيم المستعادة
                (ctx as? android.app.Activity)?.finishAffinity()
            }
        }
    }

    GroupTitle(R.string.g_lock)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZestChip(vm.lockEnabled, { if (vm.lockEnabled) showOff = true else showSet = true }, { Text(stringResource(R.string.app_lock)) })
        ZestChip(vm.biometricOn, { vm.toggleBiometric() }, { Text(stringResource(R.string.biometric)) }, enabled = vm.lockEnabled && bioOk)
    }
    GroupTitle(R.string.g_backup)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZestChip(false, {
            saver.launch("zest-backup-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json")
        }, { Text(stringResource(R.string.backup_export)) })
        ZestChip(vm.autoBackup, { vm.toggleAutoBackup() }, { Text(stringResource(R.string.auto_backup)) })
        ZestChip(false, { picker.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, { Text(stringResource(R.string.backup_restore)) })
    }
    Text(stringResource(R.string.backup_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

    if (showSet) SetPinDialog(
        onDone = { pin ->
            showSet = false
            val ok = vm.setPin(pin)
            Toast.makeText(ctx, if (ok) R.string.lock_enabled_msg else R.string.lock_pin_invalid, Toast.LENGTH_SHORT).show()
        },
        onDismiss = { showSet = false },
    )
    if (showOff) PinCheckDialog(
        title = R.string.lock_disable_title,
        onConfirm = { pin ->
            val ok = vm.disableLock(pin)
            if (ok) { showOff = false; Toast.makeText(ctx, R.string.lock_disabled_msg, Toast.LENGTH_SHORT).show() }
            ok
        },
        onDismiss = { showOff = false },
    )
}
