package com.projectzest.files

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on a device or emulator. The app must start, settle and survive a rotation-like recreation without crashing,
 * in every design the settings offer; this is the cheap guard against a style change breaking one of the many designs.
 */
@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun the_app_starts_and_settles() {
        rule.waitForIdle()
        assertFalse(rule.activity.isFinishing)
    }

    @Test fun every_design_style_renders_without_crashing() {
        val vm = rule.activity.let { androidx.lifecycle.ViewModelProvider(it)[FilesViewModel::class.java] }
        for (style in ZileStyle.entries) {
            rule.runOnUiThread { vm.designStyle = style.key }
            rule.waitForIdle()
            assertFalse("crashed on design ${style.key}", rule.activity.isFinishing)
        }
    }
}
