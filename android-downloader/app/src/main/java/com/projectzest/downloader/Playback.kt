package com.projectzest.downloader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** منطق المشغّل المدمج (بدون أي اعتماد على أندرويد عشان يتختبر). */
object PlaybackLogic {
    /** الملفات الطويلة (10 دقايق+) بس بنفتكر مكانها؛ 0 = من الأول. */
    fun resumeAt(pos: Long, dur: Long): Long = if (dur >= 600_000L && pos > 5_000L && pos < dur - 15_000L) pos else 0L
    private val SLEEP = listOf(0, 15, 30, 60)
    fun nextSleep(cur: Int): Int = SLEEP[(SLEEP.indexOf(cur) + 1) % SLEEP.size]
    fun seekTarget(pos: Long, delta: Long, dur: Long): Long = (pos + delta).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)

    private val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)

    fun playable(i: DownloadItem): Boolean = i.status == Status.DONE && !i.savedUri.isNullOrBlank()

    /**
     * الصوت: كل الأغاني الجاهزة في القايمة المعروضة بالترتيب، ونبدأ من اللي اتداس عليها.
     * الفيديو: الفيديو ده لوحده. بترجّع null لو العنصر مش جاهز للتشغيل.
     */
    fun queue(shown: List<DownloadItem>, startId: String): Pair<List<DownloadItem>, Int>? {
        val start = shown.firstOrNull { it.id == startId }?.takeIf { playable(it) } ?: return null
        if (start.kind == Kind.VIDEO) return listOf(start) to 0
        val audio = shown.filter { it.kind == Kind.AUDIO && playable(it) }
        return audio to audio.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    }

    fun nextSpeed(cur: Float): Float {
        val i = SPEEDS.indexOfFirst { kotlin.math.abs(it - cur) < 0.01f }
        return SPEEDS[(i + 1) % SPEEDS.size]
    }

    fun speedLabel(s: Float): String = (if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString().trimEnd('0')) + "x"

    fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000).toInt()
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%d:%02d", m, s)
    }

    fun fraction(pos: Long, dur: Long): Float = if (dur <= 0) 0f else (pos.toFloat() / dur).coerceIn(0f, 1f)
}

/** مشغّل واحد للتطبيق كله: الواجهة والـ Service بيشاركوه، فالصوت بيكمّل لما التطبيق يتقفل. */
object PlaybackHub {
    private var exo: ExoPlayer? = null
    private var appCtx: Context? = null
    private var queue: List<DownloadItem> = emptyList()

    var current by mutableStateOf<DownloadItem?>(null); private set
    var playing by mutableStateOf(false); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var hasNext by mutableStateOf(false); private set
    var hasPrev by mutableStateOf(false); private set
    var speed by mutableFloatStateOf(1f); private set
    /** الشاشة الكاملة للمشغّل مفتوحة؟ */
    var expanded by mutableStateOf(false)

    /** تكرار A-B (بالـ ms، -1 = مش متحدد). */
    var abA by mutableLongStateOf(-1L); private set
    var abB by mutableLongStateOf(-1L); private set
    private val abHandler by lazy { Handler(Looper.getMainLooper()) }
    private val abTick = object : Runnable {
        override fun run() {
            val p = exo ?: return
            if (abB < 0) return
            if (AbLogic.shouldRewind(abA, abB, p.currentPosition)) p.seekTo(abA)
            abHandler.postDelayed(this, 200)
        }
    }

    fun pressAb() {
        val p = exo ?: return
        val (a, b) = AbLogic.press(abA, abB, p.currentPosition, p.duration)
        abA = a; abB = b
        abHandler.removeCallbacks(abTick)
        if (b >= 0) abHandler.post(abTick)
    }

