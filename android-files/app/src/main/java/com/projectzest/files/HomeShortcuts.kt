package com.projectzest.files

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.io.File

/** "Add to Home screen" for a file or a folder: a launcher shortcut that opens Zile on that path. */
object HomeShortcuts {
    const val ACTION = "com.projectzest.files.action.OPEN_PATH"
    const val EXTRA_OPEN_FILE = "open_file"

    /** The intent the launcher fires: open [path] (a folder is shown, a file is opened). */
    fun intentFor(ctx: Context, path: String, isFile: Boolean): Intent =
        Intent(ctx, MainActivity::class.java).setAction(ACTION).putExtra("path", path).putExtra(EXTRA_OPEN_FILE, isFile)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Asks the launcher to pin the shortcut. false = this launcher cannot pin shortcuts. */
    fun pin(ctx: Context, name: String, path: String, isFile: Boolean): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) return false
        val label = name.trim().ifEmpty { path.substringAfterLast('/').ifEmpty { "/" } }
        val info = ShortcutInfoCompat.Builder(ctx, "zile_" + path.hashCode())
            .setShortLabel(label.take(24)).setLongLabel(label)
            .setIcon(IconCompat.createWithBitmap(icon(isFile)))
            .setIntent(intentFor(ctx, path, isFile)).build()
        return ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
    }

    private var lastDynamic = ""

    /**
     * Long-press on the launcher icon: "last folder" and "last tool" (up to what the launcher allows).
     * Only rebuilt when one of the two changed, so calling it after every folder load costs nothing.
     */
    fun refreshDynamic(ctx: Context, lastFolder: String?, lastTool: String?) {
        val key = "$lastFolder|$lastTool"
        if (key == lastDynamic) return
        runCatching {
            val list = ArrayList<ShortcutInfoCompat>()
            if (lastFolder != null && java.io.File(lastFolder).isDirectory) {
                val label = lastFolder.substringAfterLast('/').ifEmpty { "/" }
                list.add(
                    ShortcutInfoCompat.Builder(ctx, "zile_last_folder")
                        .setShortLabel(label.take(24)).setLongLabel(tr("Last folder: ", "آخر مجلد: ") + label)
                        .setIcon(IconCompat.createWithBitmap(icon(false)))
                        .setIntent(intentFor(ctx, lastFolder, false)).build(),
                )
            }
            val sub = lastTool?.let { n -> runCatching { Sub.valueOf(n) }.getOrNull() }
            if (sub != null && sub != Sub.HUB) {
                val label = sub.name.lowercase().replaceFirstChar { it.uppercase() }
                list.add(
                    ShortcutInfoCompat.Builder(ctx, "zile_last_tool")
                        .setShortLabel(label.take(24)).setLongLabel(tr("Last tool: ", "آخر أداة: ") + label)
                        .setIcon(IconCompat.createWithBitmap(icon(true)))
                        .setIntent(
                            Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                                .putExtra(WidgetKit.EXTRA_TOOL, sub.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        ).build(),
                )
            }
            val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(ctx).coerceAtLeast(0)
            ShortcutManagerCompat.setDynamicShortcuts(ctx, list.take(max))
            lastDynamic = key
        }
    }

    /** A plain folder / page glyph on a blue tile (drawn here so no extra resources are needed). */
    fun icon(isFile: Boolean): Bitmap {
        val s = 192
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF2156AB.toInt()
        c.drawRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), 44f, 44f, p)
        p.color = 0xFFFFFFFF.toInt()
        if (isFile) {
            val path = Path().apply {
                moveTo(58f, 40f); lineTo(106f, 40f); lineTo(138f, 72f); lineTo(138f, 152f); lineTo(58f, 152f); close()
            }
            c.drawPath(path, p)
            p.color = 0xFF9DB9E8.toInt()
            c.drawPath(Path().apply { moveTo(106f, 40f); lineTo(106f, 72f); lineTo(138f, 72f); close() }, p)
        } else {
            c.drawRoundRect(RectF(40f, 56f, 98f, 78f), 8f, 8f, p)
            c.drawRoundRect(RectF(40f, 66f, 152f, 144f), 14f, 14f, p)
        }
        return bmp
    }
}

