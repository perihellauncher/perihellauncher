// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LeftPageTest {
    private val a = AppKey("a", "A", 0)
    private val b = AppKey("b", "B", 0)
    private val c = AppKey("c", "C", 10)

    @Test
    fun defaultsAndRoundTrip() {
        val setup = LeftPageSetup().withRows(LeftPart.CONTACTS, 7).withShown(LeftPart.PINNED, false).moved(LeftPart.MOST_USED, -1)
        assertEquals(listOf(LeftPart.CONTACTS, LeftPart.MOST_USED, LeftPart.PINNED), setup.parts.map { it.part })
        assertEquals(setup, LeftPageSetup.parse(setup.serialize()))
        assertEquals(7, setup.rows(LeftPart.CONTACTS))
        assertEquals(listOf(LeftPart.CONTACTS, LeftPart.MOST_USED), setup.shown.map { it.part })
    }

    @Test
    fun rowsAreClamped() {
        assertEquals(LeftPart.PINNED.maxRows, LeftPageSetup().withRows(LeftPart.PINNED, 99).rows(LeftPart.PINNED))
        assertEquals(1, LeftPageSetup.parse("CONTACTS:1:0").rows(LeftPart.CONTACTS))
    }

    @Test
    fun collapsedPartsAreKept() {
        val setup = LeftPageSetup().withCollapsed(LeftPart.PINNED, true)
        assertEquals(listOf(LeftPart.PINNED), setup.parts.filter { it.collapsed }.map { it.part })
        assertEquals(setup, LeftPageSetup.parse(setup.serialize()))
        assertEquals(LeftPageSetup(), setup.withCollapsed(LeftPart.PINNED, false))
        // Folding a part does not take it off the page.
        assertEquals(3, setup.shown.size)
    }

    @Test
    fun setupsFromBeforeCollapsingAreOpen() {
        assertEquals(LeftPageSetup(), LeftPageSetup.parse("CONTACTS:1:4,PINNED:1:1,MOST_USED:1:3"))
    }

    @Test
    fun followsTheOlderChoice() {
        assertEquals(
            listOf(LeftPart.PINNED, LeftPart.MOST_USED, LeftPart.CONTACTS),
            LeftPageSetup.parse(null, "APPS_FIRST").parts.map { it.part },
        )
        assertEquals(listOf(LeftPart.CONTACTS), LeftPageSetup.parse(null, "CONTACTS_ONLY").shown.map { it.part })
        assertEquals(LeftPageSetup(), LeftPageSetup.parse(null, null))
    }

    @Test
    fun missingPartsComeBack() {
        val setup = LeftPageSetup.parse("MOST_USED:1:2,junk")
        assertEquals(listOf(LeftPart.MOST_USED, LeftPart.CONTACTS, LeftPart.PINNED), setup.parts.map { it.part })
    }

    @Test
    fun keyLists() {
        val keys = listOf(a, b, c)
        assertEquals(keys, AppKeyList.parse(AppKeyList.serialize(keys)))
        assertEquals(listOf(b, c, a), AppKeyList.moved(keys, a, 5))
        assertEquals(listOf(c, a, b), AppKeyList.moved(keys, c, 0))
    }
}
