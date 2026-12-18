package com.projectzest.files

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * The 12 top bar designs (A-L) shown as mockups in the chat, plus CLASSIC = the bar the app had before.
 * The choice is remembered in the "header" preference and changed from Settings > Design > Top bar.
 */
enum class HeaderStyle(val key: String, val letter: String, val en: String, val ar: String, val noteEn: String, val noteAr: String) {
    CLASSIC("classic", "-", "Classic (current)", "الشكل الحالي", "Name with the path under it", "الاسم والمسار تحته"),
    A("a", "A", "Compact one line", "مضغوط بسطر واحد", "One slim row, ROOT and the count under the name", "سطر واحد رفيع والروت والعدد تحت الاسم"),
    B("b", "B", "Big title, two rows", "عنوان كبير بصفين", "Icons on top, a large name below", "الأيقونات فوق واسم كبير تحتها"),
    C("c", "C", "Floating pill", "كبسولة عايمة", "Rounded bar that floats above the list", "شريط مدور عايم فوق القايمة"),
    D("d", "D", "Search in the bar", "البحث جوه الشريط", "A search field instead of the title", "خانة بحث مكان العنوان"),
    E("e", "E", "Breadcrumb", "مسار", "Path chips under the name", "مسار على شكل شرائح تحت الاسم"),
    F("f", "F", "Rounded card with storage", "بطاقة بزوايا مدورة وحجم التخزين", "Storage meter inside the bar", "عداد التخزين جوه الشريط"),
    G("g", "G", "Centered, round buttons", "عنوان في النص وأزرار دايرية", "Centered name, round icon buttons", "الاسم في النص وأزرار دايرية"),
    H("h", "H", "Side stripe and counter", "شريط جانبي وعدّاد", "Coloured stripe, ROOT and count chips", "شريط ملون وشرائح الروت والعدد"),
    I("i", "I", "No bar, title on the page", "بدون شريط، عنوان على الصفحة", "Large title on the page with chips", "عنوان كبير على الصفحة مع شرائح"),
    J("j", "J", "Icons in a pill", "أيقونات في كبسولة", "The actions grouped in one pill", "الأزرار متجمعة في كبسولة واحدة"),
    K("k", "K", "Two bars", "شريطين", "Status strip on top, tools below", "شريط حالة فوق وأدوات تحت"),
    L("l", "L", "Folder card with chips", "بطاقة مجلد وشرائح", "Big folder icon, sort and view chips", "أيقونة مجلد كبيرة وشرائح الترتيب والعرض");

    companion object {
        val offered get() = listOf(CLASSIC, A)
        fun of(k: String): HeaderStyle = offered.firstOrNull { it.key == k } ?: CLASSIC
    }
}

/** Everything a header needs from the screen. [menu] and [path] are drawn by the caller (the real menu and breadcrumb). */
class HeaderData(
    val title: String,
    val rootMode: Boolean,
    val canGoUp: Boolean,
    val items: Int,
    val onBack: () -> Unit,
    val onSearch: () -> Unit,
    val onRoot: () -> Unit,
    val menu: @Composable () -> Unit,
    val path: @Composable () -> Unit,
    val sortLabel: String = "",
    val gridMode: Boolean = false,
    val onSort: () -> Unit = {},
    val onGrid: () -> Unit = {},
    /** true inside the settings dialog: no status bar padding. */
    val preview: Boolean = false,
)

/** User-picked colour of the root-mode bar (null = theme red). Provided by [RootBarTheme]. */
val LocalRootBarColor = androidx.compose.runtime.compositionLocalOf<Color?> { null }

/** Readable text colour on top of [bg]. */
fun onBarColor(bg: Color): Color = if (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue > 0.55f) Color(0xFF1B1B1F) else Color.White

/**
 * Wraps the top bar: when the user picked a root-bar colour, every "error" slot the header uses in root mode
 * (background, ROOT text, root button, chips) follows that colour, so all header designs change together.
 */
@Composable
fun RootBarTheme(custom: Int, content: @Composable () -> Unit) {
    if (custom == 0) { content(); return }
    val c = Color(custom)
    val on = onBarColor(c)
    androidx.compose.runtime.CompositionLocalProvider(LocalRootBarColor provides c) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.copy(errorContainer = c, onErrorContainer = on, error = on, onError = c),
            typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content,
        )
    }
}

