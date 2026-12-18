package com.projectzest.launcher.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * بيولّد Baseline Profile حقيقي من مسارات الاستخدام الأساسية للانشر:
 * بدء التشغيل ← الرئيسية ← سحب لفوق (الدروار) ← كتابة في البحث ← رجوع ← ضغطة طويلة (الإعدادات).
 * التشغيل: gradle -PzestProfile :macrobenchmark:connectedBenchmarkAndroidTest (محتاج جهاز/إيميوليتور).
 * الناتج: ملف *-baseline-prof.txt بيتنسخ لـ app/src/main/baseline-prof.txt (راجع .github/workflows/launcher-profile.yml).
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "com.projectzest.launcher", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        val d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val w = d.displayWidth
        val h = d.displayHeight

        // الدروار: سحب لفوق، وبعدين كتابة حرف في البحث (لو الكيبورد مش مفتوح تلقائياً)
        d.swipe(w / 2, (h * 0.80).toInt(), w / 2, (h * 0.25).toInt(), 24)
        d.waitForIdle()
        d.click(w / 2, (h * 0.12).toInt())
        d.waitForIdle()
        // رجوع: يمسح البحث/يقفل الدروار
        d.pressBack()
        d.pressBack()
        d.waitForIdle()

        // الإعدادات: ضغطة طويلة على فراغ في الرئيسية
        d.swipe(w / 2, (h * 0.55).toInt(), w / 2, (h * 0.55).toInt(), 90)
        d.waitForIdle()
        d.pressBack()
        d.waitForIdle()
    }
}
