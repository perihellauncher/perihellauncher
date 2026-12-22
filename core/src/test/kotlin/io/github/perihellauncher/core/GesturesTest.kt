// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GesturesTest {
    private val chat = AppKey("com.chat", "com.chat.Main", 0)
    private val maps = AppKey("com.maps", "com.maps.Main", 0)
    private val work = AppKey("com.chat", "com.chat.Main", 10)

    @Test
    fun foldersOpenTheirFirstAppOnSwipeUpUnlessSwitchedOff() {
        val g = IconGestures.EMPTY
        assertEquals(GestureAction.FirstApp, g.resolve("f", Swipe.UP, isFolder = true))
        assertNull(g.resolve("f", Swipe.DOWN, isFolder = true))
        assertNull(g.resolve("a", Swipe.UP, isFolder = false))
        val off = g.with("f", Swipe.UP, GestureAction.Nothing)
        assertNull(off.resolve("f", Swipe.UP, isFolder = true))
        assertEquals(GestureAction.FirstApp, off.with("f", Swipe.UP, null).resolve("f", Swipe.UP, isFolder = true))
    }

    @Test
    fun savesAndReadsEveryKind() {
        val g = IconGestures.EMPTY
            .with("a1", Swipe.UP, GestureAction.Shortcut("new_chat", "New\tchat"))
            .with("a1", Swipe.DOWN, GestureAction.HiddenFolder(listOf(maps, work)))
            .with(IconGestures.dockTarget(chat), Swipe.SIDE, GestureAction.OpenApp(maps))
            .with("f1", Swipe.UP, GestureAction.Nothing)
            .with("f2", Swipe.DOWN, GestureAction.FirstApp)
        val back = IconGestures.parse(g.serialize())
        assertEquals(GestureAction.Shortcut("new_chat", "New chat"), back.of("a1")[Swipe.UP])
        assertEquals(GestureAction.HiddenFolder(listOf(maps, work)), back.of("a1")[Swipe.DOWN])
        assertEquals(GestureAction.OpenApp(maps), back.of("dock:" + chat.serialize())[Swipe.SIDE])
        assertEquals(GestureAction.Nothing, back.of("f1")[Swipe.UP])
        assertEquals(GestureAction.FirstApp, back.of("f2")[Swipe.DOWN])
        assertEquals(g.serialize(), back.serialize())
    }

    @Test
    fun skipsLinesItCannotRead() {
        val g = IconGestures.parse("a\tUP\tapp\tbroken\nb\tLEFT\tfirst\nc\tUP\tmystery\nd\tDOWN\tfirst\n\n")
        assertEquals(mapOf(Swipe.DOWN to GestureAction.FirstApp), g.of("d"))
        assertEquals(IconGestures.EMPTY, IconGestures.parse(null))
    }

    @Test
    fun forgetsRemovedIconsAndUninstalledApps() {
        val g = IconGestures.EMPTY
            .with("gone", Swipe.UP, GestureAction.FirstApp)
            .with("a", Swipe.UP, GestureAction.OpenApp(maps))
            .with("a", Swipe.DOWN, GestureAction.HiddenFolder(listOf(maps, chat)))
            .with("b", Swipe.UP, GestureAction.HiddenFolder(listOf(maps)))
            .keepOnly(setOf("a", "b"), installed = setOf(chat))
        assertEquals(mapOf(Swipe.DOWN to GestureAction.HiddenFolder(listOf(chat))), g.of("a"))
        assertEquals(emptyMap(), g.of("b"))
        assertEquals(emptyMap(), g.of("gone"))
    }

    @Test
    fun followsAnIconToItsNewPlace() {
        val g = IconGestures.EMPTY.with("desk1", Swipe.UP, GestureAction.OpenApp(maps))
            .moved("desk1", IconGestures.dockTarget(chat))
        assertEquals(emptyMap(), g.of("desk1"))
        assertEquals(GestureAction.OpenApp(maps), g.of(IconGestures.dockTarget(chat))[Swipe.UP])
    }
}
