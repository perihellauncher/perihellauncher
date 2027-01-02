// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.annotation.StringRes
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.SettingSearch
import io.github.perihellauncher.core.TextNormalizer

/** One setting the search in the settings can find: its [title], what it says below it, and its page. */
internal class SettingEntry(val page: String, @StringRes val title: Int, @StringRes val summary: Int? = null)

/**
 * What the search in the settings knows. A new setting gets a line here, with the page it is on,
 * so that it can be found.
 */
internal object SettingsIndex {
    private val everywhere = listOf(
        SettingEntry(Page.THEME, R.string.settings_theme),
        SettingEntry(Page.THEME, R.string.theme_light),
        SettingEntry(Page.THEME, R.string.theme_dark),
        SettingEntry(Page.THEME, R.string.settings_amoled, R.string.settings_amoled_summary),
        SettingEntry(Page.THEME, R.string.settings_dynamic_color, R.string.settings_dynamic_color_summary),
        SettingEntry(Page.THEME, R.string.settings_accent),
        SettingEntry(Page.TRANSPARENCY, R.string.settings_transparency, R.string.settings_transparency_summary),
        SettingEntry(Page.TRANSPARENCY, R.string.settings_dock_transparency),
        SettingEntry(Page.TRANSPARENCY, R.string.settings_drawer_transparency),
        SettingEntry(Page.TRANSPARENCY, R.string.settings_panel_transparency),
        SettingEntry(Page.TRANSPARENCY, R.string.settings_blur, R.string.settings_blur_summary),
        SettingEntry(Page.ICONS, R.string.settings_icons, R.string.settings_icons_summary),
        SettingEntry(Page.ICONS, R.string.settings_icon_pack),
        SettingEntry(Page.ICONS, R.string.icons_shape),
        SettingEntry(Page.ICONS, R.string.icons_reshape_legacy, R.string.icons_reshape_legacy_summary),
        SettingEntry(Page.ICONS, R.string.icons_shape_packs, R.string.icons_shape_packs_summary),
        SettingEntry(Page.ICONS, R.string.icons_shadow, R.string.icons_shadow_summary),
        SettingEntry(Page.ICONS, R.string.icons_wiggle, R.string.icons_wiggle_summary),
        SettingEntry(Page.ICONS, R.string.icons_size, R.string.icons_size_summary),
        SettingEntry(Page.WALLPAPER, R.string.sun_title),
        SettingEntry(Page.WALLPAPER, R.string.moon_title),
        SettingEntry(Page.WALLPAPER, R.string.moon_south, R.string.moon_south_summary),
        SettingEntry(Page.WALLPAPER, R.string.wall_mode_photo),
        SettingEntry(Page.WALLPAPER, R.string.wall_mode_folder),
        SettingEntry(Page.WALLPAPER, R.string.wall_effects, R.string.wall_effects_summary),
        SettingEntry(Page.FONTS, R.string.settings_fonts, R.string.settings_fonts_summary),
        SettingEntry(Page.FONTS, R.string.fonts_import),
        SettingEntry(Page.FONTS, R.string.fonts_clock),
        SettingEntry(Page.FONTS, R.string.fonts_clock_weight),
        SettingEntry(Page.FONTS, R.string.fonts_label_size),
        SettingEntry(Page.FONTS, R.string.fonts_label_weight),
        SettingEntry(Page.HOME, R.string.settings_home, R.string.settings_home_summary),
        SettingEntry(Page.HOME, R.string.grid_desktops),
        SettingEntry(Page.HOME, R.string.setting_desktop_endless, R.string.setting_desktop_endless_summary),
        SettingEntry(Page.HOME, R.string.setting_layout_locked, R.string.setting_layout_locked_summary),
        SettingEntry(Page.HOME, R.string.setting_rotation, R.string.setting_rotation_summary),
        SettingEntry(Page.WIDGETS, R.string.settings_widgets, R.string.settings_widgets_summary),
        SettingEntry(Page.WIDGETS, R.string.setting_widget_overlap, R.string.setting_widget_overlap_summary),
        SettingEntry(Page.WIDGETS, R.string.setting_widget_lock_badge, R.string.setting_widget_lock_badge_summary),
        SettingEntry(Page.DOCK, R.string.settings_dock, R.string.settings_dock_summary),
        SettingEntry(Page.DOCK, R.string.grid_dock),
        SettingEntry(Page.DOCK, R.string.setting_dock_endless, R.string.setting_dock_endless_summary),
        SettingEntry(Page.DOCK, R.string.setting_dock_left, R.string.setting_dock_left_summary),
        SettingEntry(Page.DRAWER, R.string.settings_drawer, R.string.settings_drawer_summary),
        SettingEntry(Page.DRAWER, R.string.grid_drawer),
        SettingEntry(Page.TABS, R.string.settings_tabs, R.string.settings_tabs_summary),
        SettingEntry(Page.TABS, R.string.auto_tabs, R.string.auto_tabs_hint),
        SettingEntry(Page.DRAWER, R.string.settings_open_on),
        SettingEntry(Page.DRAWER, R.string.settings_show_unsorted, R.string.settings_show_unsorted_summary),
        SettingEntry(Page.DRAWER, R.string.settings_show_all, R.string.settings_show_all_summary),
        SettingEntry(Page.DRAWER, R.string.setting_drawer_folders_locked, R.string.setting_drawer_folders_locked_summary),
        SettingEntry(Page.DRAWER, R.string.setting_mirrored, R.string.setting_mirrored_summary),
        SettingEntry(Page.HIDDEN, R.string.settings_hidden, R.string.settings_hidden_info),
        SettingEntry(Page.SCROLLING, R.string.settings_scrolling, R.string.settings_scrolling_summary),
        SettingEntry(Page.SCROLLING, R.string.setting_drawer_reachable, R.string.setting_drawer_reachable_summary),
        SettingEntry(Page.SCROLLING, R.string.setting_scroll_haptics, R.string.setting_scroll_haptics_summary),
        SettingEntry(Page.SCROLLING, R.string.setting_scrub_focus, R.string.scrub_focus_dim_blur),
        SettingEntry(Page.QUICK, R.string.settings_left_page, R.string.settings_left_page_summary),
        SettingEntry(Page.QUICK, R.string.favourite_contacts),
        SettingEntry(Page.QUICK, R.string.pinned_apps),
        SettingEntry(Page.QUICK, R.string.most_used_apps),
        SettingEntry(Page.QUICK, R.string.reset_most_used, R.string.reset_most_used_summary),
        SettingEntry(Page.GESTURES, R.string.settings_gestures, R.string.settings_gestures_summary),
        SettingEntry(Page.GESTURES, R.string.screen_gesture_double_tap),
        SettingEntry(Page.GESTURES, R.string.screen_gesture_pinch),
        SettingEntry(Page.GESTURES, R.string.screen_gesture_two_down),
        SettingEntry(Page.GESTURES, R.string.screen_gesture_two_up),
        SettingEntry(Page.GESTURES, R.string.setting_dock_swipe),
        SettingEntry(Page.GESTURES, R.string.setting_clock_tap, R.string.clock_tap_app),
        SettingEntry(Page.GESTURES, R.string.setting_gesture_dots, R.string.setting_gesture_dots_summary),
        SettingEntry(Page.SEARCH, R.string.settings_search, R.string.settings_search_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_sources, R.string.settings_search_sources_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_apps, R.string.settings_search_apps_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_contacts, R.string.settings_search_contacts_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_shortcuts, R.string.settings_search_shortcuts_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_settings, R.string.settings_search_settings_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_calendar, R.string.settings_search_calendar_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_files, R.string.settings_search_files_summary),
        SettingEntry(Page.SEARCH_SUMS, R.string.settings_search_sums, R.string.settings_search_sums_summary),
        SettingEntry(Page.SEARCH_SUMS, R.string.settings_search_calculator, R.string.settings_search_calculator_summary),
        SettingEntry(Page.SEARCH, R.string.settings_search_auto_open, R.string.settings_search_auto_open_summary),
        SettingEntry(Page.SEARCH, R.string.settings_search_recent, R.string.settings_search_recent_summary),
        SettingEntry(Page.SEARCH, R.string.settings_search_recent_clear, R.string.settings_search_recent_clear_summary),
        SettingEntry(Page.BACKUP, R.string.settings_backup),
        SettingEntry(Page.BACKUP, R.string.backup_make, R.string.backup_make_summary),
        SettingEntry(Page.BACKUP, R.string.backup_restore, R.string.backup_restore_summary),
        SettingEntry(Page.BACKUP, R.string.auto_backup),
        SettingEntry(Page.ABOUT, R.string.settings_about),
        SettingEntry(Page.ABOUT, R.string.settings_default_home),
        SettingEntry(Page.ABOUT, R.string.settings_feedback, R.string.settings_feedback_summary),
        SettingEntry(Page.ABOUT, R.string.app_info),
    )

