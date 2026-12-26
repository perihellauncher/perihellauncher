// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.DrawerConfig
import io.github.perihellauncher.core.DrawerGrid
import io.github.perihellauncher.core.ScreenPosition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** While sliding over the letter bar: apps under other letters stay, turn darker, or turn darker and blurred. */
enum class ScrubFocus { OFF, DIM, DIM_BLUR }

internal val Context.drawerDataStore by preferencesDataStore(name = "drawer")

/**
 * Saves the drawer setup on the device: tabs, folders, hidden and renamed apps,
 * and the drawer options. The launcher and the settings screen share it, so a
 * change in one shows up in the other right away.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DrawerStore(context: Context) {
    private val store = context.applicationContext.drawerDataStore
    private val configKey = stringPreferencesKey("config")
    private val showUnsortedKey = booleanPreferencesKey("show_unsorted")
    private val showAllKey = booleanPreferencesKey("show_all")
    private val openOnLastKey = booleanPreferencesKey("open_on_last_tab")
    private val lastTabKey = stringPreferencesKey("last_tab")
    private val columnsKey = intPreferencesKey("columns")
    private val scrollHapticsKey = booleanPreferencesKey("scroll_haptics")
    private val reachableKey = booleanPreferencesKey("reachable")
    private val scrubFocusKey = stringPreferencesKey("scrub_focus")
    private val foldersLockedKey = booleanPreferencesKey("folders_locked")
    private val knownAppsKey = stringSetPreferencesKey("known_apps")

    /** The apps seen last time, so newly installed ones can join their automatic tab. */
    val knownApps: Flow<Set<String>?> = store.data.map { it[knownAppsKey] }

    suspend fun setKnownApps(keys: Set<String>) = store.edit { it[knownAppsKey] = keys }

    /** While locked, no drawer folder is made, changed or removed; off by default. */
    val foldersLocked: Flow<Boolean> = store.data.map { it[foldersLockedKey] ?: false }.distinctUntilChanged()

    suspend fun setFoldersLocked(value: Boolean) = store.edit { it[foldersLockedKey] = value }

    /** What happens to apps under other letters while sliding over the letter bar; darker by default. */
    val scrubFocus: Flow<ScrubFocus> = store.data
        .map { prefs -> ScrubFocus.entries.firstOrNull { it.name == prefs[scrubFocusKey] } ?: ScrubFocus.DIM }
        .distinctUntilChanged()

    suspend fun setScrubFocus(value: ScrubFocus) = store.edit { it[scrubFocusKey] = value.name }

    /** A short tick for every new letter while sliding over the letter bar; on by default. */
    val scrollHaptics: Flow<Boolean> = store.data.map { it[scrollHapticsKey] ?: true }.distinctUntilChanged()

    /** The list starts in the lower half of the screen, within thumb reach; off by default. */
    val reachable: Flow<Boolean> = store.data.map { it[reachableKey] ?: false }.distinctUntilChanged()

    suspend fun setScrollHaptics(value: Boolean) = store.edit { it[scrollHapticsKey] = value }
    suspend fun setReachable(value: Boolean) = store.edit { it[reachableKey] = value }

    val config: Flow<DrawerConfig> = store.data.map { DrawerConfig.parse(it[configKey]) }.distinctUntilChanged()

    /** Reads, changes and saves the config in one step, so two quick changes never undo each other. */
    suspend fun update(change: (DrawerConfig) -> DrawerConfig) {
        store.edit { prefs -> prefs[configKey] = change(DrawerConfig.parse(prefs[configKey])).serialize() }
    }

    val showUnsorted: Flow<Boolean> = store.data.map { it[showUnsortedKey] ?: true }.distinctUntilChanged()
    val showAll: Flow<Boolean> = store.data.map { it[showAllKey] ?: false }.distinctUntilChanged()

    /** True: the drawer opens on the tab used last. False: always on the first tab. */
    val openOnLastTab: Flow<Boolean> = store.data.map { it[openOnLastKey] ?: true }.distinctUntilChanged()
    val lastTab: Flow<String?> = store.data.map { it[lastTabKey] }.distinctUntilChanged()

    /** Icon columns in the drawer. */
    /** The drawer columns of the position shown now. */
    val columns: Flow<Int> = ScreenPositions.current.flatMapLatest { columnsFor(it) }

    /** The drawer columns of [position]; a position never set gets two more than portrait, as it is wider. */
    fun columnsFor(position: ScreenPosition): Flow<Int> = store.data.map { prefs ->
        val portrait = prefs[columnsKey] ?: DrawerGrid.DEFAULT_COLUMNS
        DrawerGrid.clamp(if (position == ScreenPosition.PORTRAIT) portrait else prefs[intPreferencesKey("columns" + position.suffix)] ?: (portrait + 2))
    }.distinctUntilChanged()

    suspend fun setColumns(position: ScreenPosition, value: Int) =
        store.edit { it[intPreferencesKey("columns" + position.suffix)] = DrawerGrid.clamp(value) }
    suspend fun setShowUnsorted(value: Boolean) = store.edit { it[showUnsortedKey] = value }
    suspend fun setShowAll(value: Boolean) = store.edit { it[showAllKey] = value }
    suspend fun setOpenOnLastTab(value: Boolean) = store.edit { it[openOnLastKey] = value }
    suspend fun setLastTab(id: String) = store.edit { it[lastTabKey] = id }
}
