// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.perihellauncher.R
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.DesktopItem
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.core.DrawerConfig
import io.github.perihellauncher.core.DrawerFolder
import io.github.perihellauncher.core.DrawerItem
import io.github.perihellauncher.core.DrawerTab
import io.github.perihellauncher.core.DrawerTabs
import io.github.perihellauncher.core.TabKind
import io.github.perihellauncher.data.AppRepository
import io.github.perihellauncher.data.DefaultDock
import io.github.perihellauncher.data.DesktopStore
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.DrawerStore
import io.github.perihellauncher.data.LoadedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Something in a drawer tab, ready to draw. */
sealed interface UiItem {
    val id: String

    data class App(val app: LoadedApp) : UiItem {
        override val id: String get() = app.key.serialize()
    }

    data class Folder(val folder: DrawerFolder, val apps: List<LoadedApp>) : UiItem {
        override val id: String get() = "folder:" + folder.id
    }
}

/** A header with the items under it. */
data class UiSection(val letter: String, val items: List<UiItem>)

/** An icon on a desktop page, ready to draw. */
sealed interface UiDesktopItem {
    val id: String
    val cell: Cell

    data class App(override val id: String, override val cell: Cell, val app: LoadedApp) : UiDesktopItem

    data class Folder(override val id: String, override val cell: Cell, val name: String, val apps: List<LoadedApp>) : UiDesktopItem
}

/** The desktop pages with their grid size. */
data class UiDesktop(val columns: Int, val rows: Int, val pages: List<List<UiDesktopItem>>)

