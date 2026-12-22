// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

import android.content.Context
import android.content.res.Configuration
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.perihellauncher.data.OptionsStore
import io.github.perihellauncher.data.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A Quick Settings tile that switches Perihel between light and dark. The tile is "on"
 * while Perihel is dark. Tapping it picks light or dark on purpose, so "follow the system"
 * is then left until it is chosen again in the settings.
 */
class ThemeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        scope.launch { show(isDark(this@ThemeTileService)) }
    }

    override fun onClick() {
        scope.launch {
            val dark = !isDark(this@ThemeTileService)
            OptionsStore(this@ThemeTileService).setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
            show(dark)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(dark: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (dark) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    companion object {
        /** True when Perihel is dark now, by its own choice or by following the system. */
        suspend fun isDark(context: Context): Boolean = when (OptionsStore(context).theme.first().mode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM ->
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
    }
}
