// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenPositionTest {
    private val a = AppKey("a", "A", 0)
    private val b = AppKey("b", "B", 0)
    private val c = AppKey("c", "C", 0)
    private val d = AppKey("d", "D", 0)

    @Test
    fun positionFollowsTheScreen() {
        assertEquals(ScreenPosition.PORTRAIT, ScreenPosition.of(411, 891, 411))
        assertEquals(ScreenPosition.LANDSCAPE, ScreenPosition.of(891, 411, 411))
        assertEquals(ScreenPosition.UNFOLDED, ScreenPosition.of(673, 841, 673))
        assertEquals(ScreenPosition.UNFOLDED, ScreenPosition.of(1280, 800, 800))
    }

    @Test
    fun otherPositionKeepsItsSpotsButTakesTheContent() {
        val portrait = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(0, Cell(1, 0), b, "2", "F")
        val land = portrait.withGrid(6, 4).withMoved("2", 0, Cell(5, 3), "F")
        // Portrait: b leaves, c arrives, a and the new c make a folder.
        val after = portrait.withRemoved("2").withAppDropped(0, Cell(0, 0), c, "3", "Folder")
        val synced = land.withContentOf(after)
        assertNull(synced.item("2"))
        val folder = synced.pages[0].items.filterIsInstance<DesktopItem.Folder>().single()
        assertEquals(Cell(0, 0), folder.cell)
        assertEquals(listOf(a, c), folder.apps)
        assertEquals(6, synced.columns)
    }

    @Test
    fun newItemGoesToItsSpotOrTheFirstFreeOne() {
        val portrait = DesktopLayout().withAppDropped(0, Cell(0, 0), a, "1", "F")
        val land = portrait.withGrid(6, 4).withMoved("1", 0, Cell(3, 1), "F")
        val after = portrait.withAppDropped(0, Cell(3, 1), b, "2", "F").withAppDropped(0, Cell(0, 5), c, "3", "F")
        val synced = land.withContentOf(after)
        // (3,1) is taken by a here: b goes to the first free spot; (0,5) is outside the grid.
        assertEquals(Cell(0, 0), synced.item("2")?.second?.cell)
        assertEquals(Cell(1, 0), synced.item("3")?.second?.cell)
        val widget = after.withWidget(0, DesktopItem.Widget("w", Cell(0, 2), 4, 2, WidgetKind.Clock))
        val withWidget = synced.withContentOf(widget)
        val placed = withWidget.item("w")!!.second
        assertTrue(withWidget.fits(placed.cell, placed.width, placed.height))
    }

    @Test
    fun dockKeepsItsOrderAndTakesNewApps() {
        val portrait = DockLayout.of(DockPage(listOf(a, b, c), 7))
        val land = portrait.rechunked(4).let { DockLayout(listOf(it.pages[0].withMoved(2, 0))) }
        assertEquals(listOf(c, a, b), land.apps)
        val synced = land.withContentOf(DockLayout.of(DockPage(listOf(a, c, d), 7)))
        assertEquals(listOf(c, a, d), synced.apps)
        val full = DockLayout.of(DockPage(listOf(a, b, c, d), 4)).withContentOf(DockLayout.of(DockPage(listOf(a, b, c, d, AppKey("e", "E", 0)), 7)))
        assertEquals(2, full.pages.size)
    }

    @Test
    fun rechunkKeepsTheOrder() {
        val dock = DockLayout(listOf(DockPage(listOf(a, b, c), 7), DockPage(listOf(d), 7)))
        val small = dock.rechunked(4)
        assertEquals(listOf(a, b, c, d), small.apps)
        assertEquals(4, small.slots)
        assertEquals(1, small.pages.size)
    }
}
