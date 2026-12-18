package com.projectzest.site

import android.app.Application
import java.io.File

class ZestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // must happen before the first request: the lazy OkHttp client reads this folder when it is built
        Http.cacheDir = File(cacheDir, "http")
        CrashLog.install(this)
    }
}
