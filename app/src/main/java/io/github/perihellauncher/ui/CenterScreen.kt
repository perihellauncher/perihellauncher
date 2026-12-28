// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import io.github.perihellauncher.ui.theme.LocalClockFont
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.perihellauncher.core.ScreenGesture

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.geometry.Rect
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.ScreenPositions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.ui.theme.OnWallpaper
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

/**
 * The middle screen: clock and date at the top and the search bar at the bottom.
 * Kept empty on purpose; the dock is drawn over it by the launcher. Swipe down
 * for the notifications, up for the desktops.
 */
@Composable
fun CenterScreen(
    onOpenSearch: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeUp: () -> Unit,
    onClockClick: () -> Unit,
    onDateClick: () -> Unit,
    onSetDark: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    widgets: UiDesktop,
    dockLeft: Boolean,
    onAddWidget: ((Cell) -> Unit)?,
    widgetActions: (UiDesktopItem.Widget) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    onResizeWidget: (String, Cell, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    extraActions: List<IconAction> = emptyList(),
    screenGestures: Map<ScreenGesture, () -> Unit> = emptyMap(),
) {
    val widgetDrag = LocalWidgetDrag.current
    // Sideways the dock has two columns and needs more room.
    val wideDock = DockStore.twoColumns(ScreenPositions.of(LocalConfiguration.current))
    val dockRoom = if (wideDock) DOCK_ROOM_WIDE else DOCK_ROOM
    // Sideways the search bar reaches up to the dock, with a small gap: measured on the dock itself.
    var contentBounds by remember { mutableStateOf<Rect?>(null) }
    val dockBounds = LocalDragController.current?.dockBounds
    val searchDockRoom = with(LocalDensity.current) {
        val content = contentBounds
        val measured = when {
            content == null || dockBounds == null -> null
            dockLeft -> dockBounds.right - content.left
            else -> content.right - dockBounds.left
        }
        measured?.takeIf { it > 0f }?.toDp()?.plus(SEARCH_DOCK_GAP) ?: dockRoom
    }
    // The widgets use the whole width up to the dock too: no empty band between them and the dock.
    val widgetDockRoom = if (wideDock) searchDockRoom else dockRoom
    val isDark = LocalLook.current.dark
    val addWidgetLabel = stringResource(R.string.add_widget)
    val themeLabel = stringResource(if (LocalLook.current.dark) R.string.use_light_theme else R.string.use_dark_theme)
    val settingsLabel = stringResource(R.string.settings)
    // Long press on an empty spot: a widget there, the light or dark theme, the settings.
    val spotActions: (Cell) -> List<IconAction> = { cell ->
        listOfNotNull(
            onAddWidget?.let { add -> IconAction(addWidgetLabel, R.drawable.ic_widgets) { add(cell) } },
            IconAction(themeLabel, R.drawable.ic_dark_mode) { onSetDark(!isDark) },
        ) + extraActions + IconAction(settingsLabel, R.drawable.ic_settings, onOpenSettings)
    }
    val doubleTap = screenGestures[ScreenGesture.DOUBLE_TAP]
    val currentDoubleTap by rememberUpdatedState(doubleTap)
    val dark = LocalLook.current.dark
    val swipeThresholdPx = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
    val haptics = LocalHapticFeedback.current
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxSize()
            .testTag("center_screen")
            .pointerInput(Unit) {
                var total = 0f
                // A widget being moved is not a swipe: no notifications or desktops after the drop.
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
                    onDragEnd = {
                        if (movedWidget) return@detectVerticalDragGestures
                        if (total > swipeThresholdPx) onSwipeDown() else if (total < -swipeThresholdPx) onSwipeUp()
                    },
                )
            }
            .twoFingerGestures(screenGestures)
            // Long press on an empty spot: options for the screen itself.
            .pointerInput(doubleTap != null) {
                detectTapGestures(
                    onDoubleTap = if (doubleTap != null) { _ -> currentDoubleTap?.invoke() } else null,
                    onLongPress = { at ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuAt = with(density) { DpOffset(at.x.toDp(), at.y.toDp()) }
                    },
                )
            }
            .systemBarsPadding()
            .onGloballyPositioned { contentBounds = it.boundsInRoot() },
    ) {
        // The widgets, between the status bar and the search bar, beside the dock.
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = if (dockLeft) widgetDockRoom else 8.dp,
                    end = if (dockLeft) 8.dp else widgetDockRoom,
                    top = 16.dp,
                    bottom = SEARCH_ROOM,
                )
                .onGloballyPositioned { coords ->
                    widgetDrag?.centerGrid = DesktopGrid(coords.boundsInRoot(), widgets.columns, widgets.rows, 0)
                },
        ) {
            DesktopPageGrid(
                page = 0,
                items = widgets.pages.firstOrNull().orEmpty(),
                columns = widgets.columns,
                rows = widgets.rows,
                subgrid = false,
                isCurrent = { true },
                onLaunch = {},
                appActions = { emptyList() },
                folderActions = { emptyList() },
                onOpenFolder = {},
                emptySpotActions = spotActions,
                onDoubleTap = doubleTap,
                widgetActions = widgetActions,
                onOpenDrawer = onOpenDrawer,
                onClockClick = onClockClick,
                onDateClick = onDateClick,
                onResizeWidget = onResizeWidget,
                place = WidgetPlace.Center,
                dropGrid = { widgetDrag?.centerGrid },
                takesIcons = false,
                padded = false,
            )
        }
        // Keep the last spot while the menu fades out, or it jumps to the top left corner first.
        var menuSpot by remember { mutableStateOf(DpOffset.Zero) }
        menuAt?.let { menuSpot = it }
        Box(Modifier.offset(x = menuSpot.x, y = menuSpot.y)) {
            DropdownMenu(expanded = menuAt != null, onDismissRequest = { menuAt = null }) {
                if (onAddWidget != null) {
                    DropdownMenuItem(
                        text = { Text(addWidgetLabel) },
                        onClick = {
                            menuAt = null
                            onAddWidget(Cell(0, 0))
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(if (dark) R.string.use_light_theme else R.string.use_dark_theme)) },
                    onClick = {
                        menuAt = null
                        onSetDark(!dark)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings)) },
                    onClick = {
                        menuAt = null
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("center_menu_settings"),
                )
            }
        }
        // Sideways the dock reaches down to the search bar: the bar keeps clear of it, on the other side.
        SearchBar(
            onClick = onOpenSearch,
            modifier = if (wideDock) {
                Modifier
                    .align(if (dockLeft) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(start = if (dockLeft) searchDockRoom else 16.dp, end = if (dockLeft) 16.dp else searchDockRoom, top = 16.dp, bottom = 16.dp)
                    .fillMaxWidth()
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            },
        )
    }
}

