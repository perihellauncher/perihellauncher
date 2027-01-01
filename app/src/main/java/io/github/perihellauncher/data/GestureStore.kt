// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.IconGestures
import io.github.perihellauncher.core.ScreenGestures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.gestureDataStore by preferencesDataStore(name = "gestures")

/** What a tap on the time of the clock widget opens: the list of alarms, or the clock app where it was left. */
enum class ClockTap { ALARMS, CLOCK_APP }

/** Saves the gestures: swipes on icons (and their dots), screen gestures, dock swipes, and the layout lock. */
class GestureStore(context: Context) {
    private val store = context.applicationContext.gestureDataStore
    private val entriesKey = stringPreferencesKey("entries")
    private val dotsKey = booleanPreferencesKey("dots")
    private val screenKey = stringPreferencesKey("screen")
    private val dockSwipeKey = stringPreferencesKey("dock_swipe")
    private val clockTapKey = stringPreferencesKey("clock_tap")
    private val lockedKey = booleanPreferencesKey("layout_locked")

    /** The gestures on the empty background of the middle screen and the desktops. */
    val screen: Flow<ScreenGestures> = store.data.map { ScreenGestures.parse(it[screenKey]) }.distinctUntilChanged()

    suspend fun updateScreen(change: (ScreenGestures) -> ScreenGestures) {
        store.edit { prefs ->
            val current = ScreenGestures.parse(prefs[screenKey])
            val updated = change(current)
            if (updated != current) prefs[screenKey] = updated.serialize()
        }
    }

    /** What swiping up or down over the dock does; off by default. */
    val dockSwipe: Flow<DockSwipe> = store.data
        .map { prefs -> DockSwipe.entries.firstOrNull { it.name == prefs[dockSwipeKey] } ?: DockSwipe.OFF }
        .distinctUntilChanged()

    suspend fun setDockSwipe(value: DockSwipe) {
        store.edit { it[dockSwipeKey] = value.name }
    }

    /** What a tap on the clock opens; the alarms by default. */
    val clockTap: Flow<ClockTap> = store.data
        .map { prefs -> ClockTap.entries.firstOrNull { it.name == prefs[clockTapKey] } ?: ClockTap.ALARMS }
        .distinctUntilChanged()

    suspend fun setClockTap(value: ClockTap) {
        store.edit { it[clockTapKey] = value.name }
    }

    /** While locked, nothing on the desktops and in the dock can be moved, removed or added. */
    val layoutLocked: Flow<Boolean> = store.data.map { it[lockedKey] ?: false }.distinctUntilChanged()

    suspend fun setLayoutLocked(locked: Boolean) {
        store.edit { it[lockedKey] = locked }
    }

    val gestures: Flow<IconGestures> = store.data.map { IconGestures.parse(it[entriesKey]) }.distinctUntilChanged()

    val dots: Flow<Boolean> = store.data.map { it[dotsKey] ?: false }.distinctUntilChanged()

    /** Reads, changes and saves the swipes in one step. */
    suspend fun update(change: (IconGestures) -> IconGestures) {
        store.edit { prefs ->
            val current = IconGestures.parse(prefs[entriesKey])
            val updated = change(current)
            if (updated != current) prefs[entriesKey] = updated.serialize()
        }
    }

    suspend fun setDots(on: Boolean) {
        store.edit { it[dotsKey] = on }
    }
}
