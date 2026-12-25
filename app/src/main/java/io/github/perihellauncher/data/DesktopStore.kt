// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.DesktopItem
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.WidgetKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.desktopDataStore by preferencesDataStore(name = "desktop")

/** Saves the desktop pages and their grid. Shared by the launcher and the settings screen. */
class DesktopStore(context: Context) {
    private val store = context.applicationContext.desktopDataStore
    private val layoutKey = stringPreferencesKey("layout")
    private val endlessKey = booleanPreferencesKey("endless")

    /** After the last desktop page comes the first again; off by default. */
    val endless: Flow<Boolean> = store.data.map { it[endlessKey] ?: false }.distinctUntilChanged()

    suspend fun setEndless(value: Boolean) {
        store.edit { it[endlessKey] = value }
    }

    val layout: Flow<DesktopLayout> = store.data.map { DesktopLayout.parse(it[layoutKey]) }.distinctUntilChanged()

    /** Reads, changes and saves the layout in one step. */
    suspend fun update(change: (DesktopLayout) -> DesktopLayout) {
        store.edit { prefs -> prefs[layoutKey] = change(DesktopLayout.parse(prefs[layoutKey])).serialize() }
    }

    /** Widgets may lie over each other, on the desktops and the middle screen. */
    val widgetOverlap: Flow<Boolean> = layout.map { it.overlap }.distinctUntilChanged()

    suspend fun setWidgetOverlap(on: Boolean) = update { it.withOverlap(on) }

    private val centerKey = stringPreferencesKey("center")

    /**
     * The widgets on the middle screen: one page on the grid of the desktops. Until the user
     * changes it, it holds Perihel's clock at the top, as before 0.6.
     */
    val center: Flow<DesktopLayout> = store.data.map { prefs -> centerOf(prefs[centerKey], prefs[layoutKey]) }.distinctUntilChanged()

    /**
     * Changes the middle screen. It has one page only: a change that needs a second one
     * (a widget for which there is no room) is not saved, and this returns false.
     */
    suspend fun updateCenter(change: (DesktopLayout) -> DesktopLayout): Boolean {
        var saved = true
        store.edit { prefs ->
            val after = change(centerOf(prefs[centerKey], prefs[layoutKey]))
            if (after.pages.drop(1).any { it.items.isNotEmpty() }) {
                saved = false
            } else {
                prefs[centerKey] = after.serialize()
            }
        }
        return saved
    }

    private fun centerOf(text: String?, desktop: String?): DesktopLayout {
        val grid = DesktopLayout.parse(desktop)
        val saved = if (text != null) DesktopLayout.parse(text) else defaultCenter(grid)
        // Always one page, on the desktop grid (without half cells, widgets don't use them).
        // Widgets overlap on the middle screen when they may on the desktops: one switch for both.
        val one = saved.copy(pages = listOf(saved.pages.first()), overlap = grid.overlap)
        return if (one.columns == grid.columns && one.rows == grid.rows && !one.subgrid) one else one.withSubgrid(false).withGrid(grid.columns, grid.rows)
    }

    private fun defaultCenter(grid: DesktopLayout): DesktopLayout =
        DesktopLayout(grid.columns, grid.rows).withWidget(0, DesktopItem.Widget("clock", Cell(0, 0), grid.columns, 2, WidgetKind.Clock))
}
