// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import kotlin.math.abs
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import io.github.perihellauncher.core.IconPlace
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.Layout
import io.github.perihellauncher.core.DockLayout
import kotlinx.coroutines.delay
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.role
import io.github.perihellauncher.core.IconGestures
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.data.LoadedApp

/**
 * The vertical dock against the right edge (or the left one, with [onLeft]): the apps of dock
 * page [page] from top to bottom and, unless removed, a nine-dot button at the bottom that
 * opens the drawer. Swiping up or down on the dock turns the page; with [endless], the last
 * page leads back to the first.
 *
 * Icons are added, reordered and removed by dragging. While an icon hovers over the dock, a
 * line shows where it will land. Held at the top or bottom of the dock, it turns the page; at
 * the bottom of the last page it opens a new, empty page (up to [MAX_DOCK_PAGES]).
 */
@Composable
fun SideDock(
    pages: List<List<LoadedApp>>,
    page: Int,
    onPageChange: (Int) -> Unit,
    showDrawerButton: Boolean,
    onLaunch: (LoadedApp) -> Unit,
    actionsFor: (LoadedApp) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    onDrawerButtonMove: (Offset) -> Unit = {},
    onDrawerButtonDrop: () -> Unit = {},
    onDrawerButtonCancel: () -> Unit = {},
    endless: Boolean = false,
    onLeft: Boolean = false,
    hoverMargin: Dp = HOVER_MARGIN,
    /** Two sideways: icons left to right, then down, with the drawer button in the last place. */
    columns: Int = 1,
) {
    val drag = LocalDragController.current
    SideEffect { drag?.dockColumns = columns }
    val dragging = drag?.isDragging == true
    DisposableEffect(drag) { onDispose { drag?.dockBounds = null } }
    // An empty dock stays out of sight, except as a drop target while dragging.
    if (pages.all { it.isEmpty() } && !showDrawerButton && !dragging) return

    // One past the last page is the new, empty page a dragged icon opened.
    val shownPages = if (page >= pages.size) pages + listOf(emptyList()) else pages
    val apps = shownPages.getOrElse(page) { emptyList() }
    val hoverMarginPx = with(LocalDensity.current) { hoverMargin.toPx() }
    val lineIndex = if (drag != null && dragging && drag.isOverDock(hoverMarginPx)) {
        drag.dockLineIndex(apps.map { it.key })
    } else {
        -1
    }

    // -1 or 1 while a dragged icon is held at the top or bottom of the dock.
    val edgePx = with(LocalDensity.current) { DOCK_EDGE.toPx() }
    val edge by remember(drag) {
        derivedStateOf {
            val bounds = drag?.dockBounds
            if (drag == null || !drag.isDragging || bounds == null || !drag.isOverDock(hoverMarginPx)) {
                0
            } else {
                when {
                    drag.position.y <= bounds.top + edgePx -> -1
                    drag.position.y >= bounds.bottom - edgePx -> 1
                    else -> 0
                }
            }
        }
    }
    val currentPage by rememberUpdatedState(page)
    // A page turn slides the new page in from where the swipe came, also when it wraps around.
    val slide = remember { Animatable(0f) }
    var lastStep by remember { mutableIntStateOf(0) }
    var shownBefore by remember { mutableIntStateOf(page) }
    LaunchedEffect(page) {
        val from = shownBefore
        shownBefore = page
        if (from == page || dragging) return@LaunchedEffect
        val direction = if (lastStep != 0) lastStep else if (page > from) 1 else -1
        lastStep = 0
        slide.snapTo(direction.toFloat())
        slide.animateTo(0f, tween(PAGE_SLIDE_MS))
    }
    val currentPages by rememberUpdatedState(pages)
    val turn by rememberUpdatedState(onPageChange)
    LaunchedEffect(edge) {
        if (edge == 0) return@LaunchedEffect
        delay(DOCK_TURN_DELAY_MS)
        val from = currentPage
        val count = currentPages.size
        when {
            edge < 0 && from > 0 -> turn(from - 1)
            edge > 0 && from < count - 1 -> turn(from + 1)
            // The bottom of the last page: a new page, when the last one holds something.
            edge > 0 && from == count - 1 && count < MAX_DOCK_PAGES && currentPages[from].isNotEmpty() -> turn(count)
        }
    }

    val dockDescription = stringResource(R.string.dock)
    val corner = 24.dp
    Surface(
        shape = if (onLeft) RoundedCornerShape(topEnd = corner, bottomEnd = corner) else RoundedCornerShape(topStart = corner, bottomStart = corner),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = LocalLook.current.dockAlpha),
        modifier = modifier
            .testTag("dock")
            .semantics { contentDescription = dockDescription }
            .onGloballyPositioned { drag?.dockBounds = it.boundsInRoot() }
            .dockSwipeSteps(
                onStep = { up ->
                    lastStep = if (up) 1 else -1
                    val count = currentPages.size
                    val to = currentPage + if (up) 1 else -1
                    when {
                        to in 0 until count -> turn(to)
                        endless && count > 1 -> turn((to + count) % count)
                    }
                },
                paused = dragging,
                step = PAGE_SWIPE,
                once = true,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!onLeft) PageDots(shownPages.size, page)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // Scrolls only when the screen is too short, e.g. in landscape.
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = 64.dp)
                    .padding(
                        start = if (onLeft || shownPages.size < 2) 8.dp else 2.dp,
                        end = if (onLeft && shownPages.size > 1) 2.dp else 6.dp,
                        top = 8.dp,
                        bottom = 8.dp,
                    ),
            ) {
                // Every page stays composed: an icon dragged from one page to another keeps its
                // drag gesture, which lives in the page it came from. Only [page] is shown.
                Layout(
                    content = {
                        shownPages.forEachIndexed { index, pageApps ->
                            val icon = @Composable { app: LoadedApp ->
                                AppIcon(
                                    app = app,
                                    onClick = { onLaunch(app) },
                                    actions = { actionsFor(app) },
                                    dragSource = DragSource.DOCK,
                                    place = IconPlace.DOCK,
                                    gestureTarget = IconGestures.dockTarget(app.key),
                                    modifier = Modifier.onGloballyPositioned {
                                        if (index == currentPage) drag?.dockSlots?.put(app.key, it.boundsInRoot())
                                    },
                                )
                            }
                            if (columns > 1) {
                                DockGrid(columns) {
                                    pageApps.forEachIndexed { i, app ->
                                        if (index == page && i == lineIndex) key("drop") { DropSpot() }
                                        key(app.key) { icon(app) }
                                    }
                                    if (index == page && lineIndex == pageApps.size) key("drop") { DropSpot() }
                                    if (pageApps.isEmpty() && (!showDrawerButton || index > 0)) key("room") { Box(Modifier.size(52.dp)) }
                                    if (showDrawerButton && index == page) {
                                        key("drawer") { DrawerButton(onOpenDrawer, onDrawerButtonMove, onDrawerButtonDrop, onDrawerButtonCancel) }
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    pageApps.forEachIndexed { i, app ->
                                        if (index == page && i == lineIndex) DropLine()
                                        icon(app)
                                    }
                                    if (index == page && lineIndex == pageApps.size) DropLine()
                                    // Room to drop the first icon on.
                                    if (pageApps.isEmpty() && (!showDrawerButton || index > 0)) Box(Modifier.size(52.dp))
                                }
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
                    val shown = placeables.getOrNull(page)
                    // While dragging, the dock keeps the height of its tallest page, so a page
                    // turn never leaves the finger below a shorter dock.
                    val height = if (dragging) placeables.maxOfOrNull { it.height } ?: 0 else shown?.height ?: 0
                    layout(shown?.width ?: 0, height) {
                        placeables.forEachIndexed { index, placeable ->
                            // The others wait far outside the screen.
                            if (index == page) {
                                placeable.placeWithLayer(0, 0) {
                                    translationY = slide.value * placeable.height * PAGE_SLIDE
                                    alpha = 1f - abs(slide.value)
                                }
                            } else {
                                placeable.place(OFF_SCREEN, 0)
                            }
                        }
                    }
                }
                if (showDrawerButton && columns < 2) {
                    DrawerButton(onOpenDrawer, onDrawerButtonMove, onDrawerButtonDrop, onDrawerButtonCancel)
                }
            }
            if (onLeft) PageDots(shownPages.size, page)
        }
    }
}

/** Small dots beside the dock that show the page, when there is more than one. */
@Composable
private fun PageDots(count: Int, current: Int) {
    if (count < 2) return
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.padding(horizontal = 5.dp).testTag("dock_page_dots"),
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(6.dp)
                    .background(
                        if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        CircleShape,
                    ),
            )
        }
    }
}

