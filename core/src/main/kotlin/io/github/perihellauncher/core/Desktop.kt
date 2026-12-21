// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** A spot in the desktop grid, counted from the top left. */
data class Cell(val column: Int, val row: Int)

/** An icon on a desktop page: an app or a folder of apps. */
sealed interface DesktopItem {
    val id: String
    val cell: Cell

    data class App(override val id: String, override val cell: Cell, val key: AppKey) : DesktopItem

    data class Folder(
        override val id: String,
        override val cell: Cell,
        val name: String,
        val apps: List<AppKey>,
    ) : DesktopItem
}

data class DesktopPage(val items: List<DesktopItem> = emptyList()) {
    fun itemAt(cell: Cell): DesktopItem? = items.firstOrNull { it.cell == cell }
}

/**
 * All desktop pages with their icons, on a grid of [columns] by [rows].
 * Every change returns a new layout. There is always at least one page.
 */
data class DesktopLayout(
    val columns: Int = DEFAULT_COLUMNS,
    val rows: Int = DEFAULT_ROWS,
    val pages: List<DesktopPage> = listOf(DesktopPage()),
) {
    fun item(id: String): Pair<Int, DesktopItem>? {
        pages.forEachIndexed { index, page -> page.items.firstOrNull { it.id == id }?.let { return index to it } }
        return null
    }

    fun inGrid(cell: Cell): Boolean = cell.column in 0 until columns && cell.row in 0 until rows

    /** The first empty cell of a page, left to right and top to bottom, or null when it is full. */
    fun firstFreeCell(page: Int): Cell? {
        val taken = pages.getOrNull(page)?.items?.map { it.cell }?.toSet() ?: emptySet()
        for (row in 0 until rows) for (column in 0 until columns) {
            val cell = Cell(column, row)
            if (cell !in taken) return cell
        }
        return null
    }

    /**
     * Drops app [key] on [cell] of [page] as a new icon [id]. An empty cell gets the app,
     * an app there makes a folder named [folderName] with both, a folder there takes the app.
     * [page] may be one past the last page: that adds a page.
     */
    fun withAppDropped(page: Int, cell: Cell, key: AppKey, id: String, folderName: String): DesktopLayout {
        if (!inGrid(cell) || page < 0 || page > pages.size) return this
        val layout = if (page == pages.size) copy(pages = pages + DesktopPage()) else this
        val target = layout.pages[page].itemAt(cell)
        val replacement: List<DesktopItem> = when (target) {
            null -> listOf(DesktopItem.App(id, cell, key))
            is DesktopItem.App ->
                if (target.key == key) {
                    listOf(target)
                } else {
                    listOf(DesktopItem.Folder(id, cell, folderName.trim(), listOf(target.key, key)))
                }
            is DesktopItem.Folder -> listOf(if (key in target.apps) target else target.copy(apps = target.apps + key))
        }
        return layout.replaceAt(page, cell, replacement)
    }

    /**
     * Moves icon [id] to [cell] on [page]. An app dropped on an app makes a folder, an app on a
     * folder joins it. A folder dropped on another icon stays where it was.
     */
    fun withMoved(id: String, page: Int, cell: Cell, folderName: String): DesktopLayout {
        val (fromPage, item) = item(id) ?: return this
        if (!inGrid(cell) || page < 0 || page > pages.size) return this
        if (fromPage == page && item.cell == cell) return this
        val withPage = if (page == pages.size) copy(pages = pages + DesktopPage()) else this
        val target = withPage.pages[page].itemAt(cell)
        if (target != null && item is DesktopItem.Folder) return this
        val removed = withPage.withRemoved(id, cleanUp = false)
        val moved = when (item) {
            is DesktopItem.App -> removed.withAppDropped(page, cell, item.key, item.id, folderName)
            is DesktopItem.Folder -> removed.replaceAt(page, cell, listOf(item.copy(cell = cell)))
        }
        return moved.withoutEmptyPages()
    }

    /** Removes icon [id] from the desktop. The app itself stays installed. */
    fun withRemoved(id: String, cleanUp: Boolean = true): DesktopLayout {
        val updated = copy(pages = pages.map { page -> page.copy(items = page.items.filter { it.id != id }) })
        return if (cleanUp) updated.withoutEmptyPages() else updated
    }

    /**
     * Takes [key] out of folder [folderId] and puts it on the first free cell of that page
     * (or a new page). A folder left with one app turns back into that app.
     */
    fun withRemovedFromFolder(folderId: String, key: AppKey, newId: String): DesktopLayout {
        val (page, item) = item(folderId) ?: return this
        val folder = item as? DesktopItem.Folder ?: return this
        if (key !in folder.apps) return this
        val rest = folder.apps - key
        val remaining: DesktopItem = if (rest.size == 1) DesktopItem.App(folder.id, folder.cell, rest[0]) else folder.copy(apps = rest)
        val updated = replaceAt(page, folder.cell, listOf(remaining))
        val free = updated.firstFreeCell(page)
        return if (free != null) {
            updated.replaceAt(page, free, listOf(DesktopItem.App(newId, free, key)))
        } else {
            updated.copy(pages = updated.pages + DesktopPage(listOf(DesktopItem.App(newId, Cell(0, 0), key))))
        }
    }

    fun withFolderRenamed(folderId: String, name: String): DesktopLayout = copy(
        pages = pages.map { page ->
            page.copy(items = page.items.map { if (it.id == folderId && it is DesktopItem.Folder) it.copy(name = name.trim()) else it })
        },
    )

    /** Removes the folder and puts its apps on free cells, the first one where the folder was. */
    fun withFolderDissolved(folderId: String, newId: (Int) -> String): DesktopLayout {
        val (page, item) = item(folderId) ?: return this
        val folder = item as? DesktopItem.Folder ?: return this
        var layout = replaceAt(page, folder.cell, listOf(DesktopItem.App(folder.id, folder.cell, folder.apps.first())))
        folder.apps.drop(1).forEachIndexed { i, key ->
            val free = layout.firstFreeCell(page)
            layout = if (free != null) {
                layout.replaceAt(page, free, listOf(DesktopItem.App(newId(i), free, key)))
            } else {
                layout.copy(pages = layout.pages + DesktopPage(listOf(DesktopItem.App(newId(i), Cell(0, 0), key))))
            }
        }
        return layout
    }

    fun withPageAdded(): DesktopLayout = copy(pages = pages + DesktopPage())

    /** Removes a page with its icons. The last remaining page is only emptied. */
    fun withPageRemoved(index: Int): DesktopLayout {
        if (index !in pages.indices) return this
        val rest = pages.filterIndexed { i, _ -> i != index }
        return copy(pages = rest.ifEmpty { listOf(DesktopPage()) })
    }

    /** Drops pages without icons, but always keeps one. */
    fun withoutEmptyPages(): DesktopLayout {
        val kept = pages.filter { it.items.isNotEmpty() }
        return copy(pages = kept.ifEmpty { listOf(DesktopPage()) })
    }

    /**
     * Changes the grid size. Icons that no longer fit move to a free cell on their page,
     * or to a new page when their page is full.
     */
    fun withGrid(columns: Int, rows: Int): DesktopLayout {
        val c = columns.coerceIn(MIN_SIZE, MAX_COLUMNS)
        val r = rows.coerceIn(MIN_SIZE, MAX_ROWS)
        val resized = DesktopLayout(c, r, pages.map { page -> DesktopPage(page.items.filter { it.cell.column < c && it.cell.row < r }) })
        var layout = resized
        val overflow = pages.flatMapIndexed { index, page -> page.items.filter { it.cell.column >= c || it.cell.row >= r }.map { index to it } }
        overflow.forEach { (page, item) ->
            val free = layout.firstFreeCell(page)
            layout = if (free != null) {
                layout.replaceAt(page, free, listOf(moveTo(item, free)))
            } else {
                layout.copy(pages = layout.pages + DesktopPage(listOf(moveTo(item, Cell(0, 0)))))
            }
        }
        return layout
    }

    /** Drops apps that are no longer installed; folders shrink or disappear with them. */
    fun keepOnly(installed: Set<AppKey>): DesktopLayout = copy(
        pages = pages.map { page ->
            page.copy(
                items = page.items.mapNotNull { item ->
                    when (item) {
                        is DesktopItem.App -> item.takeIf { it.key in installed }
                        is DesktopItem.Folder -> {
                            val apps = item.apps.filter { it in installed }
                            when (apps.size) {
                                0 -> null
                                1 -> DesktopItem.App(item.id, item.cell, apps[0])
                                else -> item.copy(apps = apps)
                            }
                        }
                    }
                },
            )
        },
    )

    private fun replaceAt(page: Int, cell: Cell, items: List<DesktopItem>): DesktopLayout = copy(
        pages = pages.mapIndexed { index, p ->
            if (index == page) p.copy(items = p.items.filter { it.cell != cell } + items) else p
        },
    )

    private fun moveTo(item: DesktopItem, cell: Cell): DesktopItem = when (item) {
        is DesktopItem.App -> item.copy(cell = cell)
        is DesktopItem.Folder -> item.copy(cell = cell)
    }

    // Storage: one record per line, fields separated by tabs.

    fun serialize(): String = buildString {
        appendLine("grid\t$columns\t$rows\t${pages.size}")
        pages.forEachIndexed { index, page ->
            page.items.forEach { item ->
                val base = listOf(index.toString(), item.cell.column.toString(), item.cell.row.toString(), item.id)
                val fields = when (item) {
                    is DesktopItem.App -> listOf("app") + base + item.key.serialize()
                    is DesktopItem.Folder -> listOf("folder") + base + item.name + item.apps.joinToString(",") { it.serialize() }
                }
                appendLine(fields.joinToString("\t") { it.replace("\t", " ").replace("\n", " ") })
            }
        }
    }

    companion object {
        const val DEFAULT_COLUMNS = 4
        const val DEFAULT_ROWS = 6
        const val MIN_SIZE = 3
        const val MAX_COLUMNS = 6
        const val MAX_ROWS = 9

        /** Reads [serialize] output; broken lines and icons outside the grid or on a taken cell are skipped. */
        fun parse(text: String?): DesktopLayout {
            var columns = DEFAULT_COLUMNS
            var rows = DEFAULT_ROWS
            var pageCount = 1
            val items = mutableListOf<Pair<Int, DesktopItem>>()
            text.orEmpty().lineSequence().forEach { line ->
                val f = line.split('\t')
                when (f.firstOrNull()) {
                    "grid" -> if (f.size >= 4) {
                        columns = f[1].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_COLUMNS) ?: columns
                        rows = f[2].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_ROWS) ?: rows
                        pageCount = f[3].toIntOrNull()?.coerceIn(1, MAX_PAGES) ?: pageCount
                    }
                    "app" -> if (f.size >= 6) {
                        val page = f[1].toIntOrNull()
                        val cell = cellOf(f[2], f[3])
                        val key = AppKey.parse(f[5])
                        if (page != null && cell != null && key != null && f[4].isNotEmpty()) {
                            items += page to DesktopItem.App(f[4], cell, key)
                        }
                    }
                    "folder" -> if (f.size >= 7) {
                        val page = f[1].toIntOrNull()
                        val cell = cellOf(f[2], f[3])
                        val apps = f[6].split(',').mapNotNull { AppKey.parse(it.trim()) }.distinct()
                        if (page != null && cell != null && apps.size >= 2 && f[4].isNotEmpty()) {
                            items += page to DesktopItem.Folder(f[4], cell, f[5], apps)
                        }
                    }
                }
            }
            val pages = (0 until pageCount).map { index ->
                val seen = mutableSetOf<Cell>()
                DesktopPage(
                    items.filter { (page, item) ->
                        page == index && item.cell.column < columns && item.cell.row < rows && seen.add(item.cell)
                    }.map { it.second },
                )
            }
            return DesktopLayout(columns, rows, pages)
        }

        private const val MAX_PAGES = 20

        private fun cellOf(column: String, row: String): Cell? {
            val c = column.toIntOrNull() ?: return null
            val r = row.toIntOrNull() ?: return null
            return if (c >= 0 && r >= 0) Cell(c, r) else null
        }
    }
}
