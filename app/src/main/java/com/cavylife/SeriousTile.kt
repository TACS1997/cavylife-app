package com.cavylife

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: serious mode on / off from the phone's pull-down. */
class SeriousTile : TileService() {
    override fun onStartListening() = show()

    override fun onClick() {
        toggleSerious()
        show()
    }

    private fun show() {
        val t = qsTile ?: return
        t.state = if (App.store.state.value.serious()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(R.string.serious_mode)
        t.updateTile()
    }
}
