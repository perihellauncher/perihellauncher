// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.rememberOverscrollEffect
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import androidx.compose.foundation.MutatePriority
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import io.github.perihellauncher.core.IconPlace
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.runtime.compositionLocalOf
import io.github.perihellauncher.core.GridAlign
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.ScreenGesture
import io.github.perihellauncher.core.Swipe
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The desktops below the middle screen: pages of icons on a grid, swipe sideways
 * between pages and down to go back. The dock stays on the middle screen, so the grid
 * fills the width.
 *
 * While an icon is dragged, holding it at the left or right edge of the grid turns
 * the page; past the last page an empty page waits, so dropping there adds a page.
 */
@Composable
fun DesktopScreen(
    desktop: UiDesktop,
    pagerState: PagerState,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (UiDesktopItem.App) -> List<IconAction>,
    folderActions: (UiDesktopItem.Folder) -> List<IconAction>,
    onOpenFolder: (UiDesktopItem.Folder) -> Unit,
    onClose: () -> Unit,
    emptySpotActions: (page: Int, cell: Cell) -> List<IconAction>,
    widgetActions: (WidgetPlace, UiDesktopItem.Widget) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
    onResizeWidget: (WidgetPlace, String, Cell, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    screenGestures: Map<ScreenGesture, () -> Unit> = emptyMap(),
    endless: Boolean = false,
) {
    val drag = LocalDragController.current
    val widgetDrag = LocalWidgetDrag.current
    val dragging = drag?.isDragging == true || widgetDrag?.isDragging == true
    val swipeThresholdPx = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
    val edgePx = with(LocalDensity.current) { EDGE_WIDTH.toPx() }
    DisposableEffect(drag) { onDispose { drag?.desktopGrid = null } }

    // -1 or 1 while a dragged icon is held at the left or right edge of the grid.
    val edge by remember(drag) {
        derivedStateOf {
            val grid = drag?.desktopGrid
            val movingWidget = widgetDrag?.isDragging == true
            if (drag == null || !(drag.isDragging || movingWidget) || grid == null) {
                0
            } else {
                val p = if (movingWidget) widgetDrag!!.position else drag.position
                // A widget turns the page when its side is pushed past the grid's edge, since
                // the finger is in its middle and cannot reach the edge band.
                val reach = widgetDrag?.moving?.let { it.width * grid.bounds.width / grid.columns / 2f } ?: 0f
                when {
                    p.y !in grid.bounds.top..grid.bounds.bottom -> 0
                    reach > 0f && p.x - reach <= grid.bounds.left - edgePx -> -1
                    reach > 0f && p.x + reach >= grid.bounds.right + edgePx -> 1
                    reach > 0f -> 0
                    // A thin band inside the grid, so the outer columns stay usable, up to the screen edge.
                    p.x <= grid.bounds.left + edgePx -> -1
                    p.x >= grid.bounds.right - edgePx -> 1
                    else -> 0
                }
            }
        }
    }
    val scope = rememberCoroutineScope()
    val wrap = remember { Animatable(0f) }
    LaunchedEffect(edge) {
        val direction = edge
        while (direction != 0) {
            delay(EDGE_DELAY_MS)
            if (pagerState.isScrollInProgress) continue
            val target = pagerState.currentPage + direction
            if (target !in 0 until pagerState.pageCount) break
            // Started outside this effect, so the page turn always finishes.
            scope.launch { pagerState.animateScrollToPage(target) }
        }
    }

    // The grid sits at the same place on every page; it is measured once, outside the pager,
    // so it does not move while the pages slide.
    var gridBounds by remember { mutableStateOf<Rect?>(null) }
    val currentDesktop by rememberUpdatedState(desktop)
    // Kept in step with the grid's place on screen (it moves while the desktops slide in)
    // and with the page on screen, so drops from the drawer or search land on the right cell.
    LaunchedEffect(drag) {
        if (drag == null) return@LaunchedEffect
        snapshotFlow {
            gridBounds?.let {
                DesktopGrid(it, currentDesktop.columns, currentDesktop.rows, pagerState.currentPage, currentDesktop.subgrid)
            }
        }.collect { grid -> if (drag.desktopGrid != grid) drag.desktopGrid = grid }
    }
    Box(
        modifier
            .fillMaxSize()
            .testTag("desktop")
            .pointerInput(Unit) {
                var total = 0f
                // A widget being moved is not a swipe: the desktops stay open after the drop.
                var movedWidget = false
                detectVerticalDragGestures(
                    onDragStart = {
                        total = 0f
                        movedWidget = widgetDrag?.isDragging == true
                    },
                    onVerticalDrag = { _, dy ->
                        total += dy
                        if (widgetDrag?.isDragging == true) movedWidget = true
                    },
                    onDragEnd = { if (!movedWidget && total > swipeThresholdPx) onClose() },
                )
            }
            .twoFingerGestures(screenGestures)
            .endlessPages(pagerState, enabled = endless && !dragging, wrap = wrap),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !dragging,
            // While dragging, every page stays composed: the page the icon came from holds the
            // drag gesture, and the drag would end if that page left the composition.
            beyondViewportPageCount = if (dragging) pagerState.pageCount else 0,
            // Like the middle screen: a slow swipe over a quarter of the screen turns the page,
            // instead of the default half, where short swipes sprang back.
            flingBehavior = PagerDefaults.flingBehavior(state = pagerState, snapPositionalThreshold = 0.25f),
            // With endless pages the ends wrap around instead of stretching. A stretch cut short
            // by the wrap kept the screen redrawing.
            overscrollEffect = if (endless) null else rememberOverscrollEffect(),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Wrapping around slides the next page in, instead of rewinding past every page.
                    translationX = wrap.value * size.width * WRAP_SLIDE
                    alpha = 1f - abs(wrap.value)
                }
                .testTag("desktop_pager"),
        ) { page ->
            DesktopPageGrid(
                page = page,
                items = desktop.pages.getOrNull(page).orEmpty(),
                columns = desktop.columns,
                rows = desktop.rows,
                subgrid = desktop.subgrid,
                isCurrent = { pagerState.currentPage == page },
                onLaunch = onLaunch,
                appActions = appActions,
                folderActions = folderActions,
                onOpenFolder = onOpenFolder,
                emptySpotActions = { cell -> emptySpotActions(page, cell) },
                onDoubleTap = screenGestures[ScreenGesture.DOUBLE_TAP],
                widgetActions = { widgetActions(WidgetPlace.Desktop(page), it) },
                onOpenDrawer = onOpenDrawer,
                onClockClick = onClockClick,
                onDateClick = onDateClick,
                onResizeWidget = { id, cell, w, h -> onResizeWidget(WidgetPlace.Desktop(page), id, cell, w, h) },
                dropGrid = { drag?.desktopGrid },
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .gridPadding()
                .alignedGrid(desktop.columns, desktop.rows, LocalGridAlign.current)
                .onGloballyPositioned { gridBounds = it.boundsInRoot() },
        )
        PageDots(
            count = pagerState.pageCount,
            current = pagerState.currentPage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 12.dp),
        )
    }
}

