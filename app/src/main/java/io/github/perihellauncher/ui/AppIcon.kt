// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import io.github.perihellauncher.core.IconPlace
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: LoadedApp,
    onClick: () -> Unit,
    actions: () -> List<IconAction>,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    showLabel: Boolean = false,
    dragSource: DragSource? = null,
    highlighted: Boolean = false,
    plainLabel: Boolean = false,
    itemId: String? = null,
    gestureTarget: String? = null,
    place: IconPlace? = null,
) {
    // The size of the place, and on top of that the size of this one app, which may reach past
    // its spot without taking more room.
    val look = LocalIconLook.current
    val placed = if (place == null) iconSize else iconSize * (look.size(place) / 100f)
    val own = LocalAppIconSizes.current[app.key] / 100f
    // A locked layout keeps desktop and dock icons in place; their menu opens with a plain long press.
    val locked = LocalLayoutLocked.current &&
        (dragSource == DragSource.DOCK || dragSource == DragSource.DESKTOP || dragSource == DragSource.DESKTOP_FOLDER)
    @Suppress("NAME_SHADOWING")
    val dragSource = if (locked) null else dragSource
    val swipes = swipesFor(gestureTarget, app)
    val showDot = swipes.isNotEmpty() && LocalIconSwipes.current?.showDots == true
    var menuOpen by remember { mutableStateOf(false) }
    val drag = LocalDragController.current
    val haptics = LocalHapticFeedback.current
    val description = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label
    val beingDragged = drag != null && drag.app?.key == app.key && drag.source == dragSource &&
        (itemId == null || drag.itemId == itemId)

    Box(modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .dropHighlight(highlighted)
                .alpha(if (beingDragged) DRAGGED_ALPHA else 1f)
                .semantics { contentDescription = description }
                .iconSwipes(swipes)
                .then(
                    if (dragSource == null) {
                        // Not draggable (inside a folder): a plain long press opens the menu.
                        Modifier.combinedClickable(onClick = onClick, onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        })
                    } else {
                        Modifier.clickable(onClick = onClick)
                    },
                )
                .appDrag(
                    app = app,
                    source = dragSource,
                    onLongPress = { menuOpen = true },
                    onDragStarted = { menuOpen = false },
                    itemId = itemId,
                )
                .padding(vertical = 6.dp),
        ) {
            Box {
                AppIconImage(
                    app,
                    placed,
                    // A bigger icon grows upward, so it does not cover its own label.
                    Modifier.graphicsLayer {
                        scaleX = own
                        scaleY = own
                        transformOrigin = if (own > 1f) TransformOrigin(0.5f, 1f) else TransformOrigin.Center
                    },
                )
                GestureDot(showDot, Modifier.align(Alignment.BottomCenter).offset(y = 6.dp))
            }
            if (showLabel) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = app.label,
                    style = if (plainLabel) {
                        MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
                    } else {
                        OnWallpaper.style(MaterialTheme.typography.labelMedium)
                    },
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

/** The rounded glow behind a tile while an app is held over it. */
@Composable
fun Modifier.dropHighlight(active: Boolean): Modifier =
    if (active) {
        background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
    } else {
        this
    }

private const val DRAGGED_ALPHA = 0.3f
