package com.projectzest.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Whether a style would be drawn dark right now, given the in-app theme choice (same rule as ZestFilesTheme). */
@Composable
private fun styleIsDark(vm: FilesViewModel, st: ZileStyle): Boolean {
    val sys = isSystemInDarkTheme()
    return st.darkOnly || (!st.lightOnly && when (vm.themeMode) { "dark" -> true; "light" -> false; else -> sys })
}

/**
 * A small drawing of one design, painted with that design's own colours and corner shapes:
 * background, a title bar in the main colour, two file rows, an accent dot and a round button.
 */
@Composable
fun StylePreview(st: ZileStyle, dark: Boolean, modifier: Modifier = Modifier) {
    val look = remember(st, dark) { styleTheme(st, dark) }
    val c = look.scheme
    val card = look.shapes.medium
    Box(
        modifier.clip(card).background(c.background).border(BorderStroke(if (st == ZileStyle.BRUTAL) 3.dp else 1.dp, c.outlineVariant), card).padding(12.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(10.dp).clip(look.shapes.small).background(c.primary))
            Column(
                Modifier.fillMaxWidth().clip(look.shapes.small).background(c.surfaceContainerLowest)
                    .border(BorderStroke(1.dp, c.outlineVariant), look.shapes.small).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                listOf(c.primaryContainer to 0.8f, c.tertiaryContainer to 0.6f).forEach { (tint, w) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(12.dp).clip(look.shapes.extraSmall).background(tint))
                        Box(Modifier.fillMaxWidth(w).height(5.dp).clip(CircleShape).background(c.onSurfaceVariant.copy(alpha = 0.55f)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c.tertiary))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(18.dp).clip(look.shapes.small).background(c.primary))
            }
        }
    }
}

/** The designs offered in Settings. Colour variety comes from the accent row. */
private val FEATURED_STYLES = listOf(ZileStyle.PAPER, ZileStyle.CLEAN, ZileStyle.AMOLED)

/** Settings > Design > previews in a grid with the accent row on top. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DesignPickerScreen(vm: FilesViewModel, pad: PaddingValues) {
    val shown = FEATURED_STYLES
    val now = ZileStyle.of(vm.designStyle)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text(
                    tr("Current: ", "الحالي: ") + tr(now.en, now.ar),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                AccentRow(vm)
                if (now.darkOnly || now.lightOnly) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (now.darkOnly) tr("This design is dark only, so the theme choice is ignored.", "التصميم ده داكن فقط، فاختيار الثيم مش هيأثر.")
                        else tr("This design is light only, so the theme choice is ignored.", "التصميم ده فاتح فقط، فاختيار الثيم مش هيأثر."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(shown, key = { it.key }) { st ->
            val picked = st.key == vm.designStyle
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable { vm.designStyle = st.key; vm.saveSettings() },
            ) {
                Box {
                    StylePreview(st, styleIsDark(vm, st), Modifier.fillMaxWidth().aspectRatio(1.25f))
                    if (picked) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr(st.en, st.ar), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    val tag = when { st.darkOnly -> tr("dark", "داكن"); st.lightOnly -> tr("light", "فاتح"); else -> "" }
                    if (tag.isNotEmpty()) Text(tag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The one row that replaces the old chip list in Settings: shows the current design, opens the picker. */
@Composable
fun DesignEntryRow(vm: FilesViewModel) {
    val st = ZileStyle.of(vm.designStyle)
    Row(
        Modifier.fillMaxWidth().clickable { vm.sub = Sub.DESIGNS }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StylePreview(st, styleIsDark(vm, st), Modifier.width(72.dp).height(58.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(tr(st.en, st.ar), style = MaterialTheme.typography.titleMedium)
            Text(
                tr("3 designs + an accent colour", "3 تصاميم + لون تمييز"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A saved design that is no longer offered falls back to Paper. */
fun offeredDesign(key: String): String = FEATURED_STYLES.firstOrNull { it.key == key }?.key ?: ZileStyle.PAPER.key
