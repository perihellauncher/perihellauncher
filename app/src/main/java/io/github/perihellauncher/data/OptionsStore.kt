// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.UsageCounts
import io.github.perihellauncher.core.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val Context.optionsDataStore by preferencesDataStore(name = "options")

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

/** Light or dark: like the phone, or always one of them. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * How Perihel looks. Transparency is in percent (0 = solid); blur is 0 (off) to 100.
 * [accent] is used when [dynamicColor] (Material You) is off.
 */
data class ThemeOptions(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accent: Int = DEFAULT_ACCENT,
    val amoled: Boolean = false,
    val dockTransparency: Int = 12,
    val drawerTransparency: Int = 38,
    val panelTransparency: Int = 15,
    val blur: Int = 0,
) {
    companion object {
        const val DEFAULT_ACCENT: Int = 0xFF3F7FBF.toInt()
    }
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
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val accentKey = intPreferencesKey("accent")
    private val amoledKey = booleanPreferencesKey("amoled")
    private val dockTransparencyKey = intPreferencesKey("dock_transparency")
    private val drawerTransparencyKey = intPreferencesKey("drawer_transparency")
    private val panelTransparencyKey = intPreferencesKey("panel_transparency")
    private val blurKey = intPreferencesKey("blur")

    val theme: Flow<ThemeOptions> = store.data.map { prefs ->
        val defaults = ThemeOptions()
        ThemeOptions(
            mode = enumOr(prefs[themeModeKey], ThemeMode.SYSTEM),
            dynamicColor = prefs[dynamicColorKey] ?: defaults.dynamicColor,
            accent = prefs[accentKey] ?: defaults.accent,
            amoled = prefs[amoledKey] ?: defaults.amoled,
            dockTransparency = percent(prefs[dockTransparencyKey], defaults.dockTransparency),
            drawerTransparency = percent(prefs[drawerTransparencyKey], defaults.drawerTransparency),
            panelTransparency = percent(prefs[panelTransparencyKey], defaults.panelTransparency),
            blur = percent(prefs[blurKey], defaults.blur),
        )
    }.distinctUntilChanged()

    suspend fun setThemeMode(value: ThemeMode) = store.edit { it[themeModeKey] = value.name }
    suspend fun setDynamicColor(value: Boolean) = store.edit { it[dynamicColorKey] = value }
    suspend fun setAccent(value: Int) = store.edit { it[accentKey] = value }
    suspend fun setAmoled(value: Boolean) = store.edit { it[amoledKey] = value }
    suspend fun setDockTransparency(value: Int) = store.edit { it[dockTransparencyKey] = value.coerceIn(0, 100) }
    suspend fun setDrawerTransparency(value: Int) = store.edit { it[drawerTransparencyKey] = value.coerceIn(0, 100) }
    suspend fun setPanelTransparency(value: Int) = store.edit { it[panelTransparencyKey] = value.coerceIn(0, 100) }
    suspend fun setBlur(value: Int) = store.edit { it[blurKey] = value.coerceIn(0, 100) }

    private fun percent(value: Int?, default: Int) = (value ?: default).coerceIn(0, 100)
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
