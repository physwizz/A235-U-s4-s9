package com.projectzest.downloader

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * بيشتغل على جهاز أو محاكي (gradle :app:connectedDebugAndroidTest، أو workflow "Build Zest Downloader APK" ← Run workflow).
 * اختبارات الوحدة بتغطي المنطق بس؛ ده الحارس الرخيص لإن التطبيق بيقوم، وبيعيش لإعادة الإنشاء، والمحرّك بيخرج من LOADING.
 */
@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @Test fun the_app_starts_and_survives_recreation() {
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            sc.onActivity { assertFalse(it.isFinishing) }
            sc.recreate()
            sc.onActivity { assertFalse(it.isFinishing) }
        }
    }

    /** أول تشغيل بيفك Python وyt-dlp وFFmpeg (ممكن دقيقة+ على جهاز بطيء). */
    private fun settledState(): Engine.State = runBlocking {
        withTimeout(240_000) { Engine.state.first { it != Engine.State.LOADING } }
    }

    @Test fun the_engine_leaves_the_loading_state() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val state = settledState()
            assertNotEquals("engine stuck: ${Engine.initError}", Engine.State.LOADING, state)
        }
    }

    /** مكتبات yt-dlp متضمّنة لـ arm بس (build.gradle.kts بيشيل x86)، فعلى محاكي x86 المحرّك بيفشل وده متوقّع. */
    @Test fun the_engine_is_ready_on_arm_devices() {
        assumeTrue(android.os.Build.SUPPORTED_ABIS.any { it.startsWith("arm") })
        ActivityScenario.launch(MainActivity::class.java).use {
            assertEquals("engine failed: ${Engine.initError}", Engine.State.READY, settledState())
        }
    }
}
