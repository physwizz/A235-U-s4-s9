package com.projectzest.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlin.random.Random

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title).setArtist(artist).setAlbumTitle(album).setAlbumArtist(albumArtist.ifBlank { null })
            // غلاف الألبوم للإشعار وشاشة القفل (Media3 بيحمّله بنفسه)
            .setArtworkUri(Uri.parse("content://media/external/audio/albumart/$albumId"))
            .build(),
    )
    .build()

private fun repeatOf(mode: Int) = when (mode) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

/** تشغيل من أي حالة (idle/ended). مشترك بين الواجهة والـ widget والـ tile وتشغيل السماعة. */
fun Player.startPlayback() {
    if (mediaItemCount == 0) return
    if (playbackState == Player.STATE_IDLE) prepare()
    if (playbackState == Player.STATE_ENDED) seekToDefaultPosition(currentTimeline.getFirstWindowIndex(shuffleModeEnabled))
    play()
}

fun Player.togglePlayback() {
    if (isPlaying) pause() else startPlayback()
}

/** Next يدور على أول الطابور لو إحنا في الآخر. */
fun Player.nextWrapping() {
    if (mediaItemCount == 0) return
    if (hasNextMediaItem()) seekToNextMediaItem()
    else seekToDefaultPosition(currentTimeline.getFirstWindowIndex(shuffleModeEnabled))
    play()
}

/** ترتيب التشغيل الحالي في وضع الـ shuffle: مواضع الطابور من الأول للآخر (من غير لفّة الـ repeat). */
internal fun shuffleOrderOf(tl: Timeline): IntArray {
    val out = ArrayList<Int>(tl.windowCount)
    var i = tl.getFirstWindowIndex(true)
    while (i != C.INDEX_UNSET) {
        out.add(i)
        i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
    }
    return out.toIntArray()
}

/**
 * يضيف [item] بعد الأغنية الحالية. في وضع الـ shuffle ExoPlayer كان بيحطها في مكان عشوائي من الترتيب،
 * فبنعيد ضبط ترتيب الـ shuffle عشان تبقى هي الجاية فعلًا.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun ExoPlayer.addNextRespectingShuffle(item: MediaItem) {
    val at = currentMediaItemIndex + 1
    addMediaItem(at, item)
    if (!shuffleModeEnabled) return
    val order = shuffleOrderWithNextAfter(shuffleOrderOf(currentTimeline), at, currentMediaItemIndex)
    if (order.size == mediaItemCount) setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
}

/** يضيف [item] في آخر الطابور، ومع الـ shuffle في آخر ترتيب التشغيل كمان (ExoPlayer كان بيحطها عشوائي). */
@androidx.annotation.OptIn(UnstableApi::class)
fun ExoPlayer.addLastRespectingShuffle(item: MediaItem) {
    addMediaItem(item)
    if (!shuffleModeEnabled) return
    val order = shuffleOrderWithItemLast(shuffleOrderOf(currentTimeline), mediaItemCount - 1)
    if (order.size == mediaItemCount) setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
}

/**
 * ينقل الأغنية اللي في [from] لتبقى هي الجاية بعد الحالية (Play next بالسحب).
 * مع الـ shuffle بنظبط ترتيب التشغيل كمان (moveMediaItem بيحطها في مكان عشوائي من الترتيب).
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun ExoPlayer.movePlayNextRespectingShuffle(from: Int) {
    if (from !in 0 until mediaItemCount) return
    val to = playNextMoveTarget(from, currentMediaItemIndex)
    if (to != null) moveMediaItem(from, to)
    if (!shuffleModeEnabled) return
    val item = to ?: from
    val cur = currentMediaItemIndex
    if (item == cur) return
    val order = shuffleOrderWithNextAfter(shuffleOrderOf(currentTimeline), item, cur)
    if (order.size == mediaItemCount) setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
}

/**
 * جسر بين الواجهة وخدمة التشغيل.
 * بنعمل MediaController عشان نربط الخدمة (وتفضل عايشة)، لكن الأوامر بتروح لـ ExoPlayer مباشرة
 * لأنه في نفس العملية (من غير IPC، فمفيش مشكلة مع الطوابير الكبيرة).
 */
