package com.projectzest.files

import android.view.KeyEvent as K
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyMapTest {
    private fun r(code: Int, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) = KeyMap.resolve(code, ctrl, shift, alt)

    @Test fun ctrl_letters() {
        assertEquals(KeyMap.Act.COPY, r(K.KEYCODE_C, ctrl = true))
        assertEquals(KeyMap.Act.CUT, r(K.KEYCODE_X, ctrl = true))
        assertEquals(KeyMap.Act.PASTE, r(K.KEYCODE_V, ctrl = true))
        assertEquals(KeyMap.Act.SELECT_ALL, r(K.KEYCODE_A, ctrl = true))
        assertEquals(KeyMap.Act.REFRESH, r(K.KEYCODE_R, ctrl = true))
    }

    @Test fun plain_letters_do_nothing() {
        assertNull(r(K.KEYCODE_C)); assertNull(r(K.KEYCODE_A)); assertNull(r(K.KEYCODE_V))
    }

    @Test fun new_folder_needs_shift() {
        assertNull(r(K.KEYCODE_N, ctrl = true))
        assertEquals(KeyMap.Act.NEW_FOLDER, r(K.KEYCODE_N, ctrl = true, shift = true))
    }

    @Test fun function_and_delete_keys() {
        assertEquals(KeyMap.Act.RENAME, r(K.KEYCODE_F2))
        assertEquals(KeyMap.Act.REFRESH, r(K.KEYCODE_F5))
        assertEquals(KeyMap.Act.DELETE, r(K.KEYCODE_FORWARD_DEL))
        assertEquals(KeyMap.Act.ESCAPE, r(K.KEYCODE_ESCAPE))
    }

    @Test fun backspace_never_deletes_files() {
        assertNull(r(K.KEYCODE_DEL)); assertNull(r(K.KEYCODE_DEL, ctrl = true))
    }

    @Test fun alt_up_goes_to_the_parent_folder() {
        assertEquals(KeyMap.Act.UP, r(K.KEYCODE_DPAD_UP, alt = true))
        assertNull(r(K.KEYCODE_DPAD_UP))
    }

    @Test fun ctrl_alt_combinations_are_left_alone() {
        assertNull(r(K.KEYCODE_C, ctrl = true, alt = true))
    }
}
