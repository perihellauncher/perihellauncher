// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** Something in a drawer tab: an app or a folder. */
sealed interface DrawerItem {
    /** Stable id within a tab, used as list key and drop target. */
    val id: String
    val label: String
    val normalizedLabel: String

    data class App(val entry: AppEntry) : DrawerItem {
        override val id: String get() = entry.key.serialize()
        override val label: String get() = entry.label
        override val normalizedLabel: String get() = entry.normalizedLabel
    }

    data class Folder(val folder: DrawerFolder, val apps: List<AppEntry>) : DrawerItem {
        override val id: String get() = "folder:" + folder.id
        override val label: String get() = folder.name
        override val normalizedLabel: String = TextNormalizer.normalize(folder.name)
    }
}

/** A letter header with the items under it. */
data class ItemSection(val letter: String, val items: List<DrawerItem>)

enum class TabKind { OWN, WORK, PRIVATE, UNSORTED, ALL }

/** One tab as the drawer shows it. [name] is null for the built-in tabs. */
data class TabContent(
    val id: String,
    val kind: TabKind,
    val name: String?,
    val sections: List<ItemSection>,
) {
    val isEmpty: Boolean get() = sections.isEmpty()
}

/** Turns the installed apps and the user's [DrawerConfig] into the tabs of the drawer. */
object DrawerTabs {
    /**
     * [apps] are the installed apps with the user's names already applied.
     * Order: own tabs, then "Work", then "Unsorted", then "All apps". Hidden apps are left out.
     * "Work" appears by itself when there are work-profile apps; like "Unsorted" it only
     * holds the apps that are in none of the own tabs, and those apps then leave "Unsorted".
     * When no tab would be left, everything is shown in a single "All apps" tab.
     * With [privateSpace], a "Secure" tab follows "Work": the private space's apps are only
     * there, never in the other tabs, and the tab is there even while it is locked (empty).
     */
    fun build(
        config: DrawerConfig,
        apps: List<AppEntry>,
        showUnsorted: Boolean,
        showAll: Boolean,
        privateSpace: Boolean = false,
    ): List<TabContent> {
        val private = apps.filter { it.isPrivate && it.key !in config.hidden }
        val visible = apps.filter { it.key !in config.hidden && !it.isPrivate }
        val byKey = visible.associateBy { it.key }
        val inOwnTab = config.tabs.flatMap { it.apps }.toSet()

        val result = mutableListOf<TabContent>()
        config.tabs.forEach { tab ->
            val members = tab.apps.mapNotNull { byKey[it] }
            result += TabContent(tab.id, TabKind.OWN, tab.name, sections(tab.id, members, config))
        }
        val work = visible.filter { it.isWorkProfile && it.key !in inOwnTab }
        if (work.isNotEmpty()) {
            result += TabContent(DrawerConfig.WORK, TabKind.WORK, null, sections(DrawerConfig.WORK, work, config))
        }
        if (privateSpace) {
            result += TabContent(DrawerConfig.PRIVATE, TabKind.PRIVATE, null, sections(DrawerConfig.PRIVATE, private, config))
        }
        if (showUnsorted) {
            val members = visible.filter { it.key !in inOwnTab && !it.isWorkProfile }
            result += TabContent(DrawerConfig.UNSORTED, TabKind.UNSORTED, null, sections(DrawerConfig.UNSORTED, members, config))
        }
        if (showAll || result.isEmpty()) {
            result += TabContent(DrawerConfig.ALL, TabKind.ALL, null, sections(DrawerConfig.ALL, visible, config))
        }
        return result
    }

    /** Groups a tab's apps under letters, with that tab's folders in place of their apps. */
    fun sections(tabId: String, members: List<AppEntry>, config: DrawerConfig): List<ItemSection> {
        val byKey = members.associateBy { it.key }
        val inFolder = mutableSetOf<AppKey>()
        val items = mutableListOf<DrawerItem>()
        config.folders.filter { it.tabId == tabId }.forEach { folder ->
            val apps = folder.apps.mapNotNull { byKey[it] }.filter { it.key !in inFolder }
            // A folder with a single app left just shows that app.
            if (apps.size >= 2) {
                inFolder += apps.map { it.key }
                items += DrawerItem.Folder(folder, apps)
            }
        }
        members.filter { it.key !in inFolder }.forEach { items += DrawerItem.App(it) }
        return sort(items)
            .groupBy { AlphabetIndex.sectionOfNormalized(it.normalizedLabel) }
            .map { (letter, list) -> ItemSection(letter, list) }
    }

    private fun sort(items: List<DrawerItem>): List<DrawerItem> =
        items.sortedWith(
            compareBy<DrawerItem>(
                { AlphabetIndex.sectionRank(AlphabetIndex.sectionOfNormalized(it.normalizedLabel)) },
                { it.normalizedLabel },
                { it.label },
                { (it as? DrawerItem.App)?.entry?.isWorkProfile ?: false },
                { it.id },
            ),
        )
}
