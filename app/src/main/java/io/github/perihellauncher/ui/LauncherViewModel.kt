// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.perihellauncher.core.AlphabetIndex
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.data.AppRepository
import io.github.perihellauncher.data.DefaultDock
import io.github.perihellauncher.data.DockStore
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

/** A header with the apps under it, ready for the drawer. */
data class DrawerSection(val letter: String, val apps: List<LoadedApp>)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application, viewModelScope)
    private val dockStore = DockStore(application)

    private val appsByKey: StateFlow<Map<AppKey, LoadedApp>> = repository.apps
        .map { list -> list.associateBy { it.key } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val drawerSections: StateFlow<List<DrawerSection>> = repository.apps
        .map { list ->
            val byKey = list.associateBy { it.key }
            AlphabetIndex.sections(list.map { it.entry }).map { section ->
                DrawerSection(section.letter, section.apps.mapNotNull { byKey[it.key] })
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val dockPage = MutableStateFlow(DockPage.EMPTY)

    val dock: StateFlow<List<LoadedApp>> = combine(dockPage, appsByKey) { page, byKey ->
        page.apps.mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchQuery = MutableStateFlow("")

    val searchResults: StateFlow<List<LoadedApp>> = combine(searchQuery, repository.apps) { query, list ->
        val byKey = list.associateBy { it.key }
        AppSearch.search(list.map { it.entry }, query, SEARCH_LIMIT).mapNotNull { byKey[it.key] }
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

    fun isInDock(app: LoadedApp): Boolean = app.key in dockPage.value.apps

    /** Returns false when the dock is full. */
    fun addToDock(app: LoadedApp): Boolean {
        val current = dockPage.value
        if (app.key in current.apps) return true
        if (current.isFull) return false
        updateDock(current.withAdded(app.key))
        return true
    }

    fun removeFromDock(app: LoadedApp) = updateDock(dockPage.value.withRemoved(app.key))

    private fun updateDock(page: DockPage) {
        dockPage.value = page
        viewModelScope.launch { dockStore.save(page) }
    }

    override fun onCleared() {
        repository.stop()
    }

    private companion object {
        const val SEARCH_LIMIT = 30
    }
}