/** The status-bar padding goes inside the coloured bar, so the area behind the clock/battery icons has the bar's colour. */
private fun Modifier.hdrInsets(d: HeaderData): Modifier =
    if (d.preview) this else this.statusBarsPadding()

@Composable
private fun barColor(d: HeaderData): Color =
    if (d.rootMode) (LocalRootBarColor.current ?: MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)) else MaterialTheme.colorScheme.surface

@Composable
private fun rememberStorage(): Pair<Long, Long>? = remember {
    runCatching {
        val s = StatFs(Environment.getExternalStorageDirectory().path)
        s.totalBytes to (s.totalBytes - s.availableBytes)
    }.getOrNull()
}

private fun hdrGb(bytes: Long): String = String.format(Locale.US, "%.0f GB", bytes / 1073741824.0)

@Composable
private fun HBtn(icon: ImageVector, desc: String, round: Boolean = false, tint: Color = LocalContentColor.current, onClick: () -> Unit) {
    if (round) {
        Box(
            Modifier.size(48.dp).padding(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, desc, Modifier.size(20.dp), tint = tint) }
    } else {
        IconButton(onClick = onClick) { Icon(icon, desc, tint = tint) }
    }
}

@Composable
private fun BackBtn(d: HeaderData, round: Boolean = false) {
    if (d.canGoUp) HBtn(Icons.AutoMirrored.Rounded.ArrowBack, tr("Up", "لفوق"), round, onClick = d.onBack)
}

@Composable
private fun SearchBtn(d: HeaderData, round: Boolean = false) = HBtn(Icons.Rounded.Search, tr("Search", "بحث"), round, onClick = d.onSearch)

@Composable
private fun RootBtn(d: HeaderData, round: Boolean = false) = HBtn(
    Icons.Rounded.AdminPanelSettings, tr("Root mode", "وضع الروت"), round,
    if (d.rootMode) MaterialTheme.colorScheme.error else LocalContentColor.current, d.onRoot,
)

