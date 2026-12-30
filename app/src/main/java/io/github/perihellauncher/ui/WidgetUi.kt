// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.util.SizeF
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import io.github.perihellauncher.R
import io.github.perihellauncher.core.WidgetConfirm
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.WidgetKind
import io.github.perihellauncher.core.stackable
import io.github.perihellauncher.widget.PerihelWidgetView
import io.github.perihellauncher.widget.Widgets
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A widget the user can add: one of Perihel's own, or one an app offers. */
data class WidgetChoice(
    val label: String,
    val app: String,
    val width: Int,
    val height: Int,
    val own: WidgetKind? = null,
    val info: AppWidgetProviderInfo? = null,
)

/** A widget being dragged: a new one from the list, or one already on a screen. */
data class WidgetMove(
    val width: Int,
    val height: Int,
    val choice: WidgetChoice? = null,
    val from: WidgetPlace? = null,
    val id: String? = null,
    /** The name shown under the finger while it moves. */
    val label: String? = null,
    /** What the moved widget is, for a widget already on screen. */
    val kind: WidgetKind? = null,
    /** The drawer button, picked up from its spot in the dock. */
    val fromDock: Boolean = false,
)

/** The widget under the finger while one is dragged, and where the screens with widgets are. */
@Stable
class WidgetDrag {
    var moving by mutableStateOf<WidgetMove?>(null)
    var position by mutableStateOf(Offset.Zero)

    /** The widget grid of the middle screen, set while it is on screen. */
    var centerGrid by mutableStateOf<DesktopGrid?>(null)

    /** The widget whose size is being changed. */
    var resizing by mutableStateOf<String?>(null)

    /** Lands the dragged widget where the finger is; set by the launcher. */
    var dropNow: (() -> Unit)? = null

    val isDragging: Boolean get() = moving != null
}

val LocalWidgetDrag = staticCompositionLocalOf<WidgetDrag?> { null }

/**
 * The spot where an area of [width] by [height] cells lands on [grid] when the finger is at
 * [position], with the finger in its middle. Null when the finger is outside the grid.
 */
fun areaCell(grid: DesktopGrid, position: Offset, width: Int, height: Int): Cell? {
    if (!grid.bounds.contains(position)) return null
    val span = if (grid.subgrid) 2 else 1
    val stepW = grid.bounds.width / (grid.columns * span)
    val stepH = grid.bounds.height / (grid.rows * span)
    val left = position.x - grid.bounds.left - width * span * stepW / 2
    val top = position.y - grid.bounds.top - height * span * stepH / 2
    return Cell(
        (left / stepW).roundToInt().coerceIn(0, (grid.columns - width).coerceAtLeast(0) * span),
        (top / stepH).roundToInt().coerceIn(0, (grid.rows - height).coerceAtLeast(0) * span),
    )
}

/** Every widget on the phone, with Perihel's own first, sorted by app. */
suspend fun loadWidgetChoices(context: Context, own: List<WidgetChoice>): List<WidgetChoice> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val density = context.resources.displayMetrics.density
    val apps = Widgets.providers(context).mapNotNull { info ->
        runCatching {
            val appLabel = pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            WidgetChoice(
                label = info.loadLabel(pm),
                app = appLabel,
                width = cellsFor(info.targetCellWidth, info.minWidth / density),
                height = cellsFor(info.targetCellHeight, info.minHeight / density),
                info = info,
            )
        }.getOrNull()
    }
    own + apps.sortedWith(compareBy<WidgetChoice> { it.app.lowercase() }.thenBy { it.label.lowercase() })
}

/** A widget's size in cells: what it asks for, or the usual estimate from its minimum size in dp. */
private fun cellsFor(target: Int, minDp: Float): Int =
    if (target > 0) target.coerceIn(1, 8) else ((minDp + 30) / 70).toInt().coerceIn(1, 8)

/**
 * A widget, or a stack of widgets, on a grid. Long press opens a menu (its actions come from
 * [actions]); moving after the long press drags it to another spot. A stack is swiped through
 * along its axis, with dots that show where you are for a moment.
 */
