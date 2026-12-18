@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.projectzest.downloader

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private data class Preset(val name: String, val kind: Kind, val height: Int, val bitrate: Int, val format: String) {
    fun encode() = listOf(name, kind.name, height, bitrate, format).joinToString("|")
    fun apply(vm: MainViewModel) {
        vm.kind = kind
        vm.videoHeight = height
        vm.audioFormat = AudioFormatLogic.clamp(format)
        repeat(BitrateLogic.STEPS.size) { if (vm.bitrate != bitrate) vm.nextBitrate() }
    }
}

private fun decode(s: String?): Preset? = runCatching {
    val p = s!!.split("|")
    Preset(p[0], Kind.valueOf(p[1]), p[2].toInt(), p[3].toInt(), p[4])
}.getOrNull()

private fun siteKey(url: String) = android.net.Uri.parse(url.trim()).host?.removePrefix("www.")?.let { "site:$it" }

@Composable
internal fun UserPresets(vm: MainViewModel) {
    // نفس ملف الإعدادات، فالقوالب بتدخل في النسخة الاحتياطية
    val prefs = LocalContext.current.getSharedPreferences("app", Context.MODE_PRIVATE)
    var list by remember { mutableStateOf(prefs.getString("userPresets", "").orEmpty().lines().mapNotNull { decode(it) }) }
    var adding by remember { mutableStateOf(false) }
    val site = siteKey(vm.url)

    fun save(new: List<Preset>) {
        list = new
        prefs.edit().putString("userPresets", new.joinToString("\n") { it.encode() }).apply()
    }

    var applied by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    LaunchedEffect(vm.url) {
        if (site != null && applied != vm.url) {
            decode(prefs.getString(site, null))?.apply(vm)
            applied = vm.url
        }
    }

    var hasDefault by remember(site) { mutableStateOf(site != null && prefs.contains(site)) }
    if (hasDefault && site != null) TextButton({ prefs.edit().remove(site).apply(); hasDefault = false }) {
        Text(stringResource(R.string.clear_site, site.removePrefix("site:")))
    }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { p ->
            InputChip(false, { p.apply(vm) }, { Text(p.name) }, trailingIcon = {
                IconButton({ save(list - p) }, Modifier.size(24.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
            })
        }
        AssistChip({ adding = true }, { Text(stringResource(R.string.save_preset)) })
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var forSite by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.save_preset)) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it.replace("|", "").replace("\n", "") }, singleLine = true)
                    if (site != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(forSite, { forSite = it })
                        Text(stringResource(R.string.preset_site, site.removePrefix("site:")))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val p = Preset(name.trim(), vm.kind, vm.videoHeight, vm.bitrate, vm.audioFormat)
                    save(list.filterNot { it.name == p.name } + p)
                    if (forSite && site != null) {
                        prefs.edit().putString(site, p.encode()).apply()
                        hasDefault = true
                    }
                    adding = false
                }) { Text(stringResource(R.string.proxy_save)) }
            },
            dismissButton = { TextButton({ adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
