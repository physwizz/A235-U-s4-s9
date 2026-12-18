package com.projectzest.player

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** بيشتغل على جهاز/emulator: التطبيق لازم يفتح ويستقر ويتحمّل إعادة إنشاء الـ activity (زي التدوير) من غير ما يقع. */
@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    // الصلاحيات قبل فتح الـ activity عشان نافذة الطلب ما تقفش الاختبار
    @get:Rule(order = 0) val perms: GrantPermissionRule = GrantPermissionRule.grant(
        *buildList {
            add(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray(),
    )

    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    @Test fun the_app_starts_and_settles() {
        rule.waitForIdle()
        assertFalse(rule.activity.isFinishing)
    }

    @Test fun the_activity_survives_recreation() {
        rule.waitForIdle()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertFalse(rule.activity.isFinishing)
    }
}
