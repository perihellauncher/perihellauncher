// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.wallpaper

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlin.math.max
import kotlin.math.min

/**
 * The main colour of the wallpaper, for the "From the wallpaper" colour choice. Perihel's own
 * wallpapers know it from drawing them; for any other wallpaper Android's own reading is used,
 * taking its most colourful colour. Null when the wallpaper has no colour to speak of.
 */
object WallpaperTint {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun colour(context: Context): Flow<Int?> = SunWallpaper.setup(context)
        .flatMapLatest { setup -> if (setup.enabled) flowOf(setup.accent) else system(context.applicationContext) }
        .distinctUntilChanged()

    private fun system(context: Context): Flow<Int?> = callbackFlow {
        val manager = WallpaperManager.getInstance(context)
        trySend(runCatching { pick(manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) }.getOrNull())
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) trySend(pick(colors))
        }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        awaitClose { manager.removeOnColorsChangedListener(listener) }
    }

    private fun pick(colors: WallpaperColors?): Int? {
        colors ?: return null
        return listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
            .map { it.toArgb() }
            .filter { saturation(it) >= 0.15f }
            .maxByOrNull(::saturation)
    }

    private fun saturation(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        return if (hi == 0) 0f else (hi - lo) / hi.toFloat()
    }
}
