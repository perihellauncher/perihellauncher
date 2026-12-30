// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.core.DrawerGrid
import io.github.perihellauncher.core.LeftPart
import io.github.perihellauncher.core.LeftPartSetting
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.ScreenPositions
import io.github.perihellauncher.data.ScrubFocus
import io.github.perihellauncher.ui.GridChoice
import io.github.perihellauncher.ui.GridEditorDialog
import io.github.perihellauncher.ui.PositionChoices
import kotlin.math.roundToInt

/** The desktops, and what holds for the whole home screen. */
@Composable
internal fun ColumnScope.HomePage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val grid by viewModel.desktopGrid.collectAsStateWithLifecycle()
    val desktopGrids by viewModel.desktopGrids.collectAsStateWithLifecycle()
    val desktopEndless by viewModel.desktopEndless.collectAsStateWithLifecycle()
    val layoutLocked by viewModel.layoutLocked.collectAsStateWithLifecycle()
    val allowRotation by viewModel.allowRotation.collectAsStateWithLifecycle()
    // The grid editor opens on the position the phone is held in now.
    val position = ScreenPositions.of(LocalConfiguration.current)
    var editingGrid by remember { mutableStateOf(false) }
    if (editingGrid) {
        GridEditorDialog(
            title = stringResource(R.string.grid_desktops),
            initial = grid,
            columnRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_COLUMNS,
            rowRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_ROWS,
            showSubgrid = true,
            onConfirm = viewModel::setDesktopGrid,
            onDismiss = { editingGrid = false },
            positions = PositionChoices(position, desktopGrids, viewModel::setDesktopGrid, showAlign = true),
        )
    }

    SettingsPage(stringResource(R.string.settings_home), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.grid_desktops),
                summary = stringResource(R.string.grid_size, grid.columns, grid.rows) +
                    if (grid.subgrid) " · " + stringResource(R.string.grid_subgrid) else "",
                onClick = { editingGrid = true },
                chevron = true,
                modifier = Modifier.testTag("setting_desktop_grid"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_desktop_endless),
                summary = stringResource(R.string.setting_desktop_endless_summary),
                checked = desktopEndless,
                onChange = viewModel::setDesktopEndless,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_layout_locked),
                summary = stringResource(R.string.setting_layout_locked_summary),
                checked = layoutLocked,
                onChange = viewModel::setLayoutLocked,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_rotation),
                summary = stringResource(R.string.setting_rotation_summary),
                checked = allowRotation,
                onChange = viewModel::setAllowRotation,
            )
        }
    }
}

/** Widgets on the middle screen and the desktops. */
@Composable
internal fun ColumnScope.WidgetsPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val widgetOverlap by viewModel.widgetOverlap.collectAsStateWithLifecycle()
    val widgetLockBadge by viewModel.widgetLockBadge.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_widgets), onBack) {
        item {
            SwitchRow(
                title = stringResource(R.string.setting_widget_overlap),
                summary = stringResource(R.string.setting_widget_overlap_summary),
                checked = widgetOverlap,
                onChange = viewModel::setWidgetOverlap,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_widget_lock_badge),
                summary = stringResource(R.string.setting_widget_lock_badge_summary),
                checked = widgetLockBadge,
                onChange = viewModel::setWidgetLockBadge,
            )
        }
    }
}

/** The dock: how many places, its pages and its side. */
@Composable
internal fun ColumnScope.DockSettingsPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val dockSlots by viewModel.dockSlots.collectAsStateWithLifecycle()
    val dockSlotsAll by viewModel.dockSlotsAll.collectAsStateWithLifecycle()
    val dockEndless by viewModel.dockEndless.collectAsStateWithLifecycle()
    val dockLeft by viewModel.dockLeft.collectAsStateWithLifecycle()
    // The grid editor opens on the position the phone is held in now.
    val position = ScreenPositions.of(LocalConfiguration.current)
    var editingGrid by remember { mutableStateOf(false) }
    if (editingGrid) {
        GridEditorDialog(
            title = stringResource(R.string.grid_dock),
            initial = GridChoice(1, dockSlots),
            columnRange = null,
            rowRange = DockPage.MIN_SLOTS..DockPage.MAX_APPS,
            showSubgrid = false,
            onConfirm = {},
            onDismiss = { editingGrid = false },
            positions = PositionChoices(
                position,
                dockSlotsAll.mapValues { (_, n) -> GridChoice(1, n) },
                { p, c -> viewModel.setDockSlots(p, c.rows) },
                rowRange = { p -> DockPage.MIN_SLOTS..DockStore.maxSlots(p) },
                // Sideways: two columns, with the drawer button in the last place.
                preview = { p, c -> if (DockStore.twoColumns(p)) GridChoice(2, (c.rows + 2) / 2) else c },
            ),
            rowsLabel = stringResource(R.string.grid_places_label),
        )
    }

    SettingsPage(stringResource(R.string.settings_dock), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.grid_dock),
                summary = pluralStringResource(R.plurals.grid_places, dockSlots, dockSlots),
                onClick = { editingGrid = true },
                chevron = true,
                modifier = Modifier.testTag("setting_dock_grid"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_dock_endless),
                summary = stringResource(R.string.setting_dock_endless_summary),
                checked = dockEndless,
                onChange = viewModel::setDockEndless,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_dock_left),
                summary = stringResource(R.string.setting_dock_left_summary),
                checked = dockLeft,
                onChange = viewModel::setDockLeft,
            )
        }
    }
}

