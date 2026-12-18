@file:OptIn(ExperimentalMaterial3Api::class)

package com.projectzest.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Designs for the three-dot menu of the file list.
 * CLASSIC = the menu the app always had (kept in Screens.kt); the others are the 15 mockups shown in the chat.
 * Chosen in Settings > Design > Menu, remembered in the "menuStyle" preference.
 */
enum class MenuStyle(val key: String, val en: String, val ar: String) {
    CLASSIC("classic", "Classic (current)", "الشكل الحالي"),
    GROUPED("grouped", "Grouped with headings", "أقسام بعناوين"),
    SHEET("sheet", "Bottom sheet with big icons", "قايمة من تحت بأيقونات كبيرة"),
    SWITCHES("switches", "Switches + segmented sort", "مفاتيح + ترتيب مقسوم"),
    CIRCLES("circles", "Icons in circles", "أيقونات في دوائر"),
    GRID("grid", "Two-column grid", "شبكة عمودين"),
    TEXT("text", "Text only", "نص بس من غير أيقونات"),
    SECTIONS("sections", "Two sections with chips", "قسمين بشرايح"),
    QUICKROW("quickrow", "Quick round buttons on top", "أزرار دايرية سريعة فوق"),
    SEARCH("search", "Search the actions", "بحث في الأوامر"),
    CARDS("cards", "Separate inset cards", "كروت منفصلة"),
    ACCENTBAR("accentbar", "Accent bar for the active", "شريط جانبي للمفعّل"),
    TABS("tabs", "Tabs: Actions / View / Sort", "تبويبات"),
    HYBRID("hybrid", "Big buttons + sort menu", "أزرار كبيرة + ترتيب"),
    GLASS("glass", "Glass with soft corners", "شفاف بحواف ناعمة"),
    VALUES("values", "Settings style (value on the right)", "القيمة على اليمين");

    companion object {
        fun of(k: String): MenuStyle = entries.firstOrNull { it.key == k } ?: CLASSIC
    }
}

enum class MK { TOOLS, NEW_TAB, HOME, HOME_SCREEN, GRID, BENTO, HIDDEN, SORT_NAME, SORT_SIZE, SORT_DATE, EXPORT }

/** One entry of the menu: [label] is the full text, [on] is the state of toggles / the current sort, [run] does the work. */
class MAct(val key: MK, val label: String, val on: Boolean = false, val run: () -> Unit)

private fun iconOf(a: MAct): ImageVector = when (a.key) {
    MK.TOOLS -> Icons.Rounded.Build
    MK.NEW_TAB -> Icons.Rounded.Add
    MK.HOME -> Icons.Rounded.Home
    MK.HOME_SCREEN -> Icons.Rounded.Apps
    MK.GRID -> if (a.on) Icons.Rounded.ViewList else Icons.Rounded.GridView
    MK.BENTO -> Icons.Rounded.GridView
    MK.HIDDEN -> Icons.Rounded.Visibility
    MK.SORT_NAME, MK.SORT_SIZE, MK.SORT_DATE -> Icons.Rounded.SwapVert
    MK.EXPORT -> Icons.Rounded.Download
}

private fun shortOf(a: MAct): String = when (a.key) {
    MK.TOOLS -> tr("Tools", "الأدوات")
    MK.NEW_TAB -> tr("New tab", "تبويب جديد")
    MK.HOME -> tr("Home", "الرئيسية")
    MK.HOME_SCREEN -> tr("Screen", "الهوم")
    MK.GRID -> if (a.on) tr("List", "قائمة") else tr("Grid", "شبكة")
    MK.BENTO -> tr("Bento", "بينتو")
    MK.HIDDEN -> tr("Hidden", "المخفي")
    MK.SORT_NAME -> tr("Name", "الاسم")
    MK.SORT_SIZE -> tr("Size", "الحجم")
    MK.SORT_DATE -> tr("Date", "التاريخ")
    MK.EXPORT -> tr("Export CSV", "تصدير CSV")
}

private val ACTIONS = listOf(MK.TOOLS, MK.NEW_TAB, MK.HOME, MK.HOME_SCREEN)
private val VIEWS = listOf(MK.GRID, MK.BENTO, MK.HIDDEN)
private val SORTS = listOf(MK.SORT_NAME, MK.SORT_SIZE, MK.SORT_DATE)

// ---------------------------------------------------------------- small pieces

@Composable
private fun MItem(
    text: String, go: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, compact: Boolean = false,
    color: Color = Color.Unspecified, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val lead: (@Composable () -> Unit)? = leading ?: if (icon == null) null else { { Icon(icon, null) } }
    DropdownMenuItem(
        text = { Text(text, color = color) },
        onClick = go,
        modifier = modifier,
        leadingIcon = lead,
        trailingIcon = trailing,
        contentPadding = if (compact) PaddingValues(horizontal = 12.dp, vertical = 0.dp) else MenuDefaults.DropdownMenuItemContentPadding,
    )
}

