// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.data.LoadedApp

/** Where a dragged icon was picked up. */
enum class DragSource { DRAWER, DOCK, SEARCH }

/**
 * Tracks one icon being dragged across the launcher, like in other launchers:
 * long-press an icon and move it to drop it on the dock, reorder the dock, or
 * drag a dock icon onto "Remove".
 *
 * All positions are in root coordinates, so the drop zones and the finger can be
 * compared even while the pages slide.
 */
@Stable
class DragController(
    private val onStart: (LoadedApp, DragSource) -> Unit,
    private val onDrop: (DragController) -> Unit,
) {
    var app by mutableStateOf<LoadedApp?>(null)
        private set
    var source by mutableStateOf(DragSource.DRAWER)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set

    val isDragging: Boolean get() = app != null

    /** The dock panel, set by the dock while it is on screen. */
    var dockBounds by mutableStateOf<Rect?>(null)

    /** Each dock app's slot, top to bottom, set by the dock. */
    val dockSlots = mutableStateMapOf<AppKey, Rect>()

    /** The "Remove" target shown while a dock icon is dragged. */
    var removeBounds by mutableStateOf<Rect?>(null)

    fun start(app: LoadedApp, source: DragSource, at: Offset) {
        this.app = app
        this.source = source
        position = at
        onStart(app, source)
    }

    fun move(to: Offset) {
        position = to
    }

    fun drop() {
        if (app != null) onDrop(this)
        clear()
    }

    fun cancel() = clear()

    private fun clear() {
        app = null
        removeBounds = null
    }

    /** True when the finger is over the dock, with some room around it for the thumb. */
    fun isOverDock(marginPx: Float): Boolean {
        val bounds = dockBounds ?: return false
        return position.x >= bounds.left - 2 * marginPx &&
            position.y >= bounds.top - 2 * marginPx &&
            position.y <= bounds.bottom + 2 * marginPx
    }

    fun isOverRemove(): Boolean = removeBounds?.contains(position) == true

    /**
     * Where the icon would land among the dock apps other than itself:
     * the number of those apps whose middle is above the finger.
     */
    fun dockIndex(order: List<AppKey>): Int {
        val dragged = app?.key
        return order.count { key -> key != dragged && (dockSlots[key]?.center?.y ?: Float.MAX_VALUE) < position.y }
    }

    /** Same as [dockIndex] but counting the dragged app too, to draw the drop line. */
    fun dockLineIndex(order: List<AppKey>): Int =
        order.count { key -> (dockSlots[key]?.center?.y ?: Float.MAX_VALUE) < position.y }
}

val LocalDragController = staticCompositionLocalOf<DragController?> { null }

/**
 * Makes an element a drag handle for [app]. Long press calls [onLongPress]
 * (to open a menu); moving the finger after that starts the drag and calls
 * [onDragStarted]. If the element leaves the screen mid-drag, the drag is
 * cancelled instead of left hanging.
 */
@Composable
fun Modifier.appDrag(
    app: LoadedApp,
    source: DragSource?,
    onLongPress: () -> Unit = {},
    onDragStarted: () -> Unit = {},
): Modifier {
    val drag = LocalDragController.current
    if (drag == null || source == null) return this
    val haptics = LocalHapticFeedback.current
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentApp by rememberUpdatedState(app)
    val currentLongPress by rememberUpdatedState(onLongPress)
    val currentDragStarted by rememberUpdatedState(onDragStarted)
    val threshold = LocalViewConfiguration.current.touchSlop * 2
    return this
        .onGloballyPositioned { coordinates.value = it }
        .pointerInput(source, drag) {
            var dragging = false
            var travelled = Offset.Zero
            try {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragging = false
                        travelled = Offset.Zero
                        currentLongPress()
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        travelled += amount
                        val coords = coordinates.value?.takeIf { it.isAttached }
                        if (coords != null) {
                            val root = coords.localToRoot(change.position)
                            if (!dragging && travelled.getDistance() > threshold) {
                                dragging = true
                                currentDragStarted()
                                drag.start(currentApp, source, root)
                            }
                            if (dragging) drag.move(root)
                        }
                    },
                    onDragEnd = {
                        if (dragging) drag.drop()
                        dragging = false
                    },
                    onDragCancel = {
                        if (dragging) drag.cancel()
                        dragging = false
                    },
                )
            } finally {
                // The element was removed (scrolled away, screen closed) during a drag.
                if (dragging) drag.cancel()
            }
        }
}
