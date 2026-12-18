package com.projectzest.launcher

import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.DialogWindowProvider

import androidx.compose.ui.window.Dialog
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FolderRows(vm: LauncherViewModel, cols: Int = vm.columns) {
    val look = LocalLook.current
    // مركز كل أيقونة فولدر على الشاشة، عشان لوحة الفولدر تتكبّر منها
    val centers = remember { HashMap<String, Offset>() }
    vm.folders.chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { f ->
                Column(
                    Modifier.weight(1f)
                        .onGloballyPositioned { c -> centers[f.name] = c.localToScreen(Offset(c.size.width / 2f, c.size.height / 2f)) }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { vm.openFolderOrigin = centers[f.name]; vm.openFolder = f.name }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val size = vm.iconSize.dp
                    // الدايرة محتاجة هامش أكبر عشان الأيقونات الصغيرة متتقصش
                    val pad = size * if (look.iconShape == 0) 0.18f else 0.11f
                    val gap = size * 0.06f
                    val mini = (size - pad * 2 - gap) / 2
                    val tone = look.youFolder
                    Column(
                        Modifier.size(size).glass(RoundedCornerShape(size * iconCorner(look.iconShape)), 0.14f)
                            .then(if (tone != null) Modifier.background(tone.copy(alpha = 0.42f)) else Modifier).padding(pad),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        f.keys.filter { it !in vm.hidden && vm.byKey(it) != null }.take(4).chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) { pair.forEach { AppIcon(it, mini) } }
                        }
                    }
                    if (vm.showLabels) {
                        Spacer(Modifier.height(5.dp))
                        Text(f.name, color = look.p.onBg, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                }
            }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val open = vm.folders.firstOrNull { it.name == vm.openFolder } ?: return
    FolderPanel(open, vm)
}

/** لوحة الفولدر بستايل اللانشر، وفيها تغيير الاسم. */
@Composable
private fun FolderPanel(folder: Folder, vm: LauncherViewModel) {
    val look = LocalLook.current
    var editing by remember(folder.name) { mutableStateOf(false) }
    var name by remember(folder.name) { mutableStateOf(folder.name) }
    var taken by remember(folder.name) { mutableStateOf(false) }
    var confirmDelete by remember(folder.name) { mutableStateOf(false) }
    val shape = RoundedCornerShape(28.dp)
    // الفولدر بيفتح بنطّة زنبركية خفيفة
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(if (shown) 1f else 0f, animationSpec = spring<Float>(dampingRatio = 0.78f, stiffness = 380f), label = "folderPop")
    // اللوحة بتتكبّر من مكان أيقونة الفولدر (نقطة الأصل بإحداثيات الشاشة، لأن الدايلوج نافذة لوحدها)
    var panelTopLeft by remember { mutableStateOf<Offset?>(null) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }
    val origin = vm.openFolderOrigin
    fun save() {
        if (vm.renameFolder(folder.name, name)) editing = false else taken = true
    }
    Dialog(onDismissRequest = { vm.openFolder = null }) {
        // بلور خلف الدايلوج (الرئيسية تتطمّس) على أندرويد ١٢+
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dialogWindow != null) {
                dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                dialogWindow.attributes = dialogWindow.attributes.also { it.blurBehindRadius = 28 }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .onGloballyPositioned { c -> panelTopLeft = c.localToScreen(Offset.Zero); panelSize = c.size }
                .graphicsLayer {
                    val o = origin
                    val tl = panelTopLeft
                    val ready = o != null && tl != null && panelSize.width > 0 && panelSize.height > 0
                    val from = if (ready) 0.2f else 0.86f
                    if (ready) {
                        transformOrigin = TransformOrigin(
                            ((o!!.x - tl!!.x) / panelSize.width).coerceIn(-0.5f, 1.5f),
                            ((o.y - tl.y) / panelSize.height).coerceIn(-0.5f, 1.5f),
                        )
                    }
                    val sc = from + (1f - from) * pop
                    scaleX = sc; scaleY = sc
                    alpha = (pop * 1.6f).coerceIn(0f, 1f)
                }
                .then(
                    if (look.glass == GLASS_LIQUID) Modifier.background(lerp(look.p.bg, Color.White, 0.06f), shape).glass(shape, 0.10f, 0.20f)
                    else if (!look.wallpaper) Modifier.clip(shape).background(look.surface()).border(1.dp, if (look.p.light) Color(0xFFBAE6FD) else Color.White.copy(alpha = 0.10f), shape)
                    else Modifier.clip(shape).background(lerp(look.p.bg, Color.White, 0.08f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape),
                )
                .then(look.youFolder?.let { Modifier.background(it.copy(alpha = 0.22f), shape) } ?: Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editing) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it; taken = false }, singleLine = true, isError = taken,
                        supportingText = if (taken) ({ Text(tr("اكتب اسم مش فاضي ومش مستخدم", "Use a name that isn't empty or taken")) }) else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { save() }) { Icon(Icons.Outlined.Check, tr("حفظ", "Save"), tint = look.accent) }
                } else {
                    Text(folder.name, color = look.p.onBg, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Edit, tr("تغيير اسم الفولدر", "Rename folder"), tint = look.p.onVariant) }
                }
            }
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                folder.keys.filter { it !in vm.hidden }.mapNotNull { vm.byKey(it) }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { AppCell(it, vm, Modifier.weight(1f), showLabel = true, onLaunched = { vm.openFolder = null }) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { if (confirmDelete) vm.deleteFolder(folder.name) else confirmDelete = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(if (confirmDelete) tr("اضغط تاني للحذف", "Tap again to delete") else tr("حذف الفولدر", "Delete folder")) }
                TextButton(onClick = { vm.openFolder = null }) { Text(tr("إغلاق", "Close")) }
            }
        }
    }
}

@Composable
fun AddToFolderDialog(key: String, vm: LauncherViewModel, dismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("أضف إلى فولدر", "Add to folder")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                vm.folders.forEach { f -> TextButton(onClick = { vm.putInFolder(f.name, key); dismiss() }) { Text(f.name) } }
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("فولدر جديد", "New folder")) })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { vm.putInFolder(name, key); dismiss() }) { Text(tr("إضافة", "Add")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("إلغاء", "Cancel")) } },
    )
}
