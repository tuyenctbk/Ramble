package com.example.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.audio.RecordingController
import com.example.audio.RecordingPhase

/**
 * Quick Settings tile enabling one-tap lock-screen / notification-shade voice capture.
 */
class RambleQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val isActiveRecording = RecordingController.state.value.phase != RecordingPhase.IDLE
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            if (!isActiveRecording) {
                action = MainActivity.ACTION_QUICK_RECORD
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        unlockAndRun {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pendingIntent = PendingIntent.getActivity(
                        this,
                        REQUEST_CODE_TILE,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pendingIntent)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(launchIntent)
                }
            } catch (_: Exception) {
                try {
                    startActivity(launchIntent)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val phase = RecordingController.state.value.phase
        tile.state = if (phase == RecordingPhase.IDLE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (phase) {
                RecordingPhase.RECORDING -> "Recording…"
                RecordingPhase.PAUSED -> "Paused"
                RecordingPhase.IDLE -> "Tap to talk"
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_TILE = 4301
    }
}