/** The app drawer: tabs, grid, scrolling and hidden apps. */
@Composable
internal fun ColumnScope.DrawerPage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenScrolling: () -> Unit,
    onOpenHidden: () -> Unit,
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val showUnsorted by viewModel.showUnsorted.collectAsStateWithLifecycle()
    val showAll by viewModel.showAll.collectAsStateWithLifecycle()
    val openOnLast by viewModel.openOnLastTab.collectAsStateWithLifecycle()
    val drawerColumns by viewModel.drawerColumns.collectAsStateWithLifecycle()
    val drawerColumnsAll by viewModel.drawerColumnsAll.collectAsStateWithLifecycle()
    val drawerFoldersLocked by viewModel.drawerFoldersLocked.collectAsStateWithLifecycle()
    val mirrored by viewModel.mirrored.collectAsStateWithLifecycle()
    // The grid editor opens on the position the phone is held in now.
    val position = ScreenPositions.of(LocalConfiguration.current)
    var editingGrid by remember { mutableStateOf(false) }
    if (editingGrid) {
        GridEditorDialog(
            title = stringResource(R.string.grid_drawer),
            initial = GridChoice(drawerColumns, DRAWER_PREVIEW_ROWS),
            columnRange = DrawerGrid.MIN_COLUMNS..DrawerGrid.MAX_COLUMNS,
            rowRange = null,
            showSubgrid = false,
            onConfirm = {},
            onDismiss = { editingGrid = false },
            positions = PositionChoices(
                position,
                drawerColumnsAll.mapValues { (_, c) -> GridChoice(c, DRAWER_PREVIEW_ROWS) },
                { p, c -> viewModel.setDrawerColumns(p, c.columns) },
            ),
        )
    }

    SettingsPage(stringResource(R.string.settings_drawer), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.settings_tabs),
                summary = if (config.tabs.isEmpty()) {
                    stringResource(R.string.settings_tabs_summary)
                } else {
                    config.tabs.joinToString(", ") { it.name }
                },
                onClick = onOpenTabs,
                chevron = true,
                modifier = Modifier.testTag("setting_tabs"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.grid_drawer),
                summary = pluralStringResource(R.plurals.grid_columns, drawerColumns, drawerColumns),
                onClick = { editingGrid = true },
                chevron = true,
                modifier = Modifier.testTag("setting_drawer_grid"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_scrolling),
                summary = stringResource(R.string.settings_scrolling_summary),
                onClick = onOpenScrolling,
                chevron = true,
                modifier = Modifier.testTag("setting_scrolling"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_hidden),
                summary = stringResource(R.string.settings_hidden_summary, config.hidden.size),
                onClick = onOpenHidden,
                chevron = true,
                modifier = Modifier.testTag("setting_hidden"),
            )
        }
        item {
            ChoiceRow(
                title = stringResource(R.string.settings_open_on),
                options = listOf(
                    true to stringResource(R.string.open_on_last),
                    false to stringResource(R.string.open_on_first),
                ),
                selected = openOnLast,
                onPick = viewModel::setOpenOnLastTab,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_show_unsorted),
                summary = stringResource(R.string.settings_show_unsorted_summary),
                checked = showUnsorted,
                onChange = viewModel::setShowUnsorted,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_show_all),
                summary = stringResource(R.string.settings_show_all_summary),
                checked = showAll,
                onChange = viewModel::setShowAll,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_drawer_folders_locked),
                summary = stringResource(R.string.setting_drawer_folders_locked_summary),
                checked = drawerFoldersLocked,
                onChange = viewModel::setDrawerFoldersLocked,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_mirrored),
                summary = stringResource(R.string.setting_mirrored_summary),
                checked = mirrored,
                onChange = viewModel::setMirrored,
            )
        }
    }
}

