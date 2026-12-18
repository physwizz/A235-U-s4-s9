package com.projectzest.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import android.content.SharedPreferences
import android.os.Bundle
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors
import androidx.media3.session.MediaSessionService

/**
 * خدمة التشغيل على Media3:
 *  - ExoPlayer بيمسك الطابور والـ shuffle والـ repeat (والـ gapless)، وبيتعامل مع audio focus وفصل السماعة.
 *  - MediaSession بتدّي إشعار تحكم حقيقي + أزرار القفل/البلوتوث/السماعة.
 *  - الخدمة بتحفظ الطابور والمكان في [ResumeStore] عشان نكمّل بعد ما النظام يقتل العملية.
 */
class PlayerService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var resume: ResumeStore
    private lateinit var counts: PlayCounts
    private lateinit var history: PlayHistory
    private lateinit var settings: PlayerSettings
    private lateinit var favorites: FavoritesAccess
    private lateinit var longPos: LongFormPositions
    private var counted = false
    private var listenedMs = 0L
    private var historyPushed = false

    /** ReplayGain للأغنية الحالية بالديسيبل (null = مفيش tag). بيتحسب من [onTracksChanged]. */
    private var trackGainDb: Double? = null

    /** تجاهل أول إشعارات الأجهزة بعد التسجيل (النظام بيبعت كل الأجهزة الموصّلة فورًا). */
    private var deviceEventsIgnoredUntil = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var errorStreak = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val periodicSave = object : Runnable {
        override fun run() {
            saveMeta()
            handler.postDelayed(this, 20_000)
        }
    }

    /** عدّاد التشغيل: بيحسب وقت السماع الفعلي (مش الـ seek)، وبيعدّ الأغنية بعد 30 ثانية أو نص مدتها لو أقصر. */
    private val countTick = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (!p.isPlaying) return
            listenedMs += COUNT_TICK_MS
            if (!counted && listenedMs >= countThresholdMs(p.duration)) countPlay(p)
            if (!counted) handler.postDelayed(this, COUNT_TICK_MS)
        }
    }

    /**
     * تكرار A-B: رسالة ExoPlayer عند الموضع B بالظبط (من غير polling). لما الرسالة توصل بنقفز لـ A.
     * لو المستخدم عمل seek بعد B الرسالة مش بتتسلّم، فمبنرجّعوش غصب. بتشتغل والشاشة مقفولة لأنها في الخدمة.
     */
    private var abMessage: PlayerMessage? = null

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun armAb(r: AbRange) {
        abMessage?.cancel()
        abMessage = null
        val exo = player as? ExoPlayer ?: return
        if (!r.active) return
        abMessage = exo.createMessage { _, _ -> exo.seekTo(r.a) }
            .setLooper(Looper.getMainLooper())
            .setPosition(exo.currentMediaItemIndex, r.b)
            .setDeleteAfterDelivery(false)
            .send()
    }

    /**
     * مستوى الصوت = تطبيع ReplayGain (الخفض هنا، والرفع في [ZestAudioProcessor]) × fade أول وآخر الأغنية. ExoPlayer مفيهوش crossfade متراكب،
     * فبنعمل fade-out في آخر الأغنية و fade-in في أول اللي بعدها (gapless فمفيش فجوة).
     */
    private fun applyVolume() {
        val p = player ?: return
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val g = if (settings.normalize) gainVolume(trackGainDb) else 1f
        // الجزء الموجب (الأغاني الواطية) بيترفع جوّه الـ AudioProcessor لأن p.volume ما بيعدّيش 1.0
        GainState.boost = if (settings.normalize) boostFactor(trackGainDb) else 1f
        val sleepLeft = SleepTimer.endsAt.value?.let { it - SystemClock.elapsedRealtime() }
        val v = (g * fadeFactor(p.currentPosition, dur, settings.fadeSec * 1000L) * sleepFadeFactor(sleepLeft)).coerceIn(0f, 1f)
        if (p.volume != v) p.volume = v
    }

    /** مؤقّت النوم في آخر ثواني (الصوت بيتخفّت)؟ وقتها بنحدّث الصوت أسرع. */
    private fun sleepFading(): Boolean = SleepTimer.endsAt.value?.let { it - SystemClock.elapsedRealtime() < SLEEP_FADE_MS } == true

    private val volumeTick = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (!p.isPlaying) return
            applyVolume()
            val fade = settings.fadeSec * 1000L
            val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            val pos = p.currentPosition
            val inZone = fade > 0 && dur > 0 && (pos < fade || dur - pos < fade)
            handler.postDelayed(this, if (inZone || sleepFading()) 50L else if (fade > 0) 100L else 500L)
        }
    }

    /** سماعة اتوصّلت: بنستنى لحظة لحد ما المسار يستقر، وبعدين نشغّل لو فيه طابور وواقف. */
    private val headsetPlay = Runnable {
        val p = player ?: return@Runnable
        if (settings.startOnHeadset && p.mediaItemCount > 0 && !p.playWhenReady) p.startPlayback()
    }

    /** نوع الخرج الحالي (بلوتوث/USB/سلكي/سبيكر) من الأجهزة المتوصّلة، عشان الـ EQ يطبّق preset الخرج ده. */
    private fun detectOutput(): OutputKind {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val kinds = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { d ->
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID -> OutputKind.BLUETOOTH
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputKind.USB
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> OutputKind.WIRED
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputKind.SPEAKER
                else -> if (Build.VERSION.SDK_INT >= 31 && d.type == AudioDeviceInfo.TYPE_BLE_HEADSET) OutputKind.BLUETOOTH else null
            }
        }.toSet()
        return pickOutput(kinds)
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            EqualizerHub.setOutput(detectOutput())
        }

        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            EqualizerHub.setOutput(detectOutput())
            if (!settings.startOnHeadset || SystemClock.elapsedRealtime() < deviceEventsIgnoredUntil) return
            if (addedDevices.none { it.isSink && isHeadsetDevice(it.type) }) return
            handler.removeCallbacks(headsetPlay)
            handler.postDelayed(headsetPlay, 800L)
        }
    }

    private fun isHeadsetDevice(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    /**
     * أندرويد 12+ بيمنع بدء foreground service من الخلفية (مثلًا "شغّل لما سماعة تتوصل" والتطبيق مقفول من فترة).
     * Media3 بيبلّغنا بدل ما الخدمة تقع: بنوقّف التشغيل (من غير foreground النظام ممكن يقتل العملية في أي لحظة)
     * ونطلّع إشعار عادي، ضغطة عليه بتفتح التطبيق وتكمّل من آخر طابور (والتشغيل من واجهة ظاهرة مسموح).
     */
    private val fgsListener = object : MediaSessionService.Listener {
        @androidx.annotation.RequiresApi(31)
        override fun onForegroundServiceStartNotAllowedException() {
            player?.pause()
            showResumeNotification()
        }
    }

    private fun showResumeNotification() {
        try {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(RESUME_CHANNEL, getString(R.string.resume_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = PendingIntent.getActivity(
                this, 30, PlayerWidget.autoplayIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n: Notification = Notification.Builder(this, RESUME_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_zest)
                .setContentTitle(getString(R.string.resume_title))
                .setContentText(getString(R.string.resume_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(RESUME_NOTIFICATION_ID, n)
        } catch (e: Exception) {
            // الإشعار مش أساسي (ممكن صلاحية الإشعارات مرفوضة): مش لازم يوقّع الخدمة
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_TRACKS_CHANGED,
                )
            ) applyVolume()
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) PlayerWidget.update(applicationContext)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) { saveIds(); armAb(AbLoop.range.value) }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) refreshLayout()
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) saveMeta()
            // السجل: أول ما الأغنية تبدأ فعلًا. العدّاد نفسه بيتحسب بعد 30 ثانية سماع (countTick)
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying && !historyPushed) pushHistory(player)
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                handler.removeCallbacks(periodicSave)
                handler.removeCallbacks(volumeTick)
                handler.removeCallbacks(countTick)
                if (player.isPlaying && !counted) handler.postDelayed(countTick, COUNT_TICK_MS)
                if (player.isPlaying) handler.post(volumeTick)
                if (player.isPlaying) {
                    errorStreak = 0
                    handler.postDelayed(periodicSave, 20_000)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            trackGainDb = replayGainDb(tracks)
            applyVolume()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            counted = false
            historyPushed = false
            listenedMs = 0L
            handler.removeCallbacks(countTick)
            // أغنية جديدة => نمسح A-B وقيمة الـ gain القديمة (لحد ما onTracksChanged يقرا tag الجديدة)،
            // إلا لو ده تكرار نفس الأغنية بـ Repeat One (نفس الـ tracks ومفيش onTracksChanged تاني)
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) { AbLoop.clear(); trackGainDb = null }
            val p = player ?: return
            restoreLongPosition(p, mediaItem, reason)
            if (p.isPlaying && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                pushHistory(p)
                handler.postDelayed(countTick, COUNT_TICK_MS)
            }
        }

        /** عدّينا من ملف لملف: لو ده ملف طويل متتبّع نحدّث مكانه (أو نمسحه لو خلص لوحده). */
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (!settings.allAudio || oldPosition.mediaItemIndex == newPosition.mediaItemIndex) return
            val id = oldPosition.mediaItem?.mediaId?.toLongOrNull() ?: return
            if (!longPos.isTracked(id)) return
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) longPos.clear(id)
            else longPos.get(id)?.let { (_, dur) -> longPos.save(id, oldPosition.positionMs, dur) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.onPausedAtEnd()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            EqualizerHub.attach(applicationContext, audioSessionId)
        }

        /** ملف بايظ/اتمسح: نقفز للي بعده، ولو الطابور كله بايظ نقف بدل ما نلف للأبد. */
        override fun onPlayerError(error: PlaybackException) {
            val p = player ?: return
            errorStreak++
            if (shouldSkipAfterError(errorStreak, p.mediaItemCount) && p.hasNextMediaItem()) {
                p.seekToNextMediaItem()
                p.prepare()
                p.play()
            } else {
                errorStreak = 0
                p.pause()
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        resume = ResumeStore(applicationContext)
        favorites = FavoritesAccess(applicationContext)
        longPos = LongFormPositions(applicationContext)
        counts = PlayCounts(applicationContext)
        history = PlayHistory(applicationContext)
        settings = PlayerSettings(applicationContext)
        // Balance / Mono: الـ processor بيقرا من StereoState، فلازم نرجّع آخر قيمة محفوظة قبل أول تشغيل
        StereoState.balance = settings.balance
        StereoState.mono = settings.mono
        // ZestRenderersFactory = نفس الـ renderers الافتراضية + ZestAudioProcessor (Balance/Mono وسحب عيّنات الـ Visualizer)
        val exo = ExoPlayer.Builder(this, ZestRenderersFactory(applicationContext, feedTap = true))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)   // السماعة اتفصلت => pause
            .setWakeMode(C.WAKE_MODE_LOCAL)      // الشاشة مقفولة والتشغيل مكمّل
            .build()
        exo.playbackParameters = PlaybackParameters(settings.speed)
        exo.skipSilenceEnabled = settings.skipSilence
        exo.addListener(listener)
        EqualizerHub.setOutput(detectOutput())
        EqualizerHub.attach(applicationContext, exo.audioSessionId)
        // ضغطة على إشعار التشغيل / كارت الميديا في شاشة القفل بتفتح التطبيق (Media3 بياخد الـ content intent من sessionActivity)
        val openApp = PendingIntent.getActivity(
            this, 40,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, exo).setSessionActivity(openApp).setCallback(sessionCallback).build()
        favorites.prefs.registerOnSharedPreferenceChangeListener(favPrefsListener)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_zest) },
        )
        player = exo
        scope.launch { AbLoop.range.collect { armAb(it) } }
        setListener(fgsListener)
        scope.launch { SleepTimer.endsAt.collect { PlayerWidget.update(applicationContext) } }
        // تشغيل تلقائي لما سماعة تتوصل (الإعداد بيتقرا وقت الحدث). أول إشعارات بعد التسجيل بنتجاهلها.
        deviceEventsIgnoredUntil = SystemClock.elapsedRealtime() + 3_000L
        (getSystemService(AUDIO_SERVICE) as AudioManager).registerAudioDeviceCallback(deviceCallback, handler)
        PlayerWidget.update(applicationContext)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** الواجهة اتشالت من الـ recents: نكمّل لو شغّال، وإلا نقفل الخدمة. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(periodicSave)
        abMessage?.cancel()
        scope.cancel()
        favorites.prefs.unregisterOnSharedPreferenceChangeListener(favPrefsListener)
        resumeExecutor.shutdown()
        handler.removeCallbacks(volumeTick)
        handler.removeCallbacks(countTick)
        handler.removeCallbacks(headsetPlay)
        (getSystemService(AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(deviceCallback)
        AbLoop.clear()
        saveMeta()
        player = null
        PlayerWidget.update(applicationContext)   // الخدمة وقفت: زرار الـ widget يبقى "افتح وشغّل"
        EqualizerHub.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** الملفات الخارجية (فتح من مدير الملفات) id بتاعها -1: مش بتدخل العدّاد ولا السجل. */
    private fun currentLibraryId(p: Player): Long? =
        p.currentMediaItem?.mediaId?.toLongOrNull()?.takeIf { it >= 0 }

    private fun pushHistory(p: Player) {
        historyPushed = true
        currentLibraryId(p)?.let { history.push(it) }
    }

    private fun countPlay(p: Player) {
        counted = true
        currentLibraryId(p)?.let { counts.inc(it) }
    }

    // ───────── أزرار الإشعار (مفضّلة / shuffle / repeat) ─────────

    private val favCmd = SessionCommand(CMD_FAV, Bundle.EMPTY)
    private val shuffleCmd = SessionCommand(CMD_SHUFFLE, Bundle.EMPTY)
    private val repeatCmd = SessionCommand(CMD_REPEAT, Bundle.EMPTY)

    /** لما المفضّلة تتغيّر من الواجهة بنحدّث شكل القلب في الإشعار. */
    private val favPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "fav") { refreshLayout(); PlayerWidget.update(applicationContext) }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun customLayout(): ImmutableList<CommandButton> {
        val p = player ?: return ImmutableList.of()
        val id = currentLibraryId(p)
        val fav = id != null && id in favorites.ids()
        val favBtn = CommandButton.Builder(if (fav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(getString(if (fav) R.string.remove_from_favorites else R.string.add_to_favorites))
            .setSessionCommand(favCmd)
            .setEnabled(id != null)
            .build()
        val shuffleBtn = CommandButton.Builder(if (p.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
            .setDisplayName(getString(if (p.shuffleModeEnabled) R.string.shuffle_on else R.string.shuffle_off))
            .setSessionCommand(shuffleCmd)
            .build()
        val repeatBtn = CommandButton.Builder(
            when (p.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            },
        )
            .setDisplayName(getString(when (p.repeatMode) { Player.REPEAT_MODE_ONE -> R.string.repeat_one; Player.REPEAT_MODE_ALL -> R.string.repeat_all; else -> R.string.repeat_off }))
            .setSessionCommand(repeatCmd)
            .build()
        return ImmutableList.of(favBtn, shuffleBtn, repeatBtn)
    }

    private fun refreshLayout() {
        session?.setCustomLayout(customLayout())
    }

    private val resumeExecutor: ListeningExecutorService by lazy { MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()) }

    @androidx.annotation.OptIn(UnstableApi::class)
    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(favCmd).add(shuffleCmd).add(repeatCmd).build(),
                )
                .setCustomLayout(customLayout())
                .build()

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            val p = player ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_SESSION_DISCONNECTED))
            // الأوامر المخصصة (مفضّلة/shuffle/repeat) للنظام (إشعار وشاشة القفل) وتطبيقنا بس، مش لأي تطبيق تاني متوصّل بالـ session
            if (!controller.isTrusted && controller.packageName != packageName) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
            }
            when (customCommand.customAction) {
                CMD_FAV -> currentLibraryId(p)?.let { favorites.toggle(it); refreshLayout() }
                CMD_SHUFFLE -> p.shuffleModeEnabled = !p.shuffleModeEnabled
                CMD_REPEAT -> p.repeatMode = when (p.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /**
         * ضغطة Play من البلوتوث/السماعة والطابور فاضي (العملية اتقتلت والتطبيق مقفول): بنبني الطابور المحفوظ
         * من [ResumeStore] والـ MediaStore ونكمّل من آخر مكان. من غير ده الضغطة مش بتعمل حاجة.
         */
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val ids = resume.ids()
            val meta = resume.meta()
            if (ids.isEmpty() || meta == null) return Futures.immediateFailedFuture(UnsupportedOperationException("no saved queue"))
            return resumeExecutor.submit<MediaSession.MediaItemsWithStartPosition> {
                val tracks = loadTracks(
                    contentResolver, getString(R.string.unknown_title), getString(R.string.unknown_artist), getString(R.string.unknown_album),
                    minDurationMs = settings.minDurationSec * 1000L, excluded = settings.excludedFolders, allAudio = settings.allAudio,
                )
                val byId = tracks.associateBy { it.id }
                val queue = ids.mapNotNull { byId[it] }
                if (queue.isEmpty()) throw IllegalStateException("saved queue is gone")
                val idx = remapIndex(ids, meta.index, byId.keys)
                handler.post {
                    player?.let {
                        it.shuffleModeEnabled = meta.shuffle
                        it.repeatMode = meta.repeat.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
                    }
                }
                MediaSession.MediaItemsWithStartPosition(queue.map { it.toMediaItem() }, idx ?: 0, if (idx != null) meta.positionMs else 0L)
            }
        }
    }

    private fun saveIds() {
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        resume.saveIds((0 until p.mediaItemCount).mapNotNull { p.getMediaItemAt(it).mediaId.toLongOrNull() })
    }

    /** أغنية جديدة بدأت من الأول وفيها مكان وقوف محفوظ (بودكاست/كتاب صوتي): نكمّل منه. */
    private fun restoreLongPosition(p: Player, item: MediaItem?, reason: Int) {
        if (!settings.allAudio || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
        val id = item?.mediaId?.toLongOrNull() ?: return
        val (pos, dur) = longPos.get(id) ?: return
        val target = resumePositionFor(pos, dur)
        if (target > 0 && p.currentPosition <= 1_500L) p.seekTo(target)
    }

    /** بيحفظ مكان الوقوف في الملف الطويل الحالي (20 دقيقة+) لما "كل الصوتيات" شغّال. */
    private fun saveLongPosition(p: Player) {
        if (!settings.allAudio) return
        val id = p.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (!isLongForm(dur)) return
        val pos = p.currentPosition.coerceAtLeast(0)
        if (resumePositionFor(pos, dur) == 0L) { if (pos > 0 && longPos.isTracked(id)) longPos.clear(id); return }
        longPos.save(id, pos, dur)
    }

    private fun saveMeta() {
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        saveLongPosition(p)
        resume.saveMeta(ResumeMeta(p.currentMediaItemIndex, p.currentPosition.coerceAtLeast(0), p.shuffleModeEnabled, p.repeatMode))
    }

    companion object {
        private const val RESUME_CHANNEL = "zest_player_resume"
        private const val RESUME_NOTIFICATION_ID = 4101
        private const val COUNT_TICK_MS = 1_000L
        private const val CMD_FAV = "zest.fav"
        private const val CMD_SHUFFLE = "zest.shuffle"
        private const val CMD_REPEAT = "zest.repeat"

        /**
         * نفس العملية بتاعة الواجهة، فالواجهة بتكلّم الـ player مباشرة (من غير IPC).
         * ده بيتجنّب حد الـ Binder (1MB) لما نبعت طابور بآلاف الأغاني.
         */
        @Volatile
        var player: Player? = null
            private set
    }
}

