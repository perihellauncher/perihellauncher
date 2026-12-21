// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.UsageCounts
import io.github.perihellauncher.core.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.optionsDataStore by preferencesDataStore(name = "options")

/** How a notification badge looks. */
enum class BadgeStyle { DOT, COUNT }

/** Which corner of the icon the badge sits in. */
enum class BadgeCorner { TOP_END, TOP_START, BOTTOM_END, BOTTOM_START }

/** The badge options together. */
data class BadgeOptions(
    val enabled: Boolean = false,
    val style: BadgeStyle = BadgeStyle.DOT,
    val corner: BadgeCorner = BadgeCorner.TOP_END,
)

/** What the left page shows, top to bottom. */
enum class LeftLayout(val showContacts: Boolean, val showApps: Boolean, val appsFirst: Boolean) {
    CONTACTS_FIRST(showContacts = true, showApps = true, appsFirst = false),
    APPS_FIRST(showContacts = true, showApps = true, appsFirst = true),
    CONTACTS_ONLY(showContacts = true, showApps = false, appsFirst = false),
    APPS_ONLY(showContacts = false, showApps = true, appsFirst = true),
}

/** Which sources the search looks in. Contacts and messages are off until the user turns them on. */
data class SearchSources(val apps: Boolean = true, val contacts: Boolean = false, val messages: Boolean = false)

/**
 * The search, badge and left page options, and how often each app is opened.
 * Shared by the launcher and the settings screen.
 */
class OptionsStore(context: Context) {
    private val store = context.applicationContext.optionsDataStore
    private val searchAppsKey = booleanPreferencesKey("search_apps")
    private val searchContactsKey = booleanPreferencesKey("search_contacts")
    private val searchMessagesKey = booleanPreferencesKey("search_messages")
    private val badgesKey = booleanPreferencesKey("badges")
    private val badgeStyleKey = stringPreferencesKey("badge_style")
    private val badgeCornerKey = stringPreferencesKey("badge_corner")
    private val usageKey = stringPreferencesKey("usage")
    private val leftLayoutKey = stringPreferencesKey("left_layout")

    val searchSources: Flow<SearchSources> = store.data.map {
        SearchSources(
            apps = it[searchAppsKey] ?: true,
            contacts = it[searchContactsKey] ?: false,
            messages = it[searchMessagesKey] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun setSearchApps(value: Boolean) = store.edit { it[searchAppsKey] = value }
    suspend fun setSearchContacts(value: Boolean) = store.edit { it[searchContactsKey] = value }
    suspend fun setSearchMessages(value: Boolean) = store.edit { it[searchMessagesKey] = value }

    val badges: Flow<BadgeOptions> = store.data.map { prefs ->
        BadgeOptions(
            enabled = prefs[badgesKey] ?: false,
            style = enumOr(prefs[badgeStyleKey], BadgeStyle.DOT),
            corner = enumOr(prefs[badgeCornerKey], BadgeCorner.TOP_END),
        )
    }.distinctUntilChanged()

    suspend fun setBadges(value: Boolean) = store.edit { it[badgesKey] = value }
    suspend fun setBadgeStyle(value: BadgeStyle) = store.edit { it[badgeStyleKey] = value.name }
    suspend fun setBadgeCorner(value: BadgeCorner) = store.edit { it[badgeCornerKey] = value.name }

    val leftLayout: Flow<LeftLayout> = store.data.map { enumOr(it[leftLayoutKey], LeftLayout.CONTACTS_FIRST) }.distinctUntilChanged()

    suspend fun setLeftLayout(value: LeftLayout) = store.edit { it[leftLayoutKey] = value.name }

    val usage: Flow<UsageCounts> = store.data.map { UsageCounts.parse(it[usageKey]) }.distinctUntilChanged()

    suspend fun recordLaunch(key: AppKey) {
        store.edit { prefs -> prefs[usageKey] = UsageCounts.parse(prefs[usageKey]).withLaunch(key).serialize() }
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
