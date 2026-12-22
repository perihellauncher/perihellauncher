// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.IconGestures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.gestureDataStore by preferencesDataStore(name = "gestures")

/** Saves the swipes set on icons, and whether icons with a swipe get a dot. */
class GestureStore(context: Context) {
    private val store = context.applicationContext.gestureDataStore
    private val entriesKey = stringPreferencesKey("entries")
    private val dotsKey = booleanPreferencesKey("dots")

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
