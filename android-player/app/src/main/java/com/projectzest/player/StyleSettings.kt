package com.projectzest.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** اختيارات الشكل: لون الثيم، شكل الغلاف، شكل الموجة. */
@Composable
internal fun StylePickers(settings: PlayerSettings) {
    var np by remember { mutableStateOf(settings.npStyle) }
    var wave by remember { mutableStateOf(settings.waveStyle) }
    val title = stringResource(R.string.color_theme)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Aurora.Text)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PALETTES.forEachIndexed { i, p ->
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p[0], p[1])))
                        .border(3.dp, if (AuroraMode.theme == i) Aurora.Text else Color.Transparent, CircleShape)
                        .selectable(selected = AuroraMode.theme == i) { AuroraMode.theme = i; settings.colorTheme = i }
                        .semantics { contentDescription = "$title ${i + 1}" },
                )
            }
        }
        Text(stringResource(R.string.np_style), color = Aurora.Text)
        Choices(listOf(R.string.np_square, R.string.np_vinyl, R.string.np_full), np) { np = it; settings.npStyle = it }
        Text(stringResource(R.string.wave_style), color = Aurora.Text)
        Choices(listOf(R.string.wave_bars, R.string.wave_smooth, R.string.wave_line), wave) { wave = it; settings.waveStyle = it }
    }
}

@Composable
private fun Choices(labels: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, res ->
            Text(
                stringResource(res), color = if (i == selected) Aurora.Accent else Aurora.Sub, fontSize = ZestSize.body,
                modifier = Modifier.clip(CircleShape).background(if (i == selected) Aurora.Accent.copy(alpha = .2f) else AuroraTone.fill)
                    .selectable(selected = i == selected) { onPick(i) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
