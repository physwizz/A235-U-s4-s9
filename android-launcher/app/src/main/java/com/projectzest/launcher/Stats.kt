package com.projectzest.launcher

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.os.Build
import android.os.Process
import java.util.Calendar
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs

/** كلها نسب من 0 لـ 1. */
/** [usage]: package -> مللي ثانية في الواجهة النهاردة، أو null لو إذن Usage Access مش مفعّل. */
data class DeviceStats(val ram: Float, val storage: Float, val battery: Float, val charging: Boolean = false, val usage: Map<String, Long>? = null)

@Suppress("DEPRECATION")
fun hasUsageAccess(ctx: Context): Boolean {
    val ops = ctx.getSystemService(AppOpsManager::class.java) ?: return false
    val op = "android:get_usage_stats"
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ops.unsafeCheckOpNoThrow(op, Process.myUid(), ctx.packageName)
    else ops.checkOpNoThrow(op, Process.myUid(), ctx.packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

fun readUsage(ctx: Context): Map<String, Long>? {
    if (!hasUsageAccess(ctx)) return null
    val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return null
    val midnight = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return runCatching {
        usm.queryAndAggregateUsageStats(midnight, System.currentTimeMillis())
            .mapValues { it.value.totalTimeInForeground }.filterValues { it > 0 }
    }.getOrNull()
}

fun readStats(ctx: Context): DeviceStats {
    val am = ctx.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mi)
    val ram = fraction(mi.totalMem - mi.availMem, mi.totalMem)

    val sf = StatFs(Environment.getDataDirectory().path)
    val storage = fraction(sf.totalBytes - sf.availableBytes, sf.totalBytes)

    val bi = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val battery = if (level >= 0 && scale > 0) fraction(level.toLong(), scale.toLong()) else 0f
    val charging = (bi?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    return DeviceStats(ram, storage, battery, charging, readUsage(ctx))
}
