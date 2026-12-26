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
import io.github.perihellauncher.core.ScreenPosition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.dockDataStore by preferencesDataStore(name = "dock")

/**
 * Saves the dock on the device, for every screen position. A null layout means the user never
 * set one up. Each position has its own pages and number of places but the same apps: a change
 * in one is copied to the others, where every app keeps its own spot.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DockStore(context: Context) {
    private val store = context.applicationContext.dockDataStore
    private val drawerButtonKey = booleanPreferencesKey("drawer_button")
    private fun slotsKey(position: ScreenPosition) = intPreferencesKey("slots" + position.suffix)
    private fun pageKey(position: ScreenPosition, index: Int) = stringPreferencesKey("page_$index" + position.suffix)

    /** Whether the nine-dot drawer button is shown at the bottom of the dock. */
    val drawerButton: Flow<Boolean> = store.data.map { it[drawerButtonKey] ?: true }

    suspend fun setDrawerButton(visible: Boolean) {
        store.edit { it[drawerButtonKey] = visible }
    }

    private val endlessKey = booleanPreferencesKey("endless")

    private fun read(prefs: Preferences, position: ScreenPosition): DockLayout? {
        if (prefs[pageKey(position, 0)] == null) {
            if (position == ScreenPosition.PORTRAIT) return null
            // A position never used: the apps of portrait in their order, on its own number of places.
            val portrait = read(prefs, ScreenPosition.PORTRAIT) ?: return null
            return portrait.rechunked(defaultSlots(prefs, position))
        }
        val texts = (0 until DockLayout.MAX_PAGES).mapNotNull { prefs[pageKey(position, it)] }
        return DockLayout.parse(texts, prefs[slotsKey(position)]).let { it.withSlots(it.slots.coerceAtMost(maxSlots(position))) }
    }

    private fun defaultSlots(prefs: Preferences, position: ScreenPosition): Int =
        (prefs[slotsKey(position)] ?: prefs[slotsKey(ScreenPosition.PORTRAIT)] ?: DockPage.DEFAULT_SLOTS).coerceAtMost(maxSlots(position))

    private fun write(prefs: MutablePreferences, position: ScreenPosition, layout: DockLayout) {
        for (i in 0 until DockLayout.MAX_PAGES) {
            val page = layout.pages.getOrNull(i)
            if (page != null) prefs[pageKey(position, i)] = page.serialize() else prefs.remove(pageKey(position, i))
        }
        prefs[slotsKey(position)] = layout.slots
    }

    /** Writes [layout] for [position] and gives the other positions the same apps. */
    private fun writeAll(prefs: MutablePreferences, position: ScreenPosition, layout: DockLayout) {
        ScreenPosition.entries.filter { it != position && (it == ScreenPosition.PORTRAIT || prefs[pageKey(it, 0)] != null) }.forEach { other ->
            val synced = read(prefs, other)?.withContentOf(layout) ?: layout.rechunked(defaultSlots(prefs, other))
            write(prefs, other, synced)
        }
        write(prefs, position, layout)
    }

    /** All dock pages of the position shown now; null when the user never set one up. */
    val layout: Flow<DockLayout?> = combine(store.data, ScreenPositions.current) { prefs, position -> read(prefs, position) }

    /** The number of places on every page, as the settings show it before a dock exists. */
    val slots: Flow<Int> = ScreenPositions.current.flatMapLatest { slotsFor(it) }

    fun slotsFor(position: ScreenPosition): Flow<Int> = store.data.map { prefs -> read(prefs, position)?.slots ?: defaultSlots(prefs, position) }

    /** Changes the number of places in [position]; apps below the last place leave the dock there. */
    suspend fun setSlots(position: ScreenPosition, count: Int) {
        val n = count.coerceAtMost(maxSlots(position))
        store.edit { prefs ->
            val layout = read(prefs, position)
            if (layout != null) write(prefs, position, layout.withSlots(n)) else prefs[slotsKey(position)] = DockPage.parse(null, n).slots
        }
    }

    /** Saves every page and the number of places together, for the position shown now. */
    suspend fun save(layout: DockLayout) {
        val position = ScreenPositions.current.value
        store.edit { writeAll(it, position, layout) }
    }

    companion object {
        /** Sideways the dock has two columns of three: five apps and the drawer button. */
        fun maxSlots(position: ScreenPosition): Int = if (position == ScreenPosition.LANDSCAPE) LANDSCAPE_SLOTS else DockPage.MAX_APPS

        /** The dock has two columns in this position. */
        fun twoColumns(position: ScreenPosition): Boolean = position == ScreenPosition.LANDSCAPE

        const val LANDSCAPE_SLOTS = 5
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
