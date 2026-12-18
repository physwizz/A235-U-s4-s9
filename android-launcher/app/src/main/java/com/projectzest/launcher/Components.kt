package com.projectzest.launcher

import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Activity
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.PushPin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** أيقونة صغيرة جنب نص (بدل الإيموجي)، وبتاخد نفس لون النص. */
@Composable
fun IconText(icon: ImageVector, text: String, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Text(text, color = color, fontSize = fontSize)
    }
}

/** نسبة استدارة الأيقونة حسب الشكل المختار (نفسها للتطبيقات والفولدرات). */
fun iconCorner(shape: Int): Float = when (shape) { 0 -> 0.5f; 2 -> 0.14f; else -> 0.28f }

/** أيقونة تطبيق (بتتحمل في الخلفية وبتتخزن في الكاش). */
@Composable
fun AppIcon(key: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val look = LocalLook.current
    val tint = if ((look.themedIcons || look.youIcon != null) && Build.VERSION.SDK_INT >= 33) (look.youIcon ?: look.accent).toArgb() else 0
    val rev = IconRev.rev
    val img by produceState<ImageBitmap?>(IconCache.peek(key, tint), key, tint, rev) {
        value = IconCache.peek(key, tint) ?: withContext(Dispatchers.Default) { IconCache.load(ctx, key, tint) }
    }
    val shape = RoundedCornerShape(size * iconCorner(look.iconShape))
    val finish = if (look.glass == GLASS_LIQUID) Modifier.liquidIconFinish(shape, look.glassLevel) else Modifier
    Box(modifier.size(size).clip(shape).then(finish)) {
        img?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** خلية تطبيق: ضغطة = فتح، ضغطة طويلة = قايمة (رئيسية/دوك/إخفاء/معلومات/إزالة). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCell(
    app: AppEntry,
    vm: LauncherViewModel,
    modifier: Modifier = Modifier,
    iconSize: Dp = vm.iconSize.dp,
    showLabel: Boolean = vm.showLabels,
    onLaunched: () -> Unit = {},
    swipeMenu: Boolean = false,
    /** لو موجود، بيتعرض بدل الأيقونة والاسم (للتخطيط النصّي) والقايمة بتفضل شغالة. */
    content: (@Composable (AppEntry) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // في Liquid الضغطة بترجع بنطّة زنبركية خفيفة (إحساس سايل)
    val liquidFeel = look.glass == GLASS_LIQUID
    // الضغطة كمان بتخفّت الأيقونة شوية (إحساس لمس واضح)
    val pressAlpha by animateFloatAsState(if (pressed) 0.78f else 1f, animationSpec = androidx.compose.animation.core.tween(90), label = "pressAlpha")
    val scale by animateFloatAsState(
        if (pressed) (if (liquidFeel) 0.90f else 0.92f) else 1f,
        animationSpec = if (liquidFeel) spring<Float>(dampingRatio = 0.45f, stiffness = 380f) else spring<Float>(),
        label = "press",
    )
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale; alpha = pressAlpha }.clip(RoundedCornerShape(16.dp))
                .semantics { contentDescription = app.label }
                // سحب لفوق على الأيقونة = قايمتها (اختياري من الإعدادات). التحرّك البسيط مش بيتحسب، فالضغطة العادية شغالة
                .then(
                    if (!swipeMenu) Modifier else Modifier.pointerInput(app.key) {
                        val need = 36.dp.toPx()
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                if (total < -need && !vm.locked) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }
                                total = 0f
                            },
                            onDragCancel = { total = 0f },
                        ) { change, dy -> total += dy; change.consume() }
                    },
                )
                .combinedClickable(
                    interactionSource = src, indication = LocalIndication.current,
                    onClick = { launchApp(ctx, app.key); vm.recordLaunch(app.key); onLaunched() },
                    onLongClick = {
                        if (vm.locked) Toast.makeText(ctx, tr("الترتيب مقفول، افتحه من الإعدادات", "Layout is locked, unlock in settings"), Toast.LENGTH_SHORT).show()
                        else { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }
                    },
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (content != null) content(app) else Box {
                AppIcon(app.key, iconSize)
                val n = Dots.counts[app.pkg] ?: 0
                if (n > 0) {
                    val t = badgeText(n)
                    if (t == null) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(look.accent))
                    else Box(Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp)).background(look.accent).padding(horizontal = 4.dp, vertical = 1.dp)) {
                        Text(t, color = Color.White, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
            if (content == null && showLabel) {
                Spacer(Modifier.height(5.dp))
                Text(
                    app.label, color = look.p.onBg, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 2.dp),
                    // على خلفية الجهاز: ظل خفيف عشان الاسم يبان على أي صورة
                    style = if (look.wallpaper) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)) else androidx.compose.ui.text.TextStyle.Default,
                )
            }
        }
        AppMenu(menu, { menu = false }, app, vm, { renaming = true }) { adding = true }
        if (renaming) RenameDialog(app, vm) { renaming = false }
        if (adding) AddToFolderDialog(app.key, vm) { adding = false }
    }
}

