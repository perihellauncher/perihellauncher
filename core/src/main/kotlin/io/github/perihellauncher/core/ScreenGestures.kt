// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** Gestures on the empty background of the middle screen and the desktops. */
enum class ScreenGesture { DOUBLE_TAP, PINCH, TWO_FINGERS_DOWN, TWO_FINGERS_UP }

/** What a screen gesture does. */
sealed interface ScreenAction {
    data object Nothing : ScreenAction
    data object Notifications : ScreenAction
    data object QuickSettings : ScreenAction
    data object Search : ScreenAction
    data object Drawer : ScreenAction
    data object Settings : ScreenAction

    /** Locks the screen; only in the full edition, through its accessibility service. */
    data object LockScreen : ScreenAction

    /** Shows the wallpaper without blur and dim for a moment. */
    data object SharpWallpaper : ScreenAction
    data class OpenApp(val key: AppKey) : ScreenAction
}

/** What swiping up or down over the dock does. */
enum class DockSwipe { OFF, BRIGHTNESS, VOLUME, LAST_DESKTOP }

/**
 * The action chosen for every screen gesture. Gestures that were never set use [DEFAULTS]:
 * two fingers down opens Quick Settings, a double tap shows the wallpaper sharp (which only
 * does something with a blurred or dimmed wallpaper), the others do nothing.
 */
class ScreenGestures(private val set: Map<ScreenGesture, ScreenAction> = emptyMap()) {

    fun action(gesture: ScreenGesture): ScreenAction = set[gesture] ?: DEFAULTS[gesture] ?: ScreenAction.Nothing

    fun with(gesture: ScreenGesture, action: ScreenAction): ScreenGestures = ScreenGestures(set + (gesture to action))

    /**
     * The gestures that do something. Without [lockAllowed] (the standard edition)
     * a saved screen lock does nothing; without [sharpAllowed] (a wallpaper that is neither
     * blurred nor dimmed) showing it sharp does nothing either.
     */
    fun active(lockAllowed: Boolean, sharpAllowed: Boolean = false): Map<ScreenGesture, ScreenAction> = ScreenGesture.entries
        .associateWith { action(it) }
        .filterValues {
            it != ScreenAction.Nothing &&
                (lockAllowed || it != ScreenAction.LockScreen) &&
                (sharpAllowed || it != ScreenAction.SharpWallpaper)
        }

    /** An app that is no longer installed is forgotten, so its gesture falls back to its default. */
    fun keepOnly(installed: Set<AppKey>): ScreenGestures {
        val kept = set.filterValues { it !is ScreenAction.OpenApp || it.key in installed }
        return if (kept == set) this else ScreenGestures(kept)
    }

    /** One line per gesture: name, tab, action (and the app for [ScreenAction.OpenApp]). */
    fun serialize(): String = set.toSortedMap().entries.joinToString("\n") { (gesture, action) ->
        val value = when (action) {
            is ScreenAction.OpenApp -> "app\t" + action.key.serialize()
            else -> NAMES.entries.first { it.value == action }.key
        }
        gesture.name + "\t" + value
    }

    override fun equals(other: Any?): Boolean = other is ScreenGestures && other.set == set
    override fun hashCode(): Int = set.hashCode()

    companion object {
        val DEFAULTS: Map<ScreenGesture, ScreenAction> = mapOf(
            ScreenGesture.TWO_FINGERS_DOWN to ScreenAction.QuickSettings,
            ScreenGesture.DOUBLE_TAP to ScreenAction.SharpWallpaper,
        )

        private val NAMES: Map<String, ScreenAction> = mapOf(
            "nothing" to ScreenAction.Nothing,
            "notifications" to ScreenAction.Notifications,
            "quick_settings" to ScreenAction.QuickSettings,
            "search" to ScreenAction.Search,
            "drawer" to ScreenAction.Drawer,
            "settings" to ScreenAction.Settings,
            "lock" to ScreenAction.LockScreen,
            "sharp_wallpaper" to ScreenAction.SharpWallpaper,
        )

        /** Reads [serialize] output; lines that cannot be read are skipped. */
        fun parse(text: String?): ScreenGestures {
            if (text.isNullOrBlank()) return ScreenGestures()
            val set = mutableMapOf<ScreenGesture, ScreenAction>()
            text.lineSequence().forEach { line ->
                val f = line.split('\t')
                val gesture = ScreenGesture.entries.firstOrNull { it.name == f[0] } ?: return@forEach
                val action = when (val kind = f.getOrNull(1)) {
                    "app" -> f.getOrNull(2)?.let(AppKey::parse)?.let { ScreenAction.OpenApp(it) }
                    else -> NAMES[kind]
                } ?: return@forEach
                set[gesture] = action
            }
            return ScreenGestures(set)
        }
    }
}
