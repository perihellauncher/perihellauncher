// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import android.Manifest
import android.appwidget.AppWidgetProviderInfo
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.GestureAction
import io.github.perihellauncher.core.ScreenAction
import io.github.perihellauncher.core.IconGestures
import io.github.perihellauncher.core.Swipe
import io.github.perihellauncher.data.ClockTap
import io.github.perihellauncher.data.Shortcuts
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.ScreenPositions
import io.github.perihellauncher.wallpaper.SunSetup
import io.github.perihellauncher.wallpaper.SunWallpaper
import androidx.compose.ui.platform.LocalConfiguration
import io.github.perihellauncher.settings.SettingsActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import io.github.perihellauncher.core.DrawerFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.WidgetKind
import io.github.perihellauncher.core.WidgetConfirm
import io.github.perihellauncher.widget.WidgetBinder
import io.github.perihellauncher.widget.Widgets
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.system.SystemActions
import io.github.perihellauncher.ui.theme.LocalLook
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The pages side by side: favourites on the left, the middle screen, the drawer on the right. */
private object Page {
    const val LEFT = 0
    const val CENTER = 1
    const val DRAWER = 2
    const val COUNT = 3
}

/**
 * Puts the screens together: the middle screen with the drawer to its right,
 * the search on top when it is open, an open drawer folder, and the icon that
 * is being dragged.
 *
 * [homePressed] fires when the home button is pressed while the launcher is
 * already showing; that always brings you back to the middle screen.
 */