@Composable
private fun AppMenu(open: Boolean, dismiss: () -> Unit, app: AppEntry, vm: LauncherViewModel, onRename: () -> Unit, onAddToFolder: () -> Unit) {
    val ctx = LocalContext.current
    val isFav = app.key in vm.favorites
    val isDock = app.key in vm.dock
    val look = LocalLook.current
    var more by remember(open) { mutableStateOf(false) }
    val shortcuts = remember(open) { if (open) shortcutsFor(ctx, app.pkg) else emptyList() }
    DropdownMenu(expanded = open, onDismissRequest = dismiss) {
        shortcuts.forEach { s ->
            val pin = Pin(app.pkg, s.id, (s.shortLabel ?: s.longLabel ?: "").toString())
            val pinned = vm.pins.any { it.pkg == pin.pkg && it.id == pin.id }
            DropdownMenuItem(
                text = { Text(pin.label) },
                // أيقونة الدبوس: تثبيت الاختصار في الرئيسية (ضغطة طويلة عليه هناك تشيله)
                trailingIcon = {
                    Icon(
                        Icons.Outlined.PushPin, tr("تثبيت في الرئيسية", "Pin to home"),
                        tint = if (pinned) look.accent else look.p.onVariant,
                        modifier = Modifier.clip(CircleShape).clickable {
                            if (!vm.togglePin(pin)) Toast.makeText(ctx, tr("الحد الأقصى ٨ اختصارات", "Max 8 pinned shortcuts"), Toast.LENGTH_SHORT).show()
                            dismiss()
                        }.padding(6.dp),
                    )
                },
                onClick = { startShortcut(ctx, s); dismiss() },
            )
        }
        DropdownMenuItem(
            text = { Text(if (isFav) tr("شيل من الرئيسية", "Remove from home") else tr("ثبّت في الرئيسية", "Pin to home")) },
            leadingIcon = { Icon(if (isFav) Icons.Outlined.Star else Icons.Outlined.StarBorder, null) },
            onClick = { if (!vm.toggleFavorite(app.key)) toastHomeFull(ctx); dismiss() },
        )
        DropdownMenuItem(
            text = { Text(if (isDock) tr("شيل من الدوك", "Remove from dock") else tr("حطه في الدوك", "Add to dock")) },
            leadingIcon = { Icon(Icons.Outlined.Apps, null) },
            onClick = { if (!vm.toggleDock(app.key)) toastDockFull(ctx); dismiss() },
        )
        val inFolder = vm.folders.any { app.key in it.keys }
        DropdownMenuItem(
            text = { Text(if (inFolder) tr("شيل من الفولدر", "Remove from folder") else tr("أضف إلى فولدر", "Add to folder")) },
            onClick = { if (inFolder) vm.takeFromFolder(app.key) else onAddToFolder(); dismiss() },
        )
        DropdownMenuItem(
            text = { Text(tr("معلومات التطبيق", "App info")) },
            leadingIcon = { Icon(Icons.Outlined.Info, null) },
            onClick = { openAppInfo(ctx, app.pkg); dismiss() },
        )
        DropdownMenuItem(
            text = { Text(tr("إزالة", "Uninstall")) },
            leadingIcon = { Icon(Icons.Outlined.Delete, null) },
            onClick = { uninstallApp(ctx, app.pkg); dismiss() },
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(if (more) tr("أقل", "Less") else tr("المزيد", "More")) },
            leadingIcon = { Icon(if (more) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null) },
            onClick = { more = !more },
        )
        if (more) {
            if (isFav) {
                DropdownMenuItem(text = { Text(tr("قدّم في الرئيسية", "Move earlier on home")) }, onClick = { vm.moveFavorite(app.key, -1); dismiss() })
                DropdownMenuItem(text = { Text(tr("أخّر في الرئيسية", "Move later on home")) }, onClick = { vm.moveFavorite(app.key, 1); dismiss() })
            }
            if (isDock) {
                DropdownMenuItem(text = { Text(tr("قدّم في الدوك", "Move earlier in dock")) }, onClick = { vm.moveDock(app.key, -1); dismiss() })
                DropdownMenuItem(text = { Text(tr("أخّر في الدوك", "Move later in dock")) }, onClick = { vm.moveDock(app.key, 1); dismiss() })
            }
            DropdownMenuItem(
                text = { Text(if (app.key in vm.focus) tr("شيل من المشتتات", "Not distracting") else tr("علّمه كمشتت", "Mark as distracting")) },
                onClick = { vm.toggleFocusApp(app.key); dismiss() },
            )
            DropdownMenuItem(text = { Text(tr("تغيير الاسم", "Rename")) }, onClick = { onRename(); dismiss() })
            DropdownMenuItem(text = { Text(tr("تغيير الأيقونة (من صورة)", "Change icon (from image)")) }, onClick = { vm.iconPicker?.invoke(app.key); dismiss() })
            if (IconCache.hasCustom(ctx, app.key)) {
                DropdownMenuItem(text = { Text(tr("الأيقونة الأصلية", "Original icon")) }, onClick = { IconCache.removeCustom(ctx, app.key); IconRev.rev++; dismiss() })
            }
            DropdownMenuItem(
                text = { Text(if (app.key in vm.hidden) tr("إظهار", "Unhide") else tr("إخفاء", "Hide")) },
                leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null) },
                onClick = { vm.toggleHidden(app.key); dismiss() },
            )
            DropdownMenuItem(text = { Text(tr("مشاركة", "Share")) }, onClick = { shareApp(ctx, app); dismiss() })
        }
    }
}


