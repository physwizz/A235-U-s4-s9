package com.projectzest.downloader

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

/**
 * نقط الدخول السريعة: ويدجت الشاشة الرئيسية، مربّع الإعدادات السريعة، واختصار الأيقونة.
 * التلاتة بيفتحوا التطبيق بـ [QuickLogic.ACTION]، والتطبيق بيقرا اللينك من الحافظة (أندرويد 10+ مبيسمحش بقراءة الحافظة من الخلفية)
 * ويبدأ التحميل بآخر صيغة اخترتها.
 */
object QuickIntents {
    fun clipboard(ctx: Context): Intent =
        Intent(ctx, MainActivity::class.java).setAction(QuickLogic.ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun pending(ctx: Context, intent: Intent, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, build(context))
    }

    companion object {
        private fun build(ctx: Context): RemoteViews {
            val active = QuickLogic.widgetCount(Downloads.items.value.count { it.status.active })
            return RemoteViews(ctx.packageName, R.layout.widget_quick).apply {
                setTextViewText(R.id.widget_status, if (active == 0) ctx.getString(R.string.widget_idle) else ctx.getString(R.string.widget_active, active))
                setOnClickPendingIntent(R.id.widget_paste, QuickIntents.pending(ctx, QuickIntents.clipboard(ctx), 1))
                setOnClickPendingIntent(
                    R.id.widget_info,
                    QuickIntents.pending(ctx, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), 2),
                )
            }
        }

        /** بيحدّث كل الويدجتات الموجودة (عدد التحميلات الشغّالة). لو مفيش ويدجت مبيعملش حاجة. */
        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, QuickWidget::class.java))
                if (ids.isEmpty()) return
                val views = build(ctx)
                for (id in ids) mgr.updateAppWidget(id, views)
            } catch (_: Exception) {
                // الويدجت تجميلي: مفيش داعي يوقّع التحميل
            }
        }
    }
}

class QuickTileService : TileService() {
    override fun onStartListening() {
        qsTile?.let {
            it.state = Tile.STATE_INACTIVE
            it.updateTile()
        }
    }

    override fun onClick() {
        val intent = QuickIntents.clipboard(this)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(QuickIntents.pending(this, intent, 3))
        else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