@Composable
private fun HChip(text: String, bg: Color, fg: Color, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.clip(CircleShape).background(bg).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(14.dp), tint = fg); Spacer(Modifier.width(4.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

/** "ROOT · 24 items" line under a name. */
@Composable
private fun CountLine(d: HeaderData, centered: Boolean = false) {
    Row(Modifier.then(if (centered) Modifier.fillMaxWidth() else Modifier), horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start) {
        if (d.rootMode) {
            Text("ROOT", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            Text(" · ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("${d.items} " + tr("items", "عنصر"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TitleText(d: HeaderData, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) =
    Text(d.title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** One entry point for all designs. CLASSIC is only approximated here (for the preview); the screen draws the real TopAppBar for it. */
@Composable
fun ZileHeader(style: HeaderStyle, d: HeaderData) {
    val cs = MaterialTheme.colorScheme
    val bar = barColor(d)
    val storage = rememberStorage()
    when (style) {
        HeaderStyle.CLASSIC -> Row(Modifier.fillMaxWidth().background(bar).hdrInsets(d).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            BackBtn(d)
            if (!d.canGoUp) Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { TitleText(d, MaterialTheme.typography.titleMedium); d.path() }
            SearchBtn(d); RootBtn(d); d.menu()
        }

        HeaderStyle.A -> Row(Modifier.fillMaxWidth().background(bar).hdrInsets(d).height(60.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackBtn(d)
            if (!d.canGoUp) Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { TitleText(d, MaterialTheme.typography.titleMedium); CountLine(d) }
            SearchBtn(d); RootBtn(d); d.menu()
        }

        HeaderStyle.B -> Column(Modifier.fillMaxWidth().background(bar).hdrInsets(d).padding(horizontal = 4.dp).padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackBtn(d)
                Spacer(Modifier.weight(1f))
                SearchBtn(d); RootBtn(d); d.menu()
            }
            TitleText(d, MaterialTheme.typography.headlineMedium, Modifier.padding(horizontal = 12.dp))
            Row(Modifier.padding(horizontal = 12.dp)) {
                CountLine(d)
                if (storage != null) Text("  ·  ${hdrGb(storage.second)}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }

        HeaderStyle.C -> Box(Modifier.fillMaxWidth().background(cs.surface).hdrInsets(d).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = if (d.rootMode) cs.errorContainer else cs.secondaryContainer) {
                Row(Modifier.height(52.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackBtn(d)
                    if (!d.canGoUp) Spacer(Modifier.width(16.dp))
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        TitleText(d, MaterialTheme.typography.titleMedium, Modifier.weight(1f, fill = false))
                        if (d.rootMode) Text("  ROOT", color = cs.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    SearchBtn(d); d.menu()
                }
            }
        }

        HeaderStyle.D -> Row(Modifier.fillMaxWidth().background(bar).hdrInsets(d).padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackBtn(d)
            if (!d.canGoUp) Spacer(Modifier.width(12.dp))
            Box(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).background(cs.surfaceContainerHighest).clickable(onClick = d.onSearch).padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Search in ", "بحث في ") + d.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            RootBtn(d); d.menu()
        }

        HeaderStyle.E -> Column(Modifier.fillMaxWidth().background(bar).hdrInsets(d).padding(end = 4.dp).padding(bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackBtn(d)
                if (!d.canGoUp) Spacer(Modifier.width(16.dp))
                TitleText(d, MaterialTheme.typography.titleMedium, Modifier.weight(1f))
                SearchBtn(d); RootBtn(d); d.menu()
            }
            Box(Modifier.padding(horizontal = 12.dp)) { d.path() }
        }

        HeaderStyle.F -> Surface(
            Modifier.fillMaxWidth(), color = if (d.rootMode) cs.errorContainer else cs.primaryContainer,
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        ) {
            Column(Modifier.hdrInsets(d).padding(bottom = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackBtn(d)
                    if (!d.canGoUp) Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) { TitleText(d, MaterialTheme.typography.titleMedium); CountLine(d) }
                    SearchBtn(d); RootBtn(d); d.menu()
                }
                if (storage != null) {
                    val frac = if (storage.first > 0) (storage.second.toFloat() / storage.first).coerceIn(0f, 1f) else 0f
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(cs.onPrimaryContainer.copy(alpha = 0.15f))) {
                            Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(CircleShape).background(cs.primary))
                        }
                        Text(
                            "${hdrGb(storage.second)} / ${hdrGb(storage.first)}", Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.End,
                            style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        HeaderStyle.G -> Row(
            Modifier.fillMaxWidth().background(bar).hdrInsets(d).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (d.canGoUp) BackBtn(d, round = true) else Spacer(Modifier.width(48.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TitleText(d, MaterialTheme.typography.titleMedium)
                CountLine(d, centered = true)
            }
            SearchBtn(d, round = true)
            Box(Modifier.size(48.dp).padding(4.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) { d.menu() }
        }

        HeaderStyle.H -> Row(Modifier.fillMaxWidth().background(bar).hdrInsets(d).height(64.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(if (d.rootMode) cs.error else cs.primary))
            BackBtn(d)
            if (!d.canGoUp) Spacer(Modifier.width(12.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TitleText(d, MaterialTheme.typography.titleMedium, Modifier.weight(1f, fill = false))
                if (d.rootMode) HChip("ROOT", cs.errorContainer, cs.onErrorContainer)
                HChip("${d.items}", cs.secondaryContainer, cs.onSecondaryContainer)
            }
            SearchBtn(d); d.menu()
        }

        HeaderStyle.I -> Column(Modifier.fillMaxWidth().background(cs.surface).hdrInsets(d).padding(horizontal = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackBtn(d)
                Spacer(Modifier.weight(1f))
                SearchBtn(d); RootBtn(d); d.menu()
            }
            TitleText(d, MaterialTheme.typography.headlineLarge, Modifier.padding(horizontal = 12.dp))
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (d.rootMode) HChip("ROOT", cs.errorContainer, cs.onErrorContainer)
                HChip("${d.items} " + tr("items", "عنصر"), cs.secondaryContainer, cs.onSecondaryContainer)
                if (storage != null) HChip(hdrGb(storage.second), cs.tertiaryContainer, cs.onTertiaryContainer)
            }
        }

        HeaderStyle.J -> Row(Modifier.fillMaxWidth().background(bar).hdrInsets(d).padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackBtn(d)
            if (!d.canGoUp) Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                TitleText(d, MaterialTheme.typography.titleMedium)
                CountLine(d)
            }
            Surface(shape = CircleShape, color = cs.secondaryContainer) {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { SearchBtn(d); RootBtn(d); d.menu() }
            }
        }

        HeaderStyle.K -> Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().background(if (d.rootMode) cs.errorContainer else cs.primaryContainer).hdrInsets(d).padding(horizontal = 16.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (d.rootMode) "ROOT access" else tr("Internal storage", "التخزين الداخلي"),
                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = if (d.rootMode) cs.error else cs.onPrimaryContainer, fontWeight = FontWeight.Medium,
                )
                if (storage != null) Text("${hdrGb(storage.second)} / ${hdrGb(storage.first)}", style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer)
            }
            Row(Modifier.fillMaxWidth().background(cs.surface).height(56.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackBtn(d)
                if (!d.canGoUp) Spacer(Modifier.width(16.dp))
                TitleText(d, MaterialTheme.typography.titleMedium, Modifier.weight(1f))
                SearchBtn(d); RootBtn(d); d.menu()
            }
        }

        HeaderStyle.L -> Box(Modifier.fillMaxWidth().background(cs.surface).hdrInsets(d).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = if (d.rootMode) cs.errorContainer.copy(alpha = 0.6f) else cs.surfaceContainer) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BackBtn(d)
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Folder, null, tint = cs.onPrimaryContainer)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { TitleText(d, MaterialTheme.typography.titleMedium); CountLine(d) }
                        SearchBtn(d); d.menu()
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HChip(d.sortLabel, cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.SwapVert, d.onSort)
                        HChip(
                            if (d.gridMode) tr("Grid", "شبكة") else tr("List", "قايمة"), cs.secondaryContainer, cs.onSecondaryContainer,
                            if (d.gridMode) Icons.Rounded.GridView else Icons.Rounded.ViewList, d.onGrid,
                        )
                        HChip("Root", if (d.rootMode) cs.error else cs.errorContainer, if (d.rootMode) cs.onError else cs.onErrorContainer, Icons.Rounded.AdminPanelSettings, d.onRoot)
                    }
                }
            }
        }
    }
}

/** Settings > Design > Top bar: a list with a small live drawing of each bar. */
@Composable
fun HeaderStyleDialog(vm: FilesViewModel, onDismiss: () -> Unit) {
    val demo = remember {
        HeaderData(
            title = "Download", rootMode = false, canGoUp = true, items = 24,
            onBack = {}, onSearch = {}, onRoot = {},
            menu = { IconButton(onClick = {}) { Icon(Icons.Rounded.MoreVert, tr("More options", "خيارات أكتر")) } },
            path = { Text("Internal › Download", style = androidx.compose.material3.MaterialTheme.typography.bodySmall) },
            sortLabel = "Name", preview = true,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Top bar", "الشريط العلوي")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStyle.offered.forEach { h ->
                    Column(
                        Modifier.fillMaxWidth().selectable(selected = vm.headerStyle == h.key, role = Role.RadioButton) { vm.headerStyle = h.key; vm.saveSettings(); onDismiss() },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = vm.headerStyle == h.key, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text((if (h == HeaderStyle.CLASSIC) "" else h.letter + " - ") + tr(h.en, h.ar), style = MaterialTheme.typography.bodyLarge)
                                Text(tr(h.noteEn, h.noteAr), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Box(
                            Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(12.dp)),
                        ) { ZileHeader(h, demo) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "إغلاق")) } },
    )
}

/** Settings row: shows the current top bar and opens the picker. */
@Composable
fun HeaderStyleRow(vm: FilesViewModel) {
    var open by remember { mutableStateOf(false) }
    if (open) HeaderStyleDialog(vm) { open = false }
    val h = HeaderStyle.of(vm.headerStyle)
    Column(Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Top bar", "الشريط العلوي"), style = MaterialTheme.typography.titleMedium)
        Text((if (h == HeaderStyle.CLASSIC) "" else h.letter + " - ") + tr(h.en, h.ar), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