/** Where the grids stand in the position shown now, when the screen is wider than they need. */
val LocalGridAlign = compositionLocalOf { GridAlign.FILL }

/**
 * Keeps grid cells from growing much wider than tall (sideways a grid would stretch across the
 * whole screen): the grid gets at most that width and stands at [align] in the room it has.
 */
fun Modifier.alignedGrid(columns: Int, rows: Int, align: GridAlign): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val capped = if (align != GridAlign.FILL && constraints.hasBoundedWidth && constraints.hasBoundedHeight && rows > 0) {
        minOf(width, (constraints.maxHeight.toFloat() / rows * MAX_CELL_RATIO * columns).toInt()).coerceAtLeast(0)
    } else {
        width
    }
    val placeable = measurable.measure(constraints.copy(minWidth = capped, maxWidth = capped))
    val x = when (align) {
        GridAlign.FILL, GridAlign.START -> 0
        GridAlign.CENTER -> (width - capped) / 2
        GridAlign.END -> width - capped
    }
    layout(width, placeable.height) { placeable.placeRelative(x, 0) }
}

/** A cell may be this much wider than tall. */
private const val MAX_CELL_RATIO = 1.4f

@Composable
internal fun DesktopPageGrid(
    page: Int,
    items: List<UiDesktopItem>,
    columns: Int,
    rows: Int,
    subgrid: Boolean,
    isCurrent: () -> Boolean,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (UiDesktopItem.App) -> List<IconAction>,
    folderActions: (UiDesktopItem.Folder) -> List<IconAction>,
    onOpenFolder: (UiDesktopItem.Folder) -> Unit,
    emptySpotActions: (Cell) -> List<IconAction>,
    onDoubleTap: (() -> Unit)? = null,
    widgetActions: (UiDesktopItem.Widget) -> List<IconAction> = { emptyList() },
    onOpenDrawer: () -> Unit = {},
    onClockClick: () -> Unit = {},
    onDateClick: () -> Unit = {},
    onResizeWidget: (String, Cell, Int, Int) -> Unit = { _, _, _, _ -> },
    place: WidgetPlace = WidgetPlace.Desktop(page),
    /** The grid on screen, for where a dragged widget lands. */
    dropGrid: () -> DesktopGrid? = { null },
    /** Apps and folders can be placed here; on the middle screen only widgets. */
    takesIcons: Boolean = true,
    padded: Boolean = true,
) {
    val currentDoubleTap by rememberUpdatedState(onDoubleTap)
    val drag = LocalDragController.current
    val widgetDrag = LocalWidgetDrag.current
    val locked = LocalLayoutLocked.current
    val overlap = LocalWidgetOverlap.current
    val haptics = LocalHapticFeedback.current
    val currentItems by rememberUpdatedState(items)
    var menuAt by remember { mutableStateOf<Offset?>(null) }
    var menuCell by remember { mutableStateOf(Cell(0, 0)) }

    // The desktops keep their cells about square and aligned; the middle screen uses its whole width.
    BoxWithConstraints(Modifier.fillMaxSize().then(if (padded) Modifier.gridPadding().alignedGrid(columns, rows, LocalGridAlign.current) else Modifier)) {
        val cellW = maxWidth / columns
        val cellH = maxHeight / rows
        // With subgrid positioning, positions count half cells.
        val span = if (subgrid) 2 else 1
        val stepW = cellW / span
        val stepH = cellH / span
        // Dense grids get smaller icons; when even that leaves no room, the names go.
        val withLabels = cellH - LABEL_ROOM >= MIN_ICON
        val iconScale = LocalIconLook.current.size(IconPlace.DESKTOP) / 100f
        val iconSize = minOf(ICON_SIZE * iconScale, cellW - 8.dp, if (withLabels) cellH - LABEL_ROOM else cellH - 14.dp)
        fun covers(a: Cell, b: Cell) = abs(a.column - b.column) < span && abs(a.row - b.row) < span
        val hoverCell = if (takesIcons && drag != null && drag.isDragging && isCurrent()) drag.desktopCell() else null
        // Where a dragged widget will land on this grid.
        val moving = widgetDrag?.moving
        val widgetCell = if (moving != null && isCurrent()) dropGrid()?.let { areaCell(it, widgetDrag.position, moving.width, moving.height) } else null

        Box(
            Modifier
                .fillMaxSize()
                .testTag("desktop_grid")
                // Long press on an empty spot: page options.
                .pointerInput(columns, rows, subgrid, onDoubleTap != null) {
                    detectTapGestures(
                        // Taps on icons are taken by the icons, so this only sees empty spots.
                        onDoubleTap = if (onDoubleTap != null) { _ -> currentDoubleTap?.invoke() } else null,
                        // A tap beside a widget whose size is being changed ends that.
                        onTap = { widgetDrag?.resizing = null },
                        onLongPress = { at ->
                            val x = at.x / (size.width.toFloat() / columns)
                            val y = at.y / (size.height.toFloat() / rows)
                            // Free only when no icon covers the finger itself.
                            val under = Cell(
                                (x * span).toInt().coerceIn(0, columns * span - 1),
                                (y * span).toInt().coerceIn(0, rows * span - 1),
                            )
                            val hit = currentItems.any {
                                under.column - it.cell.column in 0 until span * it.width() &&
                                    under.row - it.cell.row in 0 until span * it.height()
                            }
                            if (!hit) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuAt = at
                                // The whole cell under the finger, where a new widget starts.
                                menuCell = Cell(under.column / span * span, under.row / span * span)
                            }
                        },
                    )
                },
        ) {
            // Where the dragged icon will land: an outlined spot with a faint copy of the icon.
            // Over another icon the drop lands on that icon (a folder), which lights up instead.
            if (widgetCell != null && moving != null) {
                // On a widget of the same size it joins that stack. Otherwise a new widget finds a free
                // spot by itself, and a moved one stays put when this one is taken.
                val stacks = stackTarget(items, widgetCell, moving) != null
                val free = stacks || moving.id == null || items.none {
                    it.id != moving.id && !(overlap && it is UiDesktopItem.Widget) && it.overlaps(widgetCell, moving.width, moving.height, span)
                }
                WidgetSpot(widgetCell, cellW * moving.width, cellH * moving.height, stepW, stepH, free, stacks)
            }
            val landsOnIcon = hoverCell != null && items.any { covers(hoverCell, it.cell) && it.id != drag?.itemId }
            if (hoverCell != null && !landsOnIcon) {
                val spotColor = MaterialTheme.colorScheme.primary
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(stepW * hoverCell.column, stepH * hoverCell.row)
                        .size(cellW, cellH)
                        .padding(4.dp)
                        .background(spotColor.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .border(2.dp, spotColor.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                        .testTag("desktop_drop_spot"),
                ) {
                    drag?.app?.let { app ->
                        Image(
                            bitmap = app.icon,
                            contentDescription = null,
                            modifier = Modifier.size(iconSize).alpha(0.4f),
                        )
                    }
                }
            }
            items.forEach { item ->
                // Keyed by id, so a tile never keeps the gestures of the item that was there before.
                key(item.id) {
                if (item is UiDesktopItem.Widget) {
                    WidgetTile(
                        item = item,
                        place = place,
                        width = cellW * item.width,
                        height = cellH * item.height,
                        actions = widgetActions,
                        onOpenDrawer = onOpenDrawer,
                        onClockClick = onClockClick,
                        onDateClick = onDateClick,
                        locked = locked,
                        modifier = Modifier.offset(stepW * item.cell.column, stepH * item.cell.row),
                    )
                } else {
                val highlighted = hoverCell != null && covers(hoverCell, item.cell) && drag?.itemId != item.id
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(stepW * item.cell.column, stepH * item.cell.row)
                        .size(cellW, cellH),
                ) {
                    when (item) {
                        is UiDesktopItem.App -> AppIcon(
                            app = item.app,
                            onClick = { onLaunch(item.app) },
                            actions = { appActions(item) },
                            iconSize = iconSize,
                            showLabel = withLabels,
                            dragSource = DragSource.DESKTOP,
                            itemId = item.id,
                            gestureTarget = item.id,
                            highlighted = highlighted,
                            modifier = Modifier.cellWidth(cellW).testTag("desktop_app"),
                        )
                        is UiDesktopItem.Widget -> Unit
                        is UiDesktopItem.Folder -> DesktopFolderTile(
                            folder = item,
                            onClick = { onOpenFolder(item) },
                            actions = { folderActions(item) },
                            highlighted = highlighted,
                            iconSize = iconSize,
                            showLabel = withLabels,
                            modifier = Modifier.cellWidth(cellW).testTag("desktop_folder"),
                        )
                    }
                }
                }
            }
            }
            // On top of everything, so no icon or widget covers its grips.
            (items.firstOrNull { it.id == widgetDrag?.resizing } as? UiDesktopItem.Widget)?.let { item ->
                ResizeFrame(
                    item = item,
                    cellW = cellW,
                    cellH = cellH,
                    stepW = stepW,
                    stepH = stepH,
                    columns = columns,
                    rows = rows,
                    span = span,
                    isFree = { cell, w, h ->
                        items.none { it.id != item.id && !(overlap && it is UiDesktopItem.Widget) && it.overlaps(cell, w, h, span) }
                    },
                ) { cell, w, h -> onResizeWidget(item.id, cell, w, h) }
            }
            menuAt?.let { at ->
                Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.size(1.dp)) {
                    ButtonPopup(actions = emptySpotActions(menuCell), onDismiss = { menuAt = null })
                }
            }
        }
    }
}

