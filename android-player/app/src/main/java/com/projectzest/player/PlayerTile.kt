package com.projectzest.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.media3.common.Player

/**
 * Quick Settings tile: ضغطة واحدة تشغّل/توقّف. لو الخدمة مش شغّالة بيفتح التطبيق ويكمّل من آخر طابور محفوظ.
 * الـ tile والخدمة في نفس العملية، فبنكلّم الـ player مباشرة.
 */
class PlayerTileService : TileService() {
    private var attached: Player? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    override fun onStartListening() {
        super.onStartListening()
        attached = PlayerService.player?.also { it.addListener(listener) }
        refresh()
    }

    override fun onStopListening() {
        attached?.removeListener(listener)
        attached = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val p = PlayerService.player
        if (p != null && p.mediaItemCount > 0) {
            p.togglePlayback()
            refresh()
            return
        }
        val i = PlayerWidget.autoplayIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 20, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val p = PlayerService.player
        val live = p != null && p.mediaItemCount > 0
        val playing = live && uiPlaying(p!!.playWhenReady, p.playbackState)
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= 29) {
            val title = if (live) p!!.currentMediaItem?.mediaMetadata?.title?.toString() else null
            tile.subtitle = title?.takeIf { it.isNotBlank() } ?: getString(R.string.tile_tap_to_play)
        }
        tile.updateTile()
    }
}

/** tile تاني: عشوائي للكل بضغطة. */
class ShuffleTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.shuffle_all)
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PlayerWidget.activity(this, 63, MainActivity.ACTION_SHUFFLE_ALL))
        } else {
            val i = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SHUFFLE_ALL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}