/** One drawer tab. [name] is null for the built-in tabs, which get a translated name. */
data class UiTab(val id: String, val kind: TabKind, val name: String?, val sections: List<UiSection>)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application, viewModelScope)
    private val dockStore = DockStore(application)
    private val drawerStore = DrawerStore(application)
    private val desktopStore = DesktopStore(application)

    val drawerConfig: StateFlow<DrawerConfig> = drawerStore.config
        .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerConfig())

    /** Installed apps with the names the user gave them. */
    private val namedApps: StateFlow<List<LoadedApp>> = combine(repository.apps, drawerConfig) { apps, config ->
        apps.map { app -> withName(app, config) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val appsByKey: StateFlow<Map<AppKey, LoadedApp>> = namedApps
        .map { list -> list.associateBy { it.key } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val tabOptions = combine(drawerStore.showUnsorted, drawerStore.showAll) { unsorted, all -> unsorted to all }

    val tabs: StateFlow<List<UiTab>> = combine(namedApps, drawerConfig, tabOptions) { apps, config, (unsorted, all) ->
        val byKey = apps.associateBy { it.key }
        DrawerTabs.build(config, apps.map { it.entry }, unsorted, all).map { tab ->
            UiTab(
                id = tab.id,
                kind = tab.kind,
                name = tab.name,
                sections = tab.sections.map { section ->
                    UiSection(
                        section.letter,
                        section.items.mapNotNull { item ->
                            when (item) {
                                is DrawerItem.App -> byKey[item.entry.key]?.let { UiItem.App(it) }
                                is DrawerItem.Folder -> UiItem.Folder(item.folder, item.apps.mapNotNull { byKey[it.key] })
                            }
                        },
                    )
                },
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The user's own tabs, for the edit dialog. */
    val ownTabs: StateFlow<List<DrawerTab>> = drawerConfig
        .map { it.tabs }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val openOnLastTab: StateFlow<Boolean> = drawerStore.openOnLastTab
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** The tab id saved last time, read once at start. */
    suspend fun savedLastTab(): String? = drawerStore.lastTab.first()

    fun setLastTab(id: String) {
        viewModelScope.launch { drawerStore.setLastTab(id) }
    }

    /** The desktops. Apps that are no longer installed are left out (and folders shrink). */
    val desktop: StateFlow<UiDesktop> = combine(desktopStore.layout, appsByKey) { layout, byKey ->
        val clean = if (byKey.isEmpty()) layout else layout.keepOnly(byKey.keys)
        UiDesktop(
            columns = clean.columns,
            rows = clean.rows,
            pages = clean.pages.map { page ->
                page.items.mapNotNull { item ->
                    when (item) {
                        is DesktopItem.App -> byKey[item.key]?.let { UiDesktopItem.App(item.id, item.cell, it) }
                        is DesktopItem.Folder -> UiDesktopItem.Folder(item.id, item.cell, item.name, item.apps.mapNotNull { byKey[it] })
                    }
                }
            },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiDesktop(DesktopLayout.DEFAULT_COLUMNS, DesktopLayout.DEFAULT_ROWS, listOf(emptyList())))

    private val dockPage = MutableStateFlow(DockPage.EMPTY)

    val dock: StateFlow<List<LoadedApp>> = combine(dockPage, appsByKey) { page, byKey ->
        page.apps.mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchQuery = MutableStateFlow("")

    /** Hidden apps are never found. */
    val searchResults: StateFlow<List<LoadedApp>> = combine(searchQuery, namedApps, drawerConfig) { query, list, config ->
        val visible = list.filter { it.key !in config.hidden }
        val byKey = visible.associateBy { it.key }
        AppSearch.search(visible.map { it.entry }, query, SEARCH_LIMIT).mapNotNull { byKey[it.key] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        repository.start()
        viewModelScope.launch { loadDock() }
    }

    private suspend fun loadDock() {
        val saved = dockStore.page.first()
        if (saved != null) {
            dockPage.value = saved
            return
        }
        // First start: wait for the app list, then fill the dock with the default apps.
        repository.loaded.first { it }
        val initial = DefaultDock.build(getApplication(), repository.apps.value)
        dockPage.value = initial
        dockStore.save(initial)
    }

    val drawerButton: StateFlow<Boolean> = dockStore.drawerButton
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setDrawerButton(visible: Boolean) {
        viewModelScope.launch { dockStore.setDrawerButton(visible) }
    }

    /**
     * Drops [app] at [index] in the dock; an app already there moves.
     * Returns false when a new app does not fit because the dock is full.
     */
    fun dropOnDock(app: LoadedApp, index: Int): Boolean {
        val current = dockPage.value
        val updated = current.withInserted(app.key, index)
        if (updated == current) return app.key in current.apps
        updateDock(updated)
        return true
    }

    fun removeFromDock(app: LoadedApp) = updateDock(dockPage.value.withRemoved(app.key))

    private fun updateDock(page: DockPage) {
        dockPage.value = page
        viewModelScope.launch { dockStore.save(page) }
    }

    // Drawer arrangement

    /** Saves the edit dialog: a new name (blank = original) and the own tabs the app is in. */
    fun editApp(key: AppKey, name: String, tabIds: Set<String>) = updateDrawer {
        it.withRenamed(key, name).withAppTabs(key, tabIds)
    }

    /** An app dropped on another app in tab [tabId] makes a folder, or joins the target's folder. */
    fun dropOnApp(tabId: String, dragged: AppKey, target: AppKey) {
        val name = getApplication<Application>().getString(R.string.folder_default_name)
        updateDrawer { it.withAppDroppedOnApp(UUID.randomUUID().toString(), tabId, name, dragged, target) }
    }

    fun dropOnFolder(folderId: String, dragged: AppKey) = updateDrawer { it.withAddedToFolder(folderId, dragged) }

    fun removeFromFolder(folderId: String, key: AppKey) = updateDrawer { it.withRemovedFromFolder(folderId, key) }

    fun renameFolder(folderId: String, name: String) {
        if (name.isNotBlank()) updateDrawer { it.withFolderRenamed(folderId, name) }
    }

    fun removeFolder(folderId: String) = updateDrawer { it.withFolderRemoved(folderId) }

    // Desktops

    private val folderName: String get() = getApplication<Application>().getString(R.string.folder_default_name)

    private fun newId(): String = UUID.randomUUID().toString()

    /** Puts [key] on [cell] of [page]; on an app it makes a folder, on a folder it joins it. */
    fun dropOnDesktop(page: Int, cell: Cell, key: AppKey) = updateDesktop { it.withAppDropped(page, cell, key, newId(), folderName) }

    fun moveOnDesktop(id: String, page: Int, cell: Cell) = updateDesktop { it.withMoved(id, page, cell, folderName) }

    fun removeFromDesktop(id: String) = updateDesktop { it.withRemoved(id) }

    fun removeFromDesktopFolder(folderId: String, key: AppKey) = updateDesktop { it.withRemovedFromFolder(folderId, key, newId()) }

    fun renameDesktopFolder(folderId: String, name: String) {
        if (name.isNotBlank()) updateDesktop { it.withFolderRenamed(folderId, name) }
    }

    fun dissolveDesktopFolder(folderId: String) = updateDesktop { it.withFolderDissolved(folderId) { newId() } }

    fun addDesktopPage() = updateDesktop { it.withPageAdded() }

    fun removeDesktopPage(index: Int) = updateDesktop { it.withPageRemoved(index) }

    /** Empty pages disappear when the desktops are closed. */
    fun cleanDesktopPages() = updateDesktop { it.withoutEmptyPages() }

    private fun updateDesktop(change: (DesktopLayout) -> DesktopLayout) {
        viewModelScope.launch { desktopStore.update(change) }
    }

    private fun updateDrawer(change: (DrawerConfig) -> DrawerConfig) {
        viewModelScope.launch { drawerStore.update(change) }
    }

    override fun onCleared() {
        repository.stop()
    }

    private companion object {
        const val SEARCH_LIMIT = 30

        fun withName(app: LoadedApp, config: DrawerConfig): LoadedApp {
            val name = config.renamed[app.key] ?: return app
            return app.copy(entry = app.entry.copy(label = name))
        }
    }
}
