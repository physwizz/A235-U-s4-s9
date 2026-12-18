package com.projectzest.launcher

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** عدد الإشعارات الظاهرة لكل تطبيق (من غير الثابتة وملخّصات المجموعات). بنخزن اسم الـ package والعدد بس. */
object Dots {
    var counts by mutableStateOf(emptyMap<String, Int>())
    val packages: Set<String> get() = counts.keys
}

class DotsService : NotificationListenerService() {
    private fun update() {
        Dots.counts = runCatching {
            activeNotifications
                .filterNot { it.isOngoing || (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 }
                .groupingBy { it.packageName }.eachCount()
        }.getOrDefault(emptyMap())
    }
    override fun onListenerConnected() = update()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = update()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = update()
    override fun onListenerDisconnected() { Dots.counts = emptyMap() }
}
