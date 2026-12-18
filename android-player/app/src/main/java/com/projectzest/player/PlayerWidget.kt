package com.projectzest.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.media3.common.Player
import java.util.Date
import java.util.concurrent.Executors

/**
 * Widget الشاشة الرئيسية (RemoteViews عادي من غير مكتبات زيادة): الغلاف + العنوان + السابق/تشغيل/التالي.
 * الأزرار بتروح لـ [WidgetControlReceiver] (مش exported) اللي بيكلّم الـ player مباشرة لأنه في نفس العملية.
 * لو الخدمة مش شغّالة بنخلّي زرار التشغيل يفتح التطبيق ويبدأ من آخر طابور محفوظ.
 */
class PlayerWidgetProvider : AppWidgetProvider() {
    // goAsync: العملية ممكن تتقتل بعد onReceive، فبنستنى الرسم يخلص
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        PlayerWidget.updateNow(context) { pending.finish() }
    }

    /** قبل أندرويد 12 بنختار الـ layout بإيدينا، فلازم نعيد الرسم لما الحجم يتغيّر. */
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        PlayerWidget.update(context)
    }
}

/** widget "عشوائي للكل" / "عشوائي من المفضّلة": زرار ثابت بيفتح التطبيق. */
abstract class ShortcutWidgetProvider(private val layout: Int, private val action: String, private val code: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = RemoteViews(context.packageName, layout)
        views.setOnClickPendingIntent(R.id.w_root, PlayerWidget.activity(context, code, action))
        appWidgetManager.updateAppWidget(appWidgetIds, views)
    }
}

class ShuffleAllWidgetProvider : ShortcutWidgetProvider(R.layout.widget_shuffle_all, MainActivity.ACTION_SHUFFLE_ALL, 60)

class ShuffleFavWidgetProvider : ShortcutWidgetProvider(R.layout.widget_shuffle_fav, MainActivity.ACTION_SHUFFLE_FAVORITES, 61)

class SleepWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        PlayerWidget.updateNow(context) { pending.finish() }
    }
}

/** أوامر الـ widget. بنفصله عن الـ provider عشان يفضل exported=false (محدش بره التطبيق يقدر يتحكم في التشغيل). */
class WidgetControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // إلغاء المؤقّت مش محتاج طابور
        if (intent.action == PlayerWidget.ACTION_SLEEP_OFF) { SleepTimer.cancel(); PlayerWidget.update(context); return }
        val p = PlayerService.player
        if (p == null || p.mediaItemCount == 0) {
            // الخدمة مش عايشة: نحاول نفتح التطبيق عشان يكمّل (ممكن النظام يمنعها من الخلفية)، ونحدّث الـ widget لحالة "افتح"
            if (intent.action == PlayerWidget.ACTION_TOGGLE) {
                try { context.startActivity(PlayerWidget.autoplayIntent(context)) } catch (e: Exception) { /* ممنوع من الخلفية */ }
            }
            PlayerWidget.update(context)
            return
        }
        when (intent.action) {
            PlayerWidget.ACTION_PREV -> p.seekToPrevious()
            PlayerWidget.ACTION_TOGGLE -> p.togglePlayback()
            PlayerWidget.ACTION_NEXT -> p.nextWrapping()
            PlayerWidget.ACTION_SHUFFLE -> p.shuffleModeEnabled = !p.shuffleModeEnabled
            PlayerWidget.ACTION_REPEAT -> p.repeatMode = when (p.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            PlayerWidget.ACTION_FAV -> {
                // تغيير الـ prefs بيخلّي الخدمة تحدّث الإشعار والـ widget
                p.currentMediaItem?.mediaId?.toLongOrNull()?.takeIf { it >= 0 }?.let { FavoritesAccess(context.applicationContext).toggle(it) }
            }
            PlayerWidget.ACTION_SLEEP -> SleepTimer.start(intent.getIntExtra(PlayerWidget.EXTRA_MINUTES, 30))
        }
    }
}

enum class WidgetSize(val layout: Int, val minW: Int, val minH: Int) {
    SMALL(R.layout.widget_player_small, 110, 110),
    SLIM(R.layout.widget_player_slim, 180, 40),
    MEDIUM(R.layout.widget_player, 250, 100),
    LARGE(R.layout.widget_player_large, 250, 250),
}

/** أكبر شكل يدخل في المساحة (بالـ dp). لأندرويد الأقدم من 12. */
fun widgetSizeFor(w: Int, h: Int): WidgetSize =
    WidgetSize.entries.filter { it.minW <= w && it.minH <= h }.maxByOrNull { it.minW * it.minH } ?: WidgetSize.SLIM

