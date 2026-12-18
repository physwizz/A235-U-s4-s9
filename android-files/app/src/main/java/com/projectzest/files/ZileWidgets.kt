package com.projectzest.files

import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home-screen widgets (plain RemoteViews, no extra library). None of them runs root by itself:
 * the numbers come from normal Android APIs, and the root widget only shows the result of the last
 * "Root health check" you ran inside the app. Tapping a widget opens the matching tool.
 * Android refreshes widgets about every 30 minutes at most (updatePeriodMillis floor).
 */
object WidgetText {
    enum class RootState { UNKNOWN, BAD, WARN, OK }

    fun uptime(ms: Long): String {
        val m = ms / 60_000
        val d = m / 1440
        val h = (m % 1440) / 60
        val mm = m % 60
        return when { d > 0 -> "${d}d ${h}h"; h > 0 -> "${h}h ${mm}m"; else -> "${mm}m" }
    }

    fun gb(bytes: Long): String {
        val g = bytes / 1_073_741_824.0
        return if (g >= 10) "%.0f".format(Locale.US, g) else "%.1f".format(Locale.US, g)
    }

    fun pct(part: Long, total: Long): Int = if (total <= 0) 0 else (part * 100 / total).toInt().coerceIn(0, 100)

    fun rootState(hasData: Boolean, bad: Int, warn: Int): RootState = when {
        !hasData -> RootState.UNKNOWN
        bad > 0 -> RootState.BAD
        warn > 0 -> RootState.WARN
        else -> RootState.OK
    }
}

object WidgetKit {
    const val EXTRA_TOOL = "tool"
    private const val PREFS = "widget_cache"

    /** Opens Zile, straight on [sub] (or the normal start screen when null). */
    fun open(ctx: Context, sub: Sub?, code: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            action = "com.projectzest.files.action.OPEN_TOOL"
            sub?.let { putExtra(EXTRA_TOOL, it.name) }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun saveRoot(ctx: Context, checks: List<RootHealth.Check>) {
        val bad = checks.count { it.lvl == RootHealth.Lvl.BAD }
        val warn = checks.count { it.lvl == RootHealth.Lvl.WARN }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("bad", bad).putInt("warn", warn).putLong("time", System.currentTimeMillis()).apply()
        val m = AppWidgetManager.getInstance(ctx)
        val ids = m.getAppWidgetIds(ComponentName(ctx, RootWidget::class.java))
        if (ids.isNotEmpty()) { val rv = RootWidget().build(ctx); ids.forEach { m.updateAppWidget(it, rv) } }
    }

    fun readRoot(ctx: Context): Triple<Int, Int, Long>? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val t = p.getLong("time", 0L)
        return if (t == 0L) null else Triple(p.getInt("bad", 0), p.getInt("warn", 0), t)
    }

    fun color(ctx: Context, res: Int) = ContextCompat.getColor(ctx, res)
}

abstract class BaseZileWidget : AppWidgetProvider() {
    abstract fun build(ctx: Context): RemoteViews

    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val rv = build(ctx)
        ids.forEach { m.updateAppWidget(it, rv) }
    }
}

/** The shared "title / big value / bar / small line" card used by the info widgets. */
internal fun statViews(
    ctx: Context, title: String, value: String, sub: String, progress: Int?, valueColor: Int?, tool: Sub, code: Int,
): RemoteViews {
    val rv = RemoteViews(ctx.packageName, R.layout.widget_stat)
    rv.setTextViewText(R.id.w_title, title)
    rv.setTextViewText(R.id.w_value, value)
    rv.setTextViewText(R.id.w_sub, sub)
    if (progress == null) rv.setViewVisibility(R.id.w_bar, View.GONE)
    else { rv.setViewVisibility(R.id.w_bar, View.VISIBLE); rv.setProgressBar(R.id.w_bar, 100, progress, false) }
    valueColor?.let { rv.setTextColor(R.id.w_value, it) }
    rv.setOnClickPendingIntent(R.id.w_root, WidgetKit.open(ctx, tool, code))
    return rv
}

class StorageWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val st = runCatching { StatFs(Environment.getExternalStorageDirectory().path) }.getOrNull()
            ?: return statViews(ctx, tr("Storage", "التخزين"), "?", tr("Cannot read storage", "مقدرتش أقرا التخزين"), null, null, Sub.STORAGE, 1)
        val total = st.totalBytes
        val free = st.availableBytes
        val used = total - free
        val pct = WidgetText.pct(used, total)
        val col = if (pct >= 90) WidgetKit.color(ctx, R.color.widget_bad) else null
        return statViews(
            ctx, tr("Internal storage", "التخزين الداخلي"), "${WidgetText.gb(used)} / ${WidgetText.gb(total)} GB",
            "${WidgetText.gb(free)} GB ${tr("free", "فاضي")} · $pct%", pct, col, Sub.STORAGE, 1,
        )
    }
}

class BatteryWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val state = if (charging) tr("Charging", "بيشحن") else tr("On battery", "على البطارية")
        val col = if (!charging && pct <= 15) WidgetKit.color(ctx, R.color.widget_bad) else null
        return statViews(ctx, tr("Battery", "البطارية"), "$pct%", "$state · ${"%.1f".format(Locale.US, temp)}°C", pct, col, Sub.BATTERY, 2)
    }
}

class MemoryWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        val used = mi.totalMem - mi.availMem
        val pct = WidgetText.pct(used, mi.totalMem)
        val col = if (pct >= 92) WidgetKit.color(ctx, R.color.widget_bad) else null
        return statViews(
            ctx, tr("Memory (RAM)", "الذاكرة (RAM)"), "${WidgetText.gb(used)} / ${WidgetText.gb(mi.totalMem)} GB",
            "${WidgetText.gb(mi.availMem)} GB ${tr("free", "فاضي")} · $pct%", pct, col, Sub.PERF, 3,
        )
    }
}

class DeviceWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val up = WidgetText.uptime(SystemClock.elapsedRealtime())
        val kernel = System.getProperty("os.version").orEmpty()
        return statViews(
            ctx, Build.MODEL, tr("Up $up", "شغّال من $up"),
            "Android ${Build.VERSION.RELEASE} · $kernel", null, null, Sub.DEVICE, 4,
        )
    }
}

/** Shows the result of the last Root health check run inside the app (it never asks for root itself). */
class RootWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val r = WidgetKit.readRoot(ctx)
        val state = WidgetText.rootState(r != null, r?.first ?: 0, r?.second ?: 0)
        val (text, colRes) = when (state) {
            WidgetText.RootState.UNKNOWN -> tr("Not checked yet", "لسه ما اتفحصش") to null
            WidgetText.RootState.BAD -> tr("${r!!.first} problem(s)", "${r!!.first} مشكلة") to R.color.widget_bad
            WidgetText.RootState.WARN -> tr("Root OK · ${r!!.second} warning(s)", "الروت تمام · ${r!!.second} تنبيه") to R.color.widget_warn
            WidgetText.RootState.OK -> tr("Root healthy", "الروت سليم") to R.color.widget_accent
        }
        val sub = if (r == null) tr("Tap to run the check", "دوس عشان تفحص")
        else tr("Checked ", "آخر فحص ") + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(r.third))
        return statViews(ctx, tr("Root health", "صحة الروت"), text, sub, null, colRes?.let { WidgetKit.color(ctx, it) }, Sub.HEALTH, 5)
    }
}

/** Six big buttons that open a tool directly. */
class ToolsWidget : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tools)
        val items = listOf(
            Triple(Sub.TERMINAL, "⌨️", tr("Terminal", "الترمنال")),
            Triple(Sub.STORAGE, "📊", tr("Storage", "التخزين")),
            Triple(Sub.TRASH, "🗑️", tr("Trash", "السلة")),
            Triple(Sub.HEALTH, "🩺", tr("Health", "الصحة")),
            Triple(Sub.APPS, "📱", tr("Apps", "التطبيقات")),
            Triple(Sub.HUB, "🧰", tr("Tools", "الأدوات")),
        )
        val cell = intArrayOf(R.id.w_t1, R.id.w_t2, R.id.w_t3, R.id.w_t4, R.id.w_t5, R.id.w_t6)
        val glyph = intArrayOf(R.id.w_g1, R.id.w_g2, R.id.w_g3, R.id.w_g4, R.id.w_g5, R.id.w_g6)
        val label = intArrayOf(R.id.w_l1, R.id.w_l2, R.id.w_l3, R.id.w_l4, R.id.w_l5, R.id.w_l6)
        items.forEachIndexed { n, (sub, g, l) ->
            rv.setTextViewText(glyph[n], g)
            rv.setTextViewText(label[n], l)
            rv.setOnClickPendingIntent(cell[n], WidgetKit.open(ctx, sub, 10 + n))
        }
        return rv
    }
}

/** 1x1 shortcut: one icon, one label, opens one tool. */
abstract class ShortcutWidget(private val sub: Sub, private val glyph: String, private val en: String, private val ar: String) : BaseZileWidget() {
    override fun build(ctx: Context): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_button)
        rv.setTextViewText(R.id.w_glyph, glyph)
        rv.setTextViewText(R.id.w_label, tr(en, ar))
        rv.setOnClickPendingIntent(R.id.w_root, WidgetKit.open(ctx, sub, 100 + sub.ordinal))
        return rv
    }
}

class TerminalShortcut : ShortcutWidget(Sub.TERMINAL, "⌨️", "Terminal", "الترمنال")
class HealthShortcut : ShortcutWidget(Sub.HEALTH, "🩺", "Root health", "صحة الروت")
class TrashShortcut : ShortcutWidget(Sub.TRASH, "🗑️", "Trash", "السلة")
/** Opens Zile's own reboot menu (it does not reboot by itself). */
class RebootShortcut : ShortcutWidget(Sub.REBOOT, "🔁", "Reboot menu", "قائمة الريبوت")