@Composable
fun WidgetTile(
    item: UiDesktopItem.Widget,
    place: WidgetPlace,
    width: Dp,
    height: Dp,
    actions: (UiDesktopItem.Widget) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val drag = LocalWidgetDrag.current
    var menuOpen by remember { mutableStateOf(false) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptics = LocalHapticFeedback.current
    val beingMoved = drag?.moving?.id == item.id
    val context = LocalContext.current
    val clockName = stringResource(R.string.widget_clock)
    val drawerName = stringResource(R.string.widget_drawer_button)
    val kinds = item.kinds
    var shown by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val current = shown.coerceIn(0, kinds.lastIndex)
    // Which way the last swipe went, for the slide.
    var forward by remember { mutableStateOf(true) }
    val name = {
        when (val kind = kinds[current]) {
            is WidgetKind.System -> Widgets.info(context, kind)?.loadLabel(context.packageManager)
            WidgetKind.Clock -> clockName
            WidgetKind.DrawerButton -> drawerName
        }
    }
    val menuItem = item.copy(shown = current)
    // A locked layout leaves some widgets without menu entries: then there is no menu.
    val openMenu = { if (actions(menuItem).isNotEmpty()) menuOpen = true }
    // Taps on Perihel's own widgets, but not the lift after a long press.
    val guard: (() -> Unit) -> () -> Unit = { action -> { if (!menuOpen && drag?.moving == null) action() } }
    // Moving the finger after the long press: the first move picks the widget up.
    val dragTo: (Offset) -> Unit = { root ->
        if (drag != null && !locked) {
            if (drag.moving == null) {
                menuOpen = false
                drag.moving = WidgetMove(item.width, item.height, from = place, id = item.id, label = name(), kind = kinds[current])
            }
            drag.position = root
        }
    }
    // The next or previous widget of a stack; past the last comes the first again.
    val go: (Boolean) -> Unit = { ahead ->
        if (kinds.size > 1) {
            forward = ahead
            shown = (current + if (ahead) 1 else -1).mod(kinds.size)
        }
    }
    // A bare widget reaches over the margin that widgets keep around themselves.
    val extra = if (item.bare) BARE_EXTRA else 0.dp
    val extraPx = with(LocalDensity.current) { extra.toPx() }
    // The widget on screen asks for a confirmation first: where it was tapped, while it asks.
    val confirm = item.confirmOf(kinds[current])
    val gate = remember { WidgetGate() }
    var asking by remember(item.id, current) { mutableStateOf<Offset?>(null) }
    Box(
        modifier
            .size(width, height)
            .alpha(if (beingMoved) 0.3f else 1f)
            .onGloballyPositioned { coords = it }
            .testTag(if (item.isStack) "widget_stack" else "widget"),
    ) {
        // Keyed by the widget itself, so a new order or a removed widget shows the right one.
        AnimatedContent(
            targetState = kinds[current],
            transitionSpec = {
                val sign = if (forward) 1 else -1
                if (item.vertical) {
                    (slideInVertically { it * sign } + fadeIn()) togetherWith (slideOutVertically { -it * sign } + fadeOut())
                } else {
                    (slideInHorizontally { it * sign } + fadeIn()) togetherWith (slideOutHorizontally { -it * sign } + fadeOut())
                }
            },
            label = "stack",
            modifier = Modifier.align(Alignment.Center).requiredSize(width + extra * 2, height + extra * 2),
        ) { shownKind ->
            key(shownKind) {
            WidgetContent(
                kind = shownKind,
                width = width + extra * 2,
                height = height + extra * 2,
                swipeVertical = if (item.isStack) item.vertical else null,
                onSwipe = go,
                locked = locked,
                confirm = confirm,
                gate = gate,
                onConfirmNeeded = { x, y -> if (!menuOpen && drag?.moving == null) asking = Offset(x, y) },
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    openMenu()
                },
                onSystemLongPress = openMenu,
                dragTo = dragTo,
                toRoot = { local -> coords?.takeIf { it.isAttached }?.localToRoot(local) },
                onDragEnd = { dropped -> if (!dropped) drag?.moving = null else drag?.dropNow?.invoke() },
                onDragCancel = { drag?.moving = null },
                onOpenDrawer = guard(onOpenDrawer),
                onClockClick = guard(onClockClick),
                onDateClick = guard(onDateClick),
            )
            }
        }
        if (item.isStack) {
            StackDots(
                count = kinds.size,
                current = current,
                vertical = item.vertical,
                modifier = Modifier.align(if (item.vertical) Alignment.CenterEnd else Alignment.BottomCenter),
            )
        }
        if (confirm != WidgetConfirm.OFF && LocalWidgetLockBadge.current) {
            LockBadge(Modifier.align(Alignment.TopEnd))
        }
        asking?.let { at ->
            ConfirmOverlay(
                confirm = confirm,
                // The widget's own spot, less the margin a bare widget reaches over.
                at = Offset(at.x - extraPx, at.y - extraPx),
                name = name()?.toString().orEmpty(),
                onConfirmed = {
                    asking = null
                    gate.open(at.x, at.y)
                },
                onCancel = { asking = null },
            )
        }
        if (menuOpen) ButtonPopup(actions = actions(menuItem), onDismiss = { menuOpen = false })
    }
}