/**
 * The drawer button in the dock: a tap opens the drawer. Held and moved, it is picked up as the
 * drawer button widget, to put on the middle screen or a desktop; [onMove] gets the finger in
 * root pixels.
 */
@Composable
private fun DrawerButton(
    onOpenDrawer: () -> Unit,
    onMove: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.open_app_drawer)
    val locked = LocalLayoutLocked.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val open by rememberUpdatedState(onOpenDrawer)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(vertical = 6.dp)
            .size(52.dp)
            .onGloballyPositioned { coords = it }
            .testTag("dock_drawer_button")
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick { open(); true }
            }
            .pointerInput(locked) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val held = awaitLongPressOrCancellation(down.id)
                    if (held == null) {
                        // A tap: lifted in place, and nobody else took the touch (a dock swipe).
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed &&
                            (up.position - down.position).getDistance() < viewConfiguration.touchSlop
                        ) {
                            open()
                        }
                        return@awaitEachGesture
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (locked) return@awaitEachGesture
                    // A held finger trembles: only a real move picks the button up.
                    val pickUp = viewConfiguration.touchSlop * 2
                    var picked = false
                    val lifted = drag(held.id) { change ->
                        change.consume()
                        if (!picked && (change.position - down.position).getDistance() > pickUp) picked = true
                        if (picked) coords?.takeIf { it.isAttached }?.let { move(it.localToRoot(change.position)) }
                    }
                    if (picked) if (lifted) drop() else cancel()
                }
            },
    ) {
        Image(
            painter = painterResource(R.drawable.ic_apps),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.size(32.dp),
        )
    }
}

/**
 * The places of one dock page in [columns] columns, left to right and then down. Every place is
 * a child of this one layout, so an icon keeps its state (and a drag) when the others shift.
 */
@Composable
private fun DockGrid(columns: Int, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.testTag("dock_grid")) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val cellW = placeables.maxOfOrNull { it.width } ?: 0
        val rows = placeables.chunked(columns)
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(cellW * columns, heights.sum()) {
            var y = 0
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { c, p -> p.place(c * cellW + (cellW - p.width) / 2, y + (heights[r] - p.height) / 2) }
                y += heights[r]
            }
        }
    }
}

/** Where a dragged icon will land in a dock of two columns. */
@Composable
private fun DropSpot() {
    Box(
        Modifier
            .padding(6.dp)
            .size(52.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .testTag("dock_drop_line"),
    )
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
private val DOCK_EDGE = 36.dp
private val PAGE_SWIPE = 40.dp
private const val DOCK_TURN_DELAY_MS = 600L
private const val OFF_SCREEN = 100_000
const val MAX_DOCK_PAGES = DockLayout.MAX_PAGES

/** How far, as a part of the dock's height, a new dock page slides in, and how fast. */
private const val PAGE_SLIDE = 0.15f
private const val PAGE_SLIDE_MS = 220
