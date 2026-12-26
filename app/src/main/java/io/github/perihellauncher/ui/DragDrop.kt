// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.Cell
import kotlin.math.roundToInt
import io.github.perihellauncher.data.LoadedApp

/** Where a dragged icon was picked up. */
enum class DragSource { DRAWER, DOCK, SEARCH, FOLDER, DESKTOP, DESKTOP_FOLDER, PINNED }

/** The grid of the desktop page on screen, in root coordinates. */
data class DesktopGrid(val bounds: Rect, val columns: Int, val rows: Int, val page: Int, val subgrid: Boolean = false)

/** An app or folder tile in a drawer tab that an app can be dropped on. */
data class DrawerTarget(
    val tabId: String,
    val itemId: String,
    val bounds: Rect,
    val app: AppKey? = null,
    val folderId: String? = null,
)

/**
 * Tracks one icon being dragged across the launcher, like in other launchers:
 * long-press an icon and move it to drop it on the dock, reorder the dock,
 * drag a dock icon onto "Remove", or drop a drawer app on another one to make a folder.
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

    /** The desktop icon being moved, when [source] is [DragSource.DESKTOP]; the folder, for [DragSource.DESKTOP_FOLDER]. */
    var itemId by mutableStateOf<String?>(null)
        private set

    /** The grid of the desktop page on screen, set by the desktops while they are open. */
    var desktopGrid by mutableStateOf<DesktopGrid?>(null)

    /** The "Desktop" button shown while dragging from the drawer or search. */
    var toDesktopBounds by mutableStateOf<Rect?>(null)

    fun isOverToDesktop(): Boolean = toDesktopBounds?.contains(position) == true

    /**
     * The desktop spot under the finger, or null when the finger is not over the grid.
     * With subgrid positioning, the icon snaps to the nearest half cell around the finger.
     */
    fun desktopCell(): Cell? {
        val grid = desktopGrid ?: return null
        if (!grid.bounds.contains(position)) return null
        val x = (position.x - grid.bounds.left) / (grid.bounds.width / grid.columns)
        val y = (position.y - grid.bounds.top) / (grid.bounds.height / grid.rows)
        return if (grid.subgrid) {
            // In half cells, with the finger in the middle of the icon.
            Cell(
                (x * 2 - 1).roundToInt().coerceIn(0, grid.columns * 2 - 2),
                (y * 2 - 1).roundToInt().coerceIn(0, grid.rows * 2 - 2),
            )
        } else {
            Cell(x.toInt().coerceIn(0, grid.columns - 1), y.toInt().coerceIn(0, grid.rows - 1))
        }
    }

    val isDragging: Boolean get() = app != null

    /** The dock panel, set by the dock while it is on screen. */
    var dockBounds by mutableStateOf<Rect?>(null)

    /** Each dock app's slot, top to bottom, set by the dock. */
    val dockSlots = mutableStateMapOf<AppKey, Rect>()

    /** Each pinned app's spot on the Quick page, set by the page while it is on screen. */
    val pinnedSlots = mutableStateMapOf<AppKey, Rect>()

    /** Where a pinned app dropped now lands in [order]: the place of the nearest pinned app. */
    fun pinnedIndex(order: List<AppKey>): Int {
        val nearest = order.withIndex()
            .mapNotNull { (i, key) -> pinnedSlots[key]?.let { i to (it.center - position).getDistance() } }
            .minByOrNull { it.second }
        return nearest?.first ?: order.lastIndex
    }

    /** The "Remove" target shown while a dock icon is dragged. */
    var removeBounds by mutableStateOf<Rect?>(null)

    /** The strip at the drawer's left edge that leads to the dock. */
    var toDockBounds by mutableStateOf<Rect?>(null)

    /** The drawer tab on screen, and the tiles in the drawer, by "tabId|itemId". */
    var currentTabId by mutableStateOf<String?>(null)
    val drawerTargets = mutableStateMapOf<String, DrawerTarget>()

    /** The drawer tile under the finger, other than the dragged app itself. */
    val hoverTarget: DrawerTarget? by derivedStateOf {
        val dragged = app
        if (dragged == null || (source != DragSource.DRAWER && source != DragSource.FOLDER)) {
            null
        } else {
            drawerTargets.values.firstOrNull {
                it.tabId == currentTabId && it.app != dragged.key && it.bounds.contains(position)
            }
        }
    }

    fun isOverToDock(): Boolean = toDockBounds?.contains(position) == true

    fun start(app: LoadedApp, source: DragSource, at: Offset, itemId: String? = null) {
        this.app = app
        this.source = source
        this.itemId = itemId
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
        toDockBounds = null
        toDesktopBounds = null
        itemId = null
    }

    /** True when the finger is over the dock, with some room around it for the thumb. */
    fun isOverDock(marginPx: Float): Boolean {
        val bounds = dockBounds ?: return false
        return position.x >= bounds.left - 2 * marginPx &&
            position.x <= bounds.right + 2 * marginPx &&
            position.y >= bounds.top - 2 * marginPx &&
            position.y <= bounds.bottom + 2 * marginPx
    }

    fun isOverRemove(): Boolean = removeBounds?.contains(position) == true

    /** Columns of the dock: two sideways, where its icons go left to right, then down. */
    var dockColumns by mutableIntStateOf(1)

    /** True when the dock icon in [slot] comes before the finger. */
    private fun before(slot: Rect?): Boolean {
        if (slot == null) return false
        if (dockColumns < 2) return slot.center.y < position.y
        // A row above the finger, or the same row and left of it.
        return slot.bottom < position.y || (slot.top <= position.y && slot.center.x < position.x)
    }

    /**
     * Where the icon would land among the dock apps other than itself:
     * the number of those apps that come before the finger.
     */
    fun dockIndex(order: List<AppKey>): Int {
        val dragged = app?.key
        return order.count { key -> key != dragged && before(dockSlots[key]) }
    }

    /** Same as [dockIndex] but counting the dragged app too, to draw the drop line. */
    fun dockLineIndex(order: List<AppKey>): Int = order.count { key -> before(dockSlots[key]) }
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
    itemId: String? = null,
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
        .pointerInput(source, drag, itemId) {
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
                                drag.start(currentApp, source, root, itemId)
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

/**
 * Registers a drawer tile as a drop target, so an app dragged onto it makes or
 * fills a folder. The tile is unregistered when it leaves the screen.
 */
@Composable
fun Modifier.drawerDropTarget(tabId: String, itemId: String, app: AppKey? = null, folderId: String? = null): Modifier {
    val drag = LocalDragController.current ?: return this
    val id = "$tabId|$itemId"
    DisposableEffect(drag, id) {
        onDispose { drag.drawerTargets.remove(id) }
    }
    return onGloballyPositioned { coords ->
        val target = DrawerTarget(tabId, itemId, coords.boundsInRoot(), app, folderId)
        if (drag.drawerTargets[id] != target) drag.drawerTargets[id] = target
    }
}
