// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.system.SystemActions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** The pages side by side. Left page and desktops follow in later versions. */
private object Page {
    const val CENTER = 0
    const val DRAWER = 1
    const val COUNT = 2
}

/**
 * Puts the screens together: the middle screen with the drawer to its right,
 * and the search on top when it is open.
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
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    var searchOpen by rememberSaveable { mutableStateOf(false) }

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

    // Each time the drawer is closed, the next opening starts at the top.
    LaunchedEffect(pager.settledPage) {
        if (pager.settledPage == Page.CENTER) gridState.scrollToItem(0)
    }

    // A launcher never closes on back; handlers declared later take priority.
    BackHandler(enabled = true) { }
    BackHandler(enabled = pager.currentPage != Page.CENTER) { goToCenter(animate = true) }
    BackHandler(enabled = searchOpen) { closeSearch() }

    val addToDock = stringResource(R.string.add_to_dock)
    val removeFromDock = stringResource(R.string.remove_from_dock)
    val appInfo = stringResource(R.string.app_info)
    val uninstall = stringResource(R.string.uninstall)
    val dockFull = stringResource(R.string.dock_full)

    fun commonActions(app: LoadedApp) = listOf(
        IconAction(appInfo) { SystemActions.openAppInfo(context, app) },
        IconAction(uninstall) { SystemActions.uninstall(context, app) },
    )

    val drawerActions: (LoadedApp) -> List<IconAction> = { app ->
        val dockAction = if (viewModel.isInDock(app)) {
            IconAction(removeFromDock) { viewModel.removeFromDock(app) }
        } else {
            IconAction(addToDock) {
                if (!viewModel.addToDock(app)) Toast.makeText(context, dockFull, Toast.LENGTH_SHORT).show()
            }
        }
        listOf(dockAction) + commonActions(app)
    }
    val dockActions: (LoadedApp) -> List<IconAction> = { app ->
        listOf(IconAction(removeFromDock) { viewModel.removeFromDock(app) }) + commonActions(app)
    }

    HorizontalPager(
        state = pager,
        // Keep the drawer composed while on the middle screen, so opening it never
        // starts from an empty or half-drawn state.
        beyondViewportPageCount = 1,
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
            )
            Page.DRAWER -> AppDrawer(
                sections = sections,
                gridState = gridState,
                onLaunch = ::launch,
                actionsFor = drawerActions,
            )
        }
    }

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
