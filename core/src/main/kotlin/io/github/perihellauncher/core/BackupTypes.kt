// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * The kind of value every setting in a backup must have. Settings are read back by name only, so
 * a value of another kind (a damaged or hand-made file) would stop Perihel at every start.
 * A new setting that is not text belongs in this list; see BackupTypesTest.
 */
object BackupTypes {
    const val BOOLEAN = "b"
    const val INT = "i"
    const val LONG = "l"
    const val FLOAT = "f"
    const val TEXT = "s"
    const val TEXT_SET = "ss"

    private val types: Map<String, Map<String, Set<String>>> = mapOf(
        "dock" to mapOf(
            BOOLEAN to setOf("drawer_button", "endless", "left", "mirror"),
            INT to setOf("slots"),
        ),
        "desktop" to mapOf(BOOLEAN to setOf("endless")),
        "drawer" to mapOf(
            BOOLEAN to setOf("show_unsorted", "show_all", "open_on_last_tab", "scroll_haptics", "reachable", "folders_locked"),
            INT to setOf("columns"),
            TEXT_SET to setOf("known_apps"),
        ),
        "gestures" to mapOf(BOOLEAN to setOf("dots", "layout_locked")),
        "options" to mapOf(
            BOOLEAN to setOf(
                "search_apps", "search_contacts", "search_messages", "search_shortcuts", "search_settings", "search_calendar",
                "search_files", "search_calculator", "search_currency", "search_recent", "search_auto_open", "badges",
                "dynamic_color", "accent_wallpaper", "amoled", "icon_reshape_legacy", "icon_shape_packs", "icon_shadow",
                "icon_wiggle", "allow_rotation", "widget_lock_badge",
            ),
            INT to setOf("accent", "dock_transparency", "drawer_transparency", "panel_transparency", "blur", "icon_corner", "font_label_size"),
        ),
        "wallpaper" to mapOf(
            BOOLEAN to setOf("sun_enabled", "sun_wifi_only", "sun_lock_screen", "moon_south_up", "sky_by_clock", "sun_last_failed", "wall_applied_day"),
            INT to setOf(
                "sun_hours", "sky_day_start", "sky_night_start", "wall_accent", "wall_folder_skip", "lock_folder_skip",
                "wall_blur", "wall_dim", "wall_lock_blur", "wall_lock_dim",
            ),
            LONG to setOf(
                "sun_last_time", "wall_applied_hour", "wall_photo_time", "lock_photo_time", "wall_shown_day", "lock_shown_day",
            ),
            FLOAT to setOf(
                "sun_zoom", "moon_zoom", "wall_photo_x", "wall_photo_y", "lock_zoom", "lock_moon_zoom", "lock_photo_x", "lock_photo_y",
            ),
        ),
    )

    /** The kind [key] of [store] has; the same in every screen position. Everything not listed is text. */
    fun expected(store: String, key: String): String {
        val suffix = ScreenPosition.entries.map { it.suffix }.firstOrNull { it.isNotEmpty() && key.endsWith(it) }.orEmpty()
        val base = key.removeSuffix(suffix)
        return types[store].orEmpty().entries.firstOrNull { base in it.value }?.key ?: TEXT
    }
}
