package com.projectzest.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Designs for the two chip rows under the storage card (places: Storage / Downloads / ... and file type: All / Images / ...).
 * CLASSIC = the Material filter chips the app had before; S1-S12 = the 12 mockups shown in the chat.
 * Chosen in Settings > Design > Chips, remembered in the "chips" preference.
 */
enum class ChipStyle(val key: String, val letter: String, val en: String, val ar: String) {
    CLASSIC("classic", "", "Classic (current)", "الشكل الحالي"),
    S1("1", "1", "Thin outlined pills", "حدود رفيعة"),
    S2("2", "2", "Filled, no border", "مملوءة بدون حدود"),
    S3("3", "3", "Tabs with underline", "تبويبات بخط تحت"),
    S4("4", "4", "Connected segmented bar", "شريط مقسوم متصل"),
    S5("5", "5", "Squared with a check", "مربعة مع علامة صح"),
    S6("6", "6", "With icons", "بأيقونات"),
    S7("7", "7", "Active one grows with a dot", "النشط يكبر بنقطة"),
    S8("8", "8", "Colour dot per type", "نقطة لون لكل نوع"),
    S9("9", "9", "Bright outline for the active", "حدود مضيئة للنشط"),
    S10("10", "10", "Text only with separators", "نص فقط بفواصل"),
    S11("11", "11", "Tiles, icon on top", "بلاطات بأيقونة فوق"),
    S12("12", "12", "With file counts", "بعدّاد الملفات");

    val label get() = (if (letter.isEmpty()) "" else "$letter - ")

    companion object {
        val offered get() = listOf(CLASSIC, S2)
        fun of(k: String): ChipStyle = offered.firstOrNull { it.key == k } ?: CLASSIC
    }
}

/** One chip: [icon] shows in styles that use icons, [count] in style 12, [dot] is the colour of style 8's dot. */
class ChipItem(
    val label: String,
    val selected: Boolean,
    val icon: ImageVector? = null,
    val count: Int? = null,
    val dot: Color? = null,
    val onClick: () -> Unit,
)

private class Look(
    val shape: Shape, val bg: Color, val border: BorderStroke?, val fg: Color, val h: Dp, val v: Dp,
    val icon: Boolean = false, val check: Boolean = false, val dot: Boolean = false, val count: Boolean = false,
    val column: Boolean = false, val underline: Boolean = false, val bold: Boolean = false,
)

@Composable
private fun lookFor(st: ChipStyle, sel: Boolean): Look {
    val cs = MaterialTheme.colorScheme
    val clear = Color.Transparent
    val selBg = cs.secondaryContainer
    val selFg = cs.onSecondaryContainer
    val idleFg = cs.onSurfaceVariant
    val line = BorderStroke(1.dp, cs.outline.copy(alpha = 0.6f))
    val faint = BorderStroke(1.dp, cs.outlineVariant)
    val fg = if (sel) selFg else idleFg
    return when (st) {
        ChipStyle.S2 -> Look(CircleShape, if (sel) selBg else cs.surfaceContainerHigh, null, fg, 16.dp, 8.dp)
        ChipStyle.S3 -> Look(RectangleShape, clear, null, if (sel) cs.primary else idleFg, 2.dp, 8.dp, underline = true)
        ChipStyle.S4 -> Look(RectangleShape, if (sel) selBg else clear, null, fg, 16.dp, 8.dp)
        ChipStyle.S5 -> Look(RoundedCornerShape(8.dp), if (sel) selBg else clear, if (sel) null else line, fg, 14.dp, 8.dp, check = sel)
        ChipStyle.S6 -> Look(CircleShape, if (sel) selBg else cs.surfaceContainerHigh, null, fg, 14.dp, 8.dp, icon = true)
        ChipStyle.S7 -> Look(CircleShape, if (sel) selBg else clear, null, fg, if (sel) 16.dp else 10.dp, 8.dp, dot = sel)
        ChipStyle.S8 -> Look(CircleShape, if (sel) selBg else clear, if (sel) null else line, fg, 14.dp, 8.dp, dot = true)
        ChipStyle.S9 -> Look(CircleShape, clear, if (sel) BorderStroke(1.5.dp, cs.primary) else faint, if (sel) cs.primary else idleFg, 16.dp, 8.dp)
        ChipStyle.S10 -> Look(RectangleShape, clear, null, if (sel) cs.onSurface else idleFg, 4.dp, 6.dp, bold = sel)
        ChipStyle.S11 -> Look(RoundedCornerShape(14.dp), if (sel) selBg else cs.surfaceContainerHigh, null, fg, 14.dp, 10.dp, icon = true, column = true)
        ChipStyle.S12 -> Look(CircleShape, if (sel) selBg else cs.surfaceContainerLow, if (sel) null else faint, fg, 14.dp, 8.dp, count = true)
        else -> Look(CircleShape, if (sel) selBg else clear, if (sel) null else line, fg, 16.dp, 8.dp) // S1
    }
}

