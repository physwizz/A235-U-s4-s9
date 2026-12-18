package com.projectzest.site

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

const val CH_VERSIONS = "versions"
const val CH_CHAT = "chat"

fun ensureChannels(ctx: Context) {
    if (Build.VERSION.SDK_INT < 26) return
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CH_VERSIONS, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
    nm.createNotificationChannel(NotificationChannel(CH_CHAT, ctx.getString(R.string.nav_chat), NotificationManager.IMPORTANCE_DEFAULT))
}

fun canNotify(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** Checks the Worker's /latest in the background (no Google services needed) and notifies when it changes. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val sp = Settings.get(applicationContext)
        if (!sp.getBoolean("alerts", false)) return Result.success()
        val device = sp.getString("device", "") ?: ""
        return when (val r = Api.latest(device)) {
            is Res.Err -> Result.retry()
            is Res.Ok -> {
                val v = r.value
                if (v != null) {
                    val key = v.first + "|" + v.second
                    val seen = sp.getString("lastSeen", null)
                    sp.edit().putString("lastSeen", key).apply()
                    // the first run only records the current build; later changes notify
                    if (seen != null && seen != key && canNotify(applicationContext)) notify(v.first, v.second)
                }
                Result.success()
            }
        }
    }

    private fun notify(name: String, info: String) {
        val ctx = applicationContext
        ensureChannels(ctx)
        // tapping the notification opens the Download screen
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("dest", "Download"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = listOf(name, info).filter { it.isNotEmpty() }.joinToString(" · ")
        val n = NotificationCompat.Builder(ctx, CH_VERSIONS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(ctx.getString(R.string.notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(open).build()
        try { NotificationManagerCompat.from(ctx).notify(1001, n) } catch (_: SecurityException) { }
    }
}

object UpdateScheduler {
    fun sync(ctx: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) { wm.cancelUniqueWork("zest-updates"); return }
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork("zest-updates", ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}
