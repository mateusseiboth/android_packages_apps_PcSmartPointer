package org.lineageos.pcsmartpointer.region

import android.app.StatusBarManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.Display

/**
 * The "Select area" Quick Settings tile. Not among the default tiles: it runs only once the person adds
 * it. A click closes the shade, waits for it to be gone, then opens the area tool.
 */
class RegionTileService : TileService() {

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) return unlockAndRun(::startCapture)
        startCapture()
    }

    /** collapsePanels needs STATUS_BAR, which the platform certificate gives. */
    private fun startCapture() {
        getSystemService(StatusBarManager::class.java)?.collapsePanels()
        RegionCapture.start(this, Display.DEFAULT_DISPLAY, SHADE_CLOSE_DELAY_MS)
    }

    companion object {
        /** The shade's closing animation, so it is not in the picture. */
        private const val SHADE_CLOSE_DELAY_MS = 450L
    }
}