private fun UiDesktopItem.width(): Int = (this as? UiDesktopItem.Widget)?.width ?: 1
private fun UiDesktopItem.height(): Int = (this as? UiDesktopItem.Widget)?.height ?: 1

/** The room around the grid: status bar on top, page dots below. */
@Composable
private fun Modifier.gridPadding(): Modifier {
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    // Sideways the navigation bar and the camera cutout sit at a side, and height is scarce.
    val sideways = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    return padding(
        start = bars.calculateStartPadding(direction) + 8.dp,
        end = bars.calculateEndPadding(direction) + 8.dp,
        top = bars.calculateTopPadding() + if (sideways) 4.dp else 16.dp,
        bottom = bars.calculateBottomPadding() + if (sideways) 26.dp else 40.dp,
    )
}

private fun Modifier.cellWidth(width: Dp): Modifier = this.width(width).padding(horizontal = 2.dp)

/**
 * A folder on the desktop. Tap opens it, swipe up opens its first app (or what is set), long press
 * shows its menu, and moving after the long press drags it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DesktopFolderTile(
    folder: UiDesktopItem.Folder,
    onClick: () -> Unit,
    actions: () -> List<IconAction>,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = ICON_SIZE,
    showLabel: Boolean = true,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val drag = LocalDragController.current
    val first = folder.apps.firstOrNull() ?: return
    val locked = LocalLayoutLocked.current
    val swipes = swipesFor(folder.id, null, folder.apps)
    val showDot = LocalIconSwipes.current?.showDots == true &&
        swipes.keys.any { it != Swipe.UP } // Swiping up to the first app is the default, so it gets no dot.
    val beingDragged = drag?.isDragging == true && drag.itemId == folder.id
    Box(modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .dropHighlight(highlighted)
                .alpha(if (beingDragged) 0.3f else 1f)
                .semantics { contentDescription = folder.name }
                .iconSwipes(swipes)
                .then(
                    if (locked) {
                        // A locked layout: the folder stays put, a long press only opens its menu.
                        Modifier.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
                    } else {
                        Modifier
                            .clickable(onClick = onClick)
                            .appDrag(
                                app = first,
                                source = DragSource.DESKTOP,
                                onLongPress = { menuOpen = true },
                                onDragStarted = { menuOpen = false },
                                itemId = folder.id,
                            )
                    },
                )
                .padding(vertical = 6.dp),
        ) {
            Box {
                FolderPreview(folder.apps, Modifier.size(iconSize))
                GestureDot(showDot, Modifier.align(Alignment.BottomCenter).offset(y = 6.dp))
            }
            if (showLabel) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = folder.name,
                    style = OnWallpaper.style(MaterialTheme.typography.labelMedium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (menuOpen) ButtonPopup(actions = actions(), onDismiss = { menuOpen = false })
    }
}

/** Small dots under the desktop showing which page is on screen. */
@Composable
private fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    if (count < 2) return
    val description = stringResource(R.string.page_indicator, current + 1, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.semantics { contentDescription = description }.testTag("page_dots"),
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(if (index == current) 8.dp else 6.dp)
                    .background(Color.White.copy(alpha = if (index == current) 0.95f else 0.5f), CircleShape),
            )
        }
    }
}