@Composable
private fun ChipParts(look: Look, c: ChipItem) {
    val cs = MaterialTheme.colorScheme
    if (look.check) { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = look.fg) }
    if (look.icon && c.icon != null) { Icon(c.icon, null, Modifier.size(if (look.column) 20.dp else 16.dp), tint = look.fg) }
    if (look.dot) { Box(Modifier.size(8.dp).clip(CircleShape).background(if (c.selected && !look.count) (c.dot ?: cs.primary) else (c.dot ?: cs.primary))) }
    Text(c.label, color = look.fg, maxLines = 1, fontWeight = if (look.bold) FontWeight.Medium else null, style = MaterialTheme.typography.labelLarge)
    if (look.count && c.count != null) {
        Text(
            if (c.count > 999) "${c.count / 1000}k" else "${c.count}", color = look.fg, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(CircleShape).background(look.fg.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun OneChip(st: ChipStyle, c: ChipItem) {
    val look = lookFor(st, c.selected)
    var m: Modifier = Modifier.clip(look.shape).background(look.bg)
    if (look.border != null) m = m.border(look.border, look.shape)
    m = m.clickable(onClick = c.onClick)
    if (look.column) m = m.widthIn(min = 64.dp)
    m = m.padding(horizontal = look.h, vertical = look.v)
    when {
        look.underline -> Column(Modifier.clickable(onClick = c.onClick).padding(horizontal = look.h)) {
            Row(Modifier.padding(vertical = look.v), verticalAlignment = Alignment.CenterVertically) { ChipParts(look, c) }
            Box(Modifier.fillMaxWidth().height(2.dp).background(if (c.selected) MaterialTheme.colorScheme.primary else Color.Transparent))
        }
        look.column -> Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) { ChipParts(look, c) }
        else -> Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { ChipParts(look, c) }
    }
}

/** A horizontally scrolling row of chips in the chosen design. */
@Composable
fun ChipsRow(style: ChipStyle, items: List<ChipItem>) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    when (style) {
        ChipStyle.CLASSIC -> Row(
            Modifier.horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) { items.forEach { FilterChip(selected = it.selected, onClick = it.onClick, label = { Text(it.label) }) } }

        ChipStyle.S4 -> {
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.padding(horizontal = 12.dp, vertical = 2.dp).clip(shape)
                    .border(BorderStroke(1.dp, cs.outline.copy(alpha = 0.6f)), shape).horizontalScroll(scroll),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { i, c ->
                        if (i > 0) Box(Modifier.width(1.dp).height(24.dp).background(cs.outline.copy(alpha = 0.6f)))
                        OneChip(style, c)
                    }
                }
            }
        }

        else -> Row(
            Modifier.horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(
                when (style) { ChipStyle.S3 -> 18.dp; ChipStyle.S10 -> 4.dp; else -> 8.dp },
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, c ->
                if (style == ChipStyle.S10 && i > 0) Text("·", color = cs.outline)
                OneChip(style, c)
            }
        }
    }
}

/** Settings > Design > Chips: each design drawn with sample chips. */
@Composable
fun ChipStyleDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    val demoPlaces = listOf(
        ChipItem(tr("Storage", "التخزين"), true, Icons.Rounded.Storage, dot = Color(0xFF9AA7AD)) {},
        ChipItem(tr("Downloads", "التنزيلات"), false, Icons.Rounded.Download, dot = Color(0xFF6BB6F2)) {},
        ChipItem("/data", false, Icons.Rounded.Folder, dot = Color(0xFF9AA7AD)) {},
    )
    val demoTypes = listOf(
        ChipItem(tr("All", "الكل"), true, Icons.Rounded.Folder, 1200, Color(0xFF9AA7AD)) {},
        ChipItem(tr("Images", "صور"), false, Icons.Rounded.Image, 128, Color(0xFF6BB6F2)) {},
        ChipItem(tr("Video", "فيديو"), false, Icons.Rounded.Movie, 34, Color(0xFFFF7A6B)) {},
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Chips", "الشرائح")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChipStyle.offered.forEach { s ->
                    Column(
                        Modifier.fillMaxWidth().selectable(selected = vm.chipStyle == s.key, role = Role.RadioButton) { vm.chipStyle = s.key; vm.saveSettings(); onDismiss() },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = vm.chipStyle == s.key, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text(s.label + tr(s.en, s.ar), style = MaterialTheme.typography.bodyLarge)
                        }
                        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChipsRow(s, demoPlaces)
                            ChipsRow(s, demoTypes)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current chip design and opens the picker. */
@Composable
fun ChipStyleRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) ChipStyleDialog(vm) { open = false }
    val s = ChipStyle.of(vm.chipStyle)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Chips", "الشرائح"), style = MaterialTheme.typography.titleMedium)
        Text(s.label + tr(s.en, s.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