object PlayerWidget {
    const val ACTION_PREV = "com.projectzest.player.widget.PREV"
    const val ACTION_TOGGLE = "com.projectzest.player.widget.TOGGLE"
    const val ACTION_NEXT = "com.projectzest.player.widget.NEXT"
    const val ACTION_FAV = "com.projectzest.player.widget.FAV"
    const val ACTION_SHUFFLE = "com.projectzest.player.widget.SHUFFLE"
    const val ACTION_REPEAT = "com.projectzest.player.widget.REPEAT"
    const val ACTION_SLEEP = "com.projectzest.player.widget.SLEEP"
    const val ACTION_SLEEP_OFF = "com.projectzest.player.widget.SLEEP_OFF"
    const val EXTRA_MINUTES = "minutes"

    private const val PREFS = "zest_player_widget"
    private const val ART_PX = 256
    private const val RECENT_PX = 128
    private const val DEBOUNCE_MS = 150L

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var scheduled: Runnable? = null

    private class Snap(
        val title: String, val artist: String, val id: Long, val albumId: Long, val uri: String,
        val playing: Boolean, val live: Boolean, val shuffle: Boolean, val repeat: Int,
        val fav: Boolean, val recent: List<Long>,
    )

    fun autoplayIntent(ctx: Context): Intent =
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.EXTRA_AUTOPLAY, true)

    fun activity(ctx: Context, code: Int, action: String? = null, trackId: Long? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        action?.let { i.action = it }
        trackId?.let { i.putExtra(MainActivity.EXTRA_TRACK_ID, it) }
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** بيجمّع الأحداث المتلاحقة (سحب في الطابور مثلًا) في رسمة واحدة. */
    fun update(ctx: Context) {
        val app = ctx.applicationContext
        main.post {
            if (scheduled != null) return@post
            val r = Runnable { scheduled = null; updateNow(app) }
            scheduled = r
            main.postDelayed(r, DEBOUNCE_MS)
        }
    }

    /** لازم يتنادى من الـ main thread (بيقرا حالة الـ player). التحميل والرسم على thread تاني. */
    fun updateNow(ctx: Context, done: () -> Unit = {}) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, PlayerWidgetProvider::class.java))
        val sleepIds = mgr.getAppWidgetIds(ComponentName(app, SleepWidgetProvider::class.java))
        if (sleepIds.isNotEmpty()) renderSleep(app, mgr, sleepIds)
        if (ids.isEmpty()) { done(); return }
        val snap = snapshot(app)
        io.execute {
            try { render(app, mgr, ids, snap) } catch (e: Exception) { /* widget مش مهم يوقّع التطبيق */ } finally { done() }
        }
    }

    private fun snapshot(app: Context): Snap {
        val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val favorites = FavoritesAccess(app).ids()
        val history = PlayHistory(app).ids()
        val p: Player? = PlayerService.player
        val item = p?.takeIf { it.mediaItemCount > 0 }?.currentMediaItem
        if (p != null && item != null) {
            val md = item.mediaMetadata
            val id = item.mediaId.toLongOrNull() ?: -1L
            val s = Snap(
                md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), id,
                md.artworkUri?.lastPathSegment?.toLongOrNull() ?: 0L,
                item.localConfiguration?.uri?.toString().orEmpty(),
                playing = uiPlaying(p.playWhenReady, p.playbackState),
                live = true, shuffle = p.shuffleModeEnabled, repeat = p.repeatMode,
                fav = id >= 0 && id in favorites, recent = history.filter { it != id }.take(4),
            )
            sp.edit().putString("title", s.title).putString("artist", s.artist).putLong("id", s.id)
                .putLong("album", s.albumId).putString("uri", s.uri).apply()
            return s
        }
        val id = sp.getLong("id", -1)
        return Snap(
            sp.getString("title", "").orEmpty(), sp.getString("artist", "").orEmpty(), id,
            sp.getLong("album", 0), sp.getString("uri", "").orEmpty(),
            playing = false, live = false, shuffle = false, repeat = Player.REPEAT_MODE_OFF,
            fav = id >= 0 && id in favorites, recent = history.filter { it != id }.take(4),
        )
    }

    private fun broadcast(app: Context, action: String, code: Int, minutes: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(app, code, Intent(app, WidgetControlReceiver::class.java).setAction(action).putExtra(EXTRA_MINUTES, minutes), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun renderSleep(app: Context, mgr: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(app.packageName, R.layout.widget_sleep)
        val left = SleepTimer.endsAt.value?.let { it - SystemClock.elapsedRealtime() }?.takeIf { it > 0 }
        views.setTextViewText(
            R.id.w_sleep_status,
            if (left == null) app.getString(R.string.sleep_timer)
            else app.getString(R.string.widget_sleep_until, DateFormat.getTimeFormat(app).format(Date(System.currentTimeMillis() + left))),
        )
        views.setViewVisibility(R.id.w_sleep_off, if (left == null) View.GONE else View.VISIBLE)
        views.setOnClickPendingIntent(R.id.w_sleep_off, broadcast(app, ACTION_SLEEP_OFF, 23))
        // المؤقّت بيعيش مع العملية: من غير طابور الأزرار بتفتح التطبيق بدل ما تبدأ مؤقّت ملوش لازمة
        val live = (PlayerService.player?.mediaItemCount ?: 0) > 0
        listOf(R.id.w_sleep15 to 15, R.id.w_sleep30 to 30, R.id.w_sleep60 to 60).forEachIndexed { i, (view, min) ->
            views.setOnClickPendingIntent(view, if (live) broadcast(app, ACTION_SLEEP, 20 + i, min) else activity(app, 62))
        }
        views.setOnClickPendingIntent(R.id.w_root, activity(app, 10))
        mgr.updateAppWidget(ids, views)
    }

    private fun cover(app: Context, track: Track, px: Int): Bitmap? =
        loadArt(app, track, px)?.let { roundedSquare(it, px, px * 0.2f) }

    private fun render(app: Context, mgr: AppWidgetManager, ids: IntArray, s: Snap) {
        val art = if (s.title.isNotBlank() && s.uri.isNotBlank())
            cover(app, Track(s.id, s.title, s.artist, "", s.albumId, 0, Uri.parse(s.uri)), ART_PX) else null
        // أغلفة "آخر ما تم تشغيله" (للشكل الكبير): بنستعلم عن المكتبة بس لو محتاجين
        val recent: List<Pair<Track, Bitmap?>> = if (s.recent.isEmpty()) emptyList() else {
            val settings = PlayerSettings(app)
            val byId = loadTracks(
                app.contentResolver, app.getString(R.string.unknown_title), app.getString(R.string.unknown_artist), app.getString(R.string.unknown_album),
                minDurationMs = settings.minDurationSec * 1000L, excluded = settings.excludedFolders, allAudio = settings.allAudio,
            ).associateBy { it.id }
            s.recent.mapNotNull { byId[it] }.map { it to cover(app, it, RECENT_PX) }
        }
        fun build(size: WidgetSize) = views(app, size, s, art, recent)
        if (Build.VERSION.SDK_INT >= 31) {
            val map = WidgetSize.entries.associate { SizeF(it.minW.toFloat(), it.minH.toFloat()) to build(it) }
            mgr.updateAppWidget(ids, RemoteViews(map))
        } else {
            for (id in ids) {
                val o = mgr.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WidgetSize.MEDIUM.minW)
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, WidgetSize.MEDIUM.minH)
                mgr.updateAppWidget(id, build(widgetSizeFor(w, h)))
            }
        }
    }

    private fun views(app: Context, size: WidgetSize, s: Snap, art: Bitmap?, recent: List<Pair<Track, Bitmap?>>): RemoteViews {
        val views = RemoteViews(app.packageName, size.layout)
        val open = activity(app, 10)
        views.setOnClickPendingIntent(R.id.w_root, open)
        views.setOnClickPendingIntent(R.id.w_art, open)
        if (art != null) views.setImageViewBitmap(R.id.w_art, art) else views.setImageViewResource(R.id.w_art, R.drawable.widget_art_placeholder)

        // خلفية بلون الغلاف (أندرويد 12+) فاتحة أو داكنة حسب ثيم النظام
        if (Build.VERSION.SDK_INT >= 31 && size != WidgetSize.SMALL) {
            if (art != null) {
                val avg = Bitmap.createScaledBitmap(art, 1, 1, true).getPixel(0, 0)
                fun tint(base: Int, pct: Int): ColorStateList {
                    fun mix(a: Int, b: Int) = (a * pct + b * (100 - pct)) / 100
                    return ColorStateList.valueOf(Color.argb(240, mix(Color.red(avg), Color.red(base)), mix(Color.green(avg), Color.green(base)), mix(Color.blue(avg), Color.blue(base))))
                }
                views.setColorStateList(R.id.w_root, "setBackgroundTintList", tint(Color.rgb(250, 250, 255), 20), tint(Color.rgb(10, 12, 24), 35))
            } else {
                views.setColorStateList(R.id.w_root, "setBackgroundTintList", null as ColorStateList?)
            }
        }

        if (size != WidgetSize.SMALL) {
            val hasTrack = s.title.isNotBlank()
            views.setTextViewText(R.id.w_title, if (hasTrack) s.title else app.getString(R.string.app_name))
            views.setTextViewText(R.id.w_artist, if (hasTrack) s.artist else app.getString(R.string.widget_tap_to_play))
        }

        views.setImageViewResource(R.id.w_play, if (s.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        views.setContentDescription(R.id.w_play, app.getString(if (s.playing) R.string.pause else R.string.play))
        views.setOnClickPendingIntent(
            R.id.w_play,
            if (s.live) broadcast(app, ACTION_TOGGLE, 12)
            else PendingIntent.getActivity(app, 14, autoplayIntent(app), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )

        // من غير طابور: الزرار باهت وبيفتح التطبيق بدل ما يتجاهل الضغطة
        fun control(view: Int, action: String, code: Int, on: Boolean = true) {
            views.setInt(view, "setImageAlpha", if (s.live && on) 255 else 100)
            views.setOnClickPendingIntent(view, if (s.live) broadcast(app, action, code) else open)
        }
        control(R.id.w_next, ACTION_NEXT, 13)
        if (size != WidgetSize.SLIM) control(R.id.w_prev, ACTION_PREV, 11)

        if (size == WidgetSize.MEDIUM || size == WidgetSize.LARGE) {
            val canFav = s.live && s.id >= 0
            views.setImageViewResource(R.id.w_fav, if (s.fav) R.drawable.ic_w_heart else R.drawable.ic_w_heart_off)
            views.setContentDescription(R.id.w_fav, app.getString(if (s.fav) R.string.remove_from_favorites else R.string.add_to_favorites))
            views.setInt(R.id.w_fav, "setImageAlpha", if (canFav) 255 else 100)
            views.setOnClickPendingIntent(R.id.w_fav, if (canFav) broadcast(app, ACTION_FAV, 15) else open)
        }

        if (size == WidgetSize.LARGE) {
            control(R.id.w_shuffle, ACTION_SHUFFLE, 16, on = s.shuffle)
            views.setContentDescription(R.id.w_shuffle, app.getString(if (s.shuffle) R.string.shuffle_on else R.string.shuffle_off))
            views.setImageViewResource(R.id.w_repeat, if (s.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_w_repeat_one else R.drawable.ic_w_repeat)
            control(R.id.w_repeat, ACTION_REPEAT, 17, on = s.repeat != Player.REPEAT_MODE_OFF)
            views.setContentDescription(R.id.w_repeat, app.getString(when (s.repeat) { Player.REPEAT_MODE_ONE -> R.string.repeat_one; Player.REPEAT_MODE_ALL -> R.string.repeat_all; else -> R.string.repeat_off }))
            views.setViewVisibility(R.id.w_recent_label, if (recent.isEmpty()) View.INVISIBLE else View.VISIBLE)
            listOf(R.id.w_recent1, R.id.w_recent2, R.id.w_recent3, R.id.w_recent4).forEachIndexed { i, view ->
                val r = recent.getOrNull(i)
                views.setViewVisibility(view, if (r == null) View.INVISIBLE else View.VISIBLE)
                if (r != null) {
                    val bmp = r.second
                    if (bmp != null) views.setImageViewBitmap(view, bmp) else views.setImageViewResource(view, R.drawable.widget_art_placeholder)
                    views.setContentDescription(view, r.first.title)
                    views.setOnClickPendingIntent(view, activity(app, 70 + i, MainActivity.ACTION_PLAY_RECENT, r.first.id))
                }
            }
        }
        return views
    }

    /** يقصّ مربع من النص ويدوّر الحواف (الصور الكبيرة بتتصغّر هنا عشان حد الـ RemoteViews على حجم الـ bitmap). */
    private fun roundedSquare(src: Bitmap, px: Int, radius: Float): Bitmap? = try {
        val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        if (soft == null) null else {
            val side = minOf(soft.width, soft.height)
            val cropped = Bitmap.createBitmap(soft, (soft.width - side) / 2, (soft.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, px, px, true)
            val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            Canvas(out).drawRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), radius, radius, paint)
            out
        }
    } catch (e: Exception) {
        null
    }
}
