// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.DockPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dockDataStore by preferencesDataStore(name = "dock")

/** Saves the dock on the device. A null page means the user never set one up. */
class DockStore(context: Context) {
    private val store = context.applicationContext.dockDataStore
    private val firstPage = stringPreferencesKey("page_0")
    private val drawerButtonKey = booleanPreferencesKey("drawer_button")
    private val slotsKey = intPreferencesKey("slots")

    /** Whether the nine-dot drawer button is shown at the bottom of the dock. */
    val drawerButton: Flow<Boolean> = store.data.map { it[drawerButtonKey] ?: true }

    suspend fun setDrawerButton(visible: Boolean) {
        store.edit { it[drawerButtonKey] = visible }
    }

    val page: Flow<DockPage?> = store.data.map { prefs ->
        prefs[firstPage]?.let { DockPage.parse(it, prefs[slotsKey]) }
    }

    /** The number of places, as the settings show it before a dock exists. */
    val slots: Flow<Int> = store.data.map { prefs ->
        prefs[firstPage]?.let { DockPage.parse(it, prefs[slotsKey]).slots } ?: (prefs[slotsKey] ?: DockPage.DEFAULT_SLOTS)
    }

    /** Changes the number of places; apps below the last place leave the dock. */
    suspend fun setSlots(count: Int) {
        store.edit { prefs ->
            val page = DockPage.parse(prefs[firstPage], prefs[slotsKey]).withSlots(count)
            if (prefs[firstPage] != null) prefs[firstPage] = page.serialize()
            prefs[slotsKey] = page.slots
        }
    }

    /** Saves the apps and the number of places together. */
    suspend fun save(page: DockPage) {
        store.edit {
            it[firstPage] = page.serialize()
            it[slotsKey] = page.slots
        }
    }
}