@Composable
private fun HomeSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

/** Settings block: unpin things from the home page, and manage the named folder / file shortcuts. */
@Composable
fun HomeCustomizeSettings(vm: FilesViewModel) {
    // edit: -2 = closed, -1 = new, >= 0 = index being edited
    var edit by remember { mutableStateOf(-2) }
    Text(tr("Home page", "الصفحة الرئيسية"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
    HomeSwitchRow(tr("Unpin internal storage", "إلغاء تثبيت التخزين الداخلي"), vm.unpinStorage) { vm.unpinStorage = it; vm.saveSettings() }
    HomeSwitchRow(tr("Unpin suggested folders (root quick folders)", "إلغاء تثبيت المجلدات المقترحة (مجلدات الروت السريعة)"), vm.unpinSuggested) { vm.unpinSuggested = it; vm.saveSettings() }
    HomeSwitchRow(tr("Unpin storage & download", "إلغاء تثبيت التخزين والتنزيلات"), vm.unpinPlaces) { vm.unpinPlaces = it; vm.saveSettings() }
    HomeSwitchRow(tr("Hide the quick places row (Storage, Downloads, / , /data ...)", "إخفاء صف الأماكن السريعة (التخزين، التنزيلات، / ، /data ...)"), vm.hidePlaceChips) { vm.hidePlaceChips = it; vm.saveSettings() }
    HomeSwitchRow(tr("Hide the file type row (All, Images, Video ...)", "إخفاء صف أنواع الملفات (الكل، صور، فيديو ...)"), vm.hideTypeChips) { vm.hideTypeChips = it; vm.saveSettings() }
    HorizontalDivider()
    Text(tr("My shortcuts", "اختصاراتي"), Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
    Text(
        tr("Named shortcuts to any folder or file. They show on the home page next to Storage and Downloads.", "اختصارات بأسماء لأي مجلد أو ملف. بتظهر في الصفحة الرئيسية جنب التخزين والتنزيلات."),
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    vm.homeLinks.forEachIndexed { i, (name, path) ->
        ListItem(
            headlineContent = { Text(name) },
            supportingContent = { Text(path, maxLines = 1) },
            trailingContent = {
                Row {
                    IconButton(onClick = { edit = i }) { Icon(Icons.Rounded.Edit, tr("Edit", "تعديل")) }
                    IconButton(onClick = { vm.removeHomeLink(i) }) { Icon(Icons.Rounded.Delete, tr("Delete", "حذف")) }
                }
            },
        )
    }
    TextButton(onClick = { edit = -1 }, Modifier.padding(horizontal = 8.dp)) {
        Icon(Icons.Rounded.Add, null)
        Spacer(Modifier.width(8.dp))
        Text(tr("Add shortcut", "إضافة اختصار"))
    }
    HorizontalDivider()

    if (edit >= -1) {
        val cur = vm.homeLinks.getOrNull(edit)
        var name by remember(edit) { mutableStateOf(cur?.first ?: "") }
        var path by remember(edit) { mutableStateOf(cur?.second ?: "") }
        AlertDialog(
            onDismissRequest = { edit = -2 },
            title = { Text(if (cur == null) tr("New shortcut", "اختصار جديد") else tr("Edit shortcut", "تعديل الاختصار")) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name", "الاسم")) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        path, { path = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Path, e.g. /sdcard/Download/1DM", "المسار، مثلًا /sdcard/Download/1DM")) },
                    )
                    TextButton(onClick = { path = vm.path }) { Text(tr("Use current folder", "استخدم المجلد الحالي")) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = path.trim().startsWith("/") && path.trim().length > 1,
                    onClick = { if (cur == null) vm.addHomeLink(name, path) else vm.updateHomeLink(edit, name, path); edit = -2 },
                ) { Text(tr("Save", "حفظ")) }
            },
            dismissButton = { TextButton(onClick = { edit = -2 }) { Text(tr("Cancel", "إلغاء")) } },
        )
    }
}
