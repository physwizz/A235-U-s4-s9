package com.projectzest.site

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Home-screen widget: the newest build for the phone's device. Tap it to open the Download screen. */
class LatestWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        draw(context, appWidgetManager, appWidgetIds) // straight away, from the saved list
        // then refresh the saved list; Api.roms() redraws the widget when it succeeds
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try { withTimeoutOrNull(8_000L) { Api.roms(app) } } finally { pending.finish() }
        }
    }

    companion object {
        /** Redraws every placed widget from the saved ROM list (no network). */
        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, LatestWidget::class.java))
                if (ids.isNotEmpty()) draw(ctx, mgr, ids)
            } catch (_: Exception) { }
        }

        private fun draw(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val dev = Settings.get(ctx).getString("device", "") ?: ""
            val rom = newestFor(Api.cachedRoms(ctx), dev)
            val v = RemoteViews(ctx.packageName, R.layout.widget_latest)
            v.setTextViewText(R.id.w_title, ctx.getString(R.string.widget_title))
            v.setTextViewText(R.id.w_name, rom?.name ?: ctx.getString(R.string.widget_empty))
            val info = if (rom == null) "" else listOf(rom.sizeText, rom.info).filter { it.isNotBlank() }.joinToString(" · ")
            v.setTextViewText(R.id.w_info, info)
            val open = PendingIntent.getActivity(
                ctx, 7, Intent(ctx, MainActivity::class.java).putExtra("dest", "Download"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.w_root, open)
            for (id in ids) mgr.updateAppWidget(id, v)
        }
    }
}
