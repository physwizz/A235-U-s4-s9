@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Designs for the floating bottom bar (dock) of the home / file list.
 * CLASSIC = the dark pill the app always had; the other 8 are new.
 * Chosen in Settings > Design > Bottom bar, remembered in the "dockStyle" preference.
 * The bar itself can be hidden with the "showDock" switch.
 */
enum class DockStyle(val key: String, val en: String, val ar: String) {
    CLASSIC("classic", "Classic pill (current)", "الشكل الحالي"),
    LABELS("labels", "Icons with names", "أيقونات بأسماء"),
    INDICATOR("indicator", "Highlight behind the active one", "خلفية ملونة للمفعّل"),
    SPLIT("split", "Bar + separate round add button", "شريط + زرار إضافة منفصل"),
    GLASS("glass", "Glass with a thin border", "شفاف بإطار رفيع"),
    OUTLINE("outline", "Light with an outline", "فاتح بإطار"),
    FULL("full", "Full width, rounded top", "بعرض الشاشة"),
    MINI("mini", "Small and compact", "صغير ومضغوط"),
    GRADIENT("gradient", "Colour gradient", "تدرّج لوني");

    companion object {
        fun of(k: String): DockStyle = entries.firstOrNull { it.key == k } ?: CLASSIC
    }
}

/** One button of the bar; [active] marks the page you're on. */
class DockItem(val icon: ImageVector, val label: String, val active: Boolean = false, val run: () -> Unit)

// ---------------------------------------------------------------- small pieces

@Composable
private fun DBtn(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit, box: Dp = 48.dp, iconSize: Dp = 24.dp, bg: Color = Color.Transparent) {
    Box(
        Modifier.size(box).clip(CircleShape).background(bg).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(iconSize), tint = tint) }
}

