// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle

/** Material You colours from the wallpaper (Android 12+), light or dark like the system. */
@Composable
fun PerihelTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colors, content = content)
}

/** Text drawn straight on the wallpaper: white with a soft shadow, readable on any image. */
object OnWallpaper {
    val textColor = Color.White
    private val shadow = Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 2f), blurRadius = 6f)

    fun style(base: TextStyle): TextStyle = base.copy(color = textColor, shadow = shadow)
}
