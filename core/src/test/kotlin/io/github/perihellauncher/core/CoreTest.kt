// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun app(label: String, pkg: String = label.lowercase(), work: Boolean = false) =
    AppEntry(AppKey(pkg, "$pkg.Main", if (work) 10 else 0), label, work)

class AppKeyTest {
    @Test
    fun roundTrip() {
        val key = AppKey("com.example", "com.example.MainActivity", 10)
        assertEquals(key, AppKey.parse(key.serialize()))
    }

    @Test
    fun malformedIsNull() {
        listOf("", "nothing", "/cls#0", "pkg/#0", "pkg/cls#", "pkg/cls#x", "pkg/cls").forEach {
            assertNull(AppKey.parse(it), "expected null for '$it'")
        }
    }
}

class AlphabetIndexTest {
    @Test
    fun groupsDigitsAndSymbolsFirst() {
        val sections = AlphabetIndex.sections(
            listOf(app("Brave"), app("112 BE"), app("adobe"), app("Authy"), app("@home")),
        )
        assertEquals(listOf("#", "A", "B"), sections.map { it.letter })
        assertEquals(listOf("112 BE", "@home"), sections[0].apps.map { it.label }.sorted())
        assertEquals(listOf("adobe", "Authy"), sections[1].apps.map { it.label })
    }

    @Test
    fun accentsSortWithTheirLetter() {
        val sections = AlphabetIndex.sections(listOf(app("Zoom"), app("Éclair"), app("Email")))
        assertEquals(listOf("E", "Z"), sections.map { it.letter })
        assertEquals(listOf("Éclair", "Email"), sections[0].apps.map { it.label })
    }

    @Test
    fun personalBeforeWorkWithSameName() {
        val sorted = AlphabetIndex.sort(listOf(app("WhatsApp", work = true), app("WhatsApp")))
        assertEquals(listOf(false, true), sorted.map { it.isWorkProfile })
    }
}

class AppSearchTest {
    private val apps = listOf(
        app("Google Maps"), app("Maps.me"), app("Gmail"), app("Camera"), app("Kaart"), app("Café Finder"),
    )

    @Test
    fun emptyQueryFindsNothing() {
        assertTrue(AppSearch.search(apps, "  ").isEmpty())
    }

    @Test
    fun ranksPrefixBeforeWordBeforeContains() {
        val result = AppSearch.search(apps, "ma").map { it.label }
        assertEquals(listOf("Maps.me", "Google Maps", "Gmail"), result)
    }

    @Test
    fun initialsMatch() {
        assertEquals(listOf("Gmail", "Google Maps"), AppSearch.search(apps, "gm").map { it.label })
    }

    @Test
    fun ignoresAccentsAndCase() {
        assertEquals(listOf("Café Finder"), AppSearch.search(apps, "CAFE").map { it.label })
    }

    @Test
    fun respectsLimit() {
        assertEquals(1, AppSearch.search(apps, "a", limit = 1).size)
    }
}

class DockPageTest {
    private val a = AppKey("a", "a.Main", 0)
    private val b = AppKey("b", "b.Main", 0)
    private val c = AppKey("c", "c.Main", 0)

    @Test
    fun addIgnoresDuplicatesAndFullPage() {
        val page = DockPage.EMPTY.withAdded(a).withAdded(a)
        assertEquals(listOf(a), page.apps)
        val full = DockPage((0 until DockPage.MAX_APPS).map { AppKey("p$it", "C", 0) })
        assertEquals(full, full.withAdded(b))
    }

    @Test
    fun moveAndRemove() {
        val page = DockPage(listOf(a, b, c))
        assertEquals(listOf(b, c, a), page.withMoved(0, 2).apps)
        assertEquals(listOf(c, a, b), page.withMoved(2, -5).apps)
        assertEquals(listOf(a, c), page.withRemoved(b).apps)
    }

    @Test
    fun insertNewAndMoveExisting() {
        val page = DockPage(listOf(a, b))
        assertEquals(listOf(a, c, b), page.withInserted(c, 1).apps)
        assertEquals(listOf(b, a), page.withInserted(a, 5).apps)
        assertEquals(listOf(b, a), page.withInserted(b, -1).apps)
    }

    @Test
    fun insertRefusedWhenFullButMoveAllowed() {
        val keys = (0 until DockPage.MAX_APPS).map { AppKey("p$it", "C", 0) }
        val full = DockPage(keys)
        assertEquals(full, full.withInserted(c, 0))
        assertEquals(keys.last(), full.withInserted(keys.last(), 0).apps.first())
    }

    @Test
    fun keepOnlyInstalled() {
        assertEquals(listOf(b), DockPage(listOf(a, b)).keepOnly(setOf(b, c)).apps)
    }

    @Test
    fun serializeRoundTripSkipsJunk() {
        val page = DockPage(listOf(a, b))
        assertEquals(page.apps, DockPage.parse(page.serialize()).apps)
        assertEquals(page.copy(slots = 6), DockPage.parse(page.serialize(), 6))
        assertEquals(listOf(a), DockPage.parse("junk\n${a.serialize()}\n${a.serialize()}\n").apps)
        assertEquals(DockPage.EMPTY, DockPage.parse(null))
    }

    @Test
    fun dockSlotsLimitTheDock() {
        val keys = (0 until 7).map { AppKey("p$it", "C", 0) }
        val page = DockPage(keys, 7).withSlots(5)
        assertEquals(keys.take(5), page.apps)
        assertEquals(page, page.withAdded(AppKey("x", "C", 0)))
        assertEquals(DockPage.MIN_SLOTS, page.withSlots(1).slots)
        assertEquals(DockPage.MAX_APPS, page.withSlots(20).slots)
    }

    @Test
    fun anOldDockKeepsAllItsApps() {
        val keys = (0 until 7).map { AppKey("p$it", "C", 0) }
        val text = DockPage(keys).serialize()
        assertEquals(7, DockPage.parse(text).slots)
        assertEquals(DockPage.DEFAULT_SLOTS, DockPage.parse(keys.take(2).joinToString("\n") { it.serialize() }).slots)
        assertEquals(keys.take(6), DockPage.parse(text, 6).apps)
    }
}
