package com.projectzest.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow

/** مؤقّت النوم: بيوقّف التشغيل بعد N دقيقة. شغّال طول ما العملية عايشة (حتى لو الواجهة اتقفلت). */
object SleepTimer {
    /** وقت الانتهاء بـ SystemClock.elapsedRealtime، أو null لو مفيش مؤقّت. */
    val endsAt = MutableStateFlow<Long?>(null)
    /** true = هيوقف عند نهاية الأغنية الحالية (ExoPlayer.pauseAtEndOfMediaItems). */
    val endOfSong = MutableStateFlow(false)
    private val handler = Handler(Looper.getMainLooper())
    private val fire = Runnable {
        endsAt.value = null
        PlayerService.player?.pause()
    }

    fun start(minutes: Int) {
        clearEos()
        handler.removeCallbacks(fire)
        val ms = minutes * 60_000L
        endsAt.value = SystemClock.elapsedRealtime() + ms
        handler.postDelayed(fire, ms)
    }

    /** يزوّد على المؤقّت الشغّال (لو فيه واحد). */
    fun extend(minutes: Int) {
        val end = endsAt.value ?: return
        handler.removeCallbacks(fire)
        val now = SystemClock.elapsedRealtime()
        val left = (end - now).coerceAtLeast(0L) + minutes * 60_000L
        endsAt.value = now + left
        handler.postDelayed(fire, left)
    }

    fun startEndOfSong() {
        handler.removeCallbacks(fire)
        endsAt.value = null
        (PlayerService.player as? ExoPlayer)?.pauseAtEndOfMediaItems = true
        endOfSong.value = true
    }

    /** بيتنادى من الخدمة لما التشغيل يقف فعلًا عند نهاية الأغنية. */
    fun onPausedAtEnd() = clearEos()

    private fun clearEos() {
        if (endOfSong.value) (PlayerService.player as? ExoPlayer)?.pauseAtEndOfMediaItems = false
        endOfSong.value = false
    }

    fun cancel() {
        clearEos()
        handler.removeCallbacks(fire)
        endsAt.value = null
    }
}
