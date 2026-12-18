package com.projectzest.admin.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "com.projectzest.admin"

/** Starts the app and scrolls the first screen; what ran becomes the baseline profile (mostly startup). */
@RunWith(AndroidJUnit4::class)
class ZestProfile {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = APP,
        includeInStartupProfile = true,
        profileBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            device.findObject(By.scrollable(true))?.let {
                it.setGestureMargin(device.displayWidth / 5)
                it.fling(Direction.DOWN)
                it.fling(Direction.UP)
            }
            device.waitForIdle()
        },
    )
}
