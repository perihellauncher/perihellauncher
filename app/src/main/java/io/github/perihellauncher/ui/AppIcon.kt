// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper

/**
 * An app icon. Tap opens the app. Long press shows [actions]; moving the finger
 * after the long press closes the menu and starts dragging the icon, when
 * [dragSource] is set. The actions are built when the menu opens.
 */
@Composable
fun AppIcon(
    app: LoadedApp,
    onClick: () -> Unit,
    actions: () -> List<IconAction>,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    showLabel: Boolean = false,
    dragSource: DragSource? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val drag = LocalDragController.current
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentApp by rememberUpdatedState(app)
    val dragThreshold = LocalViewConfiguration.current.touchSlop * 2
    val description = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label
    val beingDragged = drag != null && drag.app?.key == app.key && drag.source == dragSource

    Box(modifier.onGloballyPositioned { coordinates.value = it }) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .alpha(if (beingDragged) DRAGGED_ALPHA else 1f)
                .semantics { contentDescription = description }
                .clickable(onClick = onClick)
                .pointerInput(dragSource, drag) {
                    var dragging = false
                    var travelled = Offset.Zero
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                            dragging = false
                            travelled = Offset.Zero
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            travelled += amount
                            val coords = coordinates.value?.takeIf { it.isAttached }
                            if (coords != null) {
                                val root = coords.localToRoot(change.position)
                                if (!dragging && drag != null && dragSource != null &&
                                    travelled.getDistance() > dragThreshold
                                ) {
                                    dragging = true
                                    menuOpen = false
                                    drag.start(currentApp, dragSource, root)
                                }
                                if (dragging) drag?.move(root)
                            }
                        },
                        onDragEnd = { if (dragging) drag?.drop() },
                        onDragCancel = { if (dragging) drag?.cancel() },
                    )
                }
                .padding(vertical = 6.dp),
        ) {
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(iconSize))
            if (showLabel) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = app.label,
                    style = OnWallpaper.style(MaterialTheme.typography.labelMedium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                )
            }
        }
        if (menuOpen) {
            IconPopup(app = app, actions = actions(), onDismiss = { menuOpen = false })
        }
    }
}

private const val DRAGGED_ALPHA = 0.3f
