// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.ScreenAction
import io.github.perihellauncher.core.ScreenGesture
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.AppPickerDialog

/** The name of a screen gesture in the settings. */
@Composable
fun screenGestureLabel(gesture: ScreenGesture): String = stringResource(
    when (gesture) {
        ScreenGesture.DOUBLE_TAP -> R.string.screen_gesture_double_tap
        ScreenGesture.PINCH -> R.string.screen_gesture_pinch
        ScreenGesture.TWO_FINGERS_DOWN -> R.string.screen_gesture_two_down
        ScreenGesture.TWO_FINGERS_UP -> R.string.screen_gesture_two_up
    },
)

/** What a screen action is called; an app goes by its name. */
@Composable
fun screenActionLabel(action: ScreenAction, appFor: (AppKey) -> LoadedApp?): String = when (action) {
    ScreenAction.Nothing -> stringResource(R.string.gesture_nothing)
    ScreenAction.Notifications -> stringResource(R.string.screen_action_notifications)
    ScreenAction.QuickSettings -> stringResource(R.string.screen_action_quick_settings)
    ScreenAction.Search -> stringResource(R.string.screen_action_search)
    ScreenAction.Drawer -> stringResource(R.string.screen_action_drawer)
    ScreenAction.Settings -> stringResource(R.string.screen_action_settings)
    // In the standard edition a saved lock does nothing; it says so instead of pretending.
    ScreenAction.LockScreen -> if (BuildConfig.FULL_EDITION) {
        stringResource(R.string.screen_action_lock)
    } else {
        stringResource(R.string.gesture_nothing)
    }
    ScreenAction.SharpWallpaper -> stringResource(R.string.screen_action_sharp_wallpaper)
    is ScreenAction.OpenApp -> appFor(action.key)?.label ?: stringResource(R.string.gesture_nothing)
}

@Composable
fun dockSwipeLabel(value: DockSwipe): String = stringResource(
    when (value) {
        DockSwipe.OFF -> R.string.dock_swipe_off
        DockSwipe.BRIGHTNESS -> R.string.dock_swipe_brightness
        DockSwipe.VOLUME -> R.string.dock_swipe_volume
        DockSwipe.LAST_DESKTOP -> R.string.dock_swipe_last_desktop
    },
)

/** Pick what a screen gesture does. The screen lock is only offered in the full edition. */
@Composable
fun ScreenActionDialog(
    gesture: ScreenGesture,
    current: ScreenAction,
    apps: List<LoadedApp>,
    onPick: (ScreenAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingApp by remember { mutableStateOf(false) }
    if (pickingApp) {
        AppPickerDialog(
            title = stringResource(R.string.gesture_other_app),
            apps = apps,
            initial = setOfNotNull((current as? ScreenAction.OpenApp)?.key),
            multiple = false,
            onConfirm = { keys ->
                keys.firstOrNull()?.let { onPick(ScreenAction.OpenApp(it)) }
                onDismiss()
            },
            onDismiss = { pickingApp = false },
        )
        return
    }
    val choices = buildList {
        add(ScreenAction.Nothing)
        add(ScreenAction.Notifications)
        add(ScreenAction.QuickSettings)
        add(ScreenAction.Search)
        add(ScreenAction.Drawer)
        add(ScreenAction.Settings)
        if (BuildConfig.FULL_EDITION) add(ScreenAction.LockScreen)
        add(ScreenAction.SharpWallpaper)
    }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(screenGestureLabel(gesture)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                choices.forEach { action ->
                    Choice(
                        label = screenActionLabel(action) { null },
                        selected = current == action,
                        tag = "screen_action_${action.javaClass.simpleName.lowercase()}",
                    ) {
                        onPick(action)
                        onDismiss()
                    }
                }
                Choice(
                    label = stringResource(R.string.gesture_other_app) +
                        ((current as? ScreenAction.OpenApp)?.let { byKey[it.key]?.label }?.let { ": $it" } ?: ""),
                    selected = current is ScreenAction.OpenApp,
                    tag = "screen_action_app",
                ) { pickingApp = true }
                if (BuildConfig.FULL_EDITION) {
                    Text(
                        text = stringResource(R.string.screen_action_lock_hint),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Pick what swiping up or down over the dock does. */
@Composable
fun DockSwipeDialog(current: DockSwipe, onPick: (DockSwipe) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.setting_dock_swipe)) },
        text = {
            Column {
                DockSwipe.entries.forEach { value ->
                    Choice(dockSwipeLabel(value), current == value, "dock_swipe_${value.name.lowercase()}") {
                        onPick(value)
                        onDismiss()
                    }
                }
                Text(
                    text = stringResource(R.string.dock_swipe_hint),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Text(label)
    }
}
