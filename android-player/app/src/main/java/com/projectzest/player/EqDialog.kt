package com.projectzest.player

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EqDialog(onDismiss: () -> Unit) {
    val info by EqualizerHub.info.collectAsState()
    val on by EqualizerHub.enabled.collectAsState()
    val levels by EqualizerHub.levels.collectAsState()
    val curPreset by EqualizerHub.preset.collectAsState()
    val customs by EqualizerHub.custom.collectAsState()
    val customSel by EqualizerHub.customName.collectAsState()
    val out by EqualizerHub.output.collectAsState()
    val assign by EqualizerHub.outputAssign.collectAsState()
    var saving by remember { mutableStateOf(false) }
    val i = info
    if (saving) NameDialog(
        title = stringResource(R.string.eq_save_preset), confirm = stringResource(R.string.save),
        onConfirm = { name -> EqualizerHub.saveCurrentAsCustom(name); saving = false },
        onDismiss = { saving = false }, label = stringResource(R.string.eq_preset_name),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.equalizer)) },
        text = {
            if (i == null) {
                Text(stringResource(R.string.eq_unavailable))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.eq_enable), modifier = Modifier.weight(1f))
                        Switch(checked = on, onCheckedChange = { EqualizerHub.setEnabled(it) })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            EqualizerHub.Preset.FLAT to R.string.eq_p_flat, EqualizerHub.Preset.BASS to R.string.eq_p_bass,
                            EqualizerHub.Preset.VOCAL to R.string.eq_p_vocal, EqualizerHub.Preset.ROCK to R.string.eq_p_rock,
                            EqualizerHub.Preset.TREBLE to R.string.eq_p_treble,
                        ).forEach { (p, label) -> FilterChip(selected = curPreset == p && customSel == null, onClick = { EqualizerHub.applyPreset(p) }, label = { Text(stringResource(label)) }) }
                        // presets المخصّصة (علامة × بتمسح الـ preset)
                        customs.forEach { cp ->
                            FilterChip(
                                selected = customSel.equals(cp.name, ignoreCase = true),
                                onClick = { EqualizerHub.applyCustom(cp) },
                                label = { Text(cp.name) },
                                trailingIcon = {
                                    // منطقة اللمس 32dp (طول الـ chip) بدل 16dp عشان الـ × متتصعبش على الصوابع
                                    Box(Modifier.size(32.dp).clickable { EqualizerHub.deleteCustom(cp.name) }, contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Close, stringResource(R.string.eq_delete_preset), modifier = Modifier.size(16.dp))
                                    }
                                },
                            )
                        }
                    }
                    TextButton(onClick = { saving = true }, enabled = on) { Text(stringResource(R.string.eq_save_preset)) }
                    Row(Modifier.fillMaxWidth().heightIn(min = 176.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                        i.freqsHz.forEachIndexed { b, hz ->
                            val lv = levels.getOrNull(b) ?: 0
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(dbLabel(lv), color = Aurora.Sub, fontSize = ZestSize.caption, maxLines = 1)
                                Box(Modifier.height(112.dp).width(36.dp), contentAlignment = Alignment.Center) {
                                    Slider(
                                        value = lv.toFloat(),
                                        onValueChange = { EqualizerHub.setLevel(b, it.toInt()) },
                                        onValueChangeFinished = { EqualizerHub.persist() },
                                        valueRange = i.minMb.toFloat()..i.maxMb.toFloat(),
                                        enabled = on,
                                        modifier = Modifier.graphicsLayer { rotationZ = -90f }.width(112.dp),
                                    )
                                }
                                Text(hzLabel(hz), color = Aurora.Text, fontSize = ZestSize.caption, maxLines = 1)
                            }
                        }
                    }
                    // تطبيق تلقائي: لما الخرج ده (سماعة/بلوتوث/...) يتوصّل بيتطبّق الـ preset المختار
                    val outLabel = stringResource(outputLabelRes(out))
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.eq_auto_output, outLabel), fontSize = ZestSize.body, modifier = Modifier.weight(1f))
                        Switch(
                            checked = assign[out] != null,
                            onCheckedChange = { want ->
                                if (!want) EqualizerHub.assignCurrentOutput(null)
                                else {
                                    // لو المستويات معدّلة يدويًا (مفيش preset مختار) بنحفظها كـ preset باسم الخرج
                                    val key = EqualizerHub.currentKey() ?: EqualizerHub.saveCurrentAsCustom(outLabel)?.let { customKey(it) }
                                    if (key != null) EqualizerHub.assignCurrentOutput(key)
                                }
                            },
                            enabled = on,
                        )
                    }
                    val bassOk by EqualizerHub.bassSupported.collectAsState()
                    val bassV by EqualizerHub.bass.collectAsState()
                    if (bassOk) {
                        Text("${stringResource(R.string.bass_boost)}   ${bassV / 10}%", fontSize = ZestSize.body, modifier = Modifier.padding(top = 12.dp))
                        Slider(
                            value = bassV.toFloat(), onValueChange = { EqualizerHub.setBass(it.toInt()) },
                            onValueChangeFinished = { EqualizerHub.persist() }, valueRange = 0f..1000f,
                        )
                    }
                    val loudOk by EqualizerHub.loudSupported.collectAsState()
                    val loudV by EqualizerHub.loud.collectAsState()
                    if (loudOk) {
                        Text("${stringResource(R.string.loudness_boost)}   +${loudV / 100}dB", fontSize = ZestSize.body, modifier = Modifier.padding(top = 12.dp))
                        Slider(
                            value = loudV.toFloat(), onValueChange = { EqualizerHub.setLoud(it.toInt()) },
                            onValueChangeFinished = { EqualizerHub.persist() }, valueRange = 0f..1000f,
                        )
                    }
                    val virtOk by EqualizerHub.virtSupported.collectAsState()
                    val virtV by EqualizerHub.virt.collectAsState()
                    if (virtOk) {
                        Text("${stringResource(R.string.stereo_widening)}   ${virtV / 10}%", fontSize = ZestSize.body, modifier = Modifier.padding(top = 12.dp))
                        Slider(
                            value = virtV.toFloat(), onValueChange = { EqualizerHub.setVirt(it.toInt()) },
                            onValueChangeFinished = { EqualizerHub.persist() }, valueRange = 0f..1000f,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = { if (i != null) TextButton(onClick = { EqualizerHub.reset() }) { Text(stringResource(R.string.eq_reset)) } },
    )
}

@androidx.annotation.StringRes
private fun outputLabelRes(k: OutputKind): Int = when (k) {
    OutputKind.BLUETOOTH -> R.string.out_bluetooth
    OutputKind.USB -> R.string.out_usb
    OutputKind.WIRED -> R.string.out_wired
    OutputKind.SPEAKER -> R.string.out_speaker
    OutputKind.OTHER -> R.string.out_other
}
