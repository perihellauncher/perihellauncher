// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.AppKeyList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Kept apart from the options, so a backup never carries it: what was searched, and the exchange rates. */
private val Context.searchMemoryDataStore by preferencesDataStore(name = "search_memory")

/** How much of each currency one euro buys, on [date] (as the bank writes it: 2026-12-29). */
data class ExchangeRates(val date: String, val rates: Map<String, Double>)

/**
 * The apps last opened from the search (only on this phone), and the daily exchange rates
 * of the European Central Bank for the full edition.
 */
class SearchMemory(context: Context) {
    private val store = context.applicationContext.searchMemoryDataStore
    private val recentKey = stringPreferencesKey("recent")
    private val ratesKey = stringPreferencesKey("rates")
    private val ratesDateKey = stringPreferencesKey("rates_date")
    private val ratesFetchedKey = longPreferencesKey("rates_fetched")

    /** Newest first. */
    val recent: Flow<List<AppKey>> = store.data.map { AppKeyList.parse(it[recentKey]) }.distinctUntilChanged()

    suspend fun remember(key: AppKey) = store.edit {
        val list = listOf(key) + AppKeyList.parse(it[recentKey]).filter { k -> k != key }
        it[recentKey] = AppKeyList.serialize(list.take(RECENT_KEPT))
    }

    suspend fun clearRecent() = store.edit { it.remove(recentKey) }

    val rates: Flow<ExchangeRates?> = store.data.map { prefs ->
        val text = prefs[ratesKey] ?: return@map null
        val rates = text.split(';').mapNotNull { pair ->
            val (code, rate) = pair.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            rate.toDoubleOrNull()?.takeIf { it > 0 }?.let { code to it }
        }.toMap()
        ExchangeRates(prefs[ratesDateKey].orEmpty(), rates).takeIf { rates.isNotEmpty() }
    }.distinctUntilChanged()

    /**
     * Fetches today's rates when the last ones are older than [MAX_AGE_MS], or always with
     * [force]. Full edition only: the standard edition has no internet. Failing is quiet;
     * the old rates stay.
     */
    suspend fun refreshRates(force: Boolean = false) {
        if (!BuildConfig.FULL_EDITION) return
        val fetched = store.data.first()[ratesFetchedKey] ?: 0L
        if (!force && System.currentTimeMillis() - fetched < MAX_AGE_MS) return
        val xml = withContext(Dispatchers.IO) { runCatching { download() }.getOrNull() } ?: return
        val date = Regex("time=['\"](\\d{4}-\\d{2}-\\d{2})['\"]").find(xml)?.groupValues?.get(1) ?: return
        val rates = Regex("currency=['\"]([A-Z]{3})['\"]\\s+rate=['\"]([0-9.]+)['\"]").findAll(xml)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        if (rates.isEmpty()) return
        store.edit {
            it[ratesKey] = rates.joinToString(";") { (code, rate) -> "$code=$rate" }
            it[ratesDateKey] = date
            it[ratesFetchedKey] = System.currentTimeMillis()
        }
    }

    private fun download(): String {
        val connection = URL(RATES_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "Perihel-Launcher")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val RECENT_KEPT = 5
        const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
        const val RATES_URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
    }
}
