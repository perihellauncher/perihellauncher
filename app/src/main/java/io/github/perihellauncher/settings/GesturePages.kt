// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.ScreenGesture
import io.github.perihellauncher.data.BadgeCorner
import io.github.perihellauncher.data.BadgeStyle
import io.github.perihellauncher.data.ClockTap
import io.github.perihellauncher.system.Badges
import io.github.perihellauncher.system.SystemActions

/** What gestures on the home screen, the dock edge and icons do. */
@Composable
internal fun ColumnScope.GesturesPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val screenGestures by viewModel.screenGestures.collectAsStateWithLifecycle()
    val dockSwipe by viewModel.dockSwipe.collectAsStateWithLifecycle()
    val clockTap by viewModel.clockTap.collectAsStateWithLifecycle()
    val gestureDots by viewModel.gestureDots.collectAsStateWithLifecycle()
    val allApps by viewModel.apps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editingScreenGesture by remember { mutableStateOf<ScreenGesture?>(null) }
    var editingDockSwipe by remember { mutableStateOf(false) }
    editingScreenGesture?.let { gesture ->
        ScreenActionDialog(
            gesture = gesture,
            current = screenGestures.action(gesture),
            apps = allApps,
            onPick = { viewModel.setScreenGesture(gesture, it) },
            onDismiss = { editingScreenGesture = null },
        )
    }
    if (editingDockSwipe) {
        DockSwipeDialog(
            current = dockSwipe,
            onPick = { value ->
                viewModel.setDockSwipe(value)
                // Brightness needs "Modify system settings"; asked for only now that it is chosen.
                if (value == DockSwipe.BRIGHTNESS && !SystemActions.canChangeBrightness(context)) {
                    SystemActions.openWriteSettings(context)
                }
            },
            onDismiss = { editingDockSwipe = false },
        )
    }

    SettingsPage(stringResource(R.string.settings_gestures), onBack) {
        ScreenGesture.entries.forEach { gesture ->
            item {
                SettingRow(
                    title = screenGestureLabel(gesture),
                    summary = screenActionLabel(screenGestures.action(gesture)) { key -> allApps.firstOrNull { it.key == key } },
                    onClick = { editingScreenGesture = gesture },
                    chevron = true,
                    modifier = Modifier.testTag("setting_screen_${gesture.name.lowercase()}"),
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.setting_dock_swipe),
                summary = dockSwipeLabel(dockSwipe),
                onClick = { editingDockSwipe = true },
                chevron = true,
                modifier = Modifier.testTag("setting_dock_swipe"),
            )
        }
        item {
            ChoiceRow(
                title = stringResource(R.string.setting_clock_tap),
                options = listOf(
                    ClockTap.ALARMS to stringResource(R.string.clock_tap_alarms),
                    ClockTap.CLOCK_APP to stringResource(R.string.clock_tap_app),
                ),
                selected = clockTap,
                onPick = viewModel::setClockTap,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_gesture_dots),
                summary = stringResource(R.string.setting_gesture_dots_summary),
                checked = gestureDots,
                onChange = viewModel::setGestureDots,
            )
        }
    }
}

/** Notification badges; only in the full edition. */
@Composable
internal fun ColumnScope.BadgesPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var badgeAccess by remember { mutableStateOf(Badges.hasAccess(context)) }
    LifecycleResumeEffect(Unit) {
        badgeAccess = Badges.hasAccess(context)
        onPauseOrDispose { }
    }

    SettingsPage(stringResource(R.string.settings_badges), onBack) {
        item {
            SwitchRow(
                title = stringResource(R.string.settings_badges_on),
                summary = stringResource(R.string.settings_badges_on_summary),
                checked = badges.enabled,
                onChange = { on ->
                    viewModel.setBadges(on)
                    if (on && !badgeAccess) SystemActions.openNotificationAccess(context)
                },
            )
        }
        if (badges.enabled && !badgeAccess) {
            item {
                SettingRow(
                    title = stringResource(R.string.settings_badges_access),
                    summary = stringResource(R.string.settings_badges_access_summary),
                    onClick = { SystemActions.openNotificationAccess(context) },
                    highlight = true,
                    chevron = true,
                )
            }
        }
        if (badges.enabled) {
            item {
                ChoiceRow(
                    title = stringResource(R.string.settings_badge_style),
                    options = listOf(
                        BadgeStyle.DOT to stringResource(R.string.badge_dot),
                        BadgeStyle.COUNT to stringResource(R.string.badge_count),
                    ),
                    selected = badges.style,
                    onPick = viewModel::setBadgeStyle,
                )
            }
            item {
                ChoiceRow(
                    title = stringResource(R.string.settings_badge_corner),
                    options = listOf(
                        BadgeCorner.TOP_START to stringResource(R.string.corner_top_start),
                        BadgeCorner.TOP_END to stringResource(R.string.corner_top_end),
                        BadgeCorner.BOTTOM_START to stringResource(R.string.corner_bottom_start),
                        BadgeCorner.BOTTOM_END to stringResource(R.string.corner_bottom_end),
                    ),
                    selected = badges.corner,
                    onPick = viewModel::setBadgeCorner,
                )
            }
        }
    }
}
