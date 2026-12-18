package com.projectzest.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/**
 * خدمة إمكانية وصول فاضية: مبتقرأ ولا بتراقب أي حاجة (مفيش أحداث ولا محتوى شاشة).
 * وظيفتها الوحيدة تنفيذ "قفل الشاشة" لما تضغط ضغطتين على فراغ في الرئيسية (أندرويد ٩+).
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }

    companion object {
        @Volatile var instance: LockService? = null

        fun lock(): Boolean =
            Build.VERSION.SDK_INT >= 28 && instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
    }
}

/** بيقفل الشاشة، ولو الخدمة مش مفعّلة بيفتح إعدادات إمكانية الوصول. */
fun lockScreenOrSetup(ctx: Context) {
    if (LockService.lock()) return
    Toast.makeText(ctx, tr("فعّل خدمة \"قفل الشاشة\" من إمكانية الوصول", "Turn on the \"Lock screen\" service in Accessibility"), Toast.LENGTH_LONG).show()
    runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
