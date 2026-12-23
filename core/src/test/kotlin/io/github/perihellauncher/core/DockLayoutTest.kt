// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DockLayoutTest {
    private fun key(name: String) = AppKey(name, "$name.Main", 0)
    private val a = key("a")
    private val b = key("b")
    private val c = key("c")

    @Test
    fun newPageAndMoveBetweenPages() {
        val one = DockLayout.of(DockPage(listOf(a, b), 5))
        val two = one.withInserted(1, c, 0)
        assertEquals(listOf(listOf(a, b), listOf(c)), two.pages.map { it.apps })
        // Moving b to page 2 takes it off page 1.
        val moved = two.withInserted(1, b, 0)
        assertEquals(listOf(listOf(a), listOf(b, c)), moved.pages.map { it.apps })
        // The last app of a page leaves: the page disappears.
        val gone = moved.withInserted(1, a, 2)
        assertEquals(listOf(listOf(b, c, a)), gone.pages.map { it.apps })
        assertEquals(0, gone.pageOf(a))
    }

    @Test
    fun atMostFivePagesAndFullPagesRefuse() {
        var layout = DockLayout.of(DockPage(listOf(key("p0")), 4))
        for (i in 1 until 8) layout = layout.withInserted(layout.pages.size, key("p$i"), 0)
        assertEquals(DockLayout.MAX_PAGES, layout.pages.size)
        val full = DockLayout.of(DockPage(listOf(a, b, c, key("d")), 4))
        assertEquals(full, full.withInserted(0, key("e"), 0))
    }

    @Test
    fun endlessWrapsAround() {
        val layout = DockLayout(listOf(DockPage(listOf(a)), DockPage(listOf(b)), DockPage(listOf(c))))
        assertEquals(1, layout.nextPage(0, forward = true, endless = false))
        assertNull(layout.nextPage(2, forward = true, endless = false))
        assertEquals(0, layout.nextPage(2, forward = true, endless = true))
        assertEquals(2, layout.nextPage(0, forward = false, endless = true))
    }

    @Test
    fun parseKeepsEachAppOnOnePage() {
        val layout = DockLayout.parse(listOf(DockPage(listOf(a, b)).serialize(), DockPage(listOf(b, c)).serialize(), ""), 5)
        assertEquals(listOf(listOf(a, b), listOf(c)), layout.pages.map { it.apps })
        assertEquals(5, layout.slots)
    }
}

class AutoTabsTest {
    private fun app(name: String, category: Int) = AppEntry(AppKey(name, "$name.Main", 0), name, category = category)

    @Test
    fun autoTabsPerCategoryAndNewAppsJoin() {
        val apps = listOf(app("chat", AppCategory.SOCIAL), app("game", AppCategory.GAME), app("calc", AppCategory.NONE))
        val config = DrawerConfig().withAutoTabs(apps, { "c$it" }, { "t$it" })
        assertEquals(listOf("c${AppCategory.SOCIAL}", "c${AppCategory.GAME}"), config.tabs.map { it.name })
        assertEquals(setOf(apps[0].key), config.tabs[0].apps)
        // Done again: no second tab for the same category.
        assertEquals(config, config.withAutoTabs(apps, { "x" }, { "y$it" }))
        val joined = config.withNewApps(listOf(app("chat2", AppCategory.SOCIAL), app("other", AppCategory.NONE)))
        assertEquals(2, joined.tabs[0].apps.size)
        assertEquals(1, joined.tabs[1].apps.size)
        // Category and colour survive saving.
        val coloured = joined.withTabColor("t${AppCategory.GAME}", 0xFF43A047.toInt())
        assertEquals(coloured, DrawerConfig.parse(coloured.serialize()))
    }
}