    /** What only the full edition has. */
    private val fullOnly = listOf(
        SettingEntry(Page.WALLPAPER, R.string.sun_wifi_only, R.string.sun_wifi_only_summary),
        SettingEntry(Page.SEARCH_SOURCES, R.string.settings_search_messages, R.string.settings_search_messages_summary),
        SettingEntry(Page.SEARCH_SUMS, R.string.settings_search_currency, R.string.settings_search_currency_summary),
        SettingEntry(Page.SEARCH, R.string.services_title, R.string.services_row_summary),
        SettingEntry(Page.BADGES, R.string.settings_badges, R.string.settings_badges_on_summary),
        SettingEntry(Page.BADGES, R.string.settings_badge_style),
        SettingEntry(Page.BADGES, R.string.settings_badge_corner),
    )

    val entries: List<SettingEntry> = if (BuildConfig.FULL_EDITION) everywhere + fullOnly else everywhere

    /**
     * The settings that match [query] in the search bar of the home screen, see [SettingSearch]:
     * fewer than [search] finds, because there they stand between the apps.
     */
    fun searchFromHome(query: String, text: (Int) -> String): List<SettingSearch.Found<SettingEntry>> =
        SettingSearch.find(entries, query, { text(it.title) }, { text(pageTitle(it.page)) }, { it.summary?.let(text) })

