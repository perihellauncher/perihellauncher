// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetStackTest {
    private val sys1 = WidgetKind.System(1, "a/.One", 0)
    private val sys2 = WidgetKind.System(2, "b/.Two", 0)
    private fun widget(id: String, cell: Cell, kind: WidgetKind, w: Int = 2, h: Int = 2) = DesktopItem.Widget(id, cell, w, h, kind)

    private val two = DesktopLayout()
        .withWidget(0, widget("a", Cell(0, 0), sys1))
        .withWidget(0, widget("b", Cell(2, 0), sys2))

    @Test
    fun sameSizeWidgetStacksOnAnother() {
        assertEquals("a", two.stackTarget(0, Cell(0, 0), 2, 2, except = "b")?.id)
        assertNull(two.stackTarget(0, Cell(0, 0), 2, 1, except = "b"))
        assertNull(two.stackTarget(0, Cell(1, 0), 2, 2, except = "b"))
        val stacked = two.withMovedOntoStack("b", "a")
        val stack = stacked.item("a")?.second as DesktopItem.Widget
        assertEquals(listOf(sys1, sys2), stack.kinds)
        assertNull(stacked.item("b"))
        assertEquals(setOf(1, 2), stacked.systemWidgetIds())
    }

    @Test
    fun drawerButtonNeverStacks() {
        val layout = two.withWidget(0, widget("d", Cell(0, 2), WidgetKind.DrawerButton))
        assertEquals(layout, layout.withMovedOntoStack("d", "a"))
        assertEquals(layout, layout.withStacked("a", listOf(WidgetKind.DrawerButton)))
        assertNull(layout.stackTarget(0, Cell(0, 2), 2, 2))
    }

    @Test
    fun stackSurvivesSaving() {
        val layout = two.withMovedOntoStack("b", "a").withStackVertical("a", false).withWidgetBare("a", true).withOverlap(true)
        assertEquals(layout, DesktopLayout.parse(layout.serialize()))
    }

    @Test
    fun oldLinesStillRead() {
        val old = "grid\t4\t6\t1\t0\nwidget\t0\t0\t0\tw\t2\t2\tclock\n"
        val w = DesktopLayout.parse(old).item("w")?.second as DesktopItem.Widget
        assertEquals(listOf<WidgetKind>(WidgetKind.Clock), w.kinds)
        assertTrue(w.vertical)
        assertFalse(w.bare)
    }

    @Test
    fun takingOneOutLeavesAPlainWidget() {
        val stacked = two.withMovedOntoStack("b", "a")
        val split = stacked.withTakenFromStack("a", 0, "n")
        val a = split.item("a")?.second as DesktopItem.Widget
        val n = split.item("n")?.second as DesktopItem.Widget
        assertEquals(listOf<WidgetKind>(sys2), a.kinds)
        assertEquals(sys1, n.kind)
        assertTrue(n.cell != a.cell)
    }

    @Test
    fun dissolveAndReorder() {
        val stacked = two.withMovedOntoStack("b", "a").withStacked("a", listOf(WidgetKind.Clock))
        val reordered = stacked.withStackReordered("a", 2, 0)
        assertEquals(listOf(WidgetKind.Clock, sys1, sys2), (reordered.item("a")?.second as DesktopItem.Widget).kinds)
        val dissolved = stacked.withStackDissolved("a") { "x$it" }
        assertEquals(3, dissolved.pages.flatMap { it.items }.size)
        assertFalse((dissolved.item("a")?.second as DesktopItem.Widget).isStack)
    }

    @Test
    fun overlapOnlyWhenSwitchedOn() {
        assertEquals(two, two.withMoved("b", 0, Cell(1, 0), "F"))
        val over = two.withOverlap(true).withMoved("b", 0, Cell(1, 0), "F")
        assertEquals(Cell(1, 0), over.item("b")?.second?.cell)
        // Icons still never land on a widget.
        val key = AppKey("p", "P", 0)
        assertEquals(two.withOverlap(true), two.withOverlap(true).withAppDropped(0, Cell(0, 0), key, "i", "F"))
    }

    @Test
    fun overlapOffKeepsEveryWidget() {
        val over = two.withOverlap(true).withMoved("b", 0, Cell(1, 0), "F")
        val off = over.withOverlap(false)
        assertEquals(2, off.pages.flatMap { it.items }.size)
        val a = off.item("a")!!.second
        val b = off.item("b")!!.second
        assertFalse(a.overlaps(b.cell, b.width, b.height, 1) && off.item("a")!!.first == off.item("b")!!.first)
        // A saved layout with overlapping widgets read without overlap also keeps both.
        val text = over.serialize().replace("\t1\n", "\t0\n")
        assertEquals(2, DesktopLayout.parse(text).pages.flatMap { it.items }.size)
    }

    @Test
    fun widgetWithNewIdKeepsItsPlaceAlsoInAStack() {
        val fresh = WidgetKind.System(9, "a/.One", 0)
        val alone = two.withWidgetKindReplaced(sys1, fresh)
        assertEquals(fresh, (alone.item("a")?.second as DesktopItem.Widget).kind)
        assertEquals(setOf(9, 2), alone.systemWidgetIds())
        val stacked = two.withMovedOntoStack("b", "a").withWidgetKindReplaced(sys1, fresh)
        val stack = stacked.item("a")?.second as DesktopItem.Widget
        assertEquals(setOf(9, 2), stack.kinds.map { (it as WidgetKind.System).widgetId }.toSet())
        assertEquals(2, stack.kinds.size)
    }
}
