package com.projectzest.files

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/** Pinch / pan / double-tap zoom state of one picture or page (used by the image, PDF and comic viewers). */
@Stable
internal class ZoomState(private val maxScale: Float = 5f) {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    /** Sharpness the content should be drawn at (1..3); updated when a gesture ends, so pages are not re-rendered while pinching. */
    var level by mutableIntStateOf(1)
    val zoomed: Boolean get() = scale > 1.01f

    fun reset() { scale = 1f; offset = Offset.Zero; level = 1 }

    /** [centroid] is relative to the centre of the view (the layer scales around its centre). */
    fun apply(zoom: Float, centroid: Offset, pan: Offset, size: IntSize) {
        val ns = (scale * zoom).coerceIn(1f, maxScale)
        val z = ns / scale
        val moved = centroid - (centroid - offset) * z + pan
        scale = ns
        val mx = size.width * (ns - 1f) / 2f
        val my = size.height * (ns - 1f) / 2f
        offset = Offset(moved.x.coerceIn(-mx, mx), moved.y.coerceIn(-my, my))
    }

    fun settle() { level = kotlin.math.ceil(scale.toDouble()).toInt().coerceIn(1, 3) }
}

/**
 * Pinch to zoom, drag to move while zoomed, double tap to zoom in / back to normal.
 * At normal size a single finger is left alone, so a pager or list around it still scrolls.
 * [onScrollY] (optional): while zoomed, vertical drags go to the list behind the page instead of moving the picture.
 */
internal fun Modifier.zoomable(z: ZoomState, onScrollY: ((Float) -> Unit)? = null): Modifier = this
    .clipToBounds()
    .pointerInput(z) {
        detectTapGestures(onDoubleTap = { p ->
            if (z.zoomed) z.reset()
            else {
                z.apply(2.5f, p - Offset(size.width / 2f, size.height / 2f), Offset.Zero, size)
                z.settle()
            }
        })
    }
    .pointerInput(z, onScrollY) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            do {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = ev.changes.count { it.pressed }
                if (fingers >= 2 || z.zoomed) {
                    val zoom = ev.calculateZoom()
                    val pan = ev.calculatePan()
                    if (zoom != 1f || pan != Offset.Zero) {
                        val centroid = ev.calculateCentroid(useCurrent = false) - Offset(size.width / 2f, size.height / 2f)
                        z.apply(zoom, centroid, if (onScrollY != null) Offset(pan.x, 0f) else pan, size)
                        if (onScrollY != null && z.zoomed) onScrollY(-pan.y / z.scale)
                        ev.changes.forEach { if (it.pressed && it.position != it.previousPosition) it.consume() }
                    }
                }
            } while (ev.changes.any { it.pressed })
            z.settle()
        }
    }
    .graphicsLayer {
        scaleX = z.scale
        scaleY = z.scale
        translationX = z.offset.x
        translationY = z.offset.y
    }