@Composable
private fun RenameDialog(app: AppEntry, vm: LauncherViewModel, dismiss: () -> Unit) {
    var name by remember { mutableStateOf(app.label) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("تغيير الاسم", "Rename")) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { vm.rename(app.key, name); dismiss() }) { Text(tr("حفظ", "Save")) } },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.rename(app.key, ""); dismiss() }) { Text(tr("الاسم الأصلي", "Original name")) }
                TextButton(onClick = dismiss) { Text(tr("إلغاء", "Cancel")) }
            }
        },
    )
}

/** بيرجّع دالة تفتح تأكيد قفل الشاشة؛ لو نجح، vm.hiddenUnlocked بيبقى true لحد ما الدروار/الإعدادات يتقفلوا. */
@Composable
fun rememberUnlockHidden(vm: LauncherViewModel): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) vm.hiddenUnlocked = true
    }
    return {
        val i = credentialIntent(ctx)
        // البصمة (أندرويد ١١+): لو شغالة ومسجّلة نستخدمها، وفيها بديل PIN/النمط جوه نفس النافذة
        if (Build.VERSION.SDK_INT >= 30 && vm.biometric && biometricAvailable(ctx)) promptBiometric(ctx) { vm.hiddenUnlocked = true }
        else if (i == null) Toast.makeText(ctx, tr("فعّل قفل الشاشة الأول", "Set a screen lock first"), Toast.LENGTH_SHORT).show()
        else runCatching { launcher.launch(i) }
    }
}
