// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                    onDragEnd = {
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
            .systemBarsPadding(),
    ) {
        // The widgets, between the status bar and the search bar, beside the dock.
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = if (dockLeft) DOCK_ROOM else 8.dp,
                    end = if (dockLeft) 8.dp else DOCK_ROOM,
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
        SearchBar(
            onClick = onOpenSearch,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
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
    // As a smaller widget, the clock and date shrink with it instead of breaking over lines.
    BoxWithConstraints(modifier) {
        val byWidth = if (constraints.hasBoundedWidth) maxWidth / CLOCK_FULL_WIDTH else 1f
        val byHeight = if (constraints.hasBoundedHeight) maxHeight / CLOCK_FULL_HEIGHT else 1f
        val scale = minOf(1f, byWidth, byHeight).coerceAtLeast(0.3f)
        val headline = MaterialTheme.typography.headlineSmall
        val title = MaterialTheme.typography.titleLarge
        Column {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.testTag("clock").clickable(onClick = onClockClick),
            ) {
                Text(
                    text = time,
                    maxLines = 1,
                    softWrap = false,
                    style = OnWallpaper.style(
                        MaterialTheme.typography.displayLarge.copy(fontSize = 76.sp * scale, lineHeight = 84.sp * scale, fontWeight = FontWeight.Light),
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
            Text(
                text = date,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = OnWallpaper.style(headline.copy(fontSize = headline.fontSize * scale, lineHeight = headline.lineHeight * scale)),
                modifier = Modifier.testTag("date").clickable(onClick = onDateClick),
            )
        }
    }
}

/** The current time, refreshed at the start of every minute. */
@Composable
private fun rememberMinuteTicker(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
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
private val SEARCH_ROOM = 88.dp
private const val MINUTE_MS = 60_000L

/** The room the clock and date take at full size; a smaller widget scales them down. */
private val CLOCK_FULL_WIDTH = 260.dp
private val CLOCK_FULL_HEIGHT = 130.dp
