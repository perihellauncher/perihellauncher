// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import io.github.perihellauncher.core.DrawerFolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.system.SystemActions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The pages side by side. Left page and desktops follow in later versions. */
private object Page {
    const val CENTER = 0
    const val DRAWER = 1
    const val COUNT = 2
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
fun LauncherRoot(viewModel: LauncherViewModel, homePressed: Flow<Unit>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = Page.CENTER) { Page.COUNT }

    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val ownTabs by viewModel.ownTabs.collectAsStateWithLifecycle()
    val drawerConfig by viewModel.drawerConfig.collectAsStateWithLifecycle()
    val openOnLastTab by viewModel.openOnLastTab.collectAsStateWithLifecycle()
    val dock by viewModel.dock.collectAsStateWithLifecycle()
    val showDrawerButton by viewModel.drawerButton.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    val currentTabs by rememberUpdatedState(tabs)
    val tabPager = rememberPagerState(initialPage = 0) { currentTabs.size }
    // One scroll position per tab.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    fun gridStateFor(tabId: String) = gridStates.getOrPut(tabId) { LazyGridState() }

    var openFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<LoadedApp?>(null) }
    var renamingFolder by remember { mutableStateOf<DrawerFolder?>(null) }

    val dockFull = stringResource(R.string.dock_full)
    val hoverMarginPx = with(LocalDensity.current) { 24.dp.toPx() }
    val currentDock by rememberUpdatedState(dock)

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
                when {
                    app == null -> Unit
                    pager.currentPage == Page.CENTER && d.isOverDock(hoverMarginPx) -> {
                        val index = d.dockIndex(currentDock.map { it.key })
                        if (!viewModel.dropOnDock(app, index)) {
                            Toast.makeText(context, dockFull, Toast.LENGTH_SHORT).show()
                        }
                    }
                    d.source == DragSource.DOCK && d.isOverRemove() -> viewModel.removeFromDock(app)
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
            },
        )
    }

    fun closeSearch() {
        searchOpen = false
        viewModel.searchQuery.value = ""
    }

    fun goToCenter(animate: Boolean) {
        closeSearch()
        openFolderId = null
        scope.launch { if (animate) pager.animateScrollToPage(Page.CENTER) else pager.scrollToPage(Page.CENTER) }
    }

    fun launch(app: LoadedApp) {
        SystemActions.launch(context, app)
        closeSearch()
        openFolderId = null
    }

    LaunchedEffect(homePressed) { homePressed.collect { goToCenter(animate = true) } }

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
            pager.animateScrollToPage(Page.CENTER)
        }
    }

    // A launcher never closes on back; handlers declared later take priority.
    BackHandler(enabled = true) { }
    BackHandler(enabled = pager.currentPage != Page.CENTER) { goToCenter(animate = true) }
    BackHandler(enabled = openFolderId != null) { openFolderId = null }
    BackHandler(enabled = searchOpen) { closeSearch() }

    val removeFromDock = stringResource(R.string.remove_from_dock)
    val appInfo = stringResource(R.string.app_info)
    val uninstall = stringResource(R.string.uninstall)
    val edit = stringResource(R.string.edit)
    val renameFolder = stringResource(R.string.rename_folder)
    val removeFolder = stringResource(R.string.remove_folder)
    val removeFromFolder = stringResource(R.string.remove_from_folder)

    val drawerActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(uninstall, R.drawable.ic_delete) { SystemActions.uninstall(context, app) },
        )
    }
    val dockActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(edit, R.drawable.ic_edit) { editing = app },
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(removeFromDock, R.drawable.ic_close) { viewModel.removeFromDock(app) },
        )
    }
    val folderActions: (UiItem.Folder) -> List<IconAction> = { folder ->
        listOf(
            IconAction(renameFolder, R.drawable.ic_edit) { renamingFolder = folder.folder },
            IconAction(removeFolder, R.drawable.ic_close) { viewModel.removeFolder(folder.folder.id) },
        )
    }

    CompositionLocalProvider(LocalDragController provides drag) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                // Keep the drawer composed while on the middle screen, so opening it never
                // starts from an empty or half-drawn state.
                beyondViewportPageCount = 1,
                // No page swiping while an icon is being dragged.
                userScrollEnabled = !drag.isDragging,
                modifier = Modifier.fillMaxSize().testTag("pager"),
            ) { page ->
                when (page) {
                    Page.CENTER -> CenterScreen(
                        dockApps = dock,
                        onLaunch = ::launch,
                        dockActionsFor = dockActions,
                        onOpenDrawer = { scope.launch { pager.animateScrollToPage(Page.DRAWER) } },
                        onOpenSearch = { searchOpen = true },
                        onSwipeDown = { SystemActions.expandNotifications(context) },
                        onClockClick = { SystemActions.openAlarms(context) },
                        onDateClick = { SystemActions.openCalendar(context) },
                        showDrawerButton = showDrawerButton,
                        onSetDrawerButton = viewModel::setDrawerButton,
                    )
                    Page.DRAWER -> AppDrawer(
                        tabs = tabs,
                        tabPager = tabPager,
                        gridStateFor = ::gridStateFor,
                        onLaunch = ::launch,
                        appActions = drawerActions,
                        folderActions = folderActions,
                        onOpenFolder = { openFolderId = it.folder.id },
                    )
                }
            }

            val openFolder = openFolderId?.let { id ->
                tabs.asSequence().flatMap { it.sections }.flatMap { it.items }
                    .filterIsInstance<UiItem.Folder>().firstOrNull { it.folder.id == id }
            }
            if (openFolder != null) {
                FolderOverlay(
                    folder = openFolder,
                    onDismiss = { openFolderId = null },
                    onLaunch = ::launch,
                    actionsFor = { app ->
                        listOf(
                            IconAction(edit, R.drawable.ic_edit) { editing = app },
                            IconAction(removeFromFolder, R.drawable.ic_close) {
                                viewModel.removeFromFolder(openFolder.folder.id, app.key)
                            },
                            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
                        )
                    },
                    onRename = { renamingFolder = openFolder.folder },
                    hidden = drag.isDragging && drag.source == DragSource.FOLDER,
                )
            }

            val fromDrawer = drag.source == DragSource.DRAWER || drag.source == DragSource.FOLDER
            if (drag.isDragging && fromDrawer && pager.currentPage == Page.DRAWER) {
                ToDockTarget(drag, Modifier.align(Alignment.CenterStart))
            }
            if (drag.isDragging && drag.source == DragSource.DOCK) {
                RemoveTarget(drag, Modifier.align(Alignment.TopCenter))
            }
            DraggedIcon(drag)

            if (searchOpen) {
                SearchOverlay(
                    query = query,
                    results = results,
                    onQueryChange = { viewModel.searchQuery.value = it },
                    onLaunch = ::launch,
                    onDismiss = ::closeSearch,
                )
            }
        }

        editing?.let { app ->
            EditAppDialog(
                app = app,
                isRenamed = app.key in drawerConfig.renamed,
                tabs = ownTabs,
                onSave = { name, tabIds -> viewModel.editApp(app.key, name, tabIds) },
                onDismiss = { editing = null },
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

/** The button at the drawer's left edge: hold a dragged app on it to go to the dock. */
@Composable
private fun ToDockTarget(drag: DragController, modifier: Modifier = Modifier) {
    val hovered = drag.isOverToDock()
    Surface(
        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        color = if (hovered) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        // Only the visible button counts, so the first drawer column stays free for folders.
        modifier = modifier
            .onGloballyPositioned { drag.toDockBounds = it.boundsInRoot() }
            .testTag("to_dock_target"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 20.dp),
        ) {
            val tint = if (hovered) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            Image(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.dock), color = tint, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** The "Remove" bar at the top while a dock icon is dragged. */
@Composable
private fun RemoveTarget(drag: DragController, modifier: Modifier = Modifier) {
    val hovered = drag.isOverRemove()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (hovered) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 16.dp)
            .testTag("remove_target")
            .onGloballyPositioned { drag.removeBounds = it.boundsInRoot() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val tint = if (hovered) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            Image(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.drop_to_remove), color = tint, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** The icon under the finger while dragging. */
@Composable
private fun DraggedIcon(drag: DragController) {
    val app = drag.app ?: return
    val halfPx = with(LocalDensity.current) { (DRAGGED_ICON_SIZE / 2).toPx() }
    Image(
        bitmap = app.icon,
        contentDescription = null,
        modifier = Modifier
            .offset { IntOffset((drag.position.x - halfPx).roundToInt(), (drag.position.y - halfPx).roundToInt()) }
            .size(DRAGGED_ICON_SIZE)
            .scale(1.1f)
            .alpha(0.92f)
            .testTag("dragged_icon"),
    )
}

private val DRAGGED_ICON_SIZE = 56.dp
private const val TO_DOCK_DELAY_MS = 450L
