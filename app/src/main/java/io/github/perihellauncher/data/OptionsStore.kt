// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.core.AppIconSizes
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.AppKeyList
import io.github.perihellauncher.core.IconChoice
import io.github.perihellauncher.core.IconChoices
import io.github.perihellauncher.core.FontChoice
import io.github.perihellauncher.core.FontSetup
import io.github.perihellauncher.core.FontWeightChoice
import io.github.perihellauncher.core.IconLook
import io.github.perihellauncher.core.IconPlace
import io.github.perihellauncher.core.IconShape
import io.github.perihellauncher.core.LeftPageSetup
import io.github.perihellauncher.core.UsageCounts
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

/** Light or dark: like the phone, or always one of them. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * How Perihel looks. Transparency is in percent (0 = solid); blur is 0 (off) to 100.
 * [accent] is used when [dynamicColor] (Material You) is off, unless [accentFromWallpaper]
 * takes the main colour of the wallpaper instead.
 */
data class ThemeOptions(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accent: Int = DEFAULT_ACCENT,
    val accentFromWallpaper: Boolean = false,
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

/**
 * Which sources the search looks in. The ones that need a permission (contacts, messages,
 * calendar, files) are off until the user turns them on.
 */
data class SearchSources(
    val apps: Boolean = true,
    val contacts: Boolean = false,
    val messages: Boolean = false,
    val shortcuts: Boolean = true,
    val settings: Boolean = true,
    val calendar: Boolean = false,
    val files: Boolean = false,
    /** Sums and units in the search bar. */
    val calculator: Boolean = true,
    /** Money with the daily rates of the European Central Bank: full edition only. */
    val currency: Boolean = false,
    /** The apps last opened from the search, while nothing is typed. */
    val recent: Boolean = true,
    /** Opens the only app left without a tap. */
    val autoOpen: Boolean = false,
)

/**
 * The search, badge and left page options, and how often each app is opened.
 * Shared by the launcher and the settings screen.
 */
class OptionsStore(context: Context) {
    private val store = context.applicationContext.optionsDataStore
    private val searchAppsKey = booleanPreferencesKey("search_apps")
    private val searchContactsKey = booleanPreferencesKey("search_contacts")
    private val searchMessagesKey = booleanPreferencesKey("search_messages")
    private val searchShortcutsKey = booleanPreferencesKey("search_shortcuts")
    private val searchSettingsKey = booleanPreferencesKey("search_settings")
    private val searchCalendarKey = booleanPreferencesKey("search_calendar")
    private val searchFilesKey = booleanPreferencesKey("search_files")
    private val searchCalculatorKey = booleanPreferencesKey("search_calculator")
    private val searchCurrencyKey = booleanPreferencesKey("search_currency")
    private val searchRecentKey = booleanPreferencesKey("search_recent")
    private val searchAutoOpenKey = booleanPreferencesKey("search_auto_open")
    private val badgesKey = booleanPreferencesKey("badges")
    private val badgeStyleKey = stringPreferencesKey("badge_style")
    private val badgeCornerKey = stringPreferencesKey("badge_corner")
    private val usageKey = stringPreferencesKey("usage")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val accentKey = intPreferencesKey("accent")
    private val accentWallpaperKey = booleanPreferencesKey("accent_wallpaper")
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
            accentFromWallpaper = prefs[accentWallpaperKey] ?: defaults.accentFromWallpaper,
            amoled = prefs[amoledKey] ?: defaults.amoled,
            dockTransparency = percent(prefs[dockTransparencyKey], defaults.dockTransparency),
            drawerTransparency = percent(prefs[drawerTransparencyKey], defaults.drawerTransparency),
            panelTransparency = percent(prefs[panelTransparencyKey], defaults.panelTransparency),
            blur = percent(prefs[blurKey], defaults.blur),
        )
    }.distinctUntilChanged()

    suspend fun setThemeMode(value: ThemeMode) = store.edit { it[themeModeKey] = value.name }
    suspend fun setDynamicColor(value: Boolean) = store.edit { it[dynamicColorKey] = value }
    suspend fun setAccent(value: Int) = store.edit {
        it[accentKey] = value
        it[accentWallpaperKey] = false
    }
    suspend fun setAccentFromWallpaper(value: Boolean) = store.edit { it[accentWallpaperKey] = value }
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
            shortcuts = it[searchShortcutsKey] ?: true,
            settings = it[searchSettingsKey] ?: true,
            calendar = it[searchCalendarKey] ?: false,
            files = it[searchFilesKey] ?: false,
            calculator = it[searchCalculatorKey] ?: true,
            currency = it[searchCurrencyKey] ?: false,
            recent = it[searchRecentKey] ?: true,
            autoOpen = it[searchAutoOpenKey] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun setSearchApps(value: Boolean) = store.edit { it[searchAppsKey] = value }
    suspend fun setSearchContacts(value: Boolean) = store.edit { it[searchContactsKey] = value }
    suspend fun setSearchMessages(value: Boolean) = store.edit { it[searchMessagesKey] = value }
    suspend fun setSearchShortcuts(value: Boolean) = store.edit { it[searchShortcutsKey] = value }
    suspend fun setSearchSettings(value: Boolean) = store.edit { it[searchSettingsKey] = value }
    suspend fun setSearchCalendar(value: Boolean) = store.edit { it[searchCalendarKey] = value }
    suspend fun setSearchFiles(value: Boolean) = store.edit { it[searchFilesKey] = value }
    suspend fun setSearchCalculator(value: Boolean) = store.edit { it[searchCalculatorKey] = value }
    suspend fun setSearchCurrency(value: Boolean) = store.edit { it[searchCurrencyKey] = value }
    suspend fun setSearchRecent(value: Boolean) = store.edit { it[searchRecentKey] = value }
    suspend fun setSearchAutoOpen(value: Boolean) = store.edit { it[searchAutoOpenKey] = value }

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

    private val iconPackKey = stringPreferencesKey("icon_pack")
    private val iconChoicesKey = stringPreferencesKey("icon_choices")

    /** The icon pack's package, or null for the apps' own icons. */
    val iconPack: Flow<String?> = store.data.map { it[iconPackKey]?.takeIf(String::isNotEmpty) }.distinctUntilChanged()

    suspend fun setIconPack(packageName: String?) = store.edit {
        if (packageName == null) it.remove(iconPackKey) else it[iconPackKey] = packageName
    }

    val iconChoices: Flow<IconChoices> = store.data.map { IconChoices.parse(it[iconChoicesKey]) }.distinctUntilChanged()

    /** The icon for one app; null follows the icon pack again. */
    suspend fun setIconChoice(key: AppKey, choice: IconChoice?) = store.edit { prefs ->
        prefs[iconChoicesKey] = IconChoices.parse(prefs[iconChoicesKey]).with(key, choice).serialize()
    }

    private val iconShapeKey = stringPreferencesKey("icon_shape")
    private val iconCornerKey = intPreferencesKey("icon_corner")
    private val iconLegacyKey = booleanPreferencesKey("icon_reshape_legacy")
    private val iconShapePacksKey = booleanPreferencesKey("icon_shape_packs")
    private val iconShadowKey = booleanPreferencesKey("icon_shadow")
    private val iconWiggleKey = booleanPreferencesKey("icon_wiggle")
    private val iconSizesKey = stringPreferencesKey("icon_sizes")
    private val appIconSizesKey = stringPreferencesKey("app_icon_sizes")

    /** Icon shape, sizes per place, shadow and the rest of the Icons settings. */
    val iconLook: Flow<IconLook> = store.data.map { prefs ->
        val defaults = IconLook()
        IconLook(
            shape = enumOr(prefs[iconShapeKey], defaults.shape),
            corner = (prefs[iconCornerKey] ?: defaults.corner).coerceIn(0, 100),
            reshapeLegacy = prefs[iconLegacyKey] ?: defaults.reshapeLegacy,
            shapePacks = prefs[iconShapePacksKey] ?: defaults.shapePacks,
            shadow = prefs[iconShadowKey] ?: defaults.shadow,
            wiggle = prefs[iconWiggleKey] ?: defaults.wiggle,
            sizes = IconLook.parseSizes(prefs[iconSizesKey]),
        )
    }.distinctUntilChanged()

    suspend fun setIconShape(value: IconShape) = store.edit { it[iconShapeKey] = value.name }
    suspend fun setIconCorner(value: Int) = store.edit { it[iconCornerKey] = value.coerceIn(0, 100) }
    suspend fun setIconReshapeLegacy(value: Boolean) = store.edit { it[iconLegacyKey] = value }
    suspend fun setIconShapePacks(value: Boolean) = store.edit { it[iconShapePacksKey] = value }
    suspend fun setIconShadow(value: Boolean) = store.edit { it[iconShadowKey] = value }
    suspend fun setIconWiggle(value: Boolean) = store.edit { it[iconWiggleKey] = value }
    suspend fun setIconSize(place: IconPlace, percent: Int) = store.edit { prefs ->
        val sizes = IconLook(sizes = IconLook.parseSizes(prefs[iconSizesKey])).withSize(place, percent).sizes
        prefs[iconSizesKey] = IconLook.serializeSizes(sizes)
    }

    /** The size of single icons, on top of the size of their place. */
    val appIconSizes: Flow<AppIconSizes> = store.data.map { AppIconSizes.parse(it[appIconSizesKey]) }.distinctUntilChanged()

    suspend fun setAppIconSize(key: AppKey, percent: Int) = store.edit { prefs ->
        prefs[appIconSizesKey] = AppIconSizes.parse(prefs[appIconSizesKey]).with(key, percent).serialize()
    }

    private val fontMainKey = stringPreferencesKey("font_main")
    private val fontClockKey = stringPreferencesKey("font_clock")
    private val fontLabelSizeKey = intPreferencesKey("font_label_size")
    private val fontLabelWeightKey = stringPreferencesKey("font_label_weight")
    private val fontClockWeightKey = stringPreferencesKey("font_clock_weight")

    /** The fonts of the launcher and the clock, with the size and weight of labels and clock. */
    val fontSetup: Flow<FontSetup> = store.data.map { prefs ->
        val defaults = FontSetup()
        FontSetup(
            main = FontChoice.parse(prefs[fontMainKey]) ?: defaults.main,
            clock = FontChoice.parse(prefs[fontClockKey]),
            labelSize = (prefs[fontLabelSizeKey] ?: defaults.labelSize).coerceIn(FontSetup.MIN_SIZE, FontSetup.MAX_SIZE),
            labelWeight = enumOr(prefs[fontLabelWeightKey], defaults.labelWeight),
            clockWeight = enumOr(prefs[fontClockWeightKey], defaults.clockWeight),
        )
    }.distinctUntilChanged()

    suspend fun setMainFont(value: FontChoice) = store.edit { it[fontMainKey] = value.serialize() }

    /** Null: the clock follows the main font. */
    suspend fun setClockFont(value: FontChoice?) = store.edit {
        if (value == null) it.remove(fontClockKey) else it[fontClockKey] = value.serialize()
    }

    suspend fun setLabelSize(value: Int) = store.edit { it[fontLabelSizeKey] = value.coerceIn(FontSetup.MIN_SIZE, FontSetup.MAX_SIZE) }
    suspend fun setLabelWeight(value: FontWeightChoice) = store.edit { it[fontLabelWeightKey] = value.name }
    suspend fun setClockWeight(value: FontWeightChoice) = store.edit { it[fontClockWeightKey] = value.name }

    private val leftSetupKey = stringPreferencesKey("left_setup")
    private val pinnedKey = stringPreferencesKey("pinned")
    private val usageHiddenKey = stringPreferencesKey("usage_hidden")

    /** The parts of the Quick page; before 0.5.7 this was one of four layouts ("left_layout"). */
    val leftSetup: Flow<LeftPageSetup> = store.data
        .map { LeftPageSetup.parse(it[leftSetupKey], legacy = it[leftLayoutKey]) }
        .distinctUntilChanged()

    suspend fun editLeftSetup(how: (LeftPageSetup) -> LeftPageSetup) = store.edit { prefs ->
        prefs[leftSetupKey] = how(LeftPageSetup.parse(prefs[leftSetupKey], legacy = prefs[leftLayoutKey])).serialize()
    }

    /** The apps pinned to the Quick page, in order. */
    val pinned: Flow<List<AppKey>> = store.data.map { AppKeyList.parse(it[pinnedKey]) }.distinctUntilChanged()

    suspend fun setPinned(key: AppKey, pinned: Boolean) = store.edit { prefs ->
        val now = AppKeyList.parse(prefs[pinnedKey])
        prefs[pinnedKey] = AppKeyList.serialize(if (pinned) now + key else now - key)
    }

    suspend fun movePinned(key: AppKey, index: Int) = store.edit { prefs ->
        prefs[pinnedKey] = AppKeyList.serialize(AppKeyList.moved(AppKeyList.parse(prefs[pinnedKey]), key, index))
    }

    /** Apps left out of the most used apps, until the counts are reset. */
    val usageHidden: Flow<Set<AppKey>> = store.data.map { AppKeyList.parse(it[usageHiddenKey]).toSet() }.distinctUntilChanged()

    suspend fun hideFromUsage(key: AppKey) = store.edit { prefs ->
        prefs[usageHiddenKey] = AppKeyList.serialize(AppKeyList.parse(prefs[usageHiddenKey]) + key)
    }

    /** Forgets how often each app was opened, and shows hidden apps again. */
    suspend fun resetUsage() = store.edit { prefs ->
        prefs.remove(usageKey)
        prefs.remove(usageHiddenKey)
    }

    val usage: Flow<UsageCounts> = store.data.map { UsageCounts.parse(it[usageKey]) }.distinctUntilChanged()

    suspend fun recordLaunch(key: AppKey) {
        store.edit { prefs -> prefs[usageKey] = UsageCounts.parse(prefs[usageKey]).withLaunch(key).serialize() }
    }

    private val rotateKey = booleanPreferencesKey("allow_rotation")

    /** The home screen turns with the phone (as Android's auto-rotate says); on by default. Off keeps it upright. */
    val allowRotation: Flow<Boolean> = store.data.map { it[rotateKey] ?: true }.distinctUntilChanged()

    suspend fun setAllowRotation(value: Boolean) = store.edit { it[rotateKey] = value }

    private val widgetLockBadgeKey = booleanPreferencesKey("widget_lock_badge")

    /** A small lock on widgets that ask for a confirmation; on by default. */
    val widgetLockBadge: Flow<Boolean> = store.data.map { it[widgetLockBadgeKey] ?: true }.distinctUntilChanged()

    suspend fun setWidgetLockBadge(value: Boolean) = store.edit { it[widgetLockBadgeKey] = value }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