@Composable
internal fun ClockAndDate(onClockClick: () -> Unit, onDateClick: () -> Unit, modifier: Modifier = Modifier) {
    val now = rememberMinuteTicker()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24h = DateFormat.is24HourFormat(context)
    // In 12-hour mode the AM/PM marker is drawn small next to the digits.
    val (time, marker) = remember(now, locale, is24h) {
        val skeleton = if (is24h) "Hm" else "hm"
        val digits = DateFormat.getBestDateTimePattern(locale, skeleton).replace(Regex("\\s*a\\s*"), "")
        val clock = SimpleDateFormat(digits, locale).format(Date(now))
        clock to (if (is24h) "" else SimpleDateFormat("a", locale).format(Date(now)))
    }
    val date = remember(now, locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMM"), locale).format(Date(now))
    }
    // The clock fills its widget: the digits as wide as the widget allows, the date under them.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The line boxes are trimmed to the letters, so the digits, not the font's spare room above
    // and below them, decide how big the clock can get.
    val tight = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both)
    val headline = MaterialTheme.typography.headlineSmall.copy(
        fontFamily = LocalClockFont.current.family,
        lineHeight = 30.sp,
        lineHeightStyle = tight,
    )
    val title = MaterialTheme.typography.titleLarge.copy(fontFamily = LocalClockFont.current.family)
    val clockFont = LocalClockFont.current
    val baseTime = MaterialTheme.typography.displayLarge.copy(
        fontSize = 76.sp,
        lineHeight = 64.sp,
        lineHeightStyle = tight,
        fontFamily = clockFont.family,
        fontWeight = clockFont.weight,
    )
    // Measured with the widest digits, so the size does not jump from minute to minute.
    val widest = remember(time) { time.replace(Regex("[0-9]"), "8") }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val timeSize = remember(widest, baseTime) { measurer.measure(widest, baseTime, maxLines = 1, softWrap = false).size }
        val markerWidth = if (marker.isEmpty()) 0 else remember(marker, title) { measurer.measure(marker, title, maxLines = 1).size.width }
        val dateSize = remember(date, headline) { measurer.measure(date, headline, maxLines = 1, softWrap = false).size }
        val slack = with(density) { 4.dp.toPx() }
        val width = constraints.maxWidth - slack
        // Without a size to fill, the clock keeps its normal size.
        fun fit(room: Float, bounded: Boolean, size: Int) = if (bounded) room / size else 1f
        // The digits take about two thirds of the height, the date the rest.
        val scale = minOf(
            fit(width, constraints.hasBoundedWidth, timeSize.width + markerWidth),
            fit(constraints.maxHeight * TIME_SHARE, constraints.hasBoundedHeight, timeSize.height),
            CLOCK_MAX_SCALE,
        ).coerceAtLeast(0.3f)
        val dateScale = minOf(
            scale,
            fit(width, constraints.hasBoundedWidth, dateSize.width),
            fit(constraints.maxHeight * (1 - TIME_SHARE), constraints.hasBoundedHeight, dateSize.height),
        ).coerceAtLeast(0.3f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.testTag("clock").clickable(onClick = onClockClick),
            ) {
                Text(
                    text = time,
                    maxLines = 1,
                    softWrap = false,
                    style = OnWallpaper.style(
                        baseTime.copy(fontSize = baseTime.fontSize * scale, lineHeight = baseTime.lineHeight * scale),
                    ),
                )
                if (marker.isNotEmpty()) {
                    Text(
                        text = marker,
                        maxLines = 1,
                        style = OnWallpaper.style(title.copy(fontSize = title.fontSize * scale)),
                        modifier = Modifier.padding(start = 6.dp * scale, bottom = 16.dp * scale),
                    )
                }
            }
            Spacer(Modifier.height(8.dp * dateScale))
            Text(
                text = date,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = OnWallpaper.style(headline.copy(fontSize = headline.fontSize * dateScale, lineHeight = headline.lineHeight * dateScale)),
                modifier = Modifier.testTag("date").clickable(onClick = onDateClick),
            )
        }
    }
}

/**
 * The current time, refreshed at the start of every minute, and at once when the time, the date
 * or the time zone is changed, so the clock never shows the old time after a jump.
 */
@Composable
private fun rememberMinuteTicker(): Long {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var jumps by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                jumps++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(jumps) {
        while (true) {
            now = System.currentTimeMillis()
            delay(MINUTE_MS - now % MINUTE_MS)
        }
    }
    return now
}

@Composable
private fun SearchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
        modifier = modifier.testTag("search_bar").clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier.height(56.dp).padding(horizontal = 20.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.search_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val SWIPE_THRESHOLD = 48.dp

/** Room kept free for the dock beside the middle screen's widgets, and for the search bar below them. */
private val DOCK_ROOM = 84.dp
private val DOCK_ROOM_WIDE = 148.dp
private val SEARCH_DOCK_GAP = 12.dp
private val SEARCH_ROOM = 88.dp
private const val MINUTE_MS = 60_000L

/** The part of the widget's height for the digits; the date gets the rest. */
private const val TIME_SHARE = 0.68f

/** How far the clock grows in a big widget. */
private const val CLOCK_MAX_SCALE = 2.5f
