// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.ai.AiProvider
import io.github.perihellauncher.ai.AiSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.secretDataStore by preferencesDataStore(name = "secrets")

/**
 * The AI settings with the user's API keys. Kept apart, so a backup never holds them; the
 * keys are encrypted with a key in the Android keystore, which never leaves the phone.
 */
class SecretStore(context: Context) {
    private val store = context.applicationContext.secretDataStore
    private val providerKey = stringPreferencesKey("ai_provider")
    private fun apiKey(p: AiProvider) = stringPreferencesKey("ai_key_${p.name}")
    private fun modelKey(p: AiProvider) = stringPreferencesKey("ai_model_${p.name}")
    private val urlKey = stringPreferencesKey("ai_custom_url")

    /** The settings for every provider, so switching back keeps what was typed. */
    val all: Flow<Map<AiProvider, AiSettings>> = store.data.map { prefs -> AiProvider.entries.associateWith { read(prefs, it) } }

    val chosen: Flow<AiProvider> = store.data.map { AiProvider.of(it[providerKey]) }

    private fun read(prefs: Preferences, p: AiProvider) = AiSettings(
        provider = p,
        key = prefs[apiKey(p)]?.let(::decrypt).orEmpty(),
        model = prefs[modelKey(p)].orEmpty(),
        url = if (p == AiProvider.CUSTOM) prefs[urlKey].orEmpty() else "",
    )

    suspend fun save(settings: AiSettings) {
        val p = settings.provider
        store.edit {
            it[providerKey] = p.name
            if (settings.key.isBlank()) it.remove(apiKey(p)) else it[apiKey(p)] = encrypt(settings.key.trim())
            if (settings.model.isBlank()) it.remove(modelKey(p)) else it[modelKey(p)] = settings.model.trim()
            if (p == AiProvider.CUSTOM) {
                if (settings.url.isBlank()) it.remove(urlKey) else it[urlKey] = settings.url.trim()
            }
        }
    }

    private val cipher = KeystoreCipher(ALIAS)

    private fun encrypt(plain: String): String = cipher.encrypt(plain)

    private fun decrypt(stored: String): String = cipher.decrypt(stored)

    private companion object {
        const val ALIAS = "perihel_ai_keys"
    }
}
