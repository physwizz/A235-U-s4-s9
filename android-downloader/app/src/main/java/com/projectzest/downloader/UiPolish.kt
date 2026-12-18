package com.projectzest.downloader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * شريحة الفلتر الموحّدة: المختارة بتاخد primaryContainer بتاع الثيم، مش اللون الافتراضي بتاع Material.
 * نفس توقيع FilterChip عشان تتبدّل في أي مكان.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZestChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    FilterChip(
        selected, onClick, label, modifier, enabled,
        leadingIcon = leadingIcon, trailingIcon = trailingIcon,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = cs.primaryContainer, selectedLabelColor = cs.onPrimaryContainer,
            selectedLeadingIconColor = cs.onPrimaryContainer, selectedTrailingIconColor = cs.onPrimaryContainer,
        ),
    )
}

/** شريحة بتفتح قايمة اختيارات (بدل ما تلف على القيم بالضغط): المستخدم يشوف كل الاختيارات ويختار مباشرة. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DropdownChip(selected: Boolean, label: String, options: List<Pair<String, () -> Unit>>, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        ZestChip(selected, { open = true }, { Text(label) }, enabled = enabled, trailingIcon = {
            Icon(Icons.Rounded.ExpandMore, null)
        })
        DropdownMenu(open, { open = false }) {
            options.forEach { (text, action) ->
                DropdownMenuItem({ Text(text) }, onClick = { open = false; action() })
            }
        }
    }
}

/** سهم بيلف لما القسم يتفتح (بدل ▲▼ كنص). */
@Composable
internal fun ExpandArrow(expanded: Boolean) {
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "arrow")
    Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(angle))
}

/** عدد الخيارات المفعّلة حاليًا (للبادج على زرار "خيارات"). */
private fun activeOptions(vm: MainViewModel): Int = listOf(
    vm.skipSponsors, vm.subtitles, vm.normalize, vm.bitrate != 0, vm.fps30, vm.chapters, vm.splitChapters, vm.lyrics,
).count { it }

/**
 * زرار "خيارات" بيفتح Bottom Sheet فيه كل شرايح الصوت والفيديو، بدل ما تتكدّس في الشاشة الرئيسية.
 * [enabled] = false لما القص شغّال (نفس قواعد الشرايح القديمة).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun OptionsSheetButton(vm: MainViewModel, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val n = activeOptions(vm)
    OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Tune, null)
        Text(stringResource(R.string.options_title) + if (n > 0) "  ·  $n" else "", Modifier.padding(start = 8.dp))
    }
    if (open) ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.options_title), style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SponsorChip(vm, enabled)
                SubtitleChip(vm, enabled)
                NormalizeChip(vm)
                BitrateChip(vm)
                FpsChip(vm)
                ChapterChip(vm, enabled)
                SplitChip(vm, enabled)
            }
            LyricsChip(vm, enabled, vm.skipSponsors, vm.splitChapters)
        }
    }
}

/** لو الجهاز في وضع توفير الطاقة منحرّكش الخلفية. */
internal object MotionGuard {
    fun powerSave(ctx: android.content.Context): Boolean = runCatching {
        (ctx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
    }.getOrDefault(false)
}

/** ألوان معاينة الثيم: (الخلفية، اللون الأساسي). */
internal fun themeSwatch(m: ThemeMode): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    fun c(v: Long) = androidx.compose.ui.graphics.Color(v)
    return when (m) {
        ThemeMode.AURORA -> c(0xFF0B0720) to c(0xFF9D8CFF)
        ThemeMode.GOLD -> c(0xFF09090A) to c(0xFFD8B36A)
        ThemeMode.LIME -> c(0xFF0A0C08) to c(0xFFC6F432)
        ThemeMode.PEARL -> c(0xFFEEF1FA) to c(0xFF3F51D8)
        ThemeMode.EMERALD -> c(0xFF04110E) to c(0xFF3CF2B0)
        ThemeMode.DARK -> c(0xFF0A0C18) to c(0xFF8C9BFF)
        ThemeMode.LIGHT -> c(0xFFF7F8FF) to c(0xFF3F51D8)
        ThemeMode.AMOLED -> c(0xFF000000) to c(0xFF8C9BFF)
        ThemeMode.SYSTEM -> c(0xFF7A7F99) to c(0xFFE8EAFF)
        ThemeMode.DYNAMIC -> c(0xFF3B6E5C) to c(0xFFF2C94C)
    }
}

/** بطاقات معاينة الثيمات (بدل قايمة أسماء بتلف). */
@Composable
internal fun ThemeCards(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().androidx_hscroll(),
        horizontalArrangement = Arrangement.spacedBy(ZestSpace.m),
    ) {
        ThemeMode.values().forEach { m ->
            val (bg, fg) = themeSwatch(m)
            val on = m == current
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
            Column(
                Modifier.width(88.dp).clip(shape).background(bg)
                    .border(2.dp, if (on) fg else androidx.compose.ui.graphics.Color(0x33808080), shape)
                    .selectable(selected = on, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(m) }
                    .padding(ZestSpace.m),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ZestSpace.s),
            ) {
                androidx.compose.foundation.layout.Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(fg))
                Text(
                    stringResource(themeNameRes(m)),
                    color = if (bg.luminance() > 0.5f) androidx.compose.ui.graphics.Color(0xFF14172B) else androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Modifier.androidx_hscroll(): Modifier = this.horizontalScroll(rememberScrollState())
