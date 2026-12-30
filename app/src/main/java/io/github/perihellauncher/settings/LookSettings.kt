// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.data.ThemeMode

/** Light or dark, and the colours. */
@Composable
internal fun ColumnScope.ThemePage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_theme), onBack) {
        item {
            ChoiceRow(
                title = stringResource(R.string.settings_theme_mode),
                options = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.theme_light),
                    ThemeMode.DARK to stringResource(R.string.theme_dark),
                ),
                selected = theme.mode,
                onPick = viewModel::setThemeMode,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_amoled),
                summary = stringResource(R.string.settings_amoled_summary),
                checked = theme.amoled,
                onChange = viewModel::setAmoled,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_summary),
                checked = theme.dynamicColor,
                onChange = viewModel::setDynamicColor,
            )
        }
        if (!theme.dynamicColor) {
            item {
                AccentPicker(
                    selected = theme.accent.takeUnless { theme.accentFromWallpaper },
                    fromWallpaper = theme.accentFromWallpaper,
                    onFromWallpaper = { viewModel.setAccentFromWallpaper(true) },
                    onPick = viewModel::setAccent,
                )
            }
        }
    }
}

/** How see-through the dock, the drawer and the panels are, and the blur behind them. */
@Composable
internal fun ColumnScope.TransparencyPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_transparency), onBack) {
        item {
            SliderRow(stringResource(R.string.settings_dock_transparency), theme.dockTransparency, viewModel::setDockTransparency)
        }
        item {
            SliderRow(stringResource(R.string.settings_drawer_transparency), theme.drawerTransparency, viewModel::setDrawerTransparency)
        }
        item {
            SliderRow(stringResource(R.string.settings_panel_transparency), theme.panelTransparency, viewModel::setPanelTransparency)
        }
        item {
            SliderRow(
                title = stringResource(R.string.settings_blur),
                value = theme.blur,
                onChange = viewModel::setBlur,
                summary = stringResource(R.string.settings_blur_summary),
                offAtZero = true,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(selected: Int?, fromWallpaper: Boolean, onFromWallpaper: () -> Unit, onPick: (Int) -> Unit) {
    val swatches = SWATCHES
    var hex by remember(selected) { mutableStateOf(selected?.let { "%06X".format(it and 0xFFFFFF) } ?: "") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleMedium)
        FilterChip(
            selected = fromWallpaper,
            onClick = onFromWallpaper,
            label = { Text(stringResource(R.string.settings_accent_wallpaper)) },
            modifier = Modifier.padding(top = 8.dp).testTag("accent_wallpaper"),
        )
        if (fromWallpaper) {
            Text(
                stringResource(R.string.settings_accent_wallpaper_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 12.dp),
        ) {
            swatches.forEach { color ->
                val isSelected = color == selected
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (isSelected) 3.dp else 0.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                        )
                        .clickable { onPick(color) }
                        .testTag("accent_swatch"),
                )
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text.removePrefix("#").take(6).uppercase()
                if (hex.length == 6) hex.toIntOrNull(16)?.let { onPick(0xFF000000.toInt() or it) }
            },
            label = { Text(stringResource(R.string.settings_accent_hex)) },
            prefix = { Text("#") },
            singleLine = true,
            modifier = Modifier.testTag("accent_hex"),
        )
    }
}
