package dev.jarvis.astra63.opening

import android.annotation.SuppressLint
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A tile in the quick settings that opens Jarvis listening. */
class JarvisTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        // Jarvis only listens once the phone is unlocked and it can be seen.
        if (isLocked) unlockAndRun(::open) else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(Opening.Talk.pending(this))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(Opening.Talk.intent(this))
        }
    }
}
