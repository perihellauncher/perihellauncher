// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetLayoutTest {
    private val a = AppKey("a", "A", 0)
    private fun widget(id: String, cell: Cell, w: Int, h: Int, kind: WidgetKind = WidgetKind.Clock) =
        DesktopItem.Widget(id, cell, w, h, kind)

    @Test
    fun widgetTakesItsArea() {
        val layout = DesktopLayout().withWidget(0, widget("w", Cell(0, 0), 4, 2))
        assertEquals("w", layout.itemCovering(0, Cell(3, 1))?.id)
        assertNull(layout.itemCovering(0, Cell(0, 2)))
        assertEquals(Cell(0, 2), layout.firstFreeCell(0))
    }

    @Test
    fun appDroppedOnWidgetDoesNotLand() {
        val layout = DesktopLayout().withWidget(0, widget("w", Cell(0, 0), 2, 2))
        assertEquals(layout, layout.withAppDropped(0, Cell(1, 1), a, "x", "Folder"))
    }

    @Test
    fun movedAppOnWidgetStaysWhereItWas() {
        val layout = DesktopLayout()
            .withWidget(0, widget("w", Cell(0, 0), 2, 2))
            .withAppDropped(0, Cell(3, 3), a, "x", "Folder")
        assertEquals(layout, layout.withMoved("x", 0, Cell(1, 1), "Folder"))
    }

    @Test
    fun takenAreaMovesWidgetToAFreeOne() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "x", "Folder")
            .withWidget(0, widget("w", Cell(0, 0), 2, 2))
        val w = layout.item("w")!!.second
        assertEquals(Cell(1, 0), w.cell)
    }

    @Test
    fun resizeOnlyIntoFreeSpace() {
        val layout = DesktopLayout()
            .withWidget(0, widget("w", Cell(0, 0), 2, 1))
            .withAppDropped(0, Cell(3, 0), a, "x", "Folder")
        assertEquals(3, (layout.withWidgetResized("w", Cell(0, 0), 3, 2).item("w")!!.second).width)
        assertEquals(layout, layout.withWidgetResized("w", Cell(0, 0), 4, 1))
        assertEquals(layout, layout.withWidgetResized("w", Cell(0, 0), 9, 1))
    }

    @Test
    fun moveWidget() {
        val layout = DesktopLayout().withWidget(0, widget("w", Cell(0, 0), 2, 2))
        assertEquals(Cell(2, 3), layout.withMoved("w", 0, Cell(2, 3), "F").item("w")!!.second.cell)
        // Not past the edge of the grid.
        assertEquals(layout, layout.withMoved("w", 0, Cell(3, 0), "F"))
    }

    @Test
    fun roundTripAndIds() {
        val sys = WidgetKind.System(42, "com.example/com.example.Clock", 10)
        val layout = DesktopLayout()
            .withWidget(0, widget("w", Cell(0, 0), 4, 2))
            .withWidget(0, widget("s", Cell(0, 3), 2, 2, sys))
            .withWidget(0, widget("d", Cell(3, 5), 1, 1, WidgetKind.DrawerButton))
        assertEquals(layout, DesktopLayout.parse(layout.serialize()))
        assertEquals(setOf(42), layout.systemWidgetIds())
        assertTrue(layout.keepOnly(emptySet()).pages[0].items.size == 3)
    }

    @Test
    fun smallerGridKeepsWidgets() {
        val layout = DesktopLayout().withWidget(0, widget("w", Cell(0, 0), 4, 2)).withGrid(3, 5)
        val w = layout.item("w")!!.second
        assertEquals(3, w.width)
    }

    @Test
    fun subgridWidgetCoversDoubleSteps() {
        val layout = DesktopLayout(subgrid = true).withWidget(0, widget("w", Cell(0, 0), 2, 1))
        assertEquals("w", layout.itemCovering(0, Cell(3, 0))?.id)
        assertNull(layout.itemCovering(0, Cell(4, 0)))
    }
}
