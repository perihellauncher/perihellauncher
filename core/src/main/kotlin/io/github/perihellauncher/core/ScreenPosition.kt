// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * How the phone is held: each position keeps its own grid and arrangement. [UNFOLDED] is a big
 * screen (the inside of a foldable, a tablet) whichever way it is turned.
 */
enum class ScreenPosition(val suffix: String) {
    PORTRAIT(""),
    LANDSCAPE("_land"),
    UNFOLDED("_unfold"),
    ;

    companion object {
        /** A screen this wide on its short side counts as unfolded. */
        const val UNFOLDED_MIN_DP = 600

        fun of(widthDp: Int, heightDp: Int, smallestWidthDp: Int): ScreenPosition = when {
            smallestWidthDp >= UNFOLDED_MIN_DP -> UNFOLDED
            widthDp > heightDp -> LANDSCAPE
            else -> PORTRAIT
        }
    }
}

/** Where the grid stands when the screen is wider than it needs. */
enum class GridAlign { START, CENTER, END }
