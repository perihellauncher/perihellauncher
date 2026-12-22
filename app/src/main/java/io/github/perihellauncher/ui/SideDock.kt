// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.IconGestures
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.data.LoadedApp

/**
 * The vertical dock against the right edge: the dock apps from top to
 * bottom and, unless removed, a nine-dot button at the bottom that opens the drawer.
 *
 * Icons are added, reordered and removed by dragging. While an icon hovers over
 * the dock, a line shows where it will land.
 */
@Composable
fun SideDock(
    apps: List<LoadedApp>,
    showDrawerButton: Boolean,
    onLaunch: (LoadedApp) -> Unit,
    actionsFor: (LoadedApp) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    onRemoveDrawerButton: () -> Unit,
    modifier: Modifier = Modifier,
    hoverMargin: Dp = HOVER_MARGIN,
    onSwipeStep: ((up: Boolean) -> Unit)? = null,
) {
    val drag = LocalDragController.current
    val dragging = drag?.isDragging == true
    DisposableEffect(drag) { onDispose { drag?.dockBounds = null } }
    // An empty dock stays out of sight, except as a drop target while dragging.
    if (apps.isEmpty() && !showDrawerButton && !dragging) return

    val hoverMarginPx = with(LocalDensity.current) { hoverMargin.toPx() }
    val lineIndex = if (drag != null && dragging && drag.isOverDock(hoverMarginPx)) {
        drag.dockLineIndex(apps.map { it.key })
    } else {
        -1
    }

    val dockDescription = stringResource(R.string.dock)
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = LocalLook.current.dockAlpha),
        modifier = modifier
            .testTag("dock")
            .semantics { contentDescription = dockDescription }
            .onGloballyPositioned { drag?.dockBounds = it.boundsInRoot() }
            .dockSwipeSteps(if (dragging) null else onSwipeStep),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // Scrolls only when the screen is too short, e.g. in landscape.
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = 64.dp)
                .padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        ) {
            apps.forEachIndexed { index, app ->
                if (index == lineIndex) DropLine()
                AppIcon(
                    app = app,
                    onClick = { onLaunch(app) },
                    actions = { actionsFor(app) },
                    dragSource = DragSource.DOCK,
                    gestureTarget = IconGestures.dockTarget(app.key),
                    modifier = Modifier.onGloballyPositioned { drag?.dockSlots?.put(app.key, it.boundsInRoot()) },
                )
            }
            if (lineIndex == apps.size) DropLine()
            if (showDrawerButton) {
                DrawerButton(onOpenDrawer = onOpenDrawer, onRemove = onRemoveDrawerButton)
            } else if (apps.isEmpty()) {
                // Room to drop the first icon on.
                Box(Modifier.size(52.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerButton(onOpenDrawer: () -> Unit, onRemove: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.open_app_drawer)
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .size(52.dp)
                .testTag("dock_drawer_button")
                .semantics { contentDescription = label }
                .combinedClickable(
                    onClick = onOpenDrawer,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                ),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.size(32.dp),
            )
        }
        if (menuOpen) {
            ButtonPopup(
                actions = listOf(IconAction(stringResource(R.string.remove_from_dock), R.drawable.ic_close, onRemove)),
                onDismiss = { menuOpen = false },
            )
        }
    }
}

/** Shows where a dragged icon will land. */
@Composable
private fun DropLine() {
    Box(
        Modifier
            .padding(vertical = 2.dp)
            .width(44.dp)
            .height(3.dp)
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
            .testTag("dock_drop_line"),
    )
}

private val HOVER_MARGIN = 24.dp