private val ICON_SIZE = 52.dp
private val MIN_ICON = 36.dp

/** Room a name takes under an icon, with the padding around both. */
private val LABEL_ROOM = 40.dp
private val SWIPE_THRESHOLD = 48.dp
private val EDGE_WIDTH = 14.dp
private const val EDGE_DELAY_MS = 650L


/**
 * Endless pages: a swipe past the last page goes to the first, and back from the first to the
 * last. Only watches the swipe (the pager itself stops at its ends) and never takes it.
 */
@Composable
private fun Modifier.endlessPages(pagerState: PagerState, enabled: Boolean, wrap: Animatable<Float, AnimationVector1D>): Modifier {
    val isEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    val minPx = with(LocalDensity.current) { WRAP_SWIPE.toPx() }
    return pointerInput(pagerState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Only a swipe that starts on the first or last page and stays there wraps around.
            val startPage = pagerState.currentPage
            var total = Offset.Zero
            var fingers = 1
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                fingers = maxOf(fingers, event.changes.count { it.pressed })
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                total += change.position - change.previousPosition
                if (!change.pressed) break
            }
            val count = pagerState.pageCount
            if (!isEnabled || fingers > 1 || count < 2 || abs(total.x) < minPx || abs(total.x) < abs(total.y) * 2) return@awaitEachGesture
            val current = pagerState.currentPage
            if (current != startPage) return@awaitEachGesture
            val target = when {
                total.x < 0 && current == count - 1 -> 0
                total.x > 0 && current == 0 -> count - 1
                else -> return@awaitEachGesture
            }
            scope.launch {
                try {
                    // Right away, ahead of the pager's own fling after the finger lifts: held with
                    // the highest priority until the slide is done, so that fling cannot undo it.
                    pagerState.scroll(MutatePriority.PreventUserInput) {
                        val page = pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing
                        // From the last page forward the first comes in from the right, and back the other way.
                        wrap.snapTo(if (target == 0) 1f else -1f)
                        scrollBy((target - pagerState.currentPage - pagerState.currentPageOffsetFraction) * page)
                        wrap.animateTo(0f, tween(WRAP_SLIDE_MS))
                    }
                } finally {
                    // Never leave the page see-through, also when something else took over.
                    withContext(NonCancellable) { wrap.snapTo(0f) }
                }
            }
        }
    }
}

private val WRAP_SWIPE = 64.dp

/** How far, as a part of the screen width, a wrapped-around page slides in, and how fast. */
private const val WRAP_SLIDE = 0.35f
private const val WRAP_SLIDE_MS = 220

/** Whether this item takes any part of the area of [w] by [h] whole cells from [cell]. */
private fun UiDesktopItem.overlaps(cell: Cell, w: Int, h: Int, span: Int): Boolean {
    val size = this as? UiDesktopItem.Widget
    val myW = (size?.width ?: 1) * span
    val myH = (size?.height ?: 1) * span
    return this.cell.column < cell.column + w * span && cell.column < this.cell.column + myW &&
        this.cell.row < cell.row + h * span && cell.row < this.cell.row + myH
}
