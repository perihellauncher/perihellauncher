// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenGesturesTest {
    private val maps = AppKey("com.maps", "com.maps.Main", 0)

    @Test
    fun twoFingersDownOpensQuickSettingsByDefault() {
        val g = ScreenGestures()
        assertEquals(ScreenAction.QuickSettings, g.action(ScreenGesture.TWO_FINGERS_DOWN))
        assertEquals(ScreenAction.SharpWallpaper, g.action(ScreenGesture.DOUBLE_TAP))
        assertEquals(mapOf(ScreenGesture.TWO_FINGERS_DOWN to ScreenAction.QuickSettings), g.active(lockAllowed = false))
        val off = g.with(ScreenGesture.TWO_FINGERS_DOWN, ScreenAction.Nothing)
        assertEquals(emptyMap(), off.active(lockAllowed = true))
    }

    @Test
    fun sharpWallpaperOnlyWithEffects() {
        val g = ScreenGestures()
        assertEquals(null, g.active(lockAllowed = true)[ScreenGesture.DOUBLE_TAP])
        assertEquals(ScreenAction.SharpWallpaper, g.active(lockAllowed = true, sharpAllowed = true)[ScreenGesture.DOUBLE_TAP])
        val parsed = ScreenGestures.parse(g.with(ScreenGesture.PINCH, ScreenAction.SharpWallpaper).serialize())
        assertEquals(ScreenAction.SharpWallpaper, parsed.action(ScreenGesture.PINCH))
    }

    @Test
    fun lockOnlyCountsWhereItIsAllowed() {
        val g = ScreenGestures().with(ScreenGesture.DOUBLE_TAP, ScreenAction.LockScreen)
        assertEquals(ScreenAction.LockScreen, g.active(lockAllowed = true)[ScreenGesture.DOUBLE_TAP])
        assertEquals(null, g.active(lockAllowed = false)[ScreenGesture.DOUBLE_TAP])
    }

    @Test
    fun savesAndReads() {
        val g = ScreenGestures()
            .with(ScreenGesture.DOUBLE_TAP, ScreenAction.LockScreen)
            .with(ScreenGesture.PINCH, ScreenAction.Settings)
            .with(ScreenGesture.TWO_FINGERS_UP, ScreenAction.OpenApp(maps))
            .with(ScreenGesture.TWO_FINGERS_DOWN, ScreenAction.Nothing)
        assertEquals(g, ScreenGestures.parse(g.serialize()))
        assertEquals(ScreenGestures(), ScreenGestures.parse("BOGUS\tlock\nPINCH\tmystery\nDOUBLE_TAP\tapp\tbad"))
    }

    @Test
    fun forgetsUninstalledApps() {
        val g = ScreenGestures().with(ScreenGesture.TWO_FINGERS_UP, ScreenAction.OpenApp(maps)).keepOnly(emptySet())
        assertEquals(ScreenAction.Nothing, g.action(ScreenGesture.TWO_FINGERS_UP))
    }
}