/** One widget of a tile: an app's widget, or one of Perihel's own. */
@Composable
private fun WidgetContent(
    kind: WidgetKind,
    width: Dp,
    height: Dp,
    swipeVertical: Boolean?,
    onSwipe: (Boolean) -> Unit,
    locked: Boolean,
    confirm: WidgetConfirm,
    gate: WidgetGate,
    onConfirmNeeded: (Float, Float) -> Unit,
    onLongPress: () -> Unit,
    onSystemLongPress: () -> Unit,
    dragTo: (Offset) -> Unit,
    toRoot: (Offset) -> Offset?,
    onDragEnd: (Boolean) -> Unit,
    onDragCancel: () -> Unit,
    onOpenDrawer: () -> Unit,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
) {
    when (kind) {
        is WidgetKind.System -> SystemWidget(
            kind = kind,
            width = width,
            height = height,
            swipeVertical = swipeVertical,
            onSwipe = onSwipe,
            confirm = confirm,
            gate = gate,
            onConfirmNeeded = onConfirmNeeded,
            onLongPress = onSystemLongPress,
            // Raw screen spots; the launcher fills the screen, so they are root spots too.
            onDragMove = { x, y -> dragTo(Offset(x, y)) },
            onDragEnd = onDragEnd,
        )
        else -> {
            val swipe by rememberUpdatedState(onSwipe)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(kind, locked) {
                        // A finger held still still trembles a little: only a real move picks the
                        // widget up and closes the menu.
                        val pickUp = viewConfiguration.touchSlop * 2
                        var start = Offset.Zero
                        var picked = false
                        detectDragGesturesAfterLongPress(
                            onDragStart = { at ->
                                start = at
                                picked = false
                                onLongPress()
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (!picked && (change.position - start).getDistance() > pickUp) picked = true
                                if (picked) toRoot(change.position)?.let(dragTo)
                            },
                            onDragEnd = { onDragEnd(true) },
                            onDragCancel = onDragCancel,
                        )
                    }
                    .then(
                        if (swipeVertical == null) {
                            Modifier
                        } else {
                            Modifier.pointerInput(swipeVertical) {
                                var total = 0f
                                val end = { if (kotlin.math.abs(total) > viewConfiguration.touchSlop * 2) swipe(total < 0) }
                                if (swipeVertical) {
                                    detectVerticalDragGestures(
                                        onDragStart = { total = 0f },
                                        onDragEnd = end,
                                    ) { change, amount ->
                                        change.consume()
                                        total += amount
                                    }
                                } else {
                                    detectHorizontalDragGestures(
                                        onDragStart = { total = 0f },
                                        onDragEnd = end,
                                    ) { change, amount ->
                                        change.consume()
                                        total += amount
                                    }
                                }
                            }
                        },
                    ),
            ) {
                when (kind) {
                    WidgetKind.Clock -> ClockAndDate(
                        onClockClick = onClockClick,
                        onDateClick = onDateClick,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    WidgetKind.DrawerButton -> DrawerButtonWidget(onOpenDrawer, Modifier.align(Alignment.Center))
                    is WidgetKind.System -> Unit
                }
            }
        }
    }
}

/** Where in a stack you are: a dot per widget, shown for a moment after each swipe. */
@Composable
private fun StackDots(count: Int, current: Int, vertical: Boolean, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(current) {
        visible = true
        delay(STACK_DOTS_MS)
        visible = false
    }
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier.padding(4.dp)) {
        val dots: @Composable () -> Unit = {
            repeat(count) { i ->
                Box(
                    Modifier
                        .padding(2.dp)
                        .size(if (i == current) 8.dp else 6.dp)
                        .background(Color.White.copy(alpha = if (i == current) 1f else 0.55f), CircleShape),
                )
            }
        }
        // On a dark pill, so they show on any widget and any wallpaper.
        val pill = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(3.dp).testTag("stack_dots")
        if (vertical) Column(pill) { dots() } else Row(pill) { dots() }
    }
}

/**
 * The stack's own window: its widgets in order, each with up and down to change the order and
 * a button to take it out of the stack; the swipe direction; and taking the stack apart.
 */
