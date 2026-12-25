// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun entry(label: String) = AppEntry(AppKey(label.lowercase(), "${label.lowercase()}.Main", 0), label)

private val chrome = entry("Chrome")
private val gmail = entry("Gmail")
private val maps = entry("Maps")
private val zoom = entry("Zoom")
private val all = listOf(chrome, gmail, maps, zoom)

private fun DrawerConfig.labels(tab: TabContent) = tab.sections.flatMap { s -> s.items.map { it.label } }

class DrawerTabsTest {
    @Test
    fun withoutOwnTabsOnlyUnsortedHoldsEverything() {
        val tabs = DrawerTabs.build(DrawerConfig(), all, showUnsorted = true, showAll = false)
        assertEquals(listOf(DrawerConfig.UNSORTED), tabs.map { it.id })
        assertEquals(listOf("Chrome", "Gmail", "Maps", "Zoom"), DrawerConfig().labels(tabs[0]))
    }

    @Test
    fun appsInATabLeaveUnsortedButStayInAll() {
        val config = DrawerConfig()
            .withTabAdded("work", "Work")
            .withTabAdded("fun", "Fun")
            .withAppTabs(gmail.key, setOf("work"))
            .withAppTabs(maps.key, setOf("work", "fun"))
        val tabs = DrawerTabs.build(config, all, showUnsorted = true, showAll = true)
        assertEquals(listOf("work", "fun", DrawerConfig.UNSORTED, DrawerConfig.ALL), tabs.map { it.id })
        assertEquals(listOf("Gmail", "Maps"), config.labels(tabs[0]))
        assertEquals(listOf("Maps"), config.labels(tabs[1]))
        assertEquals(listOf("Chrome", "Zoom"), config.labels(tabs[2]))
        assertEquals(4, config.labels(tabs[3]).size)
    }

    @Test
    fun workAppsGetTheirOwnTabUntilSortedIntoAnother() {
        val workMail = AppEntry(AppKey("mail", "mail.Main", 10), "Mail", isWorkProfile = true)
        val workDocs = AppEntry(AppKey("docs", "docs.Main", 10), "Docs", isWorkProfile = true)
        val apps = all + workMail + workDocs
        val config = DrawerConfig().withTabAdded("office", "Office").withAppTabs(workDocs.key, setOf("office"))
        val tabs = DrawerTabs.build(config, apps, showUnsorted = true, showAll = true)
        assertEquals(listOf("office", DrawerConfig.WORK, DrawerConfig.UNSORTED, DrawerConfig.ALL), tabs.map { it.id })
        assertEquals(listOf("Docs"), config.labels(tabs[0]))
        assertEquals(listOf("Mail"), config.labels(tabs[1]))
        assertEquals(listOf("Chrome", "Gmail", "Maps", "Zoom"), config.labels(tabs[2]))
        assertEquals(6, config.labels(tabs[3]).size)
    }

    @Test
    fun privateAppsOnlyInTheSecureTab() {
        val vault = AppEntry(AppKey("vault", "vault.Main", 11), "Vault", isPrivate = true)
        val config = DrawerConfig().withTabAdded("t", "T").withAppTabs(vault.key, setOf("t"))
        val tabs = DrawerTabs.build(config, all + vault, showUnsorted = true, showAll = true, privateSpace = true)
        assertEquals(listOf("t", DrawerConfig.PRIVATE, DrawerConfig.UNSORTED, DrawerConfig.ALL), tabs.map { it.id })
        assertEquals(emptyList<String>(), config.labels(tabs[0]))
        assertEquals(listOf("Vault"), config.labels(tabs[1]))
        assertTrue(tabs.drop(2).none { "Vault" in config.labels(it) })
    }

    @Test
    fun lockedSecureTabStaysEmpty() {
        val tabs = DrawerTabs.build(DrawerConfig(), all, showUnsorted = true, showAll = false, privateSpace = true)
        assertEquals(listOf(DrawerConfig.PRIVATE, DrawerConfig.UNSORTED), tabs.map { it.id })
        assertTrue(tabs[0].isEmpty)
    }

    @Test
    fun noWorkTabWithoutWorkApps() {
        val tabs = DrawerTabs.build(DrawerConfig(), all, showUnsorted = true, showAll = false)
        assertTrue(tabs.none { it.kind == TabKind.WORK })
    }

