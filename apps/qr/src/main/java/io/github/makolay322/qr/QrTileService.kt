package io.github.makolay322.qr

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: one tap collapses the shade and opens the QR scanner. */
class QrTileService : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        // On the lock screen the activity would stay hidden behind the keyguard: unlock first.
        if (isLocked) unlockAndRun { openScanner() } else openScanner()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openScanner() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(ACTION_QR_SCAN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        const val ACTION_QR_SCAN = "io.github.makolay322.qr.action.SCAN"
    }
}
