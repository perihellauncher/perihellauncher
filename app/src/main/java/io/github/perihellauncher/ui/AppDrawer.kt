// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import io.github.perihellauncher.core.IconPlace
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import io.github.perihellauncher.core.TabKind
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import android.view.HapticFeedbackConstants
import kotlin.math.roundToInt
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import io.github.perihellauncher.data.ScrubFocus
import androidx.compose.runtime.rememberUpdatedState
import io.github.perihellauncher.R
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.ColorFilter
import io.github.perihellauncher.data.PrivateSpace

/**
 * The app drawer: one page per tab, each a vertical A-Z list with letter headers
 * and an alphabet bar on the right edge. The tab names sit in a bar at the bottom;
 * swipe sideways or tap a name to switch tabs.
 *
 * The drawer is always composed and never faded in or out, so it cannot end up
 * invisible after opening it a few times, a bug seen in other launchers.
 */
@Composable
fun AppDrawer(
    tabs: List<UiTab>,
    tabPager: PagerState,
    gridStateFor: (String) -> LazyGridState,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (LoadedApp) -> List<IconAction>,
    folderActions: (UiItem.Folder) -> List<IconAction>,
    onOpenFolder: (UiItem.Folder) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 4,
    scrollHaptics: Boolean = true,
    reachable: Boolean = false,
    scrubFocus: ScrubFocus = ScrubFocus.DIM,
    privateSpace: PrivateSpace? = null,
    onPrivateLocked: (Boolean) -> Unit = {},
    onPrivateSettings: () -> Unit = {},
) {
    val bars = WindowInsets.systemBars.asPaddingValues()
    val drag = LocalDragController.current
    val showTabBar = tabs.size > 1
    val currentTabId = tabs.getOrNull(tabPager.currentPage)?.id
    SideEffect { drag?.currentTabId = currentTabId }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = LocalLook.current.drawerAlpha))
            .testTag("drawer"),
    ) {
        HorizontalPager(
            state = tabPager,
            key = { index -> tabs.getOrNull(index)?.id ?: index },
            // No tab swiping while an icon is being dragged.
            userScrollEnabled = drag?.isDragging != true,
            // With a tab bar, the grid ends above it: no app half under a tab name, where a tap
            // could hit the tab instead.
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showTabBar) TAB_BAR_HEIGHT + bars.calculateBottomPadding() else 0.dp)
                .testTag("tab_pager"),
        ) { page ->
            val tab = tabs.getOrNull(page) ?: return@HorizontalPager
            // A tab with its own colour gets a light tint of it.
            val tint = tab.color?.let { Modifier.background(Color(it).copy(alpha = TAB_TINT)) } ?: Modifier
            Box(Modifier.fillMaxSize().then(tint)) {
                TabGrid(
                    tab = tab,
                    gridState = gridStateFor(tab.id),
                    bottomInset = if (showTabBar) 0.dp else bars.calculateBottomPadding(),
                    columns = columns,
                    scrollHaptics = scrollHaptics,
                    reachable = reachable,
                    scrubFocus = scrubFocus,
                    onLaunch = onLaunch,
                    appActions = appActions,
                    folderActions = folderActions,
                    onOpenFolder = onOpenFolder,
                    privateSpace = if (tab.kind == TabKind.PRIVATE) privateSpace else null,
                    onPrivateLocked = onPrivateLocked,
                    onPrivateSettings = onPrivateSettings,
                )
            }
        }

        if (showTabBar) {
            // A dark band behind the tab names, so icons scrolling under them don't clash.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = LocalLook.current.drawerAlpha * TAB_BAR_SHARE))
                    .padding(bottom = bars.calculateBottomPadding()),
            ) {
                TabBar(tabs = tabs, pager = tabPager, modifier = Modifier.height(TAB_BAR_HEIGHT))
            }
        }
    }
}

