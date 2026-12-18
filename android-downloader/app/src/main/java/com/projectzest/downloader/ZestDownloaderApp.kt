package com.projectzest.downloader

import android.app.Application
import kotlinx.coroutines.flow.first

class ZestDownloaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLog.installCrashHandler(this)
        // المحرّك أول حاجة: بيجهّز في thread خلفي بالتوازي مع باقي تجهيز التطبيق (السجل والجداول) بدل ما يستنّاهم
        Thread({ Engine.init(this) }, "engine-init").start()
        Downloads.init(this)
        SubscriptionStore.init(this)
        SubscriptionScheduler.schedule(this)
        EngineUpdateScheduler.schedule(this)
        // النسخة الاحتياطية مش مستعجلة: نسيب المحرّك يخلّص تجهيزه الأول (30 ثانية بالكتير) عشان منزاحمهوش على الجهاز الضعيف
        Thread({
            runCatching {
                kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withTimeoutOrNull(30_000) { Engine.state.first { it != Engine.State.LOADING } }
                }
            }
            runCatching { AutoBackup.run(this) }
        }, "auto-backup").start()
    }
}