/**
 * ReplayGain من الـ tags المدمجة في الملف (بيدوّر في الـ metadata بتاع المسار الصوتي المختار):
 * ID3 (TXXX: REPLAYGAIN_TRACK_GAIN) و Vorbis/FLAC/Opus (REPLAYGAIN_TRACK_GAIN أو R128_TRACK_GAIN).
 * الأولوية: track gain ثم R128 ثم album gain. null = مفيش tag.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun replayGainDb(tracks: Tracks): Double? {
    var track: Double? = null
    var album: Double? = null
    var r128: Double? = null
    for (g in tracks.groups) {
        if (g.type != C.TRACK_TYPE_AUDIO || !g.isSelected) continue
        for (i in 0 until g.length) {
            val md = g.getTrackFormat(i).metadata ?: continue
            for (j in 0 until md.length()) {
                when (val e = md.get(j)) {
                    is TextInformationFrame -> if (e.id == "TXXX") {
                        val v = e.values.firstOrNull()
                        when (e.description?.uppercase()) {
                            "REPLAYGAIN_TRACK_GAIN" -> track = parseGainDb(v) ?: track
                            "REPLAYGAIN_ALBUM_GAIN" -> album = parseGainDb(v) ?: album
                        }
                    }
                    is VorbisComment -> when (e.key.uppercase()) {
                        "REPLAYGAIN_TRACK_GAIN" -> track = parseGainDb(e.value) ?: track
                        "REPLAYGAIN_ALBUM_GAIN" -> album = parseGainDb(e.value) ?: album
                        "R128_TRACK_GAIN" -> r128 = e.value.trim().toIntOrNull()?.let { r128ToDb(it) } ?: r128
                    }
                }
            }
        }
    }
    return track ?: r128 ?: album
}