@Composable
fun LauncherRoot(
    viewModel: LauncherViewModel,
    homePressed: Flow<Unit>,
    onBlur: (radiusPx: Int) -> Unit = {},
    widgetBinder: WidgetBinder? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = Page.CENTER) { Page.COUNT }

    // The screen position follows what the launcher is drawn in: some phones turn the home
    // screen without the activity hearing of it in time, and then a change made sideways
    // would land in the upright arrangement.
    val shownPosition = ScreenPositions.of(LocalConfiguration.current)
    SideEffect { ScreenPositions.set(shownPosition) }
    // "Sun of today" is drawn again when the screen turns, so its corner stays its corner.
    val sideways = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    LaunchedEffect(sideways) { SunWallpaper.follow(context, sideways) }
    val wallpaper by remember { SunWallpaper.setup(context) }.collectAsStateWithLifecycle(SunSetup())
    var sharpWallpaper by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var aboutWallpaper by remember { mutableStateOf(false) }
    // A folder of photos shows the next one when the launcher comes back on a new day.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        scope.launch { SunWallpaper.catchUp(context) }
        onPauseOrDispose { }
    }

    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val ownTabs by viewModel.ownTabs.collectAsStateWithLifecycle()
    val drawerConfig by viewModel.drawerConfig.collectAsStateWithLifecycle()
    val openOnLastTab by viewModel.openOnLastTab.collectAsStateWithLifecycle()
    val drawerColumns by viewModel.drawerColumns.collectAsStateWithLifecycle()
    val scrollHaptics by viewModel.scrollHaptics.collectAsStateWithLifecycle()
    val drawerReachable by viewModel.drawerReachable.collectAsStateWithLifecycle()
    val scrubFocus by viewModel.scrubFocus.collectAsStateWithLifecycle()
    val drawerFoldersLocked by viewModel.drawerFoldersLocked.collectAsStateWithLifecycle()
    val foldersLockedNow by rememberUpdatedState(drawerFoldersLocked)
    val foldersLockedText = stringResource(R.string.drawer_folders_locked_notice)
    val dock by viewModel.dock.collectAsStateWithLifecycle()
    val dockEndless by viewModel.dockEndless.collectAsStateWithLifecycle()
    val dockLeft by viewModel.dockLeft.collectAsStateWithLifecycle()
    val gridAlign by viewModel.gridAlign.collectAsStateWithLifecycle()
    val mirrored by viewModel.mirrored.collectAsStateWithLifecycle()
    val desktopEndless by viewModel.desktopEndless.collectAsStateWithLifecycle()
    // The dock page on screen; one past the last is a new page opened by a dragged icon.
    var dockPage by rememberSaveable { mutableIntStateOf(0) }
    val showDrawerButton by viewModel.drawerButton.collectAsStateWithLifecycle()
    val center by viewModel.center.collectAsStateWithLifecycle()
    val widgetDrag = remember { WidgetDrag() }
    // The widget list, open for a spot on a screen.
    var picker by remember { mutableStateOf<Pair<WidgetPlace, Cell>?>(null) }
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val otherResults by viewModel.otherResults.collectAsStateWithLifecycle()
    val searchAnswer by viewModel.searchAnswer.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val autoOpen by viewModel.autoOpen.collectAsStateWithLifecycle()
    val serviceResults by viewModel.serviceResults.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val contactsAllowed by viewModel.contactsAllowed.collectAsStateWithLifecycle()
    val mostUsed by viewModel.mostUsed.collectAsStateWithLifecycle()
    val leftSetup by viewModel.leftSetup.collectAsStateWithLifecycle()
    val pinnedApps by viewModel.pinned.collectAsStateWithLifecycle()
    val pinnedKeys by viewModel.pinnedKeys.collectAsStateWithLifecycle()
    val badgeOptions by viewModel.badgeOptions.collectAsStateWithLifecycle()
    val badgeCounts by viewModel.badgeCounts.collectAsStateWithLifecycle()
    val gestures by viewModel.gestures.collectAsStateWithLifecycle()
    val clockTap by viewModel.clockTap.collectAsStateWithLifecycle()
    val gestureDots by viewModel.gestureDots.collectAsStateWithLifecycle()
    val allApps by viewModel.allApps.collectAsStateWithLifecycle()
    val screenGestures by viewModel.screenGestures.collectAsStateWithLifecycle()
    val dockSwipe by viewModel.dockSwipe.collectAsStateWithLifecycle()
    val layoutLocked by viewModel.layoutLocked.collectAsStateWithLifecycle()
    val widgetOverlap by viewModel.widgetOverlap.collectAsStateWithLifecycle()
    val widgetLockBadge by viewModel.widgetLockBadge.collectAsStateWithLifecycle()
    val lockedNow by rememberUpdatedState(layoutLocked)
    val layoutLockedText = stringResource(R.string.layout_locked_notice)
    val badges = remember(badgeOptions, badgeCounts) { BadgeState(badgeOptions, badgeCounts) }

    // Permissions can change in the system settings while Perihel is in the background.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshPermissions()
    }

    val currentTabs by rememberUpdatedState(tabs)
    val tabPager = rememberPagerState(initialPage = 0) { currentTabs.size }
    // One scroll position per tab.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    fun gridStateFor(tabId: String) = gridStates.getOrPut(tabId) { LazyGridState() }

    var openFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<LoadedApp?>(null) }
    var pickingIcon by remember { mutableStateOf<AppKey?>(null) }
    val iconPack by viewModel.iconPack.collectAsStateWithLifecycle()
    val iconLook by viewModel.iconLook.collectAsStateWithLifecycle()
    val appIconSizes by viewModel.appIconSizes.collectAsStateWithLifecycle()
    val privateSpace by viewModel.privateSpace.collectAsStateWithLifecycle()
    var editingGestures by remember { mutableStateOf<GestureEdit?>(null) }
    var hiddenFolder by remember { mutableStateOf<HiddenFolderView?>(null) }
    var renamingFolder by remember { mutableStateOf<DrawerFolder?>(null) }

    // The desktops slide up from below the middle screen: 0 = closed, 1 = open.
    val desktop by viewModel.desktop.collectAsStateWithLifecycle()
    val currentDesktop by rememberUpdatedState(desktop)
    val desktopProgress = remember { Animatable(0f) }
    val desktopVisible = desktopProgress.value > 0f || desktopProgress.isRunning
    var desktopFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingDesktopFolder by remember { mutableStateOf<UiDesktopItem.Folder?>(null) }
    var confirmRemovePage by remember { mutableStateOf<Int?>(null) }
    var showNewPage by remember { mutableStateOf(false) }
    var editingDesktopGrid by remember { mutableStateOf(false) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val dockFull = stringResource(R.string.dock_full)
    val hoverMarginPx = with(LocalDensity.current) { 24.dp.toPx() }
    val currentDock by rememberUpdatedState(dock)
    val currentDockPage by rememberUpdatedState(dockPage)
    val currentPinned by rememberUpdatedState(pinnedKeys)

    fun isDesktopOpen() = desktopProgress.value > 0.99f

    fun desktopItem(id: String?): UiDesktopItem? =
        id?.let { wanted -> currentDesktop.pages.asSequence().flatten().firstOrNull { it.id == wanted } }

    // While dragging, an extra empty page waits after the last one: dropping there adds a page.
    val draggingForPages = remember { mutableStateOf(false) }
    val desktopPager = rememberPagerState(initialPage = 0) {
        currentDesktop.pages.size + if (draggingForPages.value) 1 else 0
    }

    val drag = remember {
        DragController(
            onStart = { _, _ -> },
            onDrop = { d ->
                if (d.source == DragSource.SEARCH) {
                    searchOpen = false
                    viewModel.searchQuery.value = ""
                }
                val app = d.app
                val target = d.hoverTarget
                val desktopOpen = isDesktopOpen()
                val movedItem = if (d.source == DragSource.DESKTOP) desktopItem(d.itemId) else null
                // The dock is not on the desktops; a desktop icon reaches it through the "Dock" button.
                val overDock = !desktopOpen && d.isOverDock(hoverMarginPx)
                val cell = if (desktopOpen) d.desktopCell() else null
                val grid = d.desktopGrid
                val changesLayout = (pager.currentPage == Page.CENTER && overDock) || d.isOverRemove() ||
                    (desktopOpen && cell != null && grid != null)
                when {
                    app == null -> Unit
                    // A pinned app moves to another place among the pinned apps.
                    d.source == DragSource.PINNED -> viewModel.movePinned(app.key, d.pinnedIndex(currentPinned))
                    lockedNow && changesLayout -> Toast.makeText(context, layoutLockedText, Toast.LENGTH_SHORT).show()
                    pager.currentPage == Page.CENTER && overDock && movedItem !is UiDesktopItem.Folder -> {
                        val page = currentDockPage
                        val index = d.dockIndex(currentDock.getOrElse(page) { emptyList() }.map { it.key })
                        val landed = viewModel.dropOnDock(app, page, index)
                        if (landed == null) {
                            Toast.makeText(context, dockFull, Toast.LENGTH_SHORT).show()
                        } else {
                            dockPage = landed
                            // A desktop icon moved to the dock leaves the desktop, and takes its swipes along.
                            if (movedItem != null) viewModel.moveDesktopToDock(movedItem.id, app.key)
                        }
                    }
                    d.source == DragSource.DOCK && d.isOverRemove() -> viewModel.removeFromDock(app)
                    d.source == DragSource.DESKTOP && d.isOverRemove() -> d.itemId?.let { viewModel.removeFromDesktop(it) }
                    // Out of a desktop folder and off the desktop.
                    d.source == DragSource.DESKTOP_FOLDER && d.isOverRemove() ->
                        d.itemId?.let { viewModel.leaveDesktopFolder(it, app.key) }
                    desktopOpen && cell != null && grid != null -> {
                        val id = d.itemId
                        if (d.source == DragSource.DESKTOP && id != null) {
                            viewModel.moveOnDesktop(id, grid.page, cell)
                        } else if (d.source == DragSource.DESKTOP_FOLDER && id != null) {
                            // Out of a desktop folder onto a cell (another app makes a new folder).
                            viewModel.takeFromDesktopFolder(id, app.key, grid.page, cell)
                        } else if (d.source == DragSource.DOCK) {
                            // A dock icon moved to the desktop leaves the dock.
                            viewModel.moveDockToDesktop(grid.page, cell, app)
                        } else {
                            viewModel.dropOnDesktop(grid.page, cell, app.key)
                        }
                    }
                    // Drawer folders are locked: no new folder, no app into or out of one.
                    foldersLockedNow && pager.currentPage == Page.DRAWER &&
                        (target != null || d.source == DragSource.FOLDER) ->
                        Toast.makeText(context, foldersLockedText, Toast.LENGTH_SHORT).show()
                    pager.currentPage == Page.DRAWER && target != null -> {
                        val folderId = target.folderId
                        val onApp = target.app
                        if (folderId != null) {
                            viewModel.dropOnFolder(folderId, app.key)
                        } else if (onApp != null) {
                            viewModel.dropOnApp(target.tabId, app.key, onApp)
                        }
                    }
                    // Dragged out of a folder onto an empty spot: the app is loose in the tab again.
                    d.source == DragSource.FOLDER && pager.currentPage == Page.DRAWER ->
                        openFolderId?.let { viewModel.removeFromFolder(it, app.key) }
                }
                if (d.source == DragSource.FOLDER) openFolderId = null
                if (d.source == DragSource.DESKTOP_FOLDER) desktopFolderId = null
            },
        )
    }
    // Another screen position can have fewer dock pages: stay on one that exists.
    LaunchedEffect(dock.size, drag.isDragging) {
        if (!drag.isDragging && dockPage >= dock.size) dockPage = (dock.size - 1).coerceAtLeast(0)
    }

    fun closeSearch() {
        searchOpen = false
        viewModel.searchQuery.value = ""
    }

    fun openDesktop() {
        scope.launch { desktopProgress.animateTo(1f) }
    }

    fun closeDesktop() {
        desktopFolderId = null
        scope.launch {
            desktopProgress.animateTo(0f)
            viewModel.cleanDesktopPages()
        }
    }

    fun goToCenter(animate: Boolean) {
        closeSearch()
        openFolderId = null
        // Read the live value: this runs from the home-button listener started at first composition.
        if (desktopProgress.value > 0f || desktopProgress.isRunning) closeDesktop()
        scope.launch { if (animate) pager.animateScrollToPage(Page.CENTER) else pager.scrollToPage(Page.CENTER) }
    }

    fun launch(app: LoadedApp) {
        SystemActions.launch(context, app)
        if (!app.paused) viewModel.recordLaunch(app)
        closeSearch()
        openFolderId = null
        desktopFolderId = null
    }

    val shortcutGone = stringResource(R.string.gesture_shortcut_gone)

    fun runGesture(action: GestureAction, app: LoadedApp?, folderApps: List<LoadedApp>?) {
        when (action) {
            is GestureAction.OpenApp -> viewModel.appFor(action.key)?.let(::launch)
            is GestureAction.Shortcut -> if (app != null) {
                if (Shortcuts.start(context, app, action.id)) {
                    closeSearch()
                } else {
                    Toast.makeText(context, shortcutGone, Toast.LENGTH_SHORT).show()
                }
            }
            is GestureAction.HiddenFolder ->
                hiddenFolder = HiddenFolderView(app?.label.orEmpty(), action.apps.mapNotNull(viewModel::appFor))
            GestureAction.FirstApp -> folderApps?.firstOrNull()?.let(::launch)
            GestureAction.Nothing -> Unit
        }
    }

    val iconSwipes = remember(gestures, gestureDots, dockLeft) {
        IconSwipes(gestureDots, sideToRight = dockLeft) { target, app, folderApps ->
            // In the dock up and down scroll, so its icons are swiped towards the screen.
            val allowed = if (IconGestures.isDockTarget(target)) listOf(Swipe.SIDE) else listOf(Swipe.UP, Swipe.DOWN)
            allowed.mapNotNull { swipe ->
                gestures.resolve(target, swipe, isFolder = folderApps != null)
                    ?.let { action -> swipe to { runGesture(action, app, folderApps) } }
            }.toMap()
        }
    }

    // A page that emptied, or a new page the dragged icon did not land on, closes again.
    LaunchedEffect(dock.size, drag.isDragging) {
        if (!drag.isDragging && dockPage > dock.lastIndex) dockPage = dock.lastIndex.coerceAtLeast(0)
    }

    LaunchedEffect(homePressed) { homePressed.collect { goToCenter(animate = true) } }

    // The wallpaper blurs as the drawer slides in, and behind search and folders.
    val blurSetting = LocalLook.current.blur
    val maxBlurPx = with(LocalDensity.current) { MAX_BLUR.toPx() } * blurSetting / 100f
    val currentOnBlur by rememberUpdatedState(onBlur)
    LaunchedEffect(maxBlurPx) {
        snapshotFlow {
            val drawer = (pager.currentPage + pager.currentPageOffsetFraction - Page.CENTER).coerceIn(0f, 1f)
            val panel = if (searchOpen || openFolderId != null || desktopFolderId != null) 1f else 0f
            // Steps of 5%, so the window is not updated on every frame of a swipe.
            (maxOf(drawer, panel) * 20).roundToInt() / 20f
        }.collect { amount -> currentOnBlur((maxBlurPx * amount).roundToInt()) }
    }

    // At start, open on the tab used last time when the user wants that.
    LaunchedEffect(Unit) {
        val saved = viewModel.savedLastTab() ?: return@LaunchedEffect
        if (!viewModel.openOnLastTab.value) return@LaunchedEffect
        val loaded = snapshotFlow { currentTabs }.first { it.isNotEmpty() }
        val index = loaded.indexOfFirst { it.id == saved }
        if (index > 0) tabPager.scrollToPage(index)
    }

    // Remember the tab the user is on.
    LaunchedEffect(tabPager) {
        snapshotFlow { tabPager.settledPage }.collect { page ->
            currentTabs.getOrNull(page)?.let { viewModel.setLastTab(it.id) }
        }
    }

    // Each time the drawer is closed, the next opening starts at the top, and on the
    // first tab if the user wants that. Not while an icon from the drawer is being
    // dragged: scrolling would remove it mid-drag.
    LaunchedEffect(pager.settledPage, drag.isDragging) {
        if (pager.settledPage == Page.CENTER && !drag.isDragging) {
            openFolderId = null
            gridStates.values.forEach { it.scrollToItem(0) }
            if (!openOnLastTab && tabPager.currentPage != 0) tabPager.scrollToPage(0)
        }
    }

    // Holding a drawer app at the left edge slides to the middle screen and its dock.
    val overToDock = drag.isDragging && drag.isOverToDock()
    LaunchedEffect(overToDock) {
        if (overToDock) {
            delay(TO_DOCK_DELAY_MS)
            // From the desktops: back to the middle screen, where the dock is.
            if (desktopProgress.value > 0f || desktopProgress.isRunning) closeDesktop()
            pager.animateScrollToPage(Page.CENTER)
        }
    }
    // Holding it on the Desktop button opens the desktops.
    val overToDesktop = drag.isDragging && drag.isOverToDesktop()
    LaunchedEffect(overToDesktop) {
        if (overToDesktop) {
            delay(TO_DOCK_DELAY_MS)
            this.launch { pager.animateScrollToPage(Page.CENTER) }
            desktopProgress.animateTo(1f)
        }
    }
    // A widget held at the bottom of the middle screen opens the desktops, like the Desktop button.
    val screenHeightPx = LocalWindowInfo.current.containerSize.height
    val widgetBottomPx = with(LocalDensity.current) { WIDGET_TO_DESKTOP_BAND.toPx() }
    val widgetToDesktop = widgetDrag.isDragging && !isDesktopOpen() && pager.currentPage == Page.CENTER &&
        widgetDrag.position.y >= screenHeightPx - widgetBottomPx
    LaunchedEffect(widgetToDesktop) {
        if (widgetToDesktop) {
            delay(TO_DOCK_DELAY_MS)
            desktopProgress.animateTo(1f)
        }
    }
    // While a widget is dragged, a button across from the dock takes it to the other screen:
    // from the middle screen to the desktops, and back. Held there a moment, the screen changes;
    // the finger has to leave the button before it works again.
    var widgetSwitchBounds by remember { mutableStateOf<Rect?>(null) }
    var widgetSwitchUsed by remember { mutableStateOf(false) }
    val overWidgetSwitch = widgetDrag.isDragging && widgetSwitchBounds?.contains(widgetDrag.position) == true
    if (!overWidgetSwitch && widgetSwitchUsed) widgetSwitchUsed = false
    LaunchedEffect(overWidgetSwitch && !widgetSwitchUsed) {
        if (overWidgetSwitch && !widgetSwitchUsed) {
            delay(TO_DOCK_DELAY_MS)
            val moving = widgetDrag.moving
            if (desktopProgress.value > 0f || desktopProgress.isRunning) {
                // The desktop and the widget held there go away when it closes, so a widget from
                // a desktop moves to the middle screen right away (to a free spot), and the drag
                // ends there. A new one from the list stays under the finger.
                val from = moving?.from
                val id = moving?.id
                if (moving != null && from is WidgetPlace.Desktop && id != null) {
                    widgetDrag.moving = null
                    viewModel.moveWidget(from, id, WidgetPlace.Center, Cell(0, 0))
                }
                closeDesktop()
            } else {
                scope.launch { pager.animateScrollToPage(Page.CENTER) }
                openDesktop()
            }
            // Set last: it is part of this effect's key and would cancel it.
            widgetSwitchUsed = true
        }
    }
    LaunchedEffect(widgetDrag.isDragging) { if (!widgetDrag.isDragging) widgetSwitchBounds = null }
    LaunchedEffect(drag.isDragging) { draggingForPages.value = drag.isDragging }
    // A page added from the menu is shown right away.
    LaunchedEffect(desktop.pages.size) {
        if (showNewPage) {
            desktopPager.animateScrollToPage(desktop.pages.lastIndex)
            showNewPage = false
        }
    }

    // A launcher never closes on back; handlers declared later take priority.
    BackHandler(enabled = true) { }
    BackHandler(enabled = pager.currentPage != Page.CENTER) { goToCenter(animate = true) }
    BackHandler(enabled = desktopVisible) { closeDesktop() }
    BackHandler(enabled = openFolderId != null) { openFolderId = null }
    BackHandler(enabled = desktopFolderId != null) { desktopFolderId = null }
    BackHandler(enabled = hiddenFolder != null) { hiddenFolder = null }
    BackHandler(enabled = searchOpen) { closeSearch() }
    BackHandler(enabled = picker != null) { picker = null }
    BackHandler(enabled = widgetDrag.resizing != null) { widgetDrag.resizing = null }

    val removeFromDock = stringResource(R.string.remove_from_dock)
    val gesturesLabel = stringResource(R.string.gestures)
    val appInfo = stringResource(R.string.app_info)
    val uninstall = stringResource(R.string.uninstall)
    val edit = stringResource(R.string.edit)
    val renameFolder = stringResource(R.string.rename_folder)
    val removeFolder = stringResource(R.string.remove_folder)
    val removeFromFolder = stringResource(R.string.remove_from_folder)
    val pinLabel = stringResource(R.string.pin_to_quick_page)
    val unpinLabel = stringResource(R.string.unpin_from_quick_page)
    val hideFromUsed = stringResource(R.string.hide_from_most_used)

    // Pin to or unpin from the Quick page, from any long-press menu.
    val pinAction: (LoadedApp) -> IconAction = { app ->
        if (app.key in pinnedKeys) {
            IconAction(unpinLabel, R.drawable.ic_pin) { viewModel.setPinned(app, false) }
        } else {
            IconAction(pinLabel, R.drawable.ic_pin) { viewModel.setPinned(app, true) }
        }
    }

    val drawerActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            pinAction(app),
            IconAction(uninstall, R.drawable.ic_delete) { SystemActions.uninstall(context, app) },
        )
    }
    val pinnedActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(unpinLabel, R.drawable.ic_close) { viewModel.setPinned(app, false) },
        )
    }
    val mostUsedActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            pinAction(app),
            IconAction(hideFromUsed, R.drawable.ic_remove) { viewModel.hideFromMostUsed(app) },
        )
    }
    val dockActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(gesturesLabel, R.drawable.ic_swipe) {
                editingGestures = GestureEdit(IconGestures.dockTarget(app.key), app.label, app, listOf(Swipe.SIDE))
            },
            pinAction(app),
            IconAction(removeFromDock, R.drawable.ic_close) { viewModel.removeFromDock(app) },
        ).filter { !layoutLocked || it.label != removeFromDock }
    }
    val folderActions: (UiItem.Folder) -> List<IconAction> = { folder ->
        listOf(
            IconAction(renameFolder, R.drawable.ic_edit) { renamingFolder = folder.folder },
            IconAction(removeFolder, R.drawable.ic_close) { viewModel.removeFolder(folder.folder.id) },
        ).filter { !drawerFoldersLocked || it.label != removeFolder }
    }

    val removeFromDesktop = stringResource(R.string.remove_from_desktop)
    val addPage = stringResource(R.string.add_page)
    val removePage = stringResource(R.string.remove_page)
    val settings = stringResource(R.string.settings)
    val gridLabel = stringResource(R.string.grid_menu)
    val desktopAppActions: (UiDesktopItem.App) -> List<IconAction> = { item ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = item.app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, item.app) },
            IconAction(gesturesLabel, R.drawable.ic_swipe) {
                editingGestures = GestureEdit(item.id, item.app.label, item.app, listOf(Swipe.UP, Swipe.DOWN))
            },
            pinAction(item.app),
            IconAction(removeFromDesktop, R.drawable.ic_close) { viewModel.removeFromDesktop(item.id) },
        ).filter { !layoutLocked || it.label != removeFromDesktop }
    }
    val desktopFolderActions: (UiDesktopItem.Folder) -> List<IconAction> = { folder ->
        listOf(
            IconAction(renameFolder, R.drawable.ic_edit) { renamingDesktopFolder = folder },
            IconAction(gesturesLabel, R.drawable.ic_swipe) {
                editingGestures = GestureEdit(folder.id, folder.name, null, listOf(Swipe.UP, Swipe.DOWN))
            },
            IconAction(removeFolder, R.drawable.ic_close) { viewModel.dissolveDesktopFolder(folder.id) },
        ).filter { !layoutLocked || it.label != removeFolder }
    }
    val lockLayout = stringResource(R.string.lock_layout)
    val unlockLayout = stringResource(R.string.unlock_layout)
    val addWidget = stringResource(R.string.add_widget)
    val aboutWallpaperLabel = stringResource(R.string.wall_about)
    val aboutWallpaperAction = IconAction(aboutWallpaperLabel, R.drawable.ic_info) { aboutWallpaper = true }
    val emptySpotActions: (Int, Cell) -> List<IconAction> = { page, cell ->
        val lockToggle = if (layoutLocked) {
            IconAction(unlockLayout, R.drawable.ic_lock_open) { viewModel.setLayoutLocked(false) }
        } else {
            IconAction(lockLayout, R.drawable.ic_lock) { viewModel.setLayoutLocked(true) }
        }
        if (layoutLocked) listOfNotNull(
            lockToggle,
            aboutWallpaperAction.takeIf { wallpaper.enabled },
            IconAction(settings, R.drawable.ic_settings) { context.startActivity(SettingsActivity.intent(context)) },
        ) else listOfNotNull(
            IconAction(addWidget, R.drawable.ic_widgets) { picker = WidgetPlace.Desktop(page) to cell },
            IconAction(addPage, R.drawable.ic_add) {
                showNewPage = true
                viewModel.addDesktopPage()
            },
            IconAction(removePage, R.drawable.ic_delete) {
                if (currentDesktop.pages.getOrNull(page).isNullOrEmpty()) viewModel.removeDesktopPage(page) else confirmRemovePage = page
            },
            IconAction(gridLabel, R.drawable.ic_apps) { editingDesktopGrid = true },
            lockToggle,
            aboutWallpaperAction.takeIf { wallpaper.enabled },
            IconAction(settings, R.drawable.ic_settings) { context.startActivity(SettingsActivity.intent(context)) },
        )
    }

    fun runScreenAction(action: ScreenAction) {
        when (action) {
            ScreenAction.Nothing -> Unit
            ScreenAction.Notifications -> SystemActions.expandNotifications(context)
            ScreenAction.QuickSettings -> SystemActions.expandQuickSettings(context)
            ScreenAction.Search -> {
                if (desktopVisible) closeDesktop()
                scope.launch { pager.animateScrollToPage(Page.CENTER) }
                searchOpen = true
            }
            ScreenAction.Drawer -> {
                if (desktopVisible) closeDesktop()
                scope.launch { pager.animateScrollToPage(Page.DRAWER) }
            }
            ScreenAction.Settings -> context.startActivity(SettingsActivity.intent(context))
            ScreenAction.LockScreen -> SystemActions.lockScreen(context)
            ScreenAction.SharpWallpaper -> scope.launch {
                sharpWallpaper = withContext(Dispatchers.IO) { SunWallpaper.sharp(context)?.asImageBitmap() }
            }
            is ScreenAction.OpenApp -> viewModel.appFor(action.key)?.let(::launch)
        }
    }
    val screenHandlers: Map<io.github.perihellauncher.core.ScreenGesture, () -> Unit> =
        screenGestures.active(lockAllowed = BuildConfig.FULL_EDITION, sharpAllowed = wallpaper.softened).mapValues { (_, action) -> { runScreenAction(action) } }

    var brightnessShown by remember { mutableStateOf<Int?>(null) }
    var lastPermissionPrompt by remember { mutableStateOf(0L) }
    val brightnessNeeded = stringResource(R.string.brightness_permission_needed)
    val dockStep: ((Boolean) -> Unit)? = when (dockSwipe) {
        DockSwipe.OFF -> null
        DockSwipe.VOLUME -> { up -> SystemActions.stepVolume(context, up) }
        DockSwipe.BRIGHTNESS -> { up ->
            val level = SystemActions.stepBrightness(context, if (up) 1 else -1)
            if (level != null) {
                brightnessShown = level
            } else if (System.currentTimeMillis() - lastPermissionPrompt > PERMISSION_PROMPT_GAP_MS) {
                // One prompt per swipe, not one per step.
                lastPermissionPrompt = System.currentTimeMillis()
                Toast.makeText(context, brightnessNeeded, Toast.LENGTH_LONG).show()
                SystemActions.openWriteSettings(context)
            }
        }
        DockSwipe.LAST_DESKTOP -> { _ ->
            if (!desktopVisible) {
                scope.launch { desktopPager.scrollToPage((currentDesktop.pages.size - 1).coerceAtLeast(0)) }
                openDesktop()
            }
        }
    }
    LaunchedEffect(brightnessShown) {
        if (brightnessShown != null) {
            delay(BRIGHTNESS_LABEL_MS)
            brightnessShown = null
        }
    }

    val openDrawer: () -> Unit = {
        if (desktopVisible) closeDesktop()
        scope.launch { pager.animateScrollToPage(Page.DRAWER) }
    }
    val openClock = {
        when (clockTap) {
            ClockTap.ALARMS -> SystemActions.openAlarms(context)
            ClockTap.CLOCK_APP -> SystemActions.openClockApp(context)
        }
    }
    val openCalendar = { SystemActions.openCalendar(context) }
    val resizeLabel = stringResource(R.string.widget_resize)
    val reconfigureLabel = stringResource(R.string.widget_reconfigure)
    val removeLabel = stringResource(R.string.remove)
    val manageStackLabel = stringResource(R.string.widget_stack_manage)
    val bareOnLabel = stringResource(R.string.widget_bare_on)
    val bareOffLabel = stringResource(R.string.widget_bare_off)
    var managingStack by remember { mutableStateOf<Pair<WidgetPlace, String>?>(null) }
    val confirmLabel = stringResource(R.string.widget_confirm)
    // The widget whose confirmation is being chosen: where, which tile, which widget of it.
    var choosingConfirm by remember { mutableStateOf<Triple<WidgetPlace, String, WidgetKind>?>(null) }
    val widgetActions: (WidgetPlace, UiDesktopItem.Widget) -> List<IconAction> = { place, item ->
        // In a stack, the menu is about the widget on screen.
        val kind = item.shownKind
        val reconfigurable = kind is WidgetKind.System && Widgets.info(context, kind)?.configure != null
        buildList {
            if (!layoutLocked) add(IconAction(resizeLabel, R.drawable.ic_resize) { widgetDrag.resizing = item.id })
            if (reconfigurable && widgetBinder != null) {
                add(IconAction(reconfigureLabel, R.drawable.ic_settings) { scope.launch { widgetBinder.configure((kind as WidgetKind.System).widgetId) } })
            }
            // Only an app's widget can switch something; a lock is no change to the layout.
            if (kind is WidgetKind.System) {
                add(IconAction(confirmLabel, R.drawable.ic_lock) { choosingConfirm = Triple(place, item.id, kind) })
            }
            if (!layoutLocked && item.isStack) add(IconAction(manageStackLabel, R.drawable.ic_layers) { managingStack = place to item.id })
            if (!layoutLocked && kind != WidgetKind.DrawerButton) {
                add(
                    IconAction(if (item.bare) bareOffLabel else bareOnLabel, R.drawable.ic_fullscreen) {
                        viewModel.setWidgetBare(place, item.id, !item.bare)
                    },
                )
            }
            if (!layoutLocked) {
                add(
                    IconAction(removeLabel, R.drawable.ic_delete) {
                        if (item.isStack) viewModel.removeFromStack(place, item.id, item.shown) else viewModel.removeWidget(place, item.id)
                    },
                )
            }
            if (layoutLocked) add(IconAction(unlockLayout, R.drawable.ic_lock_open) { viewModel.setLayoutLocked(false) })
        }
    }
    // A choice that takes the fingerprint off a widget: kept until that fingerprint is given.
    var unlockingConfirm by remember { mutableStateOf<Pair<Triple<WidgetPlace, String, WidgetKind>, WidgetConfirm>?>(null) }
    unlockingConfirm?.let { (target, confirm) ->
        val (place, id, kind) = target
        val name = (kind as? WidgetKind.System)?.let { Widgets.info(context, it)?.loadLabel(context.packageManager) }.orEmpty()
        BiometricCheck(
            name = name,
            onConfirmed = {
                unlockingConfirm = null
                viewModel.setWidgetConfirm(place, id, kind, confirm)
            },
            onCancel = { unlockingConfirm = null },
        )
    }
    choosingConfirm?.let { (place, id, kind) ->
        val items = if (place == WidgetPlace.Center) center.pages.firstOrNull() else desktop.pages.getOrNull((place as WidgetPlace.Desktop).page)
        val tile = items?.firstOrNull { it.id == id } as? UiDesktopItem.Widget
        if (tile == null || kind !in tile.kinds) {
            LaunchedEffect(Unit) { choosingConfirm = null }
        } else {
            ConfirmChoiceDialog(
                current = tile.confirmOf(kind),
                onPick = { confirm ->
                    choosingConfirm = null
                    if (tile.confirmOf(kind) == WidgetConfirm.BIOMETRIC && confirm != WidgetConfirm.BIOMETRIC) {
                        unlockingConfirm = Triple(place, id, kind) to confirm
                    } else {
                        viewModel.setWidgetConfirm(place, id, kind, confirm)
                    }
                },
                onDismiss = { choosingConfirm = null },
            )
        }
    }
    managingStack?.let { (place, id) ->
        val items = if (place == WidgetPlace.Center) center.pages.firstOrNull() else desktop.pages.getOrNull((place as WidgetPlace.Desktop).page)
        val stack = items?.firstOrNull { it.id == id } as? UiDesktopItem.Widget
        if (stack == null || !stack.isStack) {
            // Taken apart or gone: the window closes.
            LaunchedEffect(Unit) { managingStack = null }
        } else {
            StackDialog(
                stack = stack,
                onMove = { from, to -> viewModel.reorderStack(place, id, from, to) },
                onTakeOut = { index -> viewModel.takeFromStack(place, id, index) },
                onDissolve = {
                    managingStack = null
                    viewModel.dissolveStack(place, id)
                },
                onVertical = { viewModel.setStackVertical(place, id, it) },
                onDismiss = { managingStack = null },
            )
        }
    }
    // The widget of the same size that a widget let go at [cell] of [place] stacks onto, if any.
    fun stackTargetAt(place: WidgetPlace, cell: Cell, moving: WidgetMove): UiDesktopItem.Widget? {
        val items = if (place == WidgetPlace.Center) center.pages.firstOrNull() else desktop.pages.getOrNull((place as WidgetPlace.Desktop).page)
        return stackTarget(items.orEmpty(), cell, moving)
    }
    val ownWidgets = listOf(
        WidgetChoice(stringResource(R.string.widget_clock), stringResource(R.string.app_name), center.columns, 2, own = WidgetKind.Clock),
        WidgetChoice(stringResource(R.string.widget_drawer_button), stringResource(R.string.app_name), 1, 1, own = WidgetKind.DrawerButton),
    )
    // Puts a chosen widget on a screen; an app's widget first gets its id and permission.
    fun placeChoice(choice: WidgetChoice, place: WidgetPlace, cell: Cell) {
        val own = choice.own
        val info = choice.info
        if (own != null) {
            viewModel.placeWidget(place, cell, choice.width, choice.height, own)
        } else if (info != null && widgetBinder != null) {
            scope.launch {
                val id = widgetBinder.create(info) ?: return@launch
                val kind = WidgetKind.System(id, Widgets.flatten(info.provider), Widgets.serialOf(context, info.profile))
                viewModel.placeWidget(place, cell, choice.width, choice.height, kind)
            }
        }
    }
    // Puts a chosen widget on top of the stack [targetId]; an app's widget first gets its id.
    fun stackChoice(choice: WidgetChoice, place: WidgetPlace, targetId: String) {
        val own = choice.own
        val info = choice.info
        if (own != null) {
            viewModel.stackWidget(place, targetId, own)
        } else if (info != null && widgetBinder != null) {
            scope.launch {
                val id = widgetBinder.create(info) ?: return@launch
                viewModel.stackWidget(place, targetId, WidgetKind.System(id, Widgets.flatten(info.provider), Widgets.serialOf(context, info.profile)))
            }
        }
    }
    // A widget whose id is gone gets a new id for the same widget, with its setup if it has one.
    val restoreWidget: (WidgetKind.System, AppWidgetProviderInfo) -> Unit = { old, info ->
        if (widgetBinder != null) {
            scope.launch {
                val id = widgetBinder.create(info) ?: return@launch
                viewModel.replaceWidgetKind(old, WidgetKind.System(id, old.provider, old.userSerial))
            }
        }
    }
    val widgetMoved = stringResource(R.string.drawer_button_back)
    widgetDrag.dropNow = drop@{
        val moving = widgetDrag.moving ?: return@drop
        widgetDrag.moving = null
        val at = widgetDrag.position
        val onCenter = !isDesktopOpen() && pager.currentPage == Page.CENTER
        val choice = moving.choice
        // The drawer button back into its own place in the dock.
        // From the list or a drawer button widget already placed: it goes back to its place in the dock.
        val isDrawerButton = choice?.own == WidgetKind.DrawerButton || moving.kind == WidgetKind.DrawerButton
        if (isDrawerButton && onCenter && drag.dockBounds?.inflate(hoverMarginPx * 2)?.contains(at) == true) {
            // Let go over the dock again, from the dock itself: nothing changes.
            if (moving.fromDock) return@drop
            viewModel.setDrawerButton(true)
            val from = moving.from
            val id = moving.id
            if (from != null && id != null) viewModel.removeWidget(from, id)
            picker = null
            Toast.makeText(context, widgetMoved, Toast.LENGTH_SHORT).show()
            return@drop
        }
        val desktopGrid = drag.desktopGrid
        val centerGrid = widgetDrag.centerGrid
        val target: Pair<WidgetPlace, Cell>? = when {
            isDesktopOpen() && desktopGrid != null ->
                areaCell(desktopGrid, at, moving.width, moving.height)?.let { WidgetPlace.Desktop(desktopGrid.page) to it }
            onCenter && centerGrid != null ->
                areaCell(centerGrid, at, moving.width, moving.height)?.let { WidgetPlace.Center to it }
            else -> null
        }
        picker = null
        if (target == null) return@drop
        val from = moving.from
        val id = moving.id
        val stackOnto = stackTargetAt(target.first, target.second, moving)
        when {
            stackOnto != null && choice != null -> {
                stackChoice(choice, target.first, stackOnto.id)
                if (moving.fromDock) viewModel.setDrawerButton(false)
            }
            stackOnto != null && from != null && id != null -> viewModel.moveWidgetOntoStack(from, id, target.first, stackOnto.id)
            choice != null -> {
                placeChoice(choice, target.first, target.second)
                // Out of the dock and onto a screen: the dock's own spot is free again.
                if (moving.fromDock) viewModel.setDrawerButton(false)
            }
            from != null && id != null -> viewModel.moveWidget(from, id, target.first, target.second)
        }
    }

    CompositionLocalProvider(
        LocalWidgetRestore provides restoreWidget,
        LocalGridAlign provides gridAlign,
        LocalWidgetDrag provides widgetDrag,
        LocalDragController provides drag,
        LocalBadges provides badges,
        LocalIconSwipes provides iconSwipes,
        LocalLayoutLocked provides layoutLocked,
        LocalWidgetOverlap provides widgetOverlap,
        LocalWidgetLockBadge provides widgetLockBadge,
        LocalMirrored provides mirrored,
        LocalIconLook provides iconLook,
        LocalAppIconSizes provides appIconSizes,
    ) {
        // The screen edge across from the dock: swiping up or down there changes the brightness,
        // the volume or opens the last desktop, on the middle screen and the desktops.
        val edgeSwipePx = with(LocalDensity.current) { EDGE_SWIPE_WIDTH.toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
                .dockSwipeSteps(
                    onStep = dockStep,
                    paused = drag.isDragging || searchOpen || openFolderId != null || desktopFolderId != null ||
                        (pager.currentPage != Page.CENTER && !desktopVisible),
                    startsAt = { at, width -> if (dockLeft) at.x >= width - edgeSwipePx else at.x <= edgeSwipePx },
                ),
        ) {
            HorizontalPager(
                state = pager,
                // Keep the drawer composed while on the middle screen, so opening it never
                // starts from an empty or half-drawn state.
                beyondViewportPageCount = 1,
                // No page swiping while an icon is being dragged or the desktops are open.
                userScrollEnabled = !drag.isDragging && !desktopVisible && !widgetDrag.isDragging && widgetDrag.resizing == null,
                // A slow swipe over a quarter of the screen is enough to open the drawer.
                flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.25f),
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, (-desktopProgress.value * rootSize.height).roundToInt()) }
                    .testTag("pager"),
            ) { page ->
                when (page) {
                    Page.LEFT -> LeftScreen(
                        setup = leftSetup,
                        onCollapse = viewModel::setQuickPartCollapsed,
                        contacts = favourites,
                        contactsAllowed = contactsAllowed,
                        pinned = pinnedApps,
                        mostUsed = mostUsed,
                        onAllowContacts = { contactsPermission.launch(Manifest.permission.READ_CONTACTS) },
                        onOpenContact = { SystemActions.openContact(context, it.uri) },
                        onCall = { c -> c.number?.let { SystemActions.dial(context, it) } },
                        onMessage = { c -> c.number?.let { SystemActions.message(context, it) } },
                        onLaunch = ::launch,
                        pinnedActions = pinnedActions,
                        mostUsedActions = mostUsedActions,
                    )
                    Page.CENTER -> CenterScreen(
                        onOpenSearch = { searchOpen = true },
                        onSwipeDown = { SystemActions.expandNotifications(context) },
                        onSwipeUp = ::openDesktop,
                        onClockClick = openClock,
                        onDateClick = openCalendar,
                        onSetDark = viewModel::setDark,
                        onOpenSettings = { context.startActivity(SettingsActivity.intent(context)) },
                        screenGestures = screenHandlers,
                        widgets = center,
                        dockLeft = dockLeft,
                        onAddWidget = if (layoutLocked) null else { cell -> picker = WidgetPlace.Center to cell },
                        extraActions = listOfNotNull(
                            if (layoutLocked) {
                                IconAction(unlockLayout, R.drawable.ic_lock_open) { viewModel.setLayoutLocked(false) }
                            } else {
                                IconAction(lockLayout, R.drawable.ic_lock) { viewModel.setLayoutLocked(true) }
                            },
                            aboutWallpaperAction.takeIf { wallpaper.enabled },
                        ),
                        widgetActions = { widgetActions(WidgetPlace.Center, it) },
                        onOpenDrawer = openDrawer,
                        onResizeWidget = { id, cell, w, h -> viewModel.resizeWidget(WidgetPlace.Center, id, cell, w, h) },
                    )
                    Page.DRAWER -> AppDrawer(
                        tabs = tabs,
                        tabPager = tabPager,
                        gridStateFor = ::gridStateFor,
                        onLaunch = ::launch,
                        appActions = drawerActions,
                        folderActions = folderActions,
                        onOpenFolder = { openFolderId = it.folder.id },
                        columns = drawerColumns,
                        scrollHaptics = scrollHaptics,
                        reachable = drawerReachable,
                        scrubFocus = scrubFocus,
                        privateSpace = privateSpace,
                        onPrivateLocked = viewModel::setPrivateLocked,
                        onPrivateSettings = { viewModel.openPrivateSpaceSettings(context) },
                    )
                }
            }

            // Kept while a desktop icon is dragged to the dock, because its page holds the drag.
            if (desktopVisible || (drag.isDragging && drag.source == DragSource.DESKTOP)) {
                DesktopScreen(
                    desktop = desktop,
                    pagerState = desktopPager,
                    onLaunch = ::launch,
                    appActions = desktopAppActions,
                    folderActions = desktopFolderActions,
                    onOpenFolder = { desktopFolderId = it.id },
                    onClose = ::closeDesktop,
                    emptySpotActions = emptySpotActions,
                    widgetActions = widgetActions,
                    onOpenDrawer = openDrawer,
                    onClockClick = openClock,
                    onDateClick = openCalendar,
                    onResizeWidget = viewModel::resizeWidget,
                    screenGestures = screenHandlers,
                    endless = desktopEndless,
                    modifier = Modifier.offset {
                        IntOffset(0, ((1f - desktopProgress.value) * rootSize.height).roundToInt())
                    },
                )
            }

            // The dock: on the middle screen only, sliding away with it to the drawer and the desktops.
            SideDock(
                pages = dock,
                page = dockPage,
                onPageChange = { dockPage = it },
                endless = dockEndless,
                onLeft = dockLeft,
                columns = if (DockStore.twoColumns(ScreenPositions.of(LocalConfiguration.current))) 2 else 1,
                showDrawerButton = showDrawerButton,
                onLaunch = ::launch,
                actionsFor = dockActions,
                onOpenDrawer = {
                    if (desktopVisible) closeDesktop()
                    scope.launch { pager.animateScrollToPage(Page.DRAWER) }
                },
                // Held and moved out of the dock, the drawer button becomes its widget.
                onDrawerButtonMove = { at ->
                    if (widgetDrag.moving == null) {
                        widgetDrag.moving = WidgetMove(1, 1, choice = ownWidgets[1], label = ownWidgets[1].label, fromDock = true)
                    }
                    widgetDrag.position = at
                },
                onDrawerButtonDrop = { widgetDrag.dropNow?.invoke() },
                onDrawerButtonCancel = { widgetDrag.moving = null },
                modifier = Modifier
                    .align(if (dockLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .offset {
                        val shift = pager.currentPage + pager.currentPageOffsetFraction - Page.CENTER
                        IntOffset((-shift * rootSize.width).roundToInt(), (-desktopProgress.value * rootSize.height).roundToInt())
                    }
                    // Hidden under the search, so results never sit on top of it; it shows again
                    // when a result is dragged to it.
                    .alpha(if (searchOpen && !(drag.isDragging && drag.source == DragSource.SEARCH)) 0f else 1f)
                    .systemBarsPadding(),
            )

            val desktopFolder = desktopItem(desktopFolderId) as? UiDesktopItem.Folder
            if (desktopFolder != null) {
                FolderOverlay(
                    name = desktopFolder.name,
                    apps = desktopFolder.apps,
                    onDismiss = { desktopFolderId = null },
                    onLaunch = ::launch,
                    actionsFor = { app ->
                        listOf(
                            IconAction(edit, R.drawable.ic_edit) { editing = app },
                            IconAction(removeFromFolder, R.drawable.ic_close) {
                                viewModel.removeFromDesktopFolder(desktopFolder.id, app.key)
                            },
                            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
                            pinAction(app),
                        ).filter { !layoutLocked || it.label != removeFromFolder }
                    },
                    onRename = { renamingDesktopFolder = desktopFolder },
                    // An app is dragged out onto the desktop; meanwhile the folder hides.
                    dragSource = DragSource.DESKTOP_FOLDER,
                    itemId = desktopFolder.id,
                    hidden = drag.isDragging && drag.source == DragSource.DESKTOP_FOLDER,
                )
            }

            hiddenFolder?.let { folder ->
                FolderOverlay(
                    name = folder.name,
                    apps = folder.apps,
                    onDismiss = { hiddenFolder = null },
                    onLaunch = {
                        hiddenFolder = null
                        launch(it)
                    },
                    actionsFor = { app ->
                        listOf(IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) })
                    },
                    onRename = {},
                    dragSource = null,
                )
            }

            val openFolder = openFolderId?.let { id ->
                tabs.asSequence().flatMap { it.sections }.flatMap { it.items }
                    .filterIsInstance<UiItem.Folder>().firstOrNull { it.folder.id == id }
            }
            if (openFolder != null) {
                FolderOverlay(
                    name = openFolder.folder.name,
                    apps = openFolder.apps,
                    onDismiss = { openFolderId = null },
                    onLaunch = ::launch,
                    actionsFor = { app ->
                        listOf(
                            IconAction(edit, R.drawable.ic_edit) { editing = app },
                            IconAction(removeFromFolder, R.drawable.ic_close) {
                                viewModel.removeFromFolder(openFolder.folder.id, app.key)
                            },
                            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
                            pinAction(app),
                        ).filter { !drawerFoldersLocked || it.label != removeFromFolder }
                    },
                    onRename = { renamingFolder = openFolder.folder },
                    hidden = drag.isDragging && drag.source == DragSource.FOLDER,
                )
            }

            val widgetOnScreen = widgetDrag.isDragging && !layoutLocked &&
                (desktopVisible || pager.currentPage == Page.CENTER) && widgetDrag.moving?.fromDock != true
            if (widgetOnScreen) {
                Box(
                    Modifier
                        .align(if (dockLeft) Alignment.CenterEnd else Alignment.CenterStart)
                        .width(IntrinsicSize.Max),
                ) {
                    EdgeButton(
                        label = stringResource(if (desktopVisible) R.string.widget_to_center else R.string.desktop),
                        icon = if (desktopVisible) R.drawable.ic_home else R.drawable.ic_desktop,
                        hovered = overWidgetSwitch,
                        onBounds = { widgetSwitchBounds = it },
                        onRight = dockLeft,
                        modifier = Modifier.testTag("widget_switch_screen"),
                    )
                }
            }
            val fromDrawer = drag.source == DragSource.DRAWER || drag.source == DragSource.FOLDER
            val showToDock = drag.isDragging && fromDrawer && pager.currentPage == Page.DRAWER && !layoutLocked
            val showToDesktop = drag.isDragging && !layoutLocked &&
                (fromDrawer || drag.source == DragSource.SEARCH || drag.source == DragSource.DOCK) && !desktopVisible
            if (showToDock || showToDesktop) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    // Across from the dock, so they never cover it; both as wide as the widest,
                    // and flat against the screen edge.
                    modifier = Modifier
                        .align(if (dockLeft) Alignment.CenterEnd else Alignment.CenterStart)
                        .width(IntrinsicSize.Max),
                ) {
                    if (showToDock) {
                        EdgeButton(
                            label = stringResource(R.string.dock),
                            icon = R.drawable.ic_arrow_back,
                            hovered = drag.isOverToDock(),
                            onBounds = { drag.toDockBounds = it },
                            onRight = dockLeft,
                            modifier = Modifier.testTag("to_dock_target"),
                        )
                    }
                    if (showToDesktop) {
                        EdgeButton(
                            label = stringResource(R.string.desktop),
                            icon = R.drawable.ic_desktop,
                            hovered = drag.isOverToDesktop(),
                            onBounds = { drag.toDesktopBounds = it },
                            onRight = dockLeft,
                            modifier = Modifier.testTag("to_desktop_target"),
                        )
                    }
                }
            }
            if (drag.isDragging &&
                (drag.source == DragSource.DOCK || drag.source == DragSource.DESKTOP || drag.source == DragSource.DESKTOP_FOLDER)
            ) {
                // A desktop app (not a folder) can go to the dock through this button.
                val toDock = drag.source == DragSource.DESKTOP && desktopVisible &&
                    desktopItem(drag.itemId) is UiDesktopItem.App
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 16.dp),
                ) {
                    if (toDock) {
                        TopTarget(
                            label = stringResource(R.string.dock),
                            icon = R.drawable.ic_arrow_back,
                            hovered = drag.isOverToDock(),
                            danger = false,
                            onBounds = { drag.toDockBounds = it },
                            modifier = Modifier.testTag("to_dock_target"),
                        )
                    }
                    TopTarget(
                        label = stringResource(R.string.drop_to_remove),
                        icon = R.drawable.ic_close,
                        hovered = drag.isOverRemove(),
                        danger = true,
                        onBounds = { drag.removeBounds = it },
                        modifier = Modifier.testTag("remove_target"),
                    )
                }
            }
            brightnessShown?.let { level ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.align(Alignment.Center).testTag("brightness_level"),
                ) {
                    Text(
                        text = stringResource(R.string.brightness_level, level),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
            DraggedIcon(drag)
            DraggedWidget(widgetDrag, widgetDrag.moving?.let { it.choice?.label ?: it.label })

            // The widget list stays while one of its widgets is dragged (it holds the finger).
            picker?.let { (place, cell) ->
                val choices by produceState<List<WidgetChoice>?>(null) { value = loadWidgetChoices(context, ownWidgets) }
                WidgetPicker(
                    choices = choices,
                    onPick = { choice ->
                        picker = null
                        placeChoice(choice, place, cell)
                    },
                    onDismiss = { picker = null },
                )
            }

            if (searchOpen) {
                LaunchedEffect(Unit) { viewModel.onSearchOpened() }
                SearchOverlay(
                    query = query,
                    results = results,
                    others = otherResults,
                    answer = searchAnswer,
                    serviceHits = serviceResults,
                    recent = recentSearches,
                    autoOpen = autoOpen,
                    onQueryChange = { viewModel.searchQuery.value = it },
                    onLaunch = { app ->
                        viewModel.rememberSearched(app)
                        launch(app)
                    },
                    appActions = drawerActions,
                    onOpenContact = { closeSearch(); SystemActions.openContact(context, it.uri) },
                    onCall = { c -> c.number?.let { closeSearch(); SystemActions.dial(context, it) } },
                    onMessage = { number -> closeSearch(); SystemActions.message(context, number) },
                    onShortcut = { hit ->
                        closeSearch()
                        if (!viewModel.phoneSearch.startShortcut(hit)) Toast.makeText(context, R.string.search_cannot_open, Toast.LENGTH_SHORT).show()
                    },
                    onOpen = { intent ->
                        closeSearch()
                        runCatching { context.startActivity(intent) }
                            .onFailure { Toast.makeText(context, R.string.search_cannot_open, Toast.LENGTH_SHORT).show() }
                    },
                    phoneSearch = viewModel.phoneSearch,
                    onDismiss = ::closeSearch,
                )
            }
            // Above everything: the wallpaper as it is, without blur or dim.
            sharpWallpaper?.let { image -> SharpWallpaper(image) { sharpWallpaper = null } }
        }

        editing?.let { app ->
            EditAppDialog(
                app = app,
                isRenamed = app.key in drawerConfig.renamed,
                nicknames = drawerConfig.nicknames[app.key].orEmpty().joinToString(", "),
                tabs = ownTabs,
                onSave = { name, nicknames, tabIds -> viewModel.editApp(app.key, name, nicknames, tabIds) },
                onDismiss = { editing = null },
                onChangeIcon = { pickingIcon = app.key },
                iconSize = appIconSizes[app.key],
                onIconSize = { viewModel.setAppIconSize(app.key, it) },
            )
        }
        pickingIcon?.let { key ->
            IconPickerDialog(
                iconPack = iconPack,
                onPick = { choice ->
                    viewModel.setIconChoice(key, choice)
                    pickingIcon = null
                    editing = null
                },
                onDismiss = { pickingIcon = null },
            )
        }
        editingGestures?.let { edit ->
            GestureDialog(
                title = stringResource(R.string.gestures_for, edit.title),
                app = edit.app,
                swipes = edit.swipes,
                current = gestures.of(edit.target),
                allApps = allApps,
                appFor = viewModel::appFor,
                onSet = { swipe, action -> viewModel.setGesture(edit.target, swipe, action) },
                onDismiss = { editingGestures = null },
            )
        }
        renamingDesktopFolder?.let { folder ->
            NameDialog(
                title = renameFolder,
                initial = folder.name,
                onConfirm = { viewModel.renameDesktopFolder(folder.id, it) },
                onDismiss = { renamingDesktopFolder = null },
            )
        }
        if (editingDesktopGrid) {
            GridEditorDialog(
                title = stringResource(R.string.grid_desktops),
                initial = GridChoice(desktop.columns, desktop.rows, desktop.subgrid),
                columnRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_COLUMNS,
                rowRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_ROWS,
                showSubgrid = true,
                onConfirm = viewModel::setDesktopGrid,
                onDismiss = { editingDesktopGrid = false },
            )
        }
        if (aboutWallpaper) AboutWallpaperDialog(wallpaper) { aboutWallpaper = false }
        confirmRemovePage?.let { page ->
            AlertDialog(
                onDismissRequest = { confirmRemovePage = null },
                title = { Text(removePage) },
                text = { Text(stringResource(R.string.remove_page_confirm)) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.removeDesktopPage(page)
                        confirmRemovePage = null
                    }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = { TextButton(onClick = { confirmRemovePage = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        renamingFolder?.let { folder ->
            NameDialog(
                title = renameFolder,
                initial = folder.name,
                onConfirm = { viewModel.renameFolder(folder.id, it) },
                onDismiss = { renamingFolder = null },
            )
        }
    }
}

/**
 * A button at the left edge (the right one with [onRight]) while dragging: hold the app on it
 * to go to the dock or the desktops.
 */
@Composable
private fun EdgeButton(
    label: String,
    @DrawableRes icon: Int,
    hovered: Boolean,
    onBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    onRight: Boolean = false,
) {
    Surface(
        shape = if (onRight) RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp) else RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        color = if (hovered) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        // Only the visible button counts, so the first drawer column stays free for folders.
        modifier = modifier.fillMaxWidth().onGloballyPositioned { onBounds(it.boundsInRoot()) },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 20.dp),
        ) {
            val tint = if (hovered) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(label, color = tint, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** A drop target at the top while a dock or desktop icon is dragged: "Remove", or "Dock" on the desktops. */
@Composable
private fun TopTarget(
    label: String,
    @DrawableRes icon: Int,
    hovered: Boolean,
    danger: Boolean,
    onBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hoverColor = if (danger) scheme.errorContainer else scheme.primaryContainer
    val onHover = if (danger) scheme.onErrorContainer else scheme.onPrimaryContainer
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (hovered) hoverColor else scheme.surfaceContainerHighest,
        modifier = modifier.onGloballyPositioned { onBounds(it.boundsInRoot()) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val tint = if (hovered) onHover else scheme.onSurface
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(label, color = tint, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** The icon under the finger while dragging. */
@Composable
private fun DraggedIcon(drag: DragController) {
    val app = drag.app ?: return
    val halfPx = with(LocalDensity.current) { (DRAGGED_ICON_SIZE / 2).toPx() }
    // A gentle wiggle while it is held, when that is on.
    val wiggle = LocalIconLook.current.wiggle
    val angle = if (wiggle) {
        val transition = rememberInfiniteTransition(label = "wiggle")
        transition.animateFloat(
            initialValue = -WIGGLE_DEGREES,
            targetValue = WIGGLE_DEGREES,
            animationSpec = infiniteRepeatable(tween(WIGGLE_MS), RepeatMode.Reverse),
            label = "wiggle",
        ).value
    } else {
        0f
    }
    Image(
        bitmap = app.icon,
        contentDescription = null,
        modifier = Modifier
            .offset { IntOffset((drag.position.x - halfPx).roundToInt(), (drag.position.y - halfPx).roundToInt()) }
            .size(DRAGGED_ICON_SIZE)
            .scale(1.1f)
            .rotate(angle)
            .alpha(0.92f)
            .testTag("dragged_icon"),
    )
}

private val DRAGGED_ICON_SIZE = 56.dp
private const val WIGGLE_DEGREES = 4f
private const val WIGGLE_MS = 140

/** The strip along the screen edge across from the dock that takes the edge swipes. */
private val EDGE_SWIPE_WIDTH = 24.dp
private val WIDGET_TO_DESKTOP_BAND = 72.dp

/** The blur at 100% in the settings. */
private val MAX_BLUR = 32.dp
private const val TO_DOCK_DELAY_MS = 450L

/** The icon whose swipes are being set: [app] is null for a folder. */
private data class GestureEdit(val target: String, val title: String, val app: LoadedApp?, val swipes: List<Swipe>)

/** A hidden folder opened by a swipe, named after its icon. */
private data class HiddenFolderView(val name: String, val apps: List<LoadedApp>)

private const val PERMISSION_PROMPT_GAP_MS = 2_000L
private const val BRIGHTNESS_LABEL_MS = 1_200L