    /** Whether [page] is a page a search can open. */
    fun knows(page: String): Boolean = entries.any { it.page == page }

    /** The settings that have every word of [query]; those with a match in the title come first. */
    fun search(query: String, text: (Int) -> String): List<SettingEntry> {
        val words = TextNormalizer.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries.mapNotNull { entry ->
            val title = TextNormalizer.normalize(text(entry.title))
            val all = listOfNotNull(title, text(pageTitle(entry.page)), entry.summary?.let(text)).joinToString(" ")
            val haystack = TextNormalizer.normalize(all)
            when {
                words.all { it in title } -> 0 to entry
                words.all { it in haystack } -> 1 to entry
                else -> null
            }
        }.sortedBy { it.first }.map { it.second }
    }

    /** The name of a page, as shown below a setting that was found. */
    @StringRes
    fun pageTitle(page: String): Int = when (page) {
        Page.THEME -> R.string.settings_theme
        Page.TRANSPARENCY -> R.string.settings_transparency
        Page.ICONS -> R.string.settings_icons
        Page.WALLPAPER -> R.string.sun_title
        Page.FONTS -> R.string.settings_fonts
        Page.HOME -> R.string.settings_home
        Page.WIDGETS -> R.string.settings_widgets
        Page.DOCK -> R.string.settings_dock
        Page.DRAWER, Page.TABS, Page.HIDDEN -> R.string.settings_drawer
        Page.SCROLLING -> R.string.settings_scrolling
        Page.QUICK -> R.string.settings_left_page
        Page.GESTURES -> R.string.settings_gestures
        Page.SEARCH -> R.string.settings_search
        Page.SEARCH_SOURCES -> R.string.settings_search_sources
        Page.SEARCH_SUMS -> R.string.settings_search_sums
        Page.BADGES -> R.string.settings_badges
        Page.BACKUP -> R.string.settings_backup
        Page.ABOUT -> R.string.settings_about
        else -> R.string.settings_title
    }
}