/** The name a tab shows: the user's name, or the translated name of a built-in tab. */
@Composable
fun tabTitle(tab: UiTab): String = when (tab.kind) {
    TabKind.OWN -> tab.name.orEmpty()
    TabKind.WORK -> stringResource(R.string.tab_work)
    TabKind.PRIVATE -> stringResource(R.string.tab_private)
    TabKind.UNSORTED -> stringResource(R.string.tab_unsorted)
    TabKind.ALL -> stringResource(R.string.tab_all)
}

/** Left-handed: the letter bar on the left and contact buttons first. */
val LocalMirrored = compositionLocalOf { false }

@Composable
private fun TabGrid(
    tab: UiTab,
    gridState: LazyGridState,
    bottomInset: Dp,
    columns: Int,
    scrollHaptics: Boolean,
    reachable: Boolean,
    scrubFocus: ScrubFocus,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (LoadedApp) -> List<IconAction>,
    folderActions: (UiItem.Folder) -> List<IconAction>,
    onOpenFolder: (UiItem.Folder) -> Unit,
    privateSpace: PrivateSpace? = null,
    onPrivateLocked: (Boolean) -> Unit = {},
    onPrivateSettings: () -> Unit = {},
) {
    val sections = tab.sections
    // The Secure tab, unlocked: a bar with Lock and the space's settings above the apps.
    val privateBar = privateSpace != null && !privateSpace.locked
    val barRoom = if (privateBar) PRIVATE_BAR_HEIGHT else 0.dp
    // Index of each header in the grid, for the alphabet bar.
    val headerIndex = remember(sections) {
        var index = 0
        sections.associate { section ->
            val at = index
            index += 1 + section.items.size
            section.letter to at
        }
    }
    val bars = WindowInsets.systemBars.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val drag = LocalDragController.current
    val hover = drag?.hoverTarget
    val mirrored = LocalMirrored.current
    val barStart = if (mirrored) ALPHABET_BAR_WIDTH else 12.dp
    val barEnd = if (mirrored) 12.dp else ALPHABET_BAR_WIDTH

    // The letter under the thumb on the letter bar, and where it is (in root pixels).
    var scrub by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var gridTop by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { gridTop = it.positionInRoot().y }) {
        // Within thumb reach: the list and the letter bar start halfway down the screen.
        val reachTop = if (reachable) maxHeight / 2 else 0.dp
        val locked = privateSpace?.locked == true
        if (!locked && sections.isEmpty()) {
            Text(
                // An unlocked private space takes a few seconds to start: say so, not "add apps".
                text = stringResource(if (privateSpace != null) R.string.private_opening else R.string.tab_empty),
                style = OnWallpaper.style(MaterialTheme.typography.bodyLarge),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(32.dp).testTag("tab_empty"),
            )
        }
        if (!locked) LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = barStart + bars.calculateStartPadding(layoutDirection),
                end = barEnd + bars.calculateEndPadding(layoutDirection),
                top = 16.dp + bars.calculateTopPadding() + reachTop + barRoom,
                bottom = 16.dp + bottomInset,
            ),
            modifier = Modifier.fillMaxSize().testTag("drawer_grid"),
        ) {
            sections.forEach { section ->
                // While sliding over the letter bar, the other letters step back.
                val faded = scrubFocus != ScrubFocus.OFF && scrub != null && scrub?.first != section.letter
                val focus = Modifier.scrubFaded(faded, blur = scrubFocus == ScrubFocus.DIM_BLUR)
                item(key = "header_${section.letter}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    Text(
                        text = section.letter,
                        style = OnWallpaper.style(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)),
                        modifier = focus.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(section.items, key = { it.id }, contentType = { if (it is UiItem.Folder) "folder" else "app" }) { item ->
                    val highlighted = hover != null && hover.tabId == tab.id && hover.itemId == item.id
                    when (item) {
                        is UiItem.App -> AppIcon(
                            app = item.app,
                            onClick = { onLaunch(item.app) },
                            actions = { appActions(item.app) },
                            showLabel = true,
                            dragSource = DragSource.DRAWER,
                            place = IconPlace.DRAWER,
                            highlighted = highlighted,
                            modifier = focus
                                .drawerDropTarget(tab.id, item.id, app = item.app.key)
                                .testTag("app_tile"),
                        )
                        is UiItem.Folder -> FolderTile(
                            folder = item,
                            onClick = { onOpenFolder(item) },
                            actions = { folderActions(item) },
                            highlighted = highlighted,
                            modifier = focus
                                .drawerDropTarget(tab.id, item.id, folderId = item.folder.id)
                                .testTag("folder_tile"),
                        )
                    }
                }
            }
        }

        // Drawn last, above the (absent) grid, so its button gets the tap.
        if (locked) {
            PrivateLocked(
                onUnlock = { onPrivateLocked(false) },
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (privateBar) {
            PrivateBar(
                onLock = { onPrivateLocked(true) },
                onSettings = onPrivateSettings,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp + bars.calculateTopPadding() + reachTop)
                    .padding(horizontal = 12.dp),
            )
        }
        if (!locked && sections.isNotEmpty()) {
            AlphabetBar(
                letters = sections.map { it.letter },
                gridState = gridState,
                headerIndex = headerIndex,
                haptics = scrollHaptics,
                onScrub = { letter, rootY -> scrub = letter?.let { it to rootY } },
                modifier = Modifier
                    .align(if (mirrored) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(
                        top = 16.dp + bars.calculateTopPadding() + reachTop + barRoom,
                        bottom = 16.dp + bottomInset,
                        start = if (mirrored) bars.calculateStartPadding(layoutDirection) else 0.dp,
                        end = if (mirrored) 0.dp else bars.calculateEndPadding(layoutDirection),
                    )
                    .fillMaxHeight()
                    .width(ALPHABET_BAR_WIDTH),
            )
        }
        scrub?.let { (letter, rootY) ->
            val density = LocalDensity.current
            val half = with(density) { (LETTER_BUBBLE / 2).toPx() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(if (mirrored) Alignment.TopStart else Alignment.TopEnd)
                    .offset { IntOffset(0, (rootY - gridTop - half).roundToInt().coerceAtLeast(0)) }
                    .padding(
                        start = if (mirrored) ALPHABET_BAR_WIDTH + 12.dp + bars.calculateStartPadding(layoutDirection) else 0.dp,
                        end = if (mirrored) 0.dp else ALPHABET_BAR_WIDTH + 12.dp + bars.calculateEndPadding(layoutDirection),
                    )
                    .size(LETTER_BUBBLE)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .testTag("letter_bubble"),
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** The locked Secure tab: nothing of what is inside, only a way to unlock. */
@Composable
private fun PrivateLocked(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(32.dp).testTag("private_locked"),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            colorFilter = ColorFilter.tint(OnWallpaper.textColor),
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = stringResource(R.string.private_locked),
            style = OnWallpaper.style(MaterialTheme.typography.bodyLarge),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
        )
        Button(onClick = onUnlock, modifier = Modifier.testTag("private_unlock")) {
            Text(stringResource(R.string.private_unlock))
        }
    }
}

/** Above the apps of the unlocked Secure tab: lock it again, or open its settings. */
@Composable
private fun PrivateBar(onLock: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(PRIVATE_BAR_HEIGHT - 8.dp),
    ) {
        // Android offers a way to open the space's settings from Android 16 on.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.BAKLAVA) {
            IconButton(onClick = onSettings, modifier = Modifier.testTag("private_settings")) {
                Image(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.private_settings),
                    colorFilter = ColorFilter.tint(OnWallpaper.textColor),
                )
            }
        }
        FilledTonalButton(onClick = onLock, modifier = Modifier.testTag("private_lock")) {
            Image(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSecondaryContainer),
                modifier = Modifier.size(18.dp),
            )
            Text(stringResource(R.string.private_lock), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

private val PRIVATE_BAR_HEIGHT = 56.dp

/** The tab names at the bottom of the drawer. The current tab is highlighted. */
@Composable
private fun TabBar(tabs: List<UiTab>, pager: PagerState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage
    val rowState = rememberLazyListState()
    LaunchedEffect(selected) { if (selected in tabs.indices) rowState.animateScrollToItem(selected) }
    LazyRow(
        state = rowState,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier.fillMaxWidth().testTag("tab_bar"),
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
            val active = index == selected
            val own = tab.color?.let { Color(it) }
            Text(
                text = tabTitle(tab),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal),
                color = when {
                    active && own != null -> if (own.luminance() > 0.5f) Color.Black else Color.White
                    active -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> OnWallpaper.textColor
                },
                maxLines = 1,
                modifier = Modifier
                    .background(
                        if (active) own ?: MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        RoundedCornerShape(50),
                    )
                    .clickable {
                        scope.launch {
                            // A tab further away slides in from its neighbour, instead of racing past every tab.
                            val from = pager.currentPage
                            if (index > from + 1) pager.scrollToPage(index - 1)
                            if (index < from - 1) pager.scrollToPage(index + 1)
                            pager.animateScrollToPage(index)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("tab_${tab.id}"),
            )
        }
    }
}

/** Tap or slide along the letters to jump through the list. */
@Composable
private fun AlphabetBar(
    letters: List<String>,
    gridState: LazyGridState,
    headerIndex: Map<String, Int>,
    modifier: Modifier = Modifier,
    haptics: Boolean = true,
    onScrub: (letter: String?, rootY: Float) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var heightPx by remember { mutableIntStateOf(1) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastLetter by remember { mutableStateOf<String?>(null) }
    // Read when a letter changes, so switching the ticks off works without restarting the gesture handlers.
    val hapticsOn by rememberUpdatedState(haptics)
    val currentOnScrub by rememberUpdatedState(onScrub)
    // The letter whose section is at the top of the list right now.
    val current by remember(headerIndex) {
        derivedStateOf {
            val first = gridState.firstVisibleItemIndex
            headerIndex.entries.lastOrNull { it.value <= first }?.key
        }
    }

    fun jumpTo(y: Float, sliding: Boolean) {
        val i = (y / heightPx * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val letter = letters[i]
        if (letter != lastLetter) {
            lastLetter = letter
            if (hapticsOn) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        if (sliding) {
            val rootY = coordinates?.takeIf { it.isAttached }?.localToRoot(Offset(0f, y.coerceIn(0f, heightPx.toFloat())))?.y
            if (rootY != null) currentOnScrub(letter, rootY)
        }
        val target = headerIndex[letter] ?: return
        scope.launch { gridState.scrollToItem(target) }
    }

    fun endScrub() {
        lastLetter = null
        currentOnScrub(null, 0f)
    }

    val description = stringResource(R.string.alphabet_index)
    Column(
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .testTag("alphabet_bar")
            .semantics { contentDescription = description }
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(letters) {
                detectTapGestures {
                    jumpTo(it.y, sliding = false)
                    lastLetter = null
                }
            }
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { jumpTo(it.y, sliding = true) },
                    onVerticalDrag = { change, _ -> jumpTo(change.position.y, sliding = true) },
                    onDragEnd = ::endScrub,
                    onDragCancel = ::endScrub,
                )
            },
    ) {
        letters.forEach { letter ->
            val active = letter == current
            Text(
                text = letter,
                style = OnWallpaper.style(
                    MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    ),
                ),
                color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified,
            )
        }
    }
}

/** Apps under other letters while scrubbing: darker, and blurred when asked. */
private fun Modifier.scrubFaded(faded: Boolean, blur: Boolean): Modifier = when {
    !faded -> this
    blur -> this.alpha(SCRUB_FADED_ALPHA).blur(SCRUB_BLUR)
    else -> this.alpha(SCRUB_FADED_ALPHA)
}

private const val SCRUB_FADED_ALPHA = 0.3f
private val SCRUB_BLUR = 4.dp
private val ALPHABET_BAR_WIDTH = 28.dp
private val LETTER_BUBBLE = 64.dp
private val TAB_BAR_HEIGHT = 52.dp
/** The tab bar band is a little lighter than the drawer behind it. */
private const val TAB_BAR_SHARE = 0.9f

/** How strongly a tab colour tints the drawer behind that tab. */
private const val TAB_TINT = 0.12f
