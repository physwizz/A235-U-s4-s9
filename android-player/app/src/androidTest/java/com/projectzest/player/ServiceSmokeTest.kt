package com.projectzest.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** اختبارات على جهاز/emulator للخدمة والـ widget والـ Play next مع الـ shuffle (كلها كانت من غير تجربة). */
@RunWith(AndroidJUnit4::class)
class ServiceSmokeTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private var future: ListenableFuture<MediaController>? = null

    @After fun tearDown() {
        // release() لازم على الـ main thread (media3 بيتأكد من الـ application looper)
        future?.let { f -> inst.runOnMainSync { MediaController.releaseFuture(f) } }
    }

    @Test fun the_service_starts_and_exposes_the_player() {
        // البناء على الـ main thread، والانتظار (get) على thread الاختبار عشان ما نعمل deadlock
        var f: ListenableFuture<MediaController>? = null
        inst.runOnMainSync {
            f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, PlayerService::class.java))).buildAsync()
        }
        future = f
        assertNotNull(f!!.get(15, TimeUnit.SECONDS))
        assertNotNull(PlayerService.player)
    }

    @Test fun widget_update_and_controls_without_a_queue_do_not_crash() {
        inst.runOnMainSync { PlayerWidget.update(ctx) }
        // PREV/NEXT من غير طابور بيرجعوا فورًا (TOGGLE بيفتح التطبيق فمش بنجرّبه هنا)
        // الـ receiver بيقرا الـ player، والـ BroadcastReceiver الحقيقي بيشتغل على الـ main thread
        inst.runOnMainSync {
            WidgetControlReceiver().onReceive(ctx, Intent(PlayerWidget.ACTION_PREV))
            WidgetControlReceiver().onReceive(ctx, Intent(PlayerWidget.ACTION_NEXT))
        }
    }

    @Test fun add_to_queue_in_shuffle_mode_plays_last() {
        var error: Throwable? = null
        var lastInOrder = -1
        var count = -1
        inst.runOnMainSync {
            val p = ExoPlayer.Builder(ctx).build()
            try {
                p.setMediaItems(List(30) { MediaItem.fromUri("content://zest.test/audio/$it") })
                p.shuffleModeEnabled = true
                p.seekTo(7, 0L)
                p.addLastRespectingShuffle(MediaItem.fromUri("content://zest.test/audio/new"))
                count = p.mediaItemCount
                lastInOrder = shuffleOrderOf(p.currentTimeline).last()
            } catch (t: Throwable) {
                error = t
            } finally {
                p.release()
            }
        }
        error?.let { throw it }
        assertEquals(31, count)
        assertEquals(30, lastInOrder)
    }

    @Test fun play_next_in_shuffle_mode_is_really_next() {
        var error: Throwable? = null
        var nextIdx = -1
        var expected = -1
        var size = -1
        inst.runOnMainSync {
            val p = ExoPlayer.Builder(ctx).build()
            try {
                p.setMediaItems(List(30) { MediaItem.fromUri("content://zest.test/audio/$it") })
                p.shuffleModeEnabled = true
                p.seekTo(7, 0L)
                p.addNextRespectingShuffle(MediaItem.Builder().setMediaId("new").setUri("content://zest.test/audio/new").build())
                expected = p.currentMediaItemIndex + 1
                nextIdx = p.currentTimeline.getNextWindowIndex(p.currentMediaItemIndex, Player.REPEAT_MODE_OFF, true)
                size = p.mediaItemCount
                assertEquals("new", p.getMediaItemAt(expected).mediaId)
            } catch (t: Throwable) {
                error = t
            } finally {
                p.release()
            }
        }
        error?.let { throw it }
        assertEquals(31, size)
        assertEquals(expected, nextIdx)
    }
}
