package com.projectzest.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Dock
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** بيفتح اختيار الخلفية بتاع النظام (لو مفيش، مفيش حاجة بتحصل). */
fun openWallpaperPicker(ctx: Context) {
    try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}

/**
 * وضع التعديل بتاع One UI (ضغطة طويلة على فراغ في الرئيسية): صفحة الرئيسية مصغّرة في كارت شفاف،
 * وتحتها أزرار: الخلفية، ترتيب المفضلة، ترتيب الدوك، الإعدادات. ضغطة على الكارت = ترتيب المفضلة، وعلى الفراغ = خروج.
 */
@Composable
fun OneUiEditMode(vm: LauncherViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var reorder by remember { mutableIntStateOf(0) } // 0 = مقفول، 1 = المفضلة، 2 = الدوك
    if (reorder != 0) ReorderDialog(vm, forDock = reorder == 2) { reorder = 0 }
    val cols = vm.homeCols.coerceAtLeast(1)
    val apps = vm.favorites.mapNotNull { vm.byKey(it) }.take(cols * vm.favRows)
    Column(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f))
            .pointerInput(Unit) { detectTapGestures { vm.editOpen = false } }
            .windowInsetsPadding(WindowInsets.systemBars),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // علامة صفحة الرئيسية (فوق الكارت)
        Box(Modifier.fillMaxWidth().height(72.dp).padding(start = 52.dp), contentAlignment = Alignment.CenterStart) {
            Icon(Icons.Filled.Home, tr("الصفحة الرئيسية", "Home page"), tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Box(
            Modifier.weight(1f).fillMaxWidth(0.76f).clip(RoundedCornerShape(32.dp)).background(Color.White.copy(alpha = 0.28f))
                .pointerInput(Unit) { detectTapGestures { reorder = 1 } }
                .padding(horizontal = 10.dp, vertical = 16.dp),
        ) {
            Column {
                apps.chunked(cols).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            Column(Modifier.weight(1f).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                AppIcon(app.key, 40.dp)
                                Text(app.label, color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Icon(Icons.Filled.Home, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            EditAction(Icons.Outlined.Wallpaper, tr("الخلفية والستايل", "Wallpaper and style"), Modifier.weight(1f)) { openWallpaperPicker(ctx) }
            EditAction(Icons.Outlined.Reorder, tr("ترتيب المفضلة", "Reorder favorites"), Modifier.weight(1f)) { reorder = 1 }
            EditAction(Icons.Outlined.Dock, tr("ترتيب الدوك", "Reorder dock"), Modifier.weight(1f)) { reorder = 2 }
            EditAction(Icons.Outlined.Settings, tr("الإعدادات", "Settings"), Modifier.weight(1f)) { vm.editOpen = false; vm.settingsOpen = true }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun EditAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}
