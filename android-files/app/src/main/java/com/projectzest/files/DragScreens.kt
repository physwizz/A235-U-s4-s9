package com.projectzest.files

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.DragAndDropSourceScope
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.platform.LocalContext

/**
 * Press and hold a row: it gets selected exactly as before. Keep holding and move the finger: the file (or every
 * selected file) lifts off and can be dropped into another app that is visible at the same time.
 *
 * The long press is NOT turned into a drag by itself, because it already selects; the drag starts only when the finger
 * moves past the touch slop after the long press.
 *
 * Everything the gesture needs is read through rememberUpdatedState and the lambdas are remembered: if the lambda
 * changed on recomposition (and selecting the row recomposes it) Compose would restart the gesture while the finger
 * is still down, and the drag would never start.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.fileDragOut(vm: FilesViewModel, item: FileItem, rows: () -> List<FileItem>): Modifier {
    if (Build.VERSION.SDK_INT < DragOut.MIN_SDK || item.isDir) return this
    val ctx = LocalContext.current
    val itemNow = rememberUpdatedState(item)
    val rowsNow = rememberUpdatedState(rows)
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val decoration = remember(tint) {
        val d: DrawScope.() -> Unit = { drawRoundRect(tint, cornerRadius = CornerRadius(24f, 24f)) }
        d
    }
    val gesture = remember {
        val g: suspend DragAndDropSourceScope.() -> Unit = {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                // finger is still down after the long press: wait for it to move, then lift the file off
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!change.pressed) return@awaitEachGesture
                    if ((change.position - held.position).getDistance() > viewConfiguration.touchSlop) break
                }
                when (val plan = DragOut.plan(itemNow.value, rowsNow.value(), vm.selected, vm.rootMode)) {
                    is DragOut.Plan.No -> vm.message = DragOut.reasonText(plan.reason)
                    is DragOut.Plan.Go -> {
                        val clip = DragOut.clipOf(ctx, plan.files, vm.rootMode)
                        if (clip == null) {
                            vm.message = tr("Could not prepare the file for dragging", "معرفتش أجهّز الملف للسحب")
                        } else {
                            // startTransfer returns Unit in this Compose version, so there is no "started" flag to check
                            startTransfer(DragAndDropTransferData(clip, flags = DragOut.FLAGS))
                        }
                    }
                }
            }
        }
        g
    }
    return this.dragAndDropSource(drawDragDecoration = decoration, block = gesture)
}
