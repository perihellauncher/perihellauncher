// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.DesktopLayout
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
}
