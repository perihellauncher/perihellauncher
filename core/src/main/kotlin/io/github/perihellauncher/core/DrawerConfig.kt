// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * A tab the user made in the app drawer. An app can be in several tabs.
 * An automatic tab has a [category] ([AppCategory]): new apps of that kind join it by
 * themselves. [color] is an ARGB colour for the tab, or null for none.
 */
data class DrawerTab(
    val id: String,
    val name: String,
    val apps: Set<AppKey> = emptySet(),
    val category: Int? = null,
    val color: Int? = null,
)

/**
 * A folder in one drawer tab. The apps in it are not shown loose in that tab.
 * [tabId] is a [DrawerTab.id] or one of the built-in tabs in [DrawerConfig].
 */
data class DrawerFolder(
    val id: String,
    val tabId: String,
    val name: String,
    val apps: List<AppKey>,
)

/**
 * Everything the user arranged in the app drawer: own tabs, folders, hidden apps
 * and renamed apps. Every change returns a new config; nothing is changed in place.
 */
data class DrawerConfig(
    val tabs: List<DrawerTab> = emptyList(),
    val folders: List<DrawerFolder> = emptyList(),
    val hidden: Set<AppKey> = emptySet(),
    val renamed: Map<AppKey, String> = emptyMap(),
    /** Extra search words per app, as the user typed them. */
    val nicknames: Map<AppKey, List<String>> = emptyMap(),
) {
    fun tab(id: String): DrawerTab? = tabs.firstOrNull { it.id == id }

    fun folder(id: String): DrawerFolder? = folders.firstOrNull { it.id == id }

    /** The ids of the own tabs that contain [key]. */
    fun tabsOf(key: AppKey): Set<String> = tabs.filter { key in it.apps }.map { it.id }.toSet()

    /** The label to show for an app: the user's name for it, or [original]. */
    fun labelFor(key: AppKey, original: String): String = renamed[key] ?: original

    // Tabs

    fun withTabAdded(id: String, name: String): DrawerConfig =
        if (tab(id) != null) this else copy(tabs = tabs + DrawerTab(id, name.trim()))

    fun withTabColor(id: String, color: Int?): DrawerConfig =
        copy(tabs = tabs.map { if (it.id == id) it.copy(color = color) else it })

    /**
     * Makes a tab for every [AppCategory] that has apps, named by [name], with those apps;
     * a category that already has its tab only gets the apps it is missing. Apps without
     * a category stay where they are.
     */
    fun withAutoTabs(apps: List<AppEntry>, name: (Int) -> String, newId: (Int) -> String): DrawerConfig {
        var config = this
        val visible = apps.filter { it.key !in hidden }
        AppCategory.ALL.forEach { category ->
            val members = visible.filter { it.category == category }.map { it.key }.toSet()
            if (members.isEmpty()) return@forEach
            val existing = config.tabs.firstOrNull { it.category == category }
            config = if (existing != null) {
                config.copy(tabs = config.tabs.map { if (it.id == existing.id) it.copy(apps = it.apps + members) else it })
            } else {
                config.copy(tabs = config.tabs + DrawerTab(newId(category), name(category), members, category))
            }
        }
        return config
    }

    /** Newly installed apps join the automatic tab of their category. */
    fun withNewApps(apps: List<AppEntry>): DrawerConfig {
        if (apps.isEmpty() || tabs.none { it.category != null }) return this
        return copy(
            tabs = tabs.map { tab ->
                val joining = apps.filter { tab.category != null && it.category == tab.category }.map { it.key }
                if (joining.isEmpty()) tab else tab.copy(apps = tab.apps + joining)
            },
        )
    }

    fun withTabRenamed(id: String, name: String): DrawerConfig =
        copy(tabs = tabs.map { if (it.id == id) it.copy(name = name.trim()) else it })

    /** Removes the tab and its folders. Its apps stay installed and go back to "Unsorted". */
    fun withTabRemoved(id: String): DrawerConfig =
        copy(tabs = tabs.filter { it.id != id }, folders = folders.filter { it.tabId != id })

    fun withTabMoved(from: Int, to: Int): DrawerConfig {
        if (from !in tabs.indices) return this
        val list = tabs.toMutableList()
        val item = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), item)
        return copy(tabs = list)
    }

    /** Sets which apps are in tab [tabId]. Apps that leave the tab also leave its folders. */
    fun withTabApps(tabId: String, apps: Set<AppKey>): DrawerConfig {
        if (tab(tabId) == null) return this
        val updated = copy(tabs = tabs.map { if (it.id == tabId) it.copy(apps = apps) else it })
        return updated.withFoldersCleaned { folder ->
            if (folder.tabId == tabId) folder.apps.filter { it in apps } else folder.apps
        }
    }

    /** Puts [key] in exactly the own tabs in [tabIds]. Leaving a tab also means leaving its folders. */
    fun withAppTabs(key: AppKey, tabIds: Set<String>): DrawerConfig {
        val updated = copy(
            tabs = tabs.map { tab -> if (tab.id in tabIds) tab.copy(apps = tab.apps + key) else tab.copy(apps = tab.apps - key) },
        )
        val ownIds = tabs.map { it.id }.toSet()
        return updated.withFoldersCleaned { folder ->
            if (folder.tabId in ownIds && folder.tabId !in tabIds) folder.apps - key else folder.apps
        }
    }

    // Hide and rename

    fun withHidden(key: AppKey, hide: Boolean): DrawerConfig =
        copy(hidden = if (hide) hidden + key else hidden - key)

    /** A blank name gives the app its own name back. */
    fun withRenamed(key: AppKey, name: String?): DrawerConfig {
        val clean = name?.trim().orEmpty()
        return copy(renamed = if (clean.isEmpty()) renamed - key else renamed + (key to clean))
    }

    /** Nicknames from text such as "b, bank"; blank text takes them all away. */
    fun withNicknames(key: AppKey, text: String?): DrawerConfig {
        val words = splitNicknames(text)
        return copy(nicknames = if (words.isEmpty()) nicknames - key else nicknames + (key to words))
    }

    // Folders

    /**
     * Drops [dragged] on [target] in tab [tabId]. If the target is already in a folder in
     * that tab, the dragged app joins it; otherwise a new folder [id] holds both.
     */
    fun withAppDroppedOnApp(id: String, tabId: String, name: String, dragged: AppKey, target: AppKey): DrawerConfig {
        if (dragged == target) return this
        val existing = folders.firstOrNull { it.tabId == tabId && target in it.apps }
        if (existing != null) return withAddedToFolder(existing.id, dragged)
        val cleaned = withoutInTab(tabId, setOf(dragged, target))
        return cleaned.copy(folders = cleaned.folders + DrawerFolder(id, tabId, name.trim(), listOf(target, dragged)))
    }

    /** Moves [key] into folder [folderId], out of any other folder in the same tab. */
    fun withAddedToFolder(folderId: String, key: AppKey): DrawerConfig {
        val folder = folder(folderId) ?: return this
        if (key in folder.apps) return this
        val cleaned = withoutInTab(folder.tabId, setOf(key))
        return cleaned.copy(folders = cleaned.folders.map { if (it.id == folderId) it.copy(apps = it.apps + key) else it })
    }

    /** Takes [key] out of the folder. A folder with fewer than two apps left is removed. */
    fun withRemovedFromFolder(folderId: String, key: AppKey): DrawerConfig =
        withFoldersCleaned { if (it.id == folderId) it.apps - key else it.apps }

    fun withFolderRenamed(folderId: String, name: String): DrawerConfig =
        copy(folders = folders.map { if (it.id == folderId) it.copy(name = name.trim()) else it })

    /** Removes the folder; its apps are shown loose in the tab again. */
    fun withFolderRemoved(folderId: String): DrawerConfig = copy(folders = folders.filter { it.id != folderId })

    private fun withoutInTab(tabId: String, keys: Set<AppKey>): DrawerConfig =
        withFoldersCleaned { if (it.tabId == tabId) it.apps - keys else it.apps }

    private fun withFoldersCleaned(appsOf: (DrawerFolder) -> List<AppKey>): DrawerConfig =
        copy(
            folders = folders.mapNotNull { folder ->
                val apps = appsOf(folder)
                if (apps.size < 2) null else folder.copy(apps = apps)
            },
        )

    // Storage

    /** One record per line, fields separated by tabs. Names are escaped. */
    fun serialize(): String = buildString {
        appendLine("v\t1")
        tabs.forEach {
            val fields = listOf("tab", it.id, it.name, keys(it.apps), it.category?.toString().orEmpty(), it.color?.toString().orEmpty())
            appendLine(fields.joinToString("\t") { f -> escape(f) })
        }
        folders.forEach {
            appendLine(listOf("folder", it.id, it.tabId, it.name, keys(it.apps)).joinToString("\t") { f -> escape(f) })
        }
        hidden.forEach { appendLine("hidden\t${escape(it.serialize())}") }
        renamed.forEach { (key, name) -> appendLine("rename\t${escape(key.serialize())}\t${escape(name)}") }
        nicknames.forEach { (key, words) -> appendLine("nick\t${escape(key.serialize())}\t${escape(words.joinToString(", "))}") }
    }

    companion object {
        /** Built-in tab with the apps that are in none of the own tabs. */
        const val UNSORTED = "_unsorted"

        /** Built-in tab with the work-profile apps that are in none of the own tabs. */
        const val WORK = "_work"
        const val PRIVATE = "_private"

        /** Built-in tab with every app. */
        const val ALL = "_all"

        /** Reads [serialize] output. Unknown or broken lines are skipped. */
        fun parse(text: String?): DrawerConfig {
            val tabs = mutableListOf<DrawerTab>()
            val folders = mutableListOf<DrawerFolder>()
            val hidden = mutableSetOf<AppKey>()
            val renamed = mutableMapOf<AppKey, String>()
            val nicknames = mutableMapOf<AppKey, List<String>>()
            text.orEmpty().lineSequence().forEach { line ->
                val f = line.split('\t').map { unescape(it) }
                when (f.firstOrNull()) {
                    "tab" -> if (f.size >= 4 && f[1].isNotEmpty() && tabs.none { it.id == f[1] }) {
                        tabs += DrawerTab(
                            f[1], f[2], parseKeys(f[3]).toSet(),
                            category = f.getOrNull(4)?.toIntOrNull()?.takeIf { it in AppCategory.ALL },
                            color = f.getOrNull(5)?.toIntOrNull(),
                        )
                    }
                    "folder" -> if (f.size >= 5 && f[1].isNotEmpty()) {
                        val apps = parseKeys(f[4])
                        if (apps.size >= 2) folders += DrawerFolder(f[1], f[2], f[3], apps)
                    }
                    "hidden" -> if (f.size >= 2) AppKey.parse(f[1])?.let { hidden += it }
                    "nick" -> if (f.size >= 3) AppKey.parse(f[1])?.let { key -> splitNicknames(f[2]).takeIf { it.isNotEmpty() }?.let { nicknames[key] = it } }
                    "rename" -> if (f.size >= 3 && f[2].isNotBlank()) AppKey.parse(f[1])?.let { renamed[it] = f[2] }
                }
            }
            return DrawerConfig(tabs, folders, hidden, renamed, nicknames)
        }

        /** "b, bank ,  b" gives [b, bank]: trimmed, no empty or repeated words. */
        fun splitNicknames(text: String?): List<String> =
            text.orEmpty().split(',').map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)

        private fun keys(keys: Collection<AppKey>): String = keys.joinToString(",") { it.serialize() }

        private fun parseKeys(text: String): List<AppKey> =
            text.split(',').mapNotNull { AppKey.parse(it.trim()) }.distinct()

        private fun escape(text: String): String =
            text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

        private fun unescape(text: String): String {
            if ('\\' !in text) return text
            val out = StringBuilder()
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    when (text[i + 1]) {
                        't' -> out.append('\t')
                        'n' -> out.append('\n')
                        else -> out.append(text[i + 1])
                    }
                    i += 2
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }
    }
}

/** The number of icon columns in the drawer; it scrolls, so rows follow from the screen. */
object DrawerGrid {
    const val MIN_COLUMNS = 3
    const val MAX_COLUMNS = 7
    const val DEFAULT_COLUMNS = 4

    fun clamp(columns: Int): Int = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
}
