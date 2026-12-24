// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.DockLayout
import io.github.perihellauncher.core.DockPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.dockDataStore by preferencesDataStore(name = "dock")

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

    private fun pageKey(index: Int) = stringPreferencesKey("page_$index")
    private val endlessKey = booleanPreferencesKey("endless")

    private fun read(prefs: Preferences): DockLayout? {
        if (prefs[firstPage] == null) return null
        val texts = (0 until DockLayout.MAX_PAGES).mapNotNull { prefs[pageKey(it)] }
        return DockLayout.parse(texts, prefs[slotsKey])
    }

    private fun write(prefs: MutablePreferences, layout: DockLayout) {
        for (i in 0 until DockLayout.MAX_PAGES) {
            val page = layout.pages.getOrNull(i)
            if (page != null) prefs[pageKey(i)] = page.serialize() else prefs.remove(pageKey(i))
        }
        prefs[slotsKey] = layout.slots
    }

    /** All dock pages; null when the user never set one up. */
    val layout: Flow<DockLayout?> = store.data.map(::read)

    /** The number of places on every page, as the settings show it before a dock exists. */
    val slots: Flow<Int> = store.data.map { prefs -> read(prefs)?.slots ?: (prefs[slotsKey] ?: DockPage.DEFAULT_SLOTS) }

    /** Changes the number of places; apps below the last place leave the dock. */
    suspend fun setSlots(count: Int) {
        store.edit { prefs ->
            val layout = read(prefs)
            if (layout != null) write(prefs, layout.withSlots(count)) else prefs[slotsKey] = DockPage.parse(null, count).slots
        }
    }

    /** Saves every page and the number of places together. */
    suspend fun save(layout: DockLayout) {
        store.edit { write(it, layout) }
    }

    private val leftKey = booleanPreferencesKey("left")
    private val mirrorKey = booleanPreferencesKey("mirror")

    /** The dock against the left edge of the screen instead of the right; off by default. */
    val onLeft: Flow<Boolean> = store.data.map { it[leftKey] ?: false }.distinctUntilChanged()

    suspend fun setOnLeft(value: Boolean) {
        store.edit { it[leftKey] = value }
    }

    /** Left-handed: the drawer and the left page mirrored too; off by default. */
    val mirror: Flow<Boolean> = store.data.map { it[mirrorKey] ?: false }.distinctUntilChanged()

    suspend fun setMirror(value: Boolean) {
        store.edit { it[mirrorKey] = value }
    }

    /** After the last dock page comes the first again; off by default. */
    val endless: Flow<Boolean> = store.data.map { it[endlessKey] ?: false }.distinctUntilChanged()

    suspend fun setEndless(value: Boolean) {
        store.edit { it[endlessKey] = value }
    }
}
