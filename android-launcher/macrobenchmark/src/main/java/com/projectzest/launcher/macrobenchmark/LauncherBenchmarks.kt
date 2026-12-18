package com.projectzest.launcher.macrobenchmark

import android.content.Intent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.Metric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * قياس الأداء قبل/بعد بلور الأسطح الزجاجية. كل قياس ليه نسختين:
 * *WithBlur = اللانشر عادي، *NoBlur = اللانشر مبعوتله extra اسمه zest_no_blur فبيقفل كل البلور (BlurSwitch).
 * التشغيل: gradle -PzestProfile :macrobenchmark:connectedBenchmarkAndroidTest (جهاز حقيقي أندرويد ١٢+ أدق من الإيميوليتور).
 * قارن الأرقام: startupMs (وقت الفتح)، frameDurationCpuMs / frameOverrunMs (سلاسة السحب)، memory*Kb (الذاكرة).
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class LauncherBenchmarks {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private val pkg = "com.projectzest.launcher"

    private fun home(blur: Boolean) = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("zest_no_blur", !blur)

    private fun run(blur: Boolean, mode: StartupMode, metrics: List<Metric>, block: androidx.benchmark.macro.MacrobenchmarkScope.() -> Unit) =
        rule.measureRepeated(
            packageName = pkg, metrics = metrics, iterations = 8, startupMode = mode,
            compilationMode = CompilationMode.Partial(),
            setupBlock = { pressHome() },
        ) {
            startActivityAndWait(home(blur))
            block()
        }

    /** فتح قايمة التطبيقات وتمرير فيها ورجوع: بيمرّ على كل الأسطح الزجاجية. */
    private fun androidx.benchmark.macro.MacrobenchmarkScope.drawerRound() {
        val d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val w = d.displayWidth
        val h = d.displayHeight
        d.swipe(w / 2, (h * 0.80).toInt(), w / 2, (h * 0.25).toInt(), 24)
        d.waitForIdle()
        repeat(3) { d.swipe(w / 2, (h * 0.75).toInt(), w / 2, (h * 0.30).toInt(), 20); d.waitForIdle() }
        d.pressBack()
        d.waitForIdle()
    }

    @Test fun startupWithBlur() = run(true, StartupMode.COLD, listOf(StartupTimingMetric())) {}
    @Test fun startupNoBlur() = run(false, StartupMode.COLD, listOf(StartupTimingMetric())) {}

    @Test fun drawerFramesWithBlur() = run(true, StartupMode.WARM, listOf(FrameTimingMetric())) { drawerRound() }
    @Test fun drawerFramesNoBlur() = run(false, StartupMode.WARM, listOf(FrameTimingMetric())) { drawerRound() }

    @Test fun memoryWithBlur() = run(true, StartupMode.WARM, listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Last))) { drawerRound() }
    @Test fun memoryNoBlur() = run(false, StartupMode.WARM, listOf(MemoryUsageMetric(MemoryUsageMetric.Mode.Last))) { drawerRound() }
}
