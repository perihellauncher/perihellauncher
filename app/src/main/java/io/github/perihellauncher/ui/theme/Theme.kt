// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import io.github.perihellauncher.core.FontSetup
import io.github.perihellauncher.data.OptionsStore
import io.github.perihellauncher.data.ThemeMode
import io.github.perihellauncher.data.ThemeOptions
import io.github.perihellauncher.wallpaper.WallpaperTint

/**
 * How see-through the parts of the launcher are, from the theme settings
 * (1 = solid). [dark] is the light/dark choice in effect.
 */
data class Look(
    val dark: Boolean = true,
    val dockAlpha: Float = 0.88f,
    val drawerAlpha: Float = 0.62f,
    val panelAlpha: Float = 0.85f,
    val blur: Int = 0,
)

val LocalLook = staticCompositionLocalOf { Look() }

/**
 * The Perihel theme: Material You colours, one chosen colour or the wallpaper's main colour,
 * light or dark like the phone or as chosen, and optionally pure black (AMOLED).
 * The launcher and the settings share it.
 */
@Composable
fun PerihelTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val store = remember { OptionsStore(context) }
    val options by store.theme.collectAsState(initial = ThemeOptions())
    val dark = when (options.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val wallpaperColour by remember { WallpaperTint.colour(context) }.collectAsState(initial = null)
    val accent = if (options.accentFromWallpaper) wallpaperColour ?: options.accent else options.accent
    val base = when {
        options.dynamicColor && dark -> dynamicDarkColorScheme(context)
        options.dynamicColor -> dynamicLightColorScheme(context)
        else -> accentScheme(Color(accent), dark)
    }
    val colors = if (dark && options.amoled) base.pureBlack() else base
    val look = Look(
        dark = dark,
        dockAlpha = 1f - options.dockTransparency / 100f,
        drawerAlpha = 1f - options.drawerTransparency / 100f,
        panelAlpha = 1f - options.panelTransparency / 100f,
        blur = options.blur,
    )
    val fonts by store.fontSetup.collectAsState(initial = FontSetup())
    val typography = remember(fonts) { Fonts.typography(Fonts.family(context, fonts.main), fonts) }
    val clock = remember(fonts) { ClockFont(Fonts.family(context, fonts.clockFont), Fonts.weight(fonts.clockWeight)) }
    CompositionLocalProvider(LocalLook provides look, LocalClockFont provides clock) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}

/** A colour scheme around one chosen colour, for when Material You is off. */
fun accentScheme(accent: Color, dark: Boolean): ColorScheme {
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    return if (dark) {
        val primary = lerp(accent, Color.White, 0.25f)
        darkColorScheme(
            primary = primary,
            onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White,
            primaryContainer = lerp(accent, Color.Black, 0.55f),
            onPrimaryContainer = lerp(accent, Color.White, 0.8f),
            secondary = lerp(accent, Color.Gray, 0.4f),
            secondaryContainer = lerp(accent, Color.Black, 0.65f),
            onSecondaryContainer = lerp(accent, Color.White, 0.8f),
            surfaceContainerHigh = lerp(Color(0xFF2B2B2F), accent, 0.06f),
            surfaceContainerHighest = lerp(Color(0xFF36363A), accent, 0.06f),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = lerp(accent, Color.White, 0.75f),
            onPrimaryContainer = lerp(accent, Color.Black, 0.6f),
            secondary = lerp(accent, Color.Gray, 0.4f),
            secondaryContainer = lerp(accent, Color.White, 0.8f),
            onSecondaryContainer = lerp(accent, Color.Black, 0.6f),
            surfaceContainerHigh = lerp(Color(0xFFECECF0), accent, 0.05f),
            surfaceContainerHighest = lerp(Color(0xFFE4E4E8), accent, 0.06f),
        )
    }
}

/** Every background pure black, for AMOLED screens; text and accents stay. */
private fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF1A1A1A),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF0E0E0E),
    surfaceContainerHighest = Color(0xFF141414),
)

/** Text drawn straight on the wallpaper: white with a soft shadow, readable on any image. */
object OnWallpaper {
    val textColor = Color.White
    private val shadow = Shadow(color = Color.Black.copy(alpha = 0.7f), offset = Offset(0f, 2f), blurRadius = 10f)

    fun style(base: TextStyle): TextStyle = base.copy(color = textColor, shadow = shadow)
}
