package com.projectzest.files

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * Quick Settings tiles (idea 27). Three slots; each runs one root command saved in Settings > Quick Settings tiles.
 * A harmless command runs on tap. A command the guard flags as risky asks first in a dialog. An empty slot opens the app.
 */
abstract class BaseZestTile(private val slot: Int) : TileService() {
    private fun cfg(): QuickTiles.Tile? =
        QuickTiles.parse(getSharedPreferences("state", Context.MODE_PRIVATE).getString(QuickTiles.key(slot), null))

    private fun refresh() {
        val t = qsTile ?: return
        t.label = cfg()?.label ?: "Zest ${slot + 1}"
        t.state = Tile.STATE_INACTIVE
        t.updateTile()
    }

    override fun onStartListening() = refresh()

    override fun onClick() {
        val t = cfg()
        if (t == null) { openApp(); return }
        when (val d = QuickTiles.decide(t)) {
            is QuickTiles.Decision.Run -> run(t)
            is QuickTiles.Decision.Confirm -> showDialog(
                AlertDialog.Builder(this)
                    .setTitle(t.label)
                    .setMessage(tr(d.risk.en, d.risk.ar) + "\n\n" + t.command)
                    .setPositiveButton(tr("Run", "نفّذ")) { _, _ -> run(t) }
                    .setNegativeButton(tr("Cancel", "إلغاء"), null)
                    .create(),
            )
        }
    }

    private fun run(t: QuickTiles.Tile) {
        val ctx = applicationContext
        thread {
            val r = Shell.run(t.command, true)
            val e = r.errText()
            Audit.add(ctx, true, "tile", t.label + ": " + t.command.take(120), e)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(ctx, if (e == null) "${t.label}: ${tr("done", "تمّ")}" else "${t.label}: $e", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openApp() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, slot, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
    }
}

class ZestTile1 : BaseZestTile(0)
class ZestTile2 : BaseZestTile(1)
class ZestTile3 : BaseZestTile(2)
