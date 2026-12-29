// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WidgetConfirmTest {
    private val garage = WidgetKind.System(1, "a/.Garage", 0)
    private val weather = WidgetKind.System(2, "b/.Weather", 0)
    private fun widget(id: String, cell: Cell, kind: WidgetKind) = DesktopItem.Widget(id, cell, 2, 2, kind)
    private fun DesktopLayout.widget(id: String) = item(id)?.second as DesktopItem.Widget

    private val two = DesktopLayout()
        .withWidget(0, widget("a", Cell(0, 0), garage))
        .withWidget(0, widget("b", Cell(2, 0), weather))

    @Test
    fun lockIsOffUntilSet() {
        assertEquals(WidgetConfirm.OFF, two.widget("a").confirmOf(garage))
        val locked = two.withWidgetConfirm("a", garage, WidgetConfirm.HOLD)
        assertEquals(WidgetConfirm.HOLD, locked.widget("a").confirmOf(garage))
        assertTrue(locked.withWidgetConfirm("a", garage, WidgetConfirm.OFF).widget("a").locks.isEmpty())
        // A kind that is not in the widget changes nothing.
        assertEquals(locked, locked.withWidgetConfirm("a", weather, WidgetConfirm.ASK))
    }

    @Test
    fun locksSurviveSavingAndOldLinesHaveNone() {
        val locked = two.withWidgetConfirm("a", garage, WidgetConfirm.BIOMETRIC).withWidgetConfirm("b", weather, WidgetConfirm.SLIDE)
        val back = DesktopLayout.parse(locked.serialize())
        assertEquals(WidgetConfirm.BIOMETRIC, back.widget("a").confirmOf(garage))
        assertEquals(WidgetConfirm.SLIDE, back.widget("b").confirmOf(weather))
        val old = two.serialize().lines().joinToString("\n") { line -> if (line.startsWith("widget")) line.split('\t').take(11).joinToString("\t") else line }
        assertTrue(DesktopLayout.parse(old).widget("a").locks.isEmpty())
    }

    @Test
    fun eachWidgetOfAStackKeepsItsOwnLock() {
        val stacked = two.withWidgetConfirm("b", weather, WidgetConfirm.ASK).withMovedOntoStack("b", "a")
        val stack = stacked.widget("a")
        assertEquals(WidgetConfirm.OFF, stack.confirmOf(garage))
        assertEquals(WidgetConfirm.ASK, stack.confirmOf(weather))
        val saved = DesktopLayout.parse(stacked.serialize()).widget("a")
        assertEquals(WidgetConfirm.ASK, saved.confirmOf(weather))
        // Taken out again, the lock goes with it, and the stack forgets it.
        val out = stacked.withTakenFromStack("a", 1, "c")
        assertEquals(WidgetConfirm.ASK, out.widget("c").confirmOf(weather))
        assertTrue(out.widget("a").locks.isEmpty())
        val apart = stacked.withStackDissolved("a") { "d$it" }
        assertEquals(WidgetConfirm.ASK, apart.widget("d0").confirmOf(weather))
        assertTrue(apart.widget("a").locks.isEmpty())
    }

    @Test
    fun aRestoredWidgetKeepsItsLock() {
        val renewed = WidgetKind.System(7, "a/.Garage", 0)
        val layout = two.withWidgetConfirm("a", garage, WidgetConfirm.HOLD).withWidgetKindReplaced(garage, renewed)
        assertEquals(WidgetConfirm.HOLD, layout.widget("a").confirmOf(renewed))
    }
}