    private fun clearAb() {
        abA = -1L; abB = -1L
        abHandler.removeCallbacks(abTick)
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { clearAb(); applySavedSpeed(mediaItem) }
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
        override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) savePos() }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            // الملف خلص لوحده: المرة الجاية يبدأ من الأول
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) oldPosition.mediaItem?.mediaId?.let { resume()?.edit()?.remove(it)?.apply() }
        }
        override fun onPlayerError(error: PlaybackException) {
            appCtx?.let { Toast.makeText(it, R.string.play_failed, Toast.LENGTH_SHORT).show() }
            exo?.let { p -> if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() } }
        }
    }

    fun player(ctx: Context): ExoPlayer = exo ?: run {
        val app = ctx.applicationContext
        appCtx = app
        ExoPlayer.Builder(app)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build().also { it.addListener(listener); exo = it }
    }

    fun playerOrNull(): ExoPlayer? = exo

    private fun resume() = appCtx?.getSharedPreferences("resume", Context.MODE_PRIVATE)

    /** سرعة التشغيل لكل ملف لوحده (محاضرة 1.5x وأغنية 1x). الملف من غير سرعة محفوظة بيشتغل 1x. */
    private fun speeds() = appCtx?.getSharedPreferences("speeds", Context.MODE_PRIVATE)
    private fun applySavedSpeed(item: MediaItem?) {
        val p = exo ?: return
        val s = item?.mediaId?.let { speeds()?.getFloat(it, 1f) } ?: 1f
        if (Math.abs(p.playbackParameters.speed - s) > 0.01f) p.setPlaybackSpeed(s)
    }
    private fun saveSpeed(id: String?, s: Float) {
        if (id == null) return
        speeds()?.edit()?.apply { if (Math.abs(s - 1f) < 0.01f) remove(id) else putFloat(id, s) }?.apply()
    }
    private fun savePos() {
        val p = exo ?: return
        val id = p.currentMediaItem?.mediaId ?: return
        if (p.duration > 0) resume()?.edit()?.putLong(id, PlaybackLogic.resumeAt(p.currentPosition, p.duration))?.apply()
    }

    private fun sync(p: Player) {
        val id = p.currentMediaItem?.mediaId
        current = queue.firstOrNull { it.id == id } ?: current
        playing = p.isPlaying
        durationMs = p.duration.coerceAtLeast(0L)
        positionMs = p.currentPosition.coerceAtLeast(0L)
        hasNext = p.hasNextMediaItem()
        hasPrev = p.hasPreviousMediaItem()
        speed = p.playbackParameters.speed
    }

    private fun mediaItem(i: DownloadItem): MediaItem = MediaItem.Builder()
        .setUri(Uri.parse(i.savedUri))
        .setMediaId(i.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(i.title).setArtist(i.uploader)
                .setArtworkUri(i.thumbnail?.let { runCatching { Uri.parse(it) }.getOrNull() })
                .build(),
        ).build()

    fun play(ctx: Context, items: List<DownloadItem>, startIndex: Int, expand: Boolean) {
        if (items.isEmpty()) return
        val p = player(ctx)
        savePos()
        clearAb()
        queue = items
        current = items[startIndex.coerceIn(items.indices)]
        p.setMediaItems(items.map(::mediaItem), startIndex.coerceIn(items.indices), resume()?.getLong(items[startIndex.coerceIn(items.indices)].id, 0L) ?: 0L)
        p.prepare()
        p.play()
        // الـ Service هو اللي بيعرض إشعار التحكم ويخلّي الصوت يكمّل في الخلفية
        ctx.applicationContext.startService(Intent(ctx.applicationContext, PlaybackService::class.java))
        expanded = expand
        sync(p)
    }

    fun toggle() { exo?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { savePos(); exo?.seekToNextMediaItem() }
    fun prev() {
        exo?.let { if (it.currentPosition > 3000 || !it.hasPreviousMediaItem()) it.seekTo(0) else it.seekToPreviousMediaItem() }
    }
    fun seekToFraction(f: Float) { exo?.let { if (it.duration > 0) it.seekTo((it.duration * f).toLong()) } }
    fun cycleSpeed() {
        exo?.let {
            val s = PlaybackLogic.nextSpeed(it.playbackParameters.speed)
            it.setPlaybackSpeed(s)
            saveSpeed(it.currentMediaItem?.mediaId, s)
        }
    }
    fun refresh() { exo?.let { positionMs = it.currentPosition.coerceAtLeast(0L); durationMs = it.duration.coerceAtLeast(0L) } }

    /** الفيديو بيقف لما التطبيق يروح للخلفية، والصوت بيكمّل. */
    fun onAppBackground() { if (current?.kind == Kind.VIDEO) exo?.pause() }

    /** مؤقت النوم بالدقايق، 0 = مقفول. */
    var sleepMin by mutableStateOf(0); private set
    private val sleepHandler by lazy { Handler(Looper.getMainLooper()) }
    private val sleepStop = Runnable { exo?.pause(); sleepMin = 0 }

    fun cycleSleep() {
        sleepMin = PlaybackLogic.nextSleep(sleepMin)
        sleepHandler.removeCallbacks(sleepStop)
        if (sleepMin > 0) sleepHandler.postDelayed(sleepStop, sleepMin * 60_000L)
    }
    fun seekBy(ms: Long) { exo?.let { it.seekTo(PlaybackLogic.seekTarget(it.currentPosition, ms, it.duration)) } }

    fun stop(ctx: Context) {
        sleepHandler.removeCallbacks(sleepStop)
        sleepMin = 0
        expanded = false
        ctx.applicationContext.stopService(Intent(ctx.applicationContext, PlaybackService::class.java))
        releasePlayer()
    }

    fun releasePlayer() {
        savePos()
        clearAb()
        exo?.let { it.removeListener(listener); it.release() }
        exo = null
        queue = emptyList()
        current = null; playing = false; positionMs = 0; durationMs = 0
        hasNext = false; hasPrev = false; expanded = false
    }
}

/** إشعار التحكم + تشغيل الصوت والتطبيق في الخلفية. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val s = MediaSession.Builder(this, PlaybackHub.player(this)).build()
        session = s
        addSession(s)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // لو مفيش حاجة شغّالة، مفيش داعي يفضل الـ Service
        if (PlaybackHub.playerOrNull()?.isPlaying != true) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        PlaybackHub.releasePlayer()
        super.onDestroy()
    }
}