    @Test
    fun noTabsLeftFallsBackToAll() {
        val tabs = DrawerTabs.build(DrawerConfig(), all, showUnsorted = false, showAll = false)
        assertEquals(listOf(DrawerConfig.ALL), tabs.map { it.id })
    }

    @Test
    fun hiddenAppsAreNowhere() {
        val config = DrawerConfig().withTabAdded("t", "T").withAppTabs(zoom.key, setOf("t")).withHidden(zoom.key, true)
        val tabs = DrawerTabs.build(config, all, showUnsorted = true, showAll = true)
        tabs.forEach { assertTrue("Zoom" !in config.labels(it)) }
    }

    @Test
    fun folderReplacesItsAppsAndSortsByName() {
        val config = DrawerConfig().withAppDroppedOnApp("f1", DrawerConfig.UNSORTED, "Google", gmail.key, maps.key)
        val tabs = DrawerTabs.build(config, all, showUnsorted = true, showAll = true)
        assertEquals(listOf("Chrome", "Google", "Zoom"), config.labels(tabs[0]))
        val folder = tabs[0].sections.flatMap { it.items }.filterIsInstance<DrawerItem.Folder>().single()
        assertEquals(listOf("Maps", "Gmail"), folder.apps.map { it.label })
        // The folder belongs to one tab only.
        assertEquals(4, config.labels(tabs[1]).size)
    }

    @Test
    fun droppingOnAFolderedAppJoinsThatFolder() {
        val config = DrawerConfig()
            .withAppDroppedOnApp("f1", DrawerConfig.UNSORTED, "F", gmail.key, maps.key)
            .withAppDroppedOnApp("f2", DrawerConfig.UNSORTED, "F", chrome.key, maps.key)
        assertEquals(1, config.folders.size)
        assertEquals(listOf(maps.key, gmail.key, chrome.key), config.folders[0].apps)
    }

    @Test
    fun folderWithOneAppLeftDisappears() {
        val config = DrawerConfig()
            .withAppDroppedOnApp("f1", DrawerConfig.UNSORTED, "F", gmail.key, maps.key)
            .withRemovedFromFolder("f1", gmail.key)
        assertTrue(config.folders.isEmpty())
    }

    @Test
    fun leavingATabLeavesItsFolders() {
        val config = DrawerConfig()
            .withTabAdded("t", "T")
            .withTabApps("t", setOf(chrome.key, gmail.key, maps.key))
            .withAppDroppedOnApp("f1", "t", "F", chrome.key, gmail.key)
            .withAddedToFolder("f1", maps.key)
            .withAppTabs(maps.key, emptySet())
        assertEquals(listOf(gmail.key, chrome.key), config.folder("f1")!!.apps)
        val removed = config.withTabRemoved("t")
        assertTrue(removed.tabs.isEmpty() && removed.folders.isEmpty())
    }

    @Test
    fun renamedAppsSortByTheirNewName() {
        val config = DrawerConfig().withRenamed(zoom.key, "  Alpha ")
        val apps = all.map { it.copy(label = config.labelFor(it.key, it.label)) }
        val tabs = DrawerTabs.build(config, apps, showUnsorted = true, showAll = false)
        assertEquals("Alpha", config.labels(tabs[0]).first())
        assertNull(config.withRenamed(zoom.key, " ").renamed[zoom.key])
    }

    @Test
    fun tabsMove() {
        val config = DrawerConfig().withTabAdded("a", "A").withTabAdded("b", "B").withTabAdded("c", "C").withTabMoved(2, 0)
        assertEquals(listOf("c", "a", "b"), config.tabs.map { it.id })
    }
}

class DrawerConfigStorageTest {
    @Test
    fun roundTrip() {
        val config = DrawerConfig()
            .withTabAdded("t1", "Werk\tmet tab, en \\ komma")
            .withTabAdded("t2", "Spelletjes\nnieuwe regel")
            .withTabApps("t1", setOf(chrome.key, gmail.key))
            .withAppDroppedOnApp("f1", "t1", "Map é", chrome.key, gmail.key)
            .withHidden(zoom.key, true)
            .withRenamed(maps.key, "Kaarten")
        assertEquals(config, DrawerConfig.parse(config.serialize()))
    }

    @Test
    fun garbageIsIgnored() {
        assertEquals(DrawerConfig(), DrawerConfig.parse("nonsense\ntab\nfolder\tx\nhidden\tbad"))
        assertEquals(DrawerConfig(), DrawerConfig.parse(null))
    }
}
