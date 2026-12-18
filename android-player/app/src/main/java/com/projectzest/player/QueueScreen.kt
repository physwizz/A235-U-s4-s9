package com.projectzest.player

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────────────────────── Queue ─────────────────────────

private data class QRow(val key: String, val track: Track)

/**
 * الطابور: سحب الصف يمين = Play next، شمال = حذف (المستخدم بيرجّعه بـ Undo من MainActivity)،
 * ومقبض ≡ في آخر الصف للسحب وإعادة الترتيب (التغيير بيتطبّق على الـ player لما تسيب إيدك).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(ui: PlayerUi, onBack: () -> Unit, onJump: (Int) -> Unit, onRemove: (Int) -> Unit, onMove: (Int, Int) -> Unit, onSave: () -> Unit = {}, onClear: () -> Unit = {}, onRemovePlayed: () -> Unit = {}, onShuffleRest: () -> Unit = {}, onPlayNext: (Int) -> Unit = {}, onToggle: () -> Unit = {}) {
    AuroraBackground(rememberArtTint(ui.current)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)) {
            var overflow by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.Rounded.ArrowBack, stringResource(R.string.back), Aurora.Sub) { onBack() }
                Column(Modifier.padding(start = 4.dp)) {
                    Text(stringResource(R.string.queue), color = Aurora.Text, fontSize = ZestSize.display, fontWeight = FontWeight.Bold)
                    QueueSubtitle(ui)
                }
                Spacer(Modifier.weight(1f))
                // تصميم A: مسح الطابور ظاهر، وباقي الأوامر في قايمة ⋮
                IconBtn(Icons.Rounded.ClearAll, stringResource(R.string.clear_queue), Aurora.Sub) { onClear() }
                Box {
                    IconBtn(Icons.Rounded.MoreVert, stringResource(R.string.more), Aurora.Sub) { overflow = true }
                    DropdownMenu(
                        expanded = overflow, onDismissRequest = { overflow = false },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                        containerColor = DockSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, AuroraTone.edge),
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.save_queue)) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) },
                            onClick = { overflow = false; onSave() },
                        )
                        if (!ui.shuffle && ui.queue.size - ui.index > 2) DropdownMenuItem(
                            text = { Text(stringResource(R.string.shuffle_rest)) },
                            leadingIcon = { Icon(Icons.Rounded.Shuffle, null) },
                            onClick = { overflow = false; onShuffleRest() },
                        )
                        if (!ui.shuffle && ui.index > 0) DropdownMenuItem(
                            text = { Text(stringResource(R.string.remove_played)) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistRemove, null) },
                            onClick = { overflow = false; onRemovePlayed() },
                        )
                    }
                }
            }
            val rows = remember(ui.queue) {
                val keys = queueKeys(ui.queue.map { it.id })
                ui.queue.mapIndexed { i, t -> QRow(keys[i], t) }
            }
            val latestRows by rememberUpdatedState(rows)
            val curKey = rows.getOrNull(ui.index)?.key
            // الطابور الطويل يفتح على الأغنية الحالية مش على أوله
            // أول صف ظاهر في القايمة: بعد الأغنية الحالية (من غير shuffle)، والكارت فوق بيعرض الحالية
            val base = queueUpcomingStart(ui.index, rows.size, ui.shuffle)
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = if (ui.shuffle) ui.index.coerceAtLeast(0) else 0)

            // حالة السحب: [drag] = ترتيب مؤقّت في الواجهة بس، و[dragTop] = مكان الصف المسحوب على الشاشة
            var drag by remember { mutableStateOf<List<QRow>?>(null) }
            var dragKey by remember { mutableStateOf<String?>(null) }
            var dragTop by remember { mutableFloatStateOf(0f) }
            val shown = drag ?: rows
            val density = LocalDensity.current
            val upLabel = stringResource(R.string.move_up)
            val downLabel = stringResource(R.string.move_down)
            val dragLabel = stringResource(R.string.drag_to_reorder)

            // لو الطابور اتغيّر من بره وإحنا بنسحب (مثلًا اتشال صف) نلغي السحب
            LaunchedEffect(rows) { if (drag?.size?.let { it != rows.size } == true) { drag = null; dragKey = null } }

            fun checkSwap() {
                val cur = drag ?: return
                val k = dragKey ?: return
                val infos = listState.layoutInfo.visibleItemsInfo
                val me = infos.firstOrNull { it.key == k } ?: return
                val from = cur.indexOfFirst { it.key == k }
                // لو الترتيب اتغيّر ولسه الـ layout ما اتحدّثش، نستنى الفريم الجاي
                if (from < 0 || me.index + base != from) return
                val center = dragTop + me.size / 2f
                val down = infos.filter { it.index + base > from && center >= it.offset + it.size / 2f }.maxByOrNull { it.index }
                val up = infos.filter { it.index + base < from && center <= it.offset + it.size / 2f }.minByOrNull { it.index }
                val to = (down?.index ?: up?.index ?: return) + base
                drag = reorderList(cur, from, to)
            }

            val dropHaptic = rememberHaptic()
            fun endDrag() {
                val list = drag
                val k = dragKey
                if (list != null && k != null) {
                    val from = latestRows.indexOfFirst { it.key == k }
                    val to = list.indexOfFirst { it.key == k }
                    if (from >= 0 && to >= 0 && from != to) onMove(from, to)
                    dropHaptic()
                }
                drag = null
                dragKey = null
            }

            // سكرول تلقائي لما الصف المسحوب يقرّب من أول/آخر القايمة
            LaunchedEffect(dragKey != null) {
                if (dragKey == null) return@LaunchedEffect
                val edge = with(density) { 72.dp.toPx() }
                val step = with(density) { 12.dp.toPx() }
                while (true) {
                    val lay = listState.layoutInfo
                    val me = lay.visibleItemsInfo.firstOrNull { it.key == dragKey }
                    if (me != null) {
                        val center = dragTop + me.size / 2f
                        val d = when {
                            center < lay.viewportStartOffset + edge -> -step
                            center > lay.viewportEndOffset - edge -> step
                            else -> 0f
                        }
                        if (d != 0f) listState.scrollBy(d)
                    }
                    checkSwap()
                    withFrameNanos { }
                }
            }

            if (shown.isEmpty()) {
                EmptyQueueState()
            }
            ui.current?.let { if (shown.isNotEmpty()) QueueNowCard(ui, it, onToggle) }
            if (shown.size > base) QueueNextHeader(ui)
            LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(shown.drop(base), key = { _, r -> r.key }) { li, r ->
                    val i = li + base
                    val t = r.track
                    val cur = r.key == curKey
                    val dragged = r.key == dragKey
                    // الـ state بيتصفّر لما حجم الطابور يتغيّر (بعد حذف أو Undo) عشان صف مكرّر ميفضلش "متشال" بالغلط
                    key(shown.size) {
                        val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                            val idx = latestRows.indexOfFirst { it.key == r.key }
                            when {
                                idx < 0 -> false
                                v == SwipeToDismissBoxValue.EndToStart -> { onRemove(idx); true }
                                v == SwipeToDismissBoxValue.StartToEnd -> { onPlayNext(idx); false }   // false = الصف يرجع مكانه
                                else -> false
                            }
                        })
                        SwipeToDismissBox(
                            state = swipe,
                            modifier = (if (dragged) {
                                Modifier.zIndex(1f).graphicsLayer {
                                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == r.key }
                                    translationY = if (info != null) dragTop - info.offset else 0f
                                    scaleX = 1.045f
                                    scaleY = 1.045f
                                }
                            } else Modifier.animateItem()).fillMaxWidth(),
                            enableDismissFromStartToEnd = !cur && drag == null,
                            enableDismissFromEndToStart = !cur && drag == null,
                            backgroundContent = {
                                val dir = swipe.dismissDirection
                                val bg = when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> Color(0xFF2E7D5B).copy(alpha = .72f) // أخضر لـ Play next
                                    SwipeToDismissBoxValue.EndToStart -> Color(0xFFE5484D).copy(alpha = .72f) // أحمر للحذف
                                    else -> Color.Transparent
                                }
                                Box(
                                    Modifier.fillMaxSize().clip(RoundedCornerShape(Aurora.rMd)).background(bg).padding(horizontal = 22.dp),
                                    contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                                ) {
                                    when (dir) {
                                        SwipeToDismissBoxValue.StartToEnd -> Icon(Icons.Rounded.PlaylistPlay, stringResource(R.string.play_next), tint = Aurora.Text, modifier = Modifier.size(26.dp))
                                        SwipeToDismissBoxValue.EndToStart -> Icon(Icons.Rounded.Delete, stringResource(R.string.remove_from_queue), tint = Aurora.Text, modifier = Modifier.size(26.dp))
                                        else -> {}
                                    }
                                }
                            },
                        ) {
                            val curTint by animateColorAsState(if (cur) Aurora.Accent.copy(alpha = .22f) else Color.Transparent, tween(280), label = "qcur")
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).background(if (dragged) DockSurface else curTint, RoundedCornerShape(Aurora.rMd))
                                    .graphicsLayer {
                                        alpha = if (!ui.shuffle && !cur && i < ui.index) 0.4f else 1f
                                        if (dragged) {
                                            shadowElevation = 12f
                                            shape = RoundedCornerShape(Aurora.rMd)
                                            clip = false
                                        }
                                    }
                                    .clickable { onJump(i) }
                                    .semantics {
                                        // بديل للسحب لمستخدمي TalkBack
                                        customActions = listOf(
                                            CustomAccessibilityAction(upLabel) { if (i > base) { onMove(i, i - 1); true } else false },
                                            CustomAccessibilityAction(downLabel) { if (i < latestRows.lastIndex) { onMove(i, i + 1); true } else false },
                                        )
                                    }
                                    .padding(start = 8.dp, end = 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                QueueRowInfo(t, cur)
                                // مقبض السحب لإعادة الترتيب
                                Box(
                                    Modifier.size(48.dp).pointerInput(r.key) {
                                        detectDragGestures(
                                            onDragStart = {
                                                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == r.key }
                                                if (info != null) {
                                                    drag = latestRows
                                                    dragKey = r.key
                                                    dragTop = info.offset.toFloat()
                                                }
                                            },
                                            onDragEnd = { endDrag() },
                                            onDragCancel = { endDrag() },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                if (dragKey == r.key) {
                                                    dragTop += amount.y
                                                    checkSwap()
                                                }
                                            },
                                        )
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.DragHandle, dragLabel, tint = Aurora.Sub, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
