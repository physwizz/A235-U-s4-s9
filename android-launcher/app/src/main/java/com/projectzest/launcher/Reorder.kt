package com.projectzest.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

private val ROW_H = 56.dp

/**
 * ترتيب المفضلة أو الدوك بالسحب: مسك أيقونة الـ≡ وسحب لفوق/تحت، والصف بيتبدل كل ما يعدّي نص صف.
 * الترتيب بيتحفظ لما تقفل الشاشة.
 */
@Composable
fun ReorderDialog(vm: LauncherViewModel, forDock: Boolean, onDismiss: () -> Unit) {
    val look = LocalLook.current
    val haptic = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { ROW_H.toPx() }
    val items = remember {
        mutableStateListOf<String>().also { l -> l.addAll((if (forDock) vm.dock else vm.favorites).filter { vm.byKey(it) != null }) }
    }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    fun finish() {
        if (forDock) vm.setDockOrder(items.toList()) else vm.setFavoritesOrder(items.toList())
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = { finish() },
        title = { Text(if (forDock) tr("ترتيب الدوك", "Reorder dock") else tr("ترتيب المفضلة", "Reorder favorites")) },
        text = {
            if (items.isEmpty()) {
                Text(tr("مفيش تطبيقات هنا لسه", "Nothing here yet"), color = look.p.onVariant)
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    items.toList().forEach { k ->
                        key(k) {
                            val isDrag = dragging == k
                            Row(
                                Modifier.fillMaxWidth().height(ROW_H).zIndex(if (isDrag) 1f else 0f)
                                    .graphicsLayer { translationY = if (isDrag) offset else 0f }
                                    .then(if (isDrag) Modifier.background(look.accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp)) else Modifier)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(k, 36.dp)
                                Text(vm.byKey(k)?.label ?: "", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(
                                    Icons.Outlined.DragHandle, tr("اسحب للترتيب", "Drag to reorder"), tint = look.p.onVariant,
                                    modifier = Modifier.size(44.dp).padding(10.dp).pointerInput(k) {
                                        detectDragGestures(
                                            onDragStart = { dragging = k; offset = 0f },
                                            onDragEnd = { dragging = null; offset = 0f },
                                            onDragCancel = { dragging = null; offset = 0f },
                                        ) { change, amount ->
                                            change.consume()
                                            offset += amount.y
                                            val i = items.indexOf(k)
                                            if (offset > rowPx / 2 && i in 0 until items.lastIndex) {
                                                items.add(i + 1, items.removeAt(i)); offset -= rowPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (offset < -rowPx / 2 && i > 0) {
                                                items.add(i - 1, items.removeAt(i)); offset += rowPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { finish() }) { Text(tr("تم", "Done")) } },
    )
}