@Composable
private fun LabelCell(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The "+" button with its drop-down menu anchored to it. */
@Composable
private fun AddSlot(addMenu: @Composable () -> Unit, content: @Composable () -> Unit) {
    Box { content(); addMenu() }
}

// ---------------------------------------------------------------- the bar

/**
 * The floating bar in [style]. [color] is the custom colour from settings (0 = theme's own).
 * [onAdd] opens the add menu, which the caller draws in [addMenu] (anchored to the + button).
 * [navBars] keeps the bar above the system navigation bar (false inside the preview dialog).
 */
@Composable
fun StyledDock(
    style: DockStyle, color: Int, items: List<DockItem>, addLabel: String, onAdd: () -> Unit,
    navBars: Boolean = true, addMenu: @Composable () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val custom = color != 0
    val bg = if (custom) Color(color) else cs.inverseSurface
    val fg = if (custom) onBarColor(bg) else cs.inverseOnSurface
    val hi = if (custom) onBarColor(bg) else cs.inversePrimary
    val full = style == DockStyle.FULL
    val outer = Modifier.fillMaxWidth()
        .then(if (navBars && !full) Modifier.navigationBarsPadding() else Modifier)
        .then(if (full) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 12.dp))

    Box(outer, contentAlignment = Alignment.Center) {
        when (style) {
            DockStyle.CLASSIC -> Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(32.dp), shadowElevation = 8.dp) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach { DBtn(it.icon, it.label, if (it.active) hi else fg, it.run) }
                    AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, fg, onAdd) }
                }
            }

            DockStyle.LABELS -> Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(28.dp), shadowElevation = 8.dp) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach { LabelCell(it.icon, it.label, if (it.active) hi else fg, it.run) }
                    AddSlot(addMenu) { LabelCell(Icons.Rounded.Add, addLabel, fg, onAdd) }
                }
            }

            DockStyle.INDICATOR -> Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(32.dp), shadowElevation = 8.dp) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach {
                        if (it.active) {
                            Box(
                                Modifier.clip(CircleShape).background(hi).clickable(onClickLabel = it.label, role = Role.Button, onClick = it.run).padding(horizontal = 20.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) { Icon(it.icon, it.label, Modifier.size(24.dp), tint = bg) }
                        } else DBtn(it.icon, it.label, fg, it.run)
                    }
                    AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, fg, onAdd) }
                }
            }

            DockStyle.SPLIT -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(32.dp), shadowElevation = 8.dp) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        items.forEach { DBtn(it.icon, it.label, if (it.active) hi else fg, it.run) }
                    }
                }
                AddSlot(addMenu) {
                    Surface(color = cs.primary, contentColor = cs.onPrimary, shape = CircleShape, shadowElevation = 8.dp) {
                        DBtn(Icons.Rounded.Add, addLabel, cs.onPrimary, onAdd, box = 56.dp, iconSize = 26.dp)
                    }
                }
            }

            DockStyle.GLASS -> Surface(
                color = bg.copy(alpha = 0.72f), contentColor = fg, shape = RoundedCornerShape(32.dp),
                border = BorderStroke(1.dp, fg.copy(alpha = 0.22f)), shadowElevation = 2.dp,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach { DBtn(it.icon, it.label, if (it.active) hi else fg, it.run) }
                    AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, fg, onAdd) }
                }
            }

            DockStyle.OUTLINE -> {
                val accent = if (custom) bg else cs.primary
                Surface(
                    color = cs.surface, contentColor = cs.onSurface, shape = RoundedCornerShape(32.dp),
                    border = BorderStroke(1.5.dp, if (custom) bg else cs.outlineVariant), shadowElevation = 3.dp,
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        items.forEach { DBtn(it.icon, it.label, if (it.active) accent else cs.onSurfaceVariant, it.run) }
                        AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, cs.onSurfaceVariant, onAdd) }
                    }
                }
            }

            DockStyle.FULL -> Surface(
                Modifier.fillMaxWidth(), color = bg, contentColor = fg,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), shadowElevation = 8.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth().then(if (navBars) Modifier.navigationBarsPadding() else Modifier).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { DBtn(it.icon, it.label, if (it.active) hi else fg, it.run) }
                    AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, fg, onAdd) }
                }
            }

            DockStyle.MINI -> Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(24.dp), shadowElevation = 6.dp) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach { DBtn(it.icon, it.label, if (it.active) hi else fg, it.run, box = 38.dp, iconSize = 19.dp) }
                    AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, fg, onAdd, box = 38.dp, iconSize = 19.dp) }
                }
            }

            DockStyle.GRADIENT -> {
                val c1 = if (custom) bg else cs.primary
                val c2 = if (custom) lerp(bg, Color.Black, 0.35f) else cs.tertiary
                val on = if (custom) onBarColor(bg) else cs.onPrimary
                Surface(color = Color.Transparent, shape = RoundedCornerShape(32.dp), shadowElevation = 8.dp) {
                    Row(
                        Modifier.background(Brush.horizontalGradient(listOf(c1, c2))).padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEach { DBtn(it.icon, it.label, on, it.run, bg = if (it.active) on.copy(alpha = 0.22f) else Color.Transparent) }
                        AddSlot(addMenu) { DBtn(Icons.Rounded.Add, addLabel, on, onAdd) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings

@Composable
fun DockStyleDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    val sample = listOf(
        DockItem(Icons.Rounded.Home, tr("Files", "الملفات"), true) {},
        DockItem(Icons.Rounded.Schedule, tr("Recent", "مؤخرًا")) {},
        DockItem(Icons.Rounded.Terminal, tr("Terminal", "ترمنال")) {},
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Bottom bar", "الشريط العايم")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DockStyle.entries.forEachIndexed { n, s ->
                    Column(
                        Modifier.fillMaxWidth().selectable(selected = vm.dockStyle == s.key, role = Role.RadioButton) { vm.dockStyle = s.key; vm.saveSettings(); onDismiss() },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = vm.dockStyle == s.key, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text("${n + 1} - " + tr(s.en, s.ar), style = MaterialTheme.typography.bodyLarge)
                        }
                        StyledDock(s, vm.dockColor, sample, tr("Add", "إضافة"), {}, navBars = false)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current bar design and opens the picker. */
@Composable
fun DockStyleRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) DockStyleDialog(vm) { open = false }
    val s = DockStyle.of(vm.dockStyle)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Bottom bar design", "تصميم الشريط العايم"), style = MaterialTheme.typography.titleMedium)
        Text(tr(s.en, s.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
