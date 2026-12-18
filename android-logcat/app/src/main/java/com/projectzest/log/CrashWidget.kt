package com.projectzest.log

import androidx.compose.ui.graphics.toArgb
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val EXTRA_SHOW_WIDGET_CRASH = "show_widget_crash"
const val EXTRA_BEFORE = "before_time"

/** Widget الشاشة الرئيسية: آخر كراش اتلقط وعدد كراشات النهارده. لمسه بيفتح التطبيق على الكراش. */
class CrashWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context))
    }

    companion object {
        fun refresh(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val ids = m.getAppWidgetIds(ComponentName(ctx, CrashWidget::class.java))
            if (ids.isNotEmpty()) m.updateAppWidget(ids, views(ctx))
        }

        private fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_crash)
            val last = CrashBoard.last(ctx)
            v.setTextViewText(R.id.widget_count, tr("كراشات النهارده: ${CrashBoard.todayCount(ctx)}", "Crashes today: ${CrashBoard.todayCount(ctx)}"))
            // الشاشة الرئيسية مكشوفة: العنوان بيعدّي على Redact
            v.setTextViewText(R.id.widget_title,
                if (last == null) tr("مفيش كراش اتلقط لسه", "No crash captured yet") else Redact.apply("${last.kind}: ${last.title}"))
            v.setTextViewText(R.id.widget_info, if (last == null) "" else
                last.pkg.ifBlank { tr("تطبيق غير معروف", "Unknown app") } + " · " +
                    SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(CrashBoard.lastAt(ctx))))
            v.setTextViewText(R.id.widget_state, if (LiveLog.running.value) tr("● المراقبة شغالة", "● Monitoring on") else tr("○ المراقبة متوقفة", "○ Monitoring off"))
            // نفس ألوان تطبيق Aurora: شريط اللون = نوع آخر مشكلة، والحالة بلون التمييز اللي اخترته
            val accent = accentArgb(ctx)
            v.setInt(R.id.widget_stripe, "setBackgroundColor", if (last == null) accent else bucketArgb(Arrange.bucket(last)))
            v.setTextColor(R.id.widget_state, accent)
            v.setTextViewText(R.id.widget_read, tr("اقرأ logcat الآن ←", "Read logcat now ←"))
            v.setTextColor(R.id.widget_read, accent)
            val read = Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_READ_NOW, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            v.setOnClickPendingIntent(R.id.widget_read, PendingIntent.getActivity(
                ctx, 4, read, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            // ثيم التطبيق: 0 = يتبع النظام (الألوان من values / values-night)، 1 = فاتح، 2..7 = ثيمات غامقة
            val mode = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("theme", 2)
            if (mode != 0) {
                val dark = mode != 1
                v.setInt(R.id.widget_root, "setBackgroundResource", if (dark) darkPalette(mode).widget else R.drawable.widget_bg_light)
                v.setTextColor(R.id.widget_count, if (dark) darkPalette(mode).onBg.toArgb() else 0xFF0F172A.toInt())
                v.setTextColor(R.id.widget_title, if (dark) 0xFFFFB4AB.toInt() else 0xFFB3261E.toInt())
                v.setTextColor(R.id.widget_info, if (dark) darkPalette(mode).onVariant.toArgb() else 0xFF475569.toInt())
            }
            val i = Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_SHOW_WIDGET_CRASH, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                ctx, 3, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return v
        }
    }
}

/** نفس ألوان [bucketColor] بس كـ ARGB للـ RemoteViews (برّه Compose). */
fun bucketArgb(b: Bucket): Int = when (b) {
    Bucket.CRASH -> 0xFFEF4444
    Bucket.ANR -> 0xFFFF9800
    Bucket.KERNEL -> 0xFF8B5CF6
    Bucket.SYSTEM -> 0xFF0EA5E9
    Bucket.PERF -> 0xFF14B8A6
}.toInt()

