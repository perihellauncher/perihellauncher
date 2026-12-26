// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.res.Configuration
import io.github.perihellauncher.core.ScreenPosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The screen position the launcher shows now. The stores read and change the arrangement of
 * this position; the launcher sets it whenever the screen turns or unfolds.
 */
object ScreenPositions {
    private val state = MutableStateFlow(ScreenPosition.PORTRAIT)
    val current: StateFlow<ScreenPosition> = state

    fun of(config: Configuration): ScreenPosition =
        ScreenPosition.of(config.screenWidthDp, config.screenHeightDp, config.smallestScreenWidthDp)

    fun update(config: Configuration) = set(of(config))

    fun set(position: ScreenPosition) {
        state.value = position
    }
}