@Composable
fun StackDialog(
    stack: UiDesktopItem.Widget,
    onMove: (Int, Int) -> Unit,
    onTakeOut: (Int) -> Unit,
    onDissolve: () -> Unit,
    onVertical: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clockName = stringResource(R.string.widget_clock)
    val drawerName = stringResource(R.string.widget_drawer_button)
    val missingName = stringResource(R.string.widget_missing)
    fun nameOf(kind: WidgetKind): String = when (kind) {
        is WidgetKind.System -> (Widgets.info(context, kind) ?: Widgets.providerOf(context, kind))?.loadLabel(context.packageManager) ?: missingName
        WidgetKind.Clock -> clockName
        WidgetKind.DrawerButton -> drawerName
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.widget_stack_manage)) },
        text = {
            Column(Modifier.testTag("stack_dialog")) {
                stack.kinds.forEachIndexed { index, kind ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(nameOf(kind), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onMove(index, index - 1) }, enabled = index > 0) {
                            Icon(painterResource(R.drawable.ic_arrow_up), contentDescription = stringResource(R.string.move_up))
                        }
                        IconButton(onClick = { onMove(index, index + 1) }, enabled = index < stack.kinds.lastIndex) {
                            Icon(painterResource(R.drawable.ic_arrow_down), contentDescription = stringResource(R.string.move_down))
                        }
                        IconButton(onClick = { onTakeOut(index) }) {
                            Icon(painterResource(R.drawable.ic_eject), contentDescription = stringResource(R.string.widget_stack_take_out))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.widget_stack_direction), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = stack.vertical, onClick = { onVertical(true) }, label = { Text(stringResource(R.string.widget_stack_vertical)) })
                    FilterChip(selected = !stack.vertical, onClick = { onVertical(false) }, label = { Text(stringResource(R.string.widget_stack_horizontal)) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.widget_stack_done)) } },
        dismissButton = { TextButton(onClick = onDissolve) { Text(stringResource(R.string.widget_stack_dissolve)) } },
    )
}

/** True when the dragged widget may join a stack; the drawer button never does. */
val WidgetMove.stackable: Boolean get() = choice?.own != WidgetKind.DrawerButton && kind != WidgetKind.DrawerButton

/** The widget in [items] that [moving], let go at [cell], stacks onto: one of exactly that spot and size. */
fun stackTarget(items: List<UiDesktopItem>, cell: Cell, moving: WidgetMove): UiDesktopItem.Widget? {
    if (!moving.stackable) return null
    return items.lastOrNull {
        it is UiDesktopItem.Widget && it.id != moving.id && it.cell == cell && it.width == moving.width && it.height == moving.height &&
            it.kinds.all { k -> k.stackable() }
    } as? UiDesktopItem.Widget
}

/** Adds a widget whose Android id is gone (restored backup) again, from the widget it was made from. */
val LocalWidgetRestore = compositionLocalOf<(WidgetKind.System, AppWidgetProviderInfo) -> Unit> { { _, _ -> } }

/** Widgets may lie over each other (a setting under Layout). */
val LocalWidgetOverlap = compositionLocalOf { false }

private val BARE_EXTRA = 8.dp
private const val STACK_DOTS_MS = 2000L

/** The drawer button as a widget: the same round button as in the dock. */
@Composable
private fun DrawerButtonWidget(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.open_app_drawer)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(56.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f), CircleShape)
            .semantics { contentDescription = label }
            .clickable(onClick = onClick)
            .testTag("drawer_button_widget"),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_apps),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.size(32.dp),
        )
    }
}

