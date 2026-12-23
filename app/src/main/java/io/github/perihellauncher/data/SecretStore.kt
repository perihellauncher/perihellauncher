// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.secretDataStore by preferencesDataStore(name = "secrets")

/** Secrets such as the user's Claude API key. Kept apart, so a backup never holds them. */
class SecretStore(context: Context) {
    private val store = context.applicationContext.secretDataStore
    private val apiKey = stringPreferencesKey("claude_api_key")

    val claudeKey: Flow<String> = store.data.map { it[apiKey].orEmpty() }

    suspend fun setClaudeKey(value: String) {
        store.edit { if (value.isBlank()) it.remove(apiKey) else it[apiKey] = value.trim() }
    }
}
