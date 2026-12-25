// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.runtime.compositionLocalOf
import io.github.perihellauncher.core.AppIconSizes
import io.github.perihellauncher.core.IconLook

/** The icon sizes per place, and whether a dragged icon wiggles. */
val LocalIconLook = compositionLocalOf { IconLook() }

/** The size of single icons, on top of the size of their place. */
val LocalAppIconSizes = compositionLocalOf { AppIconSizes() }