/** A widget of another app, drawn by Android inside Perihel. */
@Composable
private fun SystemWidget(
    kind: WidgetKind.System,
    width: Dp,
    height: Dp,
    swipeVertical: Boolean?,
    onSwipe: (Boolean) -> Unit,
    confirm: WidgetConfirm,
    gate: WidgetGate,
    onConfirmNeeded: (Float, Float) -> Unit,
    onLongPress: () -> Unit,
    onDragMove: (Float, Float) -> Unit,
    onDragEnd: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val info = remember(kind.widgetId) { Widgets.info(context, kind) }
    if (info == null) {
        // Gone: the app was removed, or the widget came from a restored backup. When its app is
        // still here, a tap adds the same widget again.
        val source = remember(kind) { Widgets.providerOf(context, kind) }
        val restore = LocalWidgetRestore.current
        val tap = if (source != null) Modifier.clickable { restore(kind, source) } else Modifier
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                .then(tap)
                .pointerInput(Unit) { detectDragGesturesAfterLongPress(onDragStart = { onLongPress() }, onDrag = { c, _ -> c.consume() }) }
                .testTag("widget_missing"),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                if (source != null) {
                    Text(
                        source.loadLabel(context.packageManager),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    stringResource(if (source != null) R.string.widget_restore else R.string.widget_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }
    val longPress by rememberUpdatedState(onLongPress)
    val move by rememberUpdatedState(onDragMove)
    val end by rememberUpdatedState(onDragEnd)
    val swipe by rememberUpdatedState(onSwipe)
    val ask by rememberUpdatedState(onConfirmNeeded)
    AndroidView(
        factory = { ctx ->
            (Widgets.host(ctx).createView(ctx, kind.widgetId, info) as PerihelWidgetView).apply {
                setPadding(0, 0, 0, 0)
            }
        },
        update = { view ->
            view.onLongPress = { longPress() }
            view.onDragMove = { x, y -> move(x, y) }
            view.onDragEnd = { end(it) }
            view.swipeVertical = swipeVertical
            view.onSwipe = { swipe(it) }
            view.locked = confirm != WidgetConfirm.OFF
            view.onConfirmNeeded = { x, y -> ask(x, y) }
            gate.view = view
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(android.os.Bundle(), listOf(SizeF(width.value, height.value)))
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** The outline where a dragged widget will land. */
@Composable
fun WidgetSpot(cell: Cell, width: Dp, height: Dp, stepW: Dp, stepH: Dp, free: Boolean = true, stacks: Boolean = false) {
    // Red where the widget would cover an icon or another widget: letting go there does nothing.
    // Over a widget of the same size it joins that stack, in another colour.
    val color = when {
        stacks -> MaterialTheme.colorScheme.tertiary
        free -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Box(
        Modifier
            .offset(stepW * cell.column, stepH * cell.row)
            .size(width, height)
            .padding(4.dp)
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .border(2.dp, color.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
            .testTag("widget_drop_spot"),
    )
}

/**
 * The frame around a widget whose size is being changed: grips on all four sides. Dragging a
 * grip grows or shrinks the widget by whole cells; [onResize] gets the new spot and size when
 * the finger lets go.
 */
@Composable
fun ResizeFrame(
    item: UiDesktopItem.Widget,
    cellW: Dp,
    cellH: Dp,
    stepW: Dp,
    stepH: Dp,
    columns: Int,
    rows: Int,
    span: Int,
    isFree: (Cell, Int, Int) -> Boolean,
    onResize: (Cell, Int, Int) -> Unit,
) {
    val density = LocalDensity.current
    var left by remember(item) { mutableStateOf(0f) }
    var top by remember(item) { mutableStateOf(0f) }
    var right by remember(item) { mutableStateOf(0f) }
    var bottom by remember(item) { mutableStateOf(0f) }
    val cellWpx = with(density) { cellW.toPx() }
    val cellHpx = with(density) { cellH.toPx() }
    // The size in cells the frame shows now.
    val col0 = item.cell.column / span
    val row0 = item.cell.row / span
    val dl = (left / cellWpx).roundToInt().coerceIn(-col0, item.width - 1)
    val dt = (top / cellHpx).roundToInt().coerceIn(-row0, item.height - 1)
    val w = (item.width - dl + (right / cellWpx).roundToInt()).coerceIn(1, columns - col0 - dl)
    val h = (item.height - dt + (bottom / cellHpx).roundToInt()).coerceIn(1, rows - row0 - dt)
    val target = Cell(item.cell.column + dl * span, item.cell.row + dt * span)
    // Red while the new size would cover another icon or widget; letting go then keeps the old size.
    val free = isFree(target, w, h)
    val color = if (free) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    // The grips' gestures start once; this way they always land the size shown now.
    val commit by rememberUpdatedState {
        if (free && (target != item.cell || w != item.width || h != item.height)) onResize(target, w, h)
        left = 0f
        top = 0f
        right = 0f
        bottom = 0f
    }
    Box(
        Modifier
            .offset(stepW * item.cell.column + cellW * dl, stepH * item.cell.row + cellH * dt)
            .size(cellW * w, cellH * h)
            .border(2.dp, color, RoundedCornerShape(12.dp))
            .testTag("widget_resize"),
    ) {
        @Composable
        fun Grip(alignment: Alignment, shift: Modifier, onDrag: (Offset) -> Unit) {
            Box(
                Modifier
                    .align(alignment)
                    .then(shift)
                    .size(GRIP)
                    .pointerInput(item) {
                        detectDragGestures(onDragEnd = { commit() }, onDragCancel = { commit() }) { change, amount ->
                            change.consume()
                            onDrag(amount)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(14.dp).background(color, CircleShape))
            }
        }
        // Each grip sits on the middle of its side, half outside the frame.
        Grip(Alignment.CenterStart, Modifier.offset(x = -GRIP / 2)) { left += it.x }
        Grip(Alignment.CenterEnd, Modifier.offset(x = GRIP / 2)) { right += it.x }
        Grip(Alignment.TopCenter, Modifier.offset(y = -GRIP / 2)) { top += it.y }
        Grip(Alignment.BottomCenter, Modifier.offset(y = GRIP / 2)) { bottom += it.y }
    }
}

/**
 * The list of widgets to add, over the whole screen. Tap one to put it where the user long
 * pressed; long press and drag one to put it anywhere (also the drawer button back in the dock).
 * While a widget is dragged the list fades out but stays, as it holds the finger.
 */
@Composable
fun WidgetPicker(
    choices: List<WidgetChoice>?,
    onPick: (WidgetChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val drag = LocalWidgetDrag.current
    val dragging = drag?.moving?.choice != null
    val haptics = LocalHapticFeedback.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize().alpha(if (dragging) 0f else 1f).testTag("widget_picker"),
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp)) {
                Text(stringResource(R.string.widgets), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
            Text(
                stringResource(R.string.widgets_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            if (choices == null) return@Column
            var query by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.widgets_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("widget_search"),
            )
            val groups = remember(choices, query) {
                val needle = query.trim()
                choices
                    .filter { needle.isEmpty() || it.app.contains(needle, ignoreCase = true) || it.label.contains(needle, ignoreCase = true) }
                    .groupBy { it.app }
                    .toList()
            }
            if (groups.isEmpty()) {
                Text(
                    stringResource(R.string.widgets_none_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).testTag("widget_none_found"),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                groups.forEach { (app, list) ->
                    item(key = "app_$app") {
                        Text(
                            app,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { "${it.app}|${it.label}|${it.info?.provider}|${it.info?.profile}" }) { choice ->
                        var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords = it }
                                .clickable { onPick(choice) }
                                .pointerInput(choice) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { at ->
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            drag?.moving = WidgetMove(choice.width, choice.height, choice = choice)
                                            drag?.position = coords?.localToRoot(at) ?: at
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            coords?.takeIf { it.isAttached }?.let { drag?.position = it.localToRoot(change.position) }
                                        },
                                        onDragEnd = { drag?.dropNow?.invoke() },
                                        onDragCancel = { drag?.moving = null },
                                    )
                                }
                                .padding(horizontal = 24.dp, vertical = 10.dp)
                                .testTag("widget_choice"),
                        ) {
                            WidgetPreview(choice, Modifier.size(width = 96.dp, height = 64.dp))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(choice.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    stringResource(R.string.widget_size, choice.width, choice.height),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The picture an app gives for its widget, or its icon when it has none. */
@Composable
private fun WidgetPreview(choice: WidgetChoice, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.densityDpi
    val image by produceState<ImageBitmap?>(null, choice) {
        value = withContext(Dispatchers.IO) {
            val info = choice.info ?: return@withContext null
            runCatching {
                val drawable = info.loadPreviewImage(context, density) ?: info.loadIcon(context, density)
                drawable?.toBitmap(drawable.intrinsicWidth.coerceIn(1, 480), drawable.intrinsicHeight.coerceIn(1, 480))?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val bitmap = image
        when {
            bitmap != null -> Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
            choice.own == WidgetKind.DrawerButton -> Image(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.size(36.dp),
            )
            choice.own == WidgetKind.Clock -> Text("12:00", style = MaterialTheme.typography.headlineMedium)
        }
    }
}

/** What follows the finger while a widget is dragged: a small card with its name. */
@Composable
fun DraggedWidget(drag: WidgetDrag, name: String?) {
    if (drag.moving == null) return
    val density = LocalDensity.current
    val halfW = with(density) { 60.dp.toPx() }
    val halfH = with(density) { 24.dp.toPx() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset((drag.position.x - halfW).roundToInt(), (drag.position.y - halfH * 3).roundToInt()) }
            .size(width = 120.dp, height = 48.dp)
            .testTag("dragged_widget"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                name ?: stringResource(R.string.widgets),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

private val GRIP = 44.dp
