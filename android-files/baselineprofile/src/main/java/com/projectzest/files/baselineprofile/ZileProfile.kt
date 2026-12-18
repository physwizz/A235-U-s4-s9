package com.projectzest.files.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "com.projectzest.files"

/** Starts the app, scrolls a folder, opens one and goes back; what ran becomes the baseline profile. */
@RunWith(AndroidJUnit4::class)
class ZileProfile {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = APP,
        includeInStartupProfile = true,
        profileBlock = {
            device.executeShellCommand("appops set $APP MANAGE_EXTERNAL_STORAGE allow")
            // "0..." sorts first, so the folder is on screen without searching for it
            device.executeShellCommand("mkdir -p /sdcard/0ZileProfile/inner")
            for (i in 1..40) device.executeShellCommand("touch /sdcard/0ZileProfile/file$i.txt")
            pressHome()
            startActivityAndWait()
            device.wait(Until.findObject(By.text("Skip")), 3_000)?.click() // first-run tour
            device.waitForIdle()
            device.wait(Until.findObject(By.text("0ZileProfile")), 5_000)?.let { folder ->
                folder.click()
                device.waitForIdle()
                device.findObject(By.scrollable(true))?.let {
                    it.setGestureMargin(device.displayWidth / 5)
                    it.fling(Direction.DOWN)
                    it.fling(Direction.UP)
                }
                // second visit: cached listing and the warm-up on touch
                device.wait(Until.findObject(By.text("inner")), 2_000)?.let { inner ->
                    inner.click()
                    device.waitForIdle()
                    device.pressBack()
                    device.waitForIdle()
                }
                device.pressBack()
                device.waitForIdle()
            }
            // home list scrolled once more (thumbnails, row animations)
            device.findObject(By.scrollable(true))?.let {
                it.setGestureMargin(device.displayWidth / 5)
                it.fling(Direction.DOWN)
                it.fling(Direction.UP)
            }
            device.waitForIdle()
        },
    )
}
