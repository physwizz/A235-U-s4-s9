package com.projectzest.files

import android.view.KeyEvent as AKey
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** Hardware keyboard shortcuts of the file list (DeX, tablets, Chromebooks). Plain key codes, so the table is testable on a JVM. */
object KeyMap {
    enum class Act { COPY, CUT, PASTE, SELECT_ALL, DELETE, RENAME, ESCAPE, REFRESH, NEW_FOLDER, UP }

    /**
     * Ctrl (or Cmd) + C / X / V / A, Ctrl+Shift+N new folder, Ctrl+R / F5 refresh, F2 rename, Delete, Esc, Alt+Up folder up.
     * Backspace is not mapped: in a text field it deletes a letter and must never delete files.
     */
    fun resolve(keyCode: Int, ctrl: Boolean, shift: Boolean, alt: Boolean): Act? = when {
        ctrl && !alt -> when (keyCode) {
            AKey.KEYCODE_C -> Act.COPY
            AKey.KEYCODE_X -> Act.CUT
            AKey.KEYCODE_V -> Act.PASTE
            AKey.KEYCODE_A -> Act.SELECT_ALL
            AKey.KEYCODE_R -> Act.REFRESH
            AKey.KEYCODE_N -> if (shift) Act.NEW_FOLDER else null
            else -> null
        }
        alt && !ctrl -> if (keyCode == AKey.KEYCODE_DPAD_UP) Act.UP else null
        else -> when (keyCode) {
            AKey.KEYCODE_FORWARD_DEL -> Act.DELETE
            AKey.KEYCODE_F2 -> Act.RENAME
            AKey.KEYCODE_F5 -> Act.REFRESH
            AKey.KEYCODE_ESCAPE -> Act.ESCAPE
            else -> null
        }
    }
}

/**
 * Receives the shortcuts of [KeyMap] when a key goes up through the tree unused: a focused text field takes its own
 * Ctrl+A / Ctrl+C / Delete first, so typing in the search box never copies or deletes files. [onAction] returns true when it used the key.
 */
fun Modifier.deskKeys(onAction: (KeyMap.Act) -> Boolean): Modifier = onKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown) false
    else KeyMap.resolve(e.nativeKeyEvent.keyCode, e.isCtrlPressed || e.isMetaPressed, e.isShiftPressed, e.isAltPressed)?.let(onAction) ?: false
}

/** Mouse right click (secondary button). The press is consumed so the row does not also get a normal click. */
fun Modifier.onSecondaryClick(action: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(action)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                    e.changes.forEach { it.consume() }
                    current()
                }
            }
        }
    }
}