@Composable
private fun MHead(text: String) {
    Text(text.uppercase(), Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun MChip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = CircleShape, modifier = modifier,
        color = if (on) cs.primary else cs.surfaceContainerHighest,
        contentColor = if (on) cs.onPrimary else cs.onSurface,
    ) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MTile(a: MAct, go: () -> Unit, modifier: Modifier = Modifier, horizontal: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val toggle = a.key == MK.BENTO || a.key == MK.HIDDEN
    val hot = toggle && a.on
    Surface(
        onClick = go, shape = RoundedCornerShape(14.dp), modifier = modifier,
        color = if (hot) cs.primary else cs.surfaceContainerHighest,
        contentColor = if (hot) cs.onPrimary else cs.onSurface,
    ) {
        if (horizontal) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(iconOf(a), null, Modifier.size(18.dp))
                Text(shortOf(a), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(iconOf(a), null, Modifier.size(22.dp))
                Text(shortOf(a), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SortSeg(sorts: List<MAct>, go: (MAct) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.clip(CircleShape).background(cs.surfaceContainerHighest).padding(3.dp)) {
        sorts.forEach { s ->
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (s.on) cs.primary else Color.Transparent).clickable { go(s) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(shortOf(s), style = MaterialTheme.typography.labelLarge, color = if (s.on) cs.onPrimary else cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Next sort in the cycle Name -> Size -> Date. */
private fun nextSort(sorts: List<MAct>): MAct {
    val cur = sorts.indexOfFirst { it.on }.coerceAtLeast(0)
    return sorts[(cur + 1) % sorts.size]
}

// ---------------------------------------------------------------- the menu

/** The three-dot menu in one of the non-classic designs. [acts] holds the 11 entries in any order. */
@Composable
fun StyledMainMenu(style: MenuStyle, expanded: Boolean, onDismiss: () -> Unit, acts: List<MAct>) {
    val cs = MaterialTheme.colorScheme
    fun a(k: MK) = acts.first { it.key == k }
    val actions = ACTIONS.map { a(it) }
    val views = VIEWS.map { a(it) }
    val sorts = SORTS.map { a(it) }
    val export = a(MK.EXPORT)
    val go: (MAct) -> Unit = { onDismiss(); it.run() }
    val wide = Modifier.width(264.dp)

    if (style == MenuStyle.SHEET) {
        if (expanded) ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (actions + views + export).chunked(3).forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        r.forEach { t -> MTile(t, { go(t) }, Modifier.weight(1f)) }
                        repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.size(4.dp))
                SortSeg(sorts, go, Modifier.fillMaxWidth())
            }
        }
        return
    }

    val glass = style == MenuStyle.GLASS
    val cards = style == MenuStyle.CARDS
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss,
        modifier = when (style) {
            MenuStyle.GRID, MenuStyle.QUICKROW, MenuStyle.HYBRID, MenuStyle.SECTIONS, MenuStyle.TABS, MenuStyle.SWITCHES, MenuStyle.SEARCH, MenuStyle.CARDS -> wide
            else -> Modifier
        },
        shape = if (glass) RoundedCornerShape(28.dp) else if (cards) RoundedCornerShape(20.dp) else MenuDefaults.shape,
        containerColor = if (glass) cs.surfaceContainerHigh.copy(alpha = 0.92f) else if (cards) Color.Transparent else MenuDefaults.containerColor,
        tonalElevation = if (cards) 0.dp else MenuDefaults.TonalElevation,
        shadowElevation = if (cards) 0.dp else MenuDefaults.ShadowElevation,
        border = if (glass) BorderStroke(1.dp, cs.onSurface.copy(alpha = 0.18f)) else null,
    ) {
        when (style) {
            MenuStyle.GROUPED -> {
                MHead(tr("Actions", "إجراءات"))
                actions.forEach { MItem(it.label, { go(it) }, icon = iconOf(it), compact = true) }
                MHead(tr("View", "العرض"))
                views.forEach { MItem(it.label, { go(it) }, icon = if (it.key == MK.GRID) iconOf(it) else if (it.on) Icons.Rounded.Check else null, compact = true) }
                MHead(tr("Sort", "الترتيب"))
                sorts.forEach { MItem(shortOf(it), { go(it) }, compact = true, leading = { Icon(if (it.on) Icons.Rounded.Check else Icons.Rounded.SwapVert, null, tint = if (it.on) cs.primary else cs.onSurfaceVariant) }) }
                MHead(tr("More", "المزيد"))
                MItem(export.label, { go(export) }, icon = iconOf(export), compact = true)
            }

            MenuStyle.SWITCHES -> {
                actions.forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                HorizontalDivider()
                views.forEach { v ->
                    MItem(v.label, { go(v) }, icon = iconOf(v), trailing = { Switch(checked = v.on, onCheckedChange = null) })
                }
                HorizontalDivider()
                MHead(tr("Sort by", "ترتيب حسب"))
                SortSeg(sorts, go, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp))
                HorizontalDivider()
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            MenuStyle.CIRCLES -> {
                val circle: (MAct, Boolean) -> (@Composable () -> Unit) = { act, hot ->
                    {
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(if (hot) cs.primary else cs.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) { Icon(if (hot && act.key == MK.HIDDEN) Icons.Rounded.Check else iconOf(act), null, Modifier.size(18.dp), tint = if (hot) cs.onPrimary else cs.onSurfaceVariant) }
                    }
                }
                (actions + views).forEach { MItem(it.label, { go(it) }, leading = circle(it, (it.key == MK.BENTO || it.key == MK.HIDDEN) && it.on)) }
                val cur = sorts.firstOrNull { it.on } ?: sorts.first()
                MItem(tr("Sort: ", "ترتيب: ") + shortOf(cur), { go(nextSort(sorts)) }, leading = circle(cur, true))
                MItem(export.label, { go(export) }, leading = circle(export, false))
            }

            MenuStyle.GRID -> {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (actions + views + export).chunked(2).forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            r.forEach { t -> MTile(t, { go(t) }, Modifier.weight(1f), horizontal = true) }
                            repeat(2 - r.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sorts.forEach { s -> MChip(shortOf(s), s.on, { go(s) }) }
                    }
                }
            }

            MenuStyle.TEXT -> {
                (actions).forEach { MItem(it.label, { go(it) }) }
                HorizontalDivider()
                views.forEach { MItem(it.label + if (it.key != MK.GRID && it.on) "  ✓" else "", { go(it) }, color = if (it.key != MK.GRID && it.on) cs.primary else Color.Unspecified) }
                HorizontalDivider()
                sorts.forEach { MItem(it.label + if (it.on) "  ✓" else "", { go(it) }, color = if (it.on) cs.primary else Color.Unspecified) }
                HorizontalDivider()
                MItem(export.label, { go(export) })
            }

            MenuStyle.SECTIONS -> {
                (actions + export).forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                HorizontalDivider()
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MHead(tr("View", "العرض"))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        views.forEach { v -> MChip(shortOf(v) + if (v.key != MK.GRID && v.on) " ✓" else "", v.key != MK.GRID && v.on, { go(v) }) }
                    }
                    MHead(tr("Sort", "الترتيب"))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sorts.forEach { s -> MChip(shortOf(s), s.on, { go(s) }) }
                    }
                }
            }

            MenuStyle.QUICKROW -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceAround) {
                    actions.forEach { t ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { go(t) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(cs.surfaceContainerHighest), contentAlignment = Alignment.Center) { Icon(iconOf(t), null, Modifier.size(20.dp)) }
                            Text(shortOf(t), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider()
                views.forEach { MItem(it.label, { go(it) }, icon = if (it.key == MK.GRID) iconOf(it) else if (it.on) Icons.Rounded.Check else iconOf(it)) }
                HorizontalDivider()
                sorts.forEach { MItem(it.label, { go(it) }, icon = if (it.on) Icons.Rounded.Check else null) }
                HorizontalDivider()
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            MenuStyle.SEARCH -> {
                var q by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true, shape = CircleShape,
                    placeholder = { Text(tr("Search actions…", "دوّر في الأوامر…")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                )
                val shown = acts.filter { q.isBlank() || it.label.contains(q.trim(), ignoreCase = true) || shortOf(it).contains(q.trim(), ignoreCase = true) }
                shown.forEach { MItem(it.label, { go(it) }, icon = if (it.on && it.key != MK.GRID) Icons.Rounded.Check else iconOf(it)) }
                if (shown.isEmpty()) Text(tr("Nothing found", "مفيش نتيجة"), Modifier.padding(16.dp), color = cs.onSurfaceVariant)
            }

            MenuStyle.CARDS -> {
                val groups = listOf(actions.take(2), actions.drop(2), views, sorts, listOf(export))
                groups.forEach { g ->
                    Surface(shape = RoundedCornerShape(16.dp), color = cs.surfaceContainerHigh, modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)) {
                        Column {
                            g.forEach { MItem(it.label, { go(it) }, icon = if (it.key in SORTS) (if (it.on) Icons.Rounded.Check else null) else if (it.on && it.key != MK.GRID) Icons.Rounded.Check else iconOf(it)) }
                        }
                    }
                }
            }

            MenuStyle.ACCENTBAR -> {
                fun bar(on: Boolean) = Modifier.drawBehind {
                    if (on) {
                        drawRect(cs.primary.copy(alpha = 0.12f))
                        drawRect(cs.primary, size = Size(3.dp.toPx(), size.height))
                    }
                }
                actions.forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                HorizontalDivider()
                views.forEach { MItem(it.label, { go(it) }, modifier = bar(it.key != MK.GRID && it.on), icon = iconOf(it)) }
                HorizontalDivider()
                sorts.forEach { MItem(it.label, { go(it) }, modifier = bar(it.on), icon = iconOf(it)) }
                HorizontalDivider()
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            MenuStyle.TABS -> {
                var tab by remember { mutableIntStateOf(0) }
                val names = listOf(tr("Actions", "إجراءات"), tr("View", "العرض"), tr("Sort", "الترتيب"))
                Row(Modifier.fillMaxWidth()) {
                    names.forEachIndexed { i, n ->
                        Column(Modifier.weight(1f).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(n, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.labelLarge, color = if (tab == i) cs.primary else cs.onSurfaceVariant)
                            Box(Modifier.fillMaxWidth().size(width = 1.dp, height = 2.dp).background(if (tab == i) cs.primary else cs.outlineVariant))
                        }
                    }
                }
                when (tab) {
                    0 -> (actions + export).forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                    1 -> views.forEach { MItem(it.label, { go(it) }, icon = if (it.key != MK.GRID && it.on) Icons.Rounded.Check else iconOf(it)) }
                    else -> sorts.forEach { MItem(it.label, { go(it) }, icon = if (it.on) Icons.Rounded.Check else null) }
                }
            }

            MenuStyle.HYBRID -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(a(MK.TOOLS), a(MK.NEW_TAB), a(MK.HOME)).forEach { t -> MTile(t, { go(t) }, Modifier.weight(1f)) }
                }
                Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    views.forEach { v -> MChip(shortOf(v) + if (v.key != MK.GRID && v.on) " ✓" else "", v.key != MK.GRID && v.on, { go(v) }) }
                }
                val cur = sorts.firstOrNull { it.on } ?: sorts.first()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainerHighest)
                        .clickable { go(nextSort(sorts)) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(tr("Sort by", "ترتيب حسب"), style = MaterialTheme.typography.bodyMedium)
                    Text(shortOf(cur) + " ▾", style = MaterialTheme.typography.bodyMedium, color = cs.primary)
                }
                HorizontalDivider()
                MItem(a(MK.HOME_SCREEN).label, { go(a(MK.HOME_SCREEN)) }, icon = iconOf(a(MK.HOME_SCREEN)))
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            MenuStyle.GLASS -> {
                actions.forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                HorizontalDivider()
                views.forEach { MItem(it.label, { go(it) }, icon = if (it.key != MK.GRID && it.on) Icons.Rounded.Check else iconOf(it)) }
                HorizontalDivider()
                sorts.forEach { MItem(it.label, { go(it) }, icon = if (it.on) Icons.Rounded.Check else null) }
                HorizontalDivider()
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            MenuStyle.VALUES -> {
                actions.forEach { MItem(it.label, { go(it) }, icon = iconOf(it)) }
                HorizontalDivider()
                fun value(on: Boolean) = @Composable { Text(if (on) tr("On", "شغال") else tr("Off", "مقفول"), color = if (on) cs.primary else cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
                views.forEach { v -> MItem(v.label, { go(v) }, icon = iconOf(v), trailing = if (v.key == MK.GRID) null else value(v.on)) }
                val cur = sorts.firstOrNull { it.on } ?: sorts.first()
                MItem(tr("Sort by", "ترتيب حسب"), { go(nextSort(sorts)) }, icon = Icons.Rounded.SwapVert, trailing = { Text(shortOf(cur) + " ›", color = cs.primary, style = MaterialTheme.typography.labelLarge) })
                HorizontalDivider()
                MItem(export.label, { go(export) }, icon = iconOf(export))
            }

            else -> {}
        }
    }
}

// ---------------------------------------------------------------- settings

/** Settings > Design > Menu: the list of designs. */
@Composable
fun MenuStyleDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Menu design", "شكل القايمة")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MenuStyle.entries.forEachIndexed { n, s ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = vm.menuStyle == s.key, role = Role.RadioButton) { vm.menuStyle = s.key; vm.saveSettings(); onDismiss() }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = vm.menuStyle == s.key, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text("${n + 1} - " + tr(s.en, s.ar), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current menu design and opens the picker. */
@Composable
fun MenuStyleRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) MenuStyleDialog(vm) { open = false }
    val s = MenuStyle.of(vm.menuStyle)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Menu design", "شكل القايمة"), style = MaterialTheme.typography.titleMedium)
        Text(tr(s.en, s.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
