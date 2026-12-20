// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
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

    val page: Flow<DockPage?> = store.data.map { prefs ->
        prefs[firstPage]?.let { DockPage.parse(it) }
    }

    suspend fun save(page: DockPage) {
        store.edit { it[firstPage] = page.serialize() }
    }
}