class Playback(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val resume = ResumeStore(ctx)
    private val settings = PlayerSettings(ctx)
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var attached: Player? = null
    private var byId: Map<Long, Track> = emptyMap()
    private var restored = false

    /** الـ widget / الـ tile فتحوا التطبيق عشان يشغّل: بنبدأ أول ما الطابور المحفوظ يترجّع. */
    private var autoplayOnRestore = false

    /** "Shuffle all" جه من الـ shortcut قبل ما الاتصال بالخدمة يخلص. */
    private var pendingList: (() -> Unit)? = null

    /** ملف صوتي اتفتح من تطبيق تاني قبل ما الاتصال بالخدمة يخلص. */
    private var pendingOpen: Track? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(rebuildQueue = events.contains(Player.EVENT_TIMELINE_CHANGED))
        }
    }

    /** تحديث الوقت في الواجهة كل نص ثانية (شغّال بس والواجهة ظاهرة). */
    private val ticker = object : Runnable {
        override fun run() {
            val p = attached
            if (p != null && p.isPlaying) {
                PlayerBus.position.value = p.currentPosition.coerceAtLeast(0)
                val ab = AbLoop.range.value
                if (PlayerBus.state.value.ab != ab) PlayerBus.update { copy(ab = ab) }
            }
            main.postDelayed(this, 500)
        }
    }

    // ───────── الاتصال ─────────

    fun connect() {
        if (future != null) return
        val f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, PlayerService::class.java))).buildAsync()
        future = f
        f.addListener({
            val c = try { f.get() } catch (e: Exception) { null }
            if (c == null || future !== f) return@addListener
            controller = c
            attach(PlayerService.player ?: c)
        }, ContextCompat.getMainExecutor(ctx))
    }

    fun disconnect() {
        main.removeCallbacks(ticker)
        attached?.removeListener(listener)
        attached = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        restored = false   // لو الخدمة اتقفلت وإحنا ساكتين، الاتصال الجاي لازم يقدر يرجّع الطابور المحفوظ
    }

    private fun attach(p: Player) {
        attached = p
        p.addListener(listener)
        sync(rebuildQueue = true)
        pendingOpen?.let { pendingOpen = null; restored = true; play(listOf(it), 0) }
        pendingList?.let { pendingList = null; restored = true; it() }
        tryRestore()
        // طلب تشغيل جه قبل الاتصال والخدمة كان فيها طابور شغّال/موقوف بالفعل
        if (autoplayOnRestore && p.mediaItemCount > 0) { autoplayOnRestore = false; p.startPlayback() }
        main.removeCallbacks(ticker)
        main.post(ticker)
    }

    // ───────── المكتبة والاستكمال ─────────

    fun setLibrary(tracks: List<Track>) {
        byId = tracks.associateBy { it.id }
        PlayerBus.update { copy(library = tracks) }
        sync(rebuildQueue = true)
        tryRestore()
    }

    /** الطابور فاضي (العملية اتقتلت قبل كده)؟ نرجّع آخر طابور ومكان وقفنا فيه، من غير ما نشغّل. */
    private fun tryRestore() {
        val p = attached ?: return
        if (restored || p.mediaItemCount > 0 || byId.isEmpty()) return
        restored = true
        val ids = resume.ids()
        val meta = resume.meta() ?: return
        val alive = byId.keys
        val tracks = ids.mapNotNull { byId[it] }
        if (tracks.isEmpty()) return
        val idx = remapIndex(ids, meta.index, alive)
        p.shuffleModeEnabled = meta.shuffle
        p.repeatMode = meta.repeat.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
        p.setMediaItems(tracks.map { it.toMediaItem() }, idx ?: 0, if (idx != null) meta.positionMs else 0L)
        p.prepare()
        if (autoplayOnRestore) { autoplayOnRestore = false; p.play() }
    }

    /** يتنادى لما التطبيق اتفتح من الـ widget أو الـ tile بطلب تشغيل. */
    fun requestAutoplay() {
        val p = attached
        if (p != null && p.mediaItemCount > 0) { p.startPlayback(); return }
        autoplayOnRestore = true
    }

    // ───────── مزامنة الحالة ─────────

    private fun trackOf(i: MediaItem): Track {
        val id = i.mediaId.toLongOrNull() ?: -1L
        byId[id]?.let { return it }
        val m = i.mediaMetadata
        return Track(id, m.title?.toString().orEmpty(), m.artist?.toString().orEmpty(), m.albumTitle?.toString().orEmpty(), 0, 0, i.localConfiguration?.uri ?: Uri.EMPTY)
    }

    private fun sync(rebuildQueue: Boolean) {
        val p = attached ?: return
        val n = p.mediaItemCount
        val rebuild = rebuildQueue || PlayerBus.state.value.queue.size != n
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val q = if (rebuild) List(n) { trackOf(p.getMediaItemAt(it)) } else null
        PlayerBus.position.value = p.currentPosition.coerceAtLeast(0)
        PlayerBus.update {
            copy(
                queue = q ?: queue,
                index = if (n == 0) -1 else p.currentMediaItemIndex,
                playing = p.isPlaying,
                durationMs = dur,
                shuffle = p.shuffleModeEnabled,
                repeat = repeatOf(p.repeatMode),
                speed = p.playbackParameters.speed,
                skipSilence = (p as? ExoPlayer)?.skipSilenceEnabled ?: false,
                ab = AbLoop.range.value,
            )
        }
    }

    // ───────── الأوامر ─────────

    private fun player(): Player? = attached

    fun play(list: List<Track>, start: Int, shuffle: Boolean? = null) {
        val p = player() ?: return
        if (list.isEmpty()) return
        shuffle?.let { p.shuffleModeEnabled = it }
        p.setMediaItems(list.map { it.toMediaItem() }, start.coerceIn(list.indices), 0L)
        p.prepare()
        p.play()
    }

    fun playShuffled(list: List<Track>) {
        if (list.isEmpty()) return
        play(list, Random.nextInt(list.size), shuffle = true)
    }

    /** عشوائي للكل من الـ shortcut: لو الاتصال لسه ما خلصش بنأجّله لحد ما يخلص. */
    fun playShuffledWhenReady(list: List<Track>) {
        if (list.isEmpty()) return
        if (attached != null) { restored = true; playShuffled(list) } else pendingList = { playShuffled(list) }
    }

    /** زي [playShuffledWhenReady] بس بالترتيب ومن أغنية معيّنة (أغلفة الـ widget). */
    fun playWhenReady(list: List<Track>, start: Int) {
        if (list.isEmpty()) return
        if (attached != null) { restored = true; play(list, start, shuffle = false) } else pendingList = { play(list, start, shuffle = false) }
    }

    /** true = اتضافت لطابور شغّال، false = مفيش طابور فبدأنا بيها. مع الـ shuffle بتبقى هي الجاية فعلًا (لو الـ player هو ExoPlayer بتاع الخدمة). */
    fun playNext(t: Track): Boolean {
        val p = player() ?: return false
        if (p.mediaItemCount == 0) { play(listOf(t), 0); return false }
        val e = p as? ExoPlayer
        if (e != null) e.addNextRespectingShuffle(t.toMediaItem()) else p.addMediaItem(p.currentMediaItemIndex + 1, t.toMediaItem())
        return true
    }

    fun addToQueue(t: Track): Boolean {
        val p = player() ?: return false
        if (p.mediaItemCount == 0) { play(listOf(t), 0); return false }
        val e = p as? ExoPlayer
        if (e != null) e.addLastRespectingShuffle(t.toMediaItem()) else p.addMediaItem(t.toMediaItem())
        return true
    }

    fun toggle() {
        val p = player() ?: return
        p.togglePlayback()
    }

    /** Next يدور على أول الطابور لو إحنا في الآخر (زي ما كان). */
    fun next() {
        val p = player() ?: return
        p.nextWrapping()
    }

    /** بعد 3 ثواني من الأغنية بيرجّعها من الأول، قبل كده بيروح للي قبلها (وفي الـ shuffle للي اتشغّلت فعلًا قبلها). */
    fun prev() {
        val p = player() ?: return
        p.seekToPrevious()
    }

    /** الأغنية اللي قبلها على طول، من غير ما يعيد الحالية من الأول (لسحب الغلاف). */
    fun prevItem() {
        val p = player() ?: return
        p.seekToPreviousMediaItem()
    }

    /** تشغيل ملف جاي من intent خارجي (VIEW). الطابور القديم بيتستبدل. */
    fun openExternal(t: Track) {
        if (attached != null) { restored = true; play(listOf(t), 0) } else pendingOpen = t
    }

    /** تقديم/ترجيع بالمللي ثانية (سالب = ترجيع). */
    fun seekBy(deltaMs: Long) {
        val p = player() ?: return
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        seekTo((p.currentPosition + deltaMs).coerceIn(0L, dur))
    }

    fun seekTo(ms: Long) {
        val p = player() ?: return
        p.seekTo(ms)
        PlayerBus.position.value = ms
    }

    fun jumpTo(index: Int) {
        val p = player() ?: return
        if (index !in 0 until p.mediaItemCount) return
        p.seekTo(index, 0L)
        p.play()
    }

    /** إضافة قايمة كاملة دفعة واحدة (أسرع من واحدة واحدة). لو الطابور فاضي بتبدأ بيها. */
    fun addAllToQueue(list: List<Track>) {
        val p = player() ?: return
        if (list.isEmpty()) return
        if (p.mediaItemCount == 0) play(list, 0) else p.addMediaItems(list.map { it.toMediaItem() })
    }

    /** يخلط اللي بعد الأغنية الحالية بس (من غير shuffle mode)، والحالية وقبلها زي ما هم. */
    fun shuffleRest() {
        val p = player() ?: return
        val n = p.mediaItemCount
        val cur = p.currentMediaItemIndex
        for (i in cur + 1 until n - 1) {
            val j = Random.nextInt(i, n)
            if (j != i) p.moveMediaItem(j, i)
        }
    }

    /** يشيل كل اللي قبل الأغنية الحالية في الطابور (من غير shuffle). */
    fun removePlayed(): Int {
        val p = player() ?: return 0
        val cur = p.currentMediaItemIndex
        if (cur > 0) p.removeMediaItems(0, cur)
        return cur.coerceAtLeast(0)
    }

    /** مسح الطابور كله (بيوقف التشغيل). */
    fun clearQueue() {
        val p = player() ?: return
        p.pause()
        p.clearMediaItems()
    }

    /** true = اتشالت فعلًا (الأغنية الحالية مبتتشالش). */
    fun removeAt(index: Int): Boolean {
        val p = player() ?: return false
        if (index !in 0 until p.mediaItemCount || index == p.currentMediaItemIndex) return false
        p.removeMediaItem(index)
        return true
    }

    /** بيشيل كل نسخ الأغنية من الطابور (بعد ما الملف اتمسح)، حتى لو هي الشغالة. */
    fun removeTrack(id: Long) {
        val p = player() ?: return
        val key = id.toString()
        for (i in p.mediaItemCount - 1 downTo 0) if (p.getMediaItemAt(i).mediaId == key) p.removeMediaItem(i)
    }

    /** Play next بالسحب: ينقل أغنية من الطابور لتبقى الجاية. */
    fun moveToPlayNext(index: Int): Boolean {
        val p = player() ?: return false
        if (index !in 0 until p.mediaItemCount || index == p.currentMediaItemIndex) return false
        val e = p as? ExoPlayer
        if (e != null) e.movePlayNextRespectingShuffle(index)
        else playNextMoveTarget(index, p.currentMediaItemIndex)?.let { p.moveMediaItem(index, it) }
        return true
    }

    /** Undo للحذف: يرجّع أغنية/أغاني في مكانها (الموضع بيتقصّ لو الطابور اتغيّر). مع الـ shuffle ترتيب التشغيل بيبقى عشوائي زي أي إضافة. */
    fun insertAt(index: Int, list: List<Track>) {
        val p = player() ?: return
        if (list.isEmpty()) return
        if (p.mediaItemCount == 0) { play(list, 0); return }
        p.addMediaItems(clampInsertIndex(index, p.mediaItemCount), list.map { it.toMediaItem() })
    }

    /** Undo لمسح الطابور: يرجّع الطابور والأغنية والوقت (واقف، زي ما المسح وقّفه). */
    fun restoreQueue(list: List<Track>, index: Int, positionMs: Long) {
        val p = player() ?: return
        if (list.isEmpty()) return
        p.setMediaItems(list.map { it.toMediaItem() }, index.coerceIn(list.indices), positionMs.coerceAtLeast(0L))
        p.prepare()
    }

    fun move(from: Int, to: Int) {
        val p = player() ?: return
        val n = p.mediaItemCount
        if (from in 0 until n && to in 0 until n && from != to) p.moveMediaItem(from, to)
    }

    /** سرعة التشغيل (الـ pitch ثابت). بتتحفظ وبتتطبّق على الخدمة عند كل تشغيل. */
    fun setSpeed(speed: Float) {
        val p = player() ?: return
        p.playbackParameters = PlaybackParameters(speed)
        settings.speed = speed
    }

    /** تخطّي الصمت (بيشتغل بس على ExoPlayer اللي في نفس العملية). */
    fun toggleSkipSilence() {
        val e = player() as? ExoPlayer ?: return
        val on = !e.skipSilenceEnabled
        e.skipSilenceEnabled = on
        settings.skipSilence = on
        sync(rebuildQueue = false)
    }

    /** زرار A-B: الضغطة الأولى تحدد A، التانية B (التكرار يبدأ)، التالتة تمسح. القفز نفسه بتعمله الخدمة. */
    fun cycleAb() {
        val p = player() ?: return
        if (p.mediaItemCount == 0) return
        AbLoop.range.value = nextAb(AbLoop.range.value, p.currentPosition)
        sync(rebuildQueue = false)
    }

    fun toggleShuffle() {
        val p = player() ?: return
        p.shuffleModeEnabled = !p.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val p = player() ?: return
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
}