/** Scrolling the drawer and sliding over its letter bar. */
@Composable
internal fun ColumnScope.ScrollingPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val drawerReachable by viewModel.drawerReachable.collectAsStateWithLifecycle()
    val scrollHaptics by viewModel.scrollHaptics.collectAsStateWithLifecycle()
    val scrubFocus by viewModel.scrubFocus.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_scrolling), onBack) {
        item {
            SwitchRow(
                title = stringResource(R.string.setting_drawer_reachable),
                summary = stringResource(R.string.setting_drawer_reachable_summary),
                checked = drawerReachable,
                onChange = viewModel::setDrawerReachable,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_scroll_haptics),
                summary = stringResource(R.string.setting_scroll_haptics_summary),
                checked = scrollHaptics,
                onChange = viewModel::setScrollHaptics,
            )
        }
        item {
            ChoiceRow(
                title = stringResource(R.string.setting_scrub_focus),
                options = listOf(
                    ScrubFocus.DIM to stringResource(R.string.scrub_focus_dim),
                    ScrubFocus.DIM_BLUR to stringResource(R.string.scrub_focus_dim_blur),
                    ScrubFocus.OFF to stringResource(R.string.scrub_focus_off),
                ),
                selected = scrubFocus,
                onPick = viewModel::setScrubFocus,
            )
        }
    }
}

/** The Quick page: its parts, their order and height. */
@Composable
internal fun ColumnScope.QuickPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val leftSetup by viewModel.leftSetup.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_left_page), onBack) {
        leftSetup.parts.forEachIndexed { index, part ->
            item(key = "quick_${part.part.name}") {
                QuickPartRow(
                    part = part,
                    first = index == 0,
                    last = index == leftSetup.parts.lastIndex,
                    onShown = { viewModel.setQuickPartShown(part.part, it) },
                    onMove = { viewModel.moveQuickPart(part.part, it) },
                    onRows = { viewModel.setQuickPartRows(part.part, it) },
                )
            }
        }
        item {
            var asking by remember { mutableStateOf(false) }
            SettingRow(
                title = stringResource(R.string.reset_most_used),
                summary = stringResource(R.string.reset_most_used_summary),
                onClick = { asking = true },
                modifier = Modifier.testTag("reset_most_used"),
            )
            if (asking) {
                AlertDialog(
                    onDismissRequest = { asking = false },
                    title = { Text(stringResource(R.string.reset_most_used)) },
                    text = { Text(stringResource(R.string.reset_most_used_confirm)) },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.resetMostUsed()
                            asking = false
                        }) { Text(stringResource(R.string.reset)) }
                    },
                    dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
    }
}

/** The drawer scrolls, so its preview just shows a handful of rows. */
private const val DRAWER_PREVIEW_ROWS = 6

/** One part of the Quick page: shown or not, its place, and how many rows high. */
@Composable
private fun QuickPartRow(
    part: LeftPartSetting,
    first: Boolean,
    last: Boolean,
    onShown: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
    onRows: (Int) -> Unit,
) {
    val title = stringResource(
        when (part.part) {
            LeftPart.CONTACTS -> R.string.favourite_contacts
            LeftPart.PINNED -> R.string.pinned_apps
            LeftPart.MOST_USED -> R.string.most_used_apps
        },
    )
    var rows by remember(part.rows) { mutableFloatStateOf(part.rows.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp).testTag("quick_part")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButtonRes(R.drawable.ic_arrow_up, stringResource(R.string.move_up), enabled = !first) { onMove(-1) }
            IconButtonRes(R.drawable.ic_arrow_down, stringResource(R.string.move_down), enabled = !last) { onMove(1) }
            Switch(checked = part.shown, onCheckedChange = onShown, modifier = Modifier.padding(start = 4.dp, end = 12.dp))
        }
        if (part.shown) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 24.dp)) {
                Text(
                    text = pluralStringResource(R.plurals.quick_rows, rows.roundToInt(), rows.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(72.dp),
                )
                Slider(
                    value = rows,
                    onValueChange = { rows = it },
                    onValueChangeFinished = { onRows(rows.roundToInt()) },
                    valueRange = 1f..part.part.maxRows.toFloat(),
                    steps = (part.part.maxRows - 2).coerceAtLeast(0),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
