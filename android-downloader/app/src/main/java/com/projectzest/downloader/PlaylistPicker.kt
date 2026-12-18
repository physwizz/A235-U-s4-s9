package com.projectzest.downloader

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * شاشة اختيار عناصر قايمة التشغيل (أو كذا لينك): صور وأسماء، تحديد متعدد، اختيار الكل/ولا حاجة/عكس،
 * مدى أرقام (من..إلى)، وبحث بكلمة. القايمة LazyColumn فمفيش مشكلة حتى مع 500 عنصر.
 * التحميل بيستخدم نفس [MainViewModel.downloadPicked] بتاع الشاشة الرئيسية.
 */
@Composable
internal fun PlaylistPicker(vm: MainViewModel, onStarted: () -> Unit) {
    val ctx = LocalContext.current
    var kw by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    // البحث بيفلتر المعروض بس؛ الأرقام جنب العناصر هي مكانها الحقيقي في القايمة
    val shown = remember(vm.results, kw) {
        vm.results.withIndex().filter { kw.isBlank() || KeywordLogic.matches(it.value.info.title, it.value.info.uploader, kw) }
    }
    val downloadsNow by Downloads.items.collectAsState()

    Dialog(onDismissRequest = { vm.closePicker() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.closePicker() }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                    Column(Modifier.weight(1f)) {
                        Text(vm.playlistTitle ?: stringResource(R.string.picker_title), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            stringResource(R.string.picked_summary, vm.picked.size, vm.results.size, FormatLogic.formatDuration(vm.pickedDurationSec).ifEmpty { "0:00" }),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                        )
                        if (vm.listLoadingMore) Text(stringResource(R.string.list_loading_more), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { vm.selectAll() }) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { vm.selectNone() }) { Text(stringResource(R.string.select_none)) }
                    TextButton(onClick = { vm.invertPick() }) { Text(stringResource(R.string.picker_invert)) }
                    TextButton(onClick = { vm.selectFirst(10) }) { Text(stringResource(R.string.select_first, 10)) }
                    TextButton(onClick = { vm.selectFirst(25) }) { Text(stringResource(R.string.select_first, 25)) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = from, onValueChange = { from = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.width(84.dp), singleLine = true,
                        label = { Text(stringResource(R.string.range_from)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = to, onValueChange = { to = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.width(84.dp), singleLine = true,
                        label = { Text(stringResource(R.string.range_to)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    val a = from.toIntOrNull()
                    val b = to.toIntOrNull() ?: a
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { if (a != null && b != null) vm.selectRange(a, b, add = true) }, enabled = a != null) {
                            Text(stringResource(R.string.range_add))
                        }
                        TextButton(onClick = { if (a != null && b != null) vm.selectRange(a, b, add = false) }, enabled = a != null) {
                            Text(stringResource(R.string.range_remove))
                        }
                    }
                }
                OutlinedTextField(
                    value = kw, onValueChange = { kw = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), singleLine = true,
                    placeholder = { Text(stringResource(R.string.match_hint)) },
                )
                if (kw.isNotBlank()) Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(onClick = {
                        val n = vm.selectMatching(kw, add = true)
                        Toast.makeText(ctx, ctx.getString(R.string.match_count, n), Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.select_match)) }
                    TextButton(onClick = {
                        val n = vm.selectMatching(kw, add = false)
                        Toast.makeText(ctx, ctx.getString(R.string.match_count, n), Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.deselect_match)) }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.index }) { row ->
                        val r = row.value
                        val already = downloadsNow.isNotEmpty() && vm.hasAlready(r.url)
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.toggle(r.url) }.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                (row.index + 1).toString(), Modifier.width(34.dp), textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
                            )
                            Checkbox(r.url in vm.picked, { vm.toggle(r.url) })
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                InfoCard(r.info)
                                if (already) Text(stringResource(R.string.already_short), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePicker(vm)
                    ZestButton(onClick = { vm.downloadPicked(); onStarted() }, enabled = vm.picked.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.download_selected, vm.picked.size))
                    }
                }
            }
        }
    }
}
