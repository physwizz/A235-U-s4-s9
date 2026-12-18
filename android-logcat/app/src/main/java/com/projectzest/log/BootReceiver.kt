package com.projectzest.log

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** بيشغّل المراقبة بعد ريستارت الموبايل لو المستخدم فعّل الخيار. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED || !CrashBoard.autoStart(context)) return
        try { CrashWatchService.start(context) } catch (e: Exception) { }
    }
}
