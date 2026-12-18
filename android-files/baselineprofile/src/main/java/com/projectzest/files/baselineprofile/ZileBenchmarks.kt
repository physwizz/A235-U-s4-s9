package com.projectzest.files.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "com.projectzest.files"

/**
 * What CI measures on every pull request (.github/workflows/files-benchmark.yml): cold start and scrolling a folder.
 * The numbers are compared with android-files/benchmark-limits.json by tools/check-benchmark.py; a test name here is a key there.
 * [CompilationMode.Partial] = the baseline profile is applied, like on a phone that installed the app from a store or from the APK.
 */
@RunWith(AndroidJUnit4::class)
class ZileBenchmarks {
    @get:Rule val rule = MacrobenchmarkRule()

    private fun MacrobenchmarkScope.prepare() {
        device.executeShellCommand("appops set $APP MANAGE_EXTERNAL_STORAGE allow")
        // "0..." sorts first, so the folder is on screen without searching for it (same trick as ZileProfile)
        device.executeShellCommand("mkdir -p /sdcard/0ZileBench")
        for (i in 1..80) device.executeShellCommand("touch /sdcard/0ZileBench/file$i.txt")
    }

    /** First-run tour: tap "Skip" if it is there. */
    private fun MacrobenchmarkScope.skipTour() {
        device.wait(Until.findObject(By.text("Skip")), 3_000)?.click()
        device.waitForIdle()
    }

    @Test
    fun startupCold() = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.COLD,
        iterations = 8,
        setupBlock = { prepare(); pressHome() },
    ) {
        startActivityAndWait()
    }

    @Test
    fun scrollFolder() = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM,
        iterations = 6,
        setupBlock = {
            prepare()
            pressHome()
            startActivityAndWait()
            skipTour()
            device.wait(Until.findObject(By.text("0ZileBench")), 5_000)?.click()
            device.waitForIdle()
        },
    ) {
        // a fling is the case that janks first: thumbnails, row animations and the floating dock hiding
        device.findObject(By.scrollable(true))?.let {
            it.setGestureMargin(device.displayWidth / 5)
            repeat(2) { _ -> it.fling(Direction.DOWN); device.waitForIdle() }
            repeat(2) { _ -> it.fling(Direction.UP); device.waitForIdle() }
        }
    }
}
