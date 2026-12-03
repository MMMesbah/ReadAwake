package com.readawake.app.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.readawake.app.MainActivity
import com.readawake.app.R
import com.readawake.app.data.KeepAwakeController
import com.readawake.app.data.ToggleOutcome

/**
 * Quick Settings active tile that starts or stops [com.readawake.app.service.KeepAwakeService]
 * directly without opening the app.
 */
class ReadAwakeTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val controller = KeepAwakeController.getInstance(applicationContext)
        when (controller.toggle()) {
            ToggleOutcome.Success -> syncTileState()
            ToggleOutcome.BackgroundStartBlocked -> launchMainActivityToStart()
            ToggleOutcome.StartFailed -> syncTileState()
        }
    }

    private fun launchMainActivityToStart() {
        if (isLocked) {
            unlockAndRun { startActivityFallback() }
        } else {
            startActivityFallback()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityFallback() {
        val intent = MainActivity.createAutoStartFromTileIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_OPEN_APP,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val state = KeepAwakeController.getInstance(applicationContext).state.value

        tile.label = getString(R.string.tile_label)
        tile.state = if (state.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(
            this,
            if (state.isActive) R.drawable.ic_tile_read_awake_on else R.drawable.ic_tile_read_awake
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (state.isActive) {
                getString(state.selectedMode.labelRes)
            } else {
                getString(R.string.tile_subtitle_off)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = if (state.isActive) {
                getString(R.string.tile_state_on_format, getString(state.selectedMode.labelRes))
            } else {
                getString(R.string.tile_state_off)
            }
        }

        tile.updateTile()
    }

    private companion object {
        const val REQUEST_CODE_OPEN_APP = 1001
    }
}
