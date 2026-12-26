// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.DesktopItem
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.GridAlign
import io.github.perihellauncher.core.ScreenPosition
import io.github.perihellauncher.core.WidgetKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

internal val Context.desktopDataStore by preferencesDataStore(name = "desktop")

/**
 * Saves the desktop pages and their grid, and the widgets of the middle screen, for every
 * screen position. Shared by the launcher and the settings screen.
 *
 * Each position has its own grid and arrangement but the same icons and widgets: a change in
 * one position is copied to the others, where every item keeps its own spot. A position that
 * was never used starts as a copy of portrait on a grid that suits it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DesktopStore(context: Context) {
    private val store = context.applicationContext.desktopDataStore
    private fun layoutKey(position: ScreenPosition) = stringPreferencesKey("layout" + position.suffix)
    private fun centerKey(position: ScreenPosition) = stringPreferencesKey("center" + position.suffix)
    private fun alignKey(position: ScreenPosition) = stringPreferencesKey("align" + position.suffix)
    private val endlessKey = booleanPreferencesKey("endless")

    /** After the last desktop page comes the first again; off by default. */
    val endless: Flow<Boolean> = store.data.map { it[endlessKey] ?: false }.distinctUntilChanged()

    suspend fun setEndless(value: Boolean) {
        store.edit { it[endlessKey] = value }
    }

    /** The desktops of the position the launcher shows now. */
    val layout: Flow<DesktopLayout> = combine(store.data, ScreenPositions.current) { prefs, position -> readLayout(prefs, position) }
        .distinctUntilChanged()

    fun layoutFor(position: ScreenPosition): Flow<DesktopLayout> = store.data.map { readLayout(it, position) }.distinctUntilChanged()

    /** Reads, changes and saves the layout of the position shown now in one step. */
    suspend fun update(change: (DesktopLayout) -> DesktopLayout) = updateFor(ScreenPositions.current.value, change)

    /** Changes the desktops of [position]; their content is copied to the other positions. */
    suspend fun updateFor(position: ScreenPosition, change: (DesktopLayout) -> DesktopLayout) {
        store.edit { prefs ->
            val after = change(readLayout(prefs, position))
            ScreenPosition.entries.filter { it != position && (it == ScreenPosition.PORTRAIT || prefs[layoutKey(it)] != null) }.forEach { other ->
                val synced = readLayout(prefs, other).withContentOf(after)
                prefs[layoutKey(other)] = synced.serialize()
            }
            prefs[layoutKey(position)] = after.serialize()
        }
    }

    private fun readLayout(prefs: Preferences, position: ScreenPosition): DesktopLayout {
        prefs[layoutKey(position)]?.let { return DesktopLayout.parse(it) }
        val portrait = DesktopLayout.parse(prefs[layoutKey(ScreenPosition.PORTRAIT)])
        return when (position) {
            ScreenPosition.PORTRAIT -> portrait
            // Turned sideways: the rows become columns, so icons keep about their shape.
            ScreenPosition.LANDSCAPE -> portrait.withGrid(portrait.rows, portrait.columns)
            ScreenPosition.UNFOLDED -> maxOf(portrait.columns, portrait.rows).let { portrait.withGrid(it, it) }
        }
    }

    /** Widgets may lie over each other, on the desktops and the middle screen. */
    val widgetOverlap: Flow<Boolean> = layout.map { it.overlap }.distinctUntilChanged()

    suspend fun setWidgetOverlap(on: Boolean) = update { it.withOverlap(on) }

    /** Where the grids stand in [position] when the screen is wider than they need. */
    fun alignFor(position: ScreenPosition): Flow<GridAlign> =
        store.data.map { prefs -> prefs[alignKey(position)]?.let { v -> GridAlign.entries.firstOrNull { it.name == v } } ?: GridAlign.CENTER }
            .distinctUntilChanged()

    val align: Flow<GridAlign> = ScreenPositions.current.flatMapLatest { alignFor(it) }

    suspend fun setAlign(position: ScreenPosition, align: GridAlign) {
        store.edit { it[alignKey(position)] = align.name }
    }

    /**
     * The widgets on the middle screen of the position shown now: one page on the grid of the
     * desktops. Until the user changes it, it holds Perihel's clock at the top, as before 0.6.
     */
    val center: Flow<DesktopLayout> = combine(store.data, ScreenPositions.current) { prefs, position -> centerOf(prefs, position) }
        .distinctUntilChanged()

    fun centerFor(position: ScreenPosition): Flow<DesktopLayout> = store.data.map { centerOf(it, position) }.distinctUntilChanged()

    suspend fun updateCenter(change: (DesktopLayout) -> DesktopLayout): Boolean = updateCenterFor(ScreenPositions.current.value, change)

    /**
     * Changes the middle screen of [position]. It has one page only: a change that needs a
     * second one (a widget for which there is no room) is not saved, and this returns false.
     * The other positions get the same widgets; where one finds no free spot there, it lies
     * over the others rather than being lost.
     */
    suspend fun updateCenterFor(position: ScreenPosition, change: (DesktopLayout) -> DesktopLayout): Boolean {
        var saved = true
        store.edit { prefs ->
            val after = change(centerOf(prefs, position))
            if (after.pages.drop(1).any { it.items.isNotEmpty() }) {
                saved = false
                return@edit
            }
            ScreenPosition.entries.filter { it != position && (it == ScreenPosition.PORTRAIT || prefs[centerKey(it)] != null) }.forEach { other ->
                prefs[centerKey(other)] = onePage(centerOf(prefs, other).withContentOf(after)).serialize()
            }
            prefs[centerKey(position)] = after.serialize()
        }
        return saved
    }

    /** Items that found no room on the first page join it anyway, over the others, inside the grid. */
    private fun onePage(layout: DesktopLayout): DesktopLayout {
        val extra = layout.pages.drop(1).flatMap { it.items }
        if (extra.isEmpty()) return layout
        val first = layout.pages.first()
        val moved = extra.map { item ->
            if (item is DesktopItem.Widget) item.copy(cell = Cell(0, 0), width = item.width.coerceAtMost(layout.columns), height = item.height.coerceAtMost(layout.rows)) else item
        }
        return layout.copy(pages = listOf(first.copy(items = first.items + moved)))
    }

    private fun centerOf(prefs: Preferences, position: ScreenPosition): DesktopLayout {
        val grid = readLayout(prefs, position)
        val text = prefs[centerKey(position)]
        val saved = when {
            text != null -> DesktopLayout.parse(text)
            position != ScreenPosition.PORTRAIT -> centerOf(prefs, ScreenPosition.PORTRAIT)
            else -> defaultCenter(grid)
        }
        // Always one page, on the desktop grid (without half cells, widgets don't use them).
        // Widgets overlap on the middle screen when they may on the desktops: one switch for both.
        val one = saved.copy(pages = listOf(saved.pages.first()), overlap = grid.overlap)
        val fitted = if (one.columns == grid.columns && one.rows == grid.rows && !one.subgrid) one else one.withSubgrid(false).withGrid(grid.columns, grid.rows)
        return onePage(fitted)
    }

    private fun defaultCenter(grid: DesktopLayout): DesktopLayout =
        DesktopLayout(grid.columns, grid.rows).withWidget(0, DesktopItem.Widget("clock", Cell(0, 0), grid.columns, 2, WidgetKind.Clock))
}
