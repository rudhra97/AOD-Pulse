package com.pixel.timedaod.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pixel.timedaod.AodPulseApplication
import com.pixel.timedaod.MainActivity
import com.pixel.timedaod.service.AodTimerService

class AodQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as AodPulseApplication
        if (!app.aodController.hasWriteSecureSettingsPermission()) {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }

        val nextEnabled = !app.preferences.current.enabled
        app.preferences.update { it.copy(enabled = nextEnabled) }
        if (nextEnabled) {
            AodTimerService.start(this)
        } else {
            AodTimerService.stop(this)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val app = application as AodPulseApplication
        val hasPerm = app.aodController.hasWriteSecureSettingsPermission()
        val config = app.preferences.current

        when {
            !hasPerm -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.label = "AOD Pulse"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Setup needed"
                }
            }

            config.enabled -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "AOD Pulse"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${config.durationSeconds}s on lock"
                }
            }

            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "AOD Pulse"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Off"
                }
            }
        }
        tile.updateTile()
    }
}
