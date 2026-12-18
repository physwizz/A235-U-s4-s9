package com.projectzest.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Big screens (tablets, unfolded foldables, DeX: 840dp wide or more, [Adaptive.Width.EXPANDED]): the file list on the left and the
 * details of the selected file on the right. Narrower windows get the list alone, exactly as before.
 */
@Composable
internal fun BrowserPane(vm: FilesViewModel, snackbar: SnackbarHostState) {
    val wide = Adaptive.widthClass(LocalConfiguration.current.screenWidthDp) == Adaptive.Width.EXPANDED
    if (!wide) { BrowserScreen(vm, snackbar); return }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(0.58f).fillMaxHeight()) { BrowserScreen(vm, snackbar) }
        VerticalDivider()
        Box(Modifier.weight(0.42f).fillMaxHeight().systemBarsPadding()) { DetailPane(vm) }
    }
}

/** What is selected: one item shows its details and quick actions, anything else shows the folder. */
@Composable
private fun DetailPane(vm: FilesViewModel) {
    val ctx = LocalContext.current
    val sel = vm.selected
    val rows = vm.visible
    val item = remember(sel, rows) { if (sel.size == 1) rows.firstOrNull { it.path == sel.first() } else null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (item != null) {
            FileIcon(item, vm.rootMode, 96.dp, canPreview = true)
            Text(item.name, style = MaterialTheme.typography.titleLarge)
            Mono(item.path, size = 11)
            Text(metaOf(item, ctx), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.showInfo(item) }) { Text(tr("Properties", "الخصائص")) }
                if (item.isDir) OutlinedButton(onClick = { vm.clearSelection(); vm.navigate(item.path) }) { Text(tr("Open", "افتح")) }
                else OutlinedButton(onClick = { vm.openWith(item) }) { Text(tr("Open with...", "افتح بواسطة...")) }
            }
        } else {
            Text(tr("Details", "التفاصيل"), style = MaterialTheme.typography.titleMedium)
            Mono(vm.path, size = 11)
            Text(
                if (sel.size > 1) tr("${sel.size} items selected", "${sel.size} عنصر محدد") else tr("${rows.size} items in this folder", "${rows.size} عنصر في المجلد"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                tr("Select a file (long press, or right click with a mouse) to see its details here. Shortcuts: Ctrl+C / X / V / A, F2 rename, Delete, Esc, F5 refresh, Alt+Up folder up.",
                    "اختار ملف (ضغطة طويلة، أو كليك يمين بالماوس) عشان تشوف تفاصيله هنا. الاختصارات: Ctrl+C / X / V / A، وF2 إعادة تسمية، وDelete، وEsc، وF5 تحديث، وAlt+Up مجلد أعلى."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
