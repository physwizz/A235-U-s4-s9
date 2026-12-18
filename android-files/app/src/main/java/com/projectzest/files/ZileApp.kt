package com.projectzest.files

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode

/**
 * Warms the preference files on a background thread while the process is still starting, so the ViewModel first
 * reads (dozens of keys, several lists) find them already loaded instead of reading the XML on the main thread.
 *
 * Debug builds also turn on StrictMode: disk or network work on the main thread and leaked closeables / activities
 * are written to logcat (filter: `StrictMode`) and the screen edge flashes red for a main-thread violation.
 * Release builds are not touched.
 */
class ZileApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) enableStrictMode()
        val ctx: Context = this
        Thread({
            // the first getAll() waits for the file to load: here, not on the UI thread
            runCatching { ctx.getSharedPreferences("state", Context.MODE_PRIVATE).all }
            runCatching { ctx.getSharedPreferences("comfort", Context.MODE_PRIVATE).all }
        }, "zile-prefs-warm").apply { isDaemon = true }.start()
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads().detectDiskWrites().detectNetwork().detectCustomSlowCalls()
                .penaltyLog().penaltyFlashScreen()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects().detectLeakedSqlLiteObjects().detectActivityLeaks()
                .detectFileUriExposure()
                .penaltyLog()
                .build(),
        )
    }
}
