// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
 * the search on top when it is open, and the icon that is being dragged.
 *
 * [homePressed] fires when the home button is pressed while the launcher is
 * already showing; that always brings you back to the middle screen.
 */
@Composable
fun LauncherRoot(viewModel: LauncherViewModel, homePressed: Flow<Unit>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = Page.CENTER) { Page.COUNT }
    val gridState = rememberLazyGridState()

    val sections by viewModel.drawerSections.collectAsStateWithLifecycle()
    val dock by viewModel.dock.collectAsStateWithLifecycle()
    val showDrawerButton by viewModel.drawerButton.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    val dockFull = stringResource(R.string.dock_full)
    val hoverMarginPx = with(LocalDensity.current) { 24.dp.toPx() }
    val currentDock by rememberUpdatedState(dock)

    val drag = remember {
        DragController(
            onStart = { _, source ->
                // Dragging out of the drawer reveals the middle screen and its dock.
                if (source == DragSource.DRAWER) scope.launch { pager.animateScrollToPage(Page.CENTER) }
            },
            onDrop = { d ->
                if (d.source == DragSource.SEARCH) {
                    searchOpen = false
                    viewModel.searchQuery.value = ""
                }
                val app = d.app
                when {
                    app == null -> Unit
                    d.isOverDock(hoverMarginPx) -> {
                        val index = d.dockIndex(currentDock.map { it.key })
                        if (!viewModel.dropOnDock(app, index)) {
                            Toast.makeText(context, dockFull, Toast.LENGTH_SHORT).show()
                        }
                    }
                    d.source == DragSource.DOCK && d.isOverRemove() -> viewModel.removeFromDock(app)
                }
            },
        )
    }

    fun closeSearch() {
        searchOpen = false
        viewModel.searchQuery.value = ""
    }

    fun goToCenter(animate: Boolean) {
        closeSearch()
        scope.launch { if (animate) pager.animateScrollToPage(Page.CENTER) else pager.scrollToPage(Page.CENTER) }
    }

    fun launch(app: LoadedApp) {
        SystemActions.launch(context, app)
        closeSearch()
    }

    LaunchedEffect(homePressed) { homePressed.collect { goToCenter(animate = true) } }

    // Each time the drawer is closed, the next opening starts at the top. Not while
    // an icon from the drawer is being dragged: scrolling would remove it mid-drag.
    LaunchedEffect(pager.settledPage, drag.isDragging) {
        if (pager.settledPage == Page.CENTER && !drag.isDragging) gridState.scrollToItem(0)
    }

    // A launcher never closes on back; handlers declared later take priority.
    BackHandler(enabled = true) { }
    BackHandler(enabled = pager.currentPage != Page.CENTER) { goToCenter(animate = true) }
    BackHandler(enabled = searchOpen) { closeSearch() }

    val removeFromDock = stringResource(R.string.remove_from_dock)
    val appInfo = stringResource(R.string.app_info)
    val uninstall = stringResource(R.string.uninstall)

    val drawerActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(uninstall, R.drawable.ic_delete) { SystemActions.uninstall(context, app) },
        )
    }
    val dockActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(
            IconAction(appInfo, R.drawable.ic_info) { SystemActions.openAppInfo(context, app) },
            IconAction(removeFromDock, R.drawable.ic_close) { viewModel.removeFromDock(app) },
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
                        sections = sections,
                        gridState = gridState,
                        onLaunch = ::launch,
                        actionsFor = drawerActions,
                    )
                }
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
