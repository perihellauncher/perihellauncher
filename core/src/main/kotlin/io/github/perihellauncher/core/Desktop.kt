// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core


/**
 * A spot in the desktop grid, counted from the top left. With subgrid positioning on,
 * the numbers count half cells, so an icon at (1, 0) sits between the first two columns.
 */
data class Cell(val column: Int, val row: Int)

/** What a widget shows: a widget of another app, or one of Perihel's own. */
sealed interface WidgetKind {
    /** A widget of an app, by its Android widget id, provider (a flattened component) and profile. */
    data class System(val widgetId: Int, val provider: String, val userSerial: Long) : WidgetKind

    /** Perihel's clock with the date. */
    data object Clock : WidgetKind

    /** A button that opens the app drawer. */
    data object DrawerButton : WidgetKind

    fun serialize(): String = when (this) {
        is System -> "sys:$widgetId:$userSerial:$provider"
        Clock -> "clock"
        DrawerButton -> "drawer"
    }

    companion object {
        fun parse(text: String): WidgetKind? = when {
            text == "clock" -> Clock
            text == "drawer" -> DrawerButton
            text.startsWith("sys:") -> {
                val f = text.split(':', limit = 4)
                val id = f.getOrNull(1)?.toIntOrNull()
                val user = f.getOrNull(2)?.toLongOrNull()
                val provider = f.getOrNull(3)
                if (id != null && user != null && !provider.isNullOrEmpty()) System(id, provider, user) else null
            }
            else -> null
        }
    }
}

/** An item on a desktop page: an app, a folder of apps, or a widget. */
sealed interface DesktopItem {
    val id: String
    val cell: Cell

    /** How many grid cells the item takes across and down. Icons take one. */
    val width: Int get() = 1
    val height: Int get() = 1

    data class App(override val id: String, override val cell: Cell, val key: AppKey) : DesktopItem

    data class Folder(
        override val id: String,
        override val cell: Cell,
        val name: String,
        val apps: List<AppKey>,
    ) : DesktopItem

    data class Widget(
        override val id: String,
        override val cell: Cell,
        override val width: Int,
        override val height: Int,
        val kind: WidgetKind,
    ) : DesktopItem
}

/** True when an area of [w] by [h] steps at [cell] overlaps [item], with items [span] steps per cell. */
fun DesktopItem.overlaps(cell: Cell, w: Int, h: Int, span: Int): Boolean =
    cell.column < this.cell.column + width * span && this.cell.column < cell.column + w &&
        cell.row < this.cell.row + height * span && this.cell.row < cell.row + h

data class DesktopPage(val items: List<DesktopItem> = emptyList()) {
    fun itemAt(cell: Cell): DesktopItem? = items.firstOrNull { it.cell == cell }

    /** The item that an icon at [cell] would overlap, when icons are [span] steps wide and high. */
    fun itemCovering(cell: Cell, span: Int): DesktopItem? = items.firstOrNull { it.overlaps(cell, span, span, span) }

    /** The item under the single step [cell] (a finger), if any. */
    fun itemAtStep(cell: Cell, span: Int): DesktopItem? = items.firstOrNull { it.overlaps(cell, 1, 1, span) }

    /** True when an area of [width] by [height] cells at [cell] overlaps nothing but [except]. */
    fun isFree(cell: Cell, width: Int, height: Int, span: Int, except: String? = null): Boolean =
        items.none { it.id != except && it.overlaps(cell, width * span, height * span, span) }
}

/**
 * All desktop pages with their icons, on a grid of [columns] by [rows].
 * Every change returns a new layout. There is always at least one page.
 *
 * With [subgrid] on, icons can also sit on half cells: positions then count half steps,
 * and every icon covers two steps in each direction.
 */
data class DesktopLayout(
    val columns: Int = DEFAULT_COLUMNS,
    val rows: Int = DEFAULT_ROWS,
    val pages: List<DesktopPage> = listOf(DesktopPage()),
    val subgrid: Boolean = false,
) {
    /** How many positions an icon covers in each direction: 1, or 2 half steps. */
    val span: Int get() = if (subgrid) 2 else 1

    /** The number of positions across and down where an icon can start. */
    val stepColumns: Int get() = if (subgrid) columns * 2 - 1 else columns
    val stepRows: Int get() = if (subgrid) rows * 2 - 1 else rows

    fun item(id: String): Pair<Int, DesktopItem>? {
        pages.forEachIndexed { index, page -> page.items.firstOrNull { it.id == id }?.let { return index to it } }
        return null
    }

    fun inGrid(cell: Cell): Boolean = cell.column in 0 until stepColumns && cell.row in 0 until stepRows

    /** True when an area of [width] by [height] cells at [cell] lies inside the grid. */
    fun fits(cell: Cell, width: Int, height: Int): Boolean =
        cell.column >= 0 && cell.row >= 0 && width >= 1 && height >= 1 &&
            cell.column + width * span <= columns * span && cell.row + height * span <= rows * span

    /** The first spot on [page] where an area of [width] by [height] cells is free, or null. */
    fun firstFreeArea(page: Int, width: Int, height: Int): Cell? {
        val p = pages.getOrNull(page) ?: DesktopPage()
        for (row in 0 until stepRows step span) for (column in 0 until stepColumns step span) {
            val cell = Cell(column, row)
            if (fits(cell, width, height) && p.isFree(cell, width, height, span)) return cell
        }
        return null
    }

    /**
     * Puts [widget] at its cell on [page] when that area is free, else on the first free area
     * of that page, else on a new page (shrunk to the grid when it is bigger). [page] may be
     * one past the last page.
     */
    fun withWidget(page: Int, widget: DesktopItem.Widget): DesktopLayout {
        val w = widget.width.coerceIn(1, columns)
        val h = widget.height.coerceIn(1, rows)
        val target = page.coerceIn(0, pages.size)
        val layout = if (target == pages.size) copy(pages = pages + DesktopPage()) else this
        val p = layout.pages[target]
        val at = widget.cell.takeIf { layout.fits(it, w, h) && p.isFree(it, w, h, span) }
            ?: layout.firstFreeArea(target, w, h)
        return if (at != null) {
            layout.withPageItems(target) { it + widget.copy(cell = at, width = w, height = h) }
        } else {
            layout.copy(pages = layout.pages + DesktopPage(listOf(widget.copy(cell = Cell(0, 0), width = w, height = h))))
        }
    }

    /** Gives widget [id] a new size (and spot), if that area fits and is free. */
    fun withWidgetResized(id: String, cell: Cell, width: Int, height: Int): DesktopLayout {
        val (page, item) = item(id) ?: return this
        if (item !is DesktopItem.Widget) return this
        if (!fits(cell, width, height) || !pages[page].isFree(cell, width, height, span, except = id)) return this
        return withPageItems(page) { items -> items.map { if (it.id == id) item.copy(cell = cell, width = width, height = height) else it } }
    }

    /** The Android widget ids in use, to free the ones that are no longer on any page. */
    fun systemWidgetIds(): Set<Int> = pages.flatMap { it.items }
        .mapNotNull { ((it as? DesktopItem.Widget)?.kind as? WidgetKind.System)?.widgetId }
        .toSet()

    private fun withPageItems(page: Int, change: (List<DesktopItem>) -> List<DesktopItem>): DesktopLayout =
        copy(pages = pages.mapIndexed { index, p -> if (index == page) p.copy(items = change(p.items)) else p })

    /** The icon on [page] that covers [cell], if any. */
    fun itemCovering(page: Int, cell: Cell): DesktopItem? = pages.getOrNull(page)?.itemCovering(cell, span)

    /**
     * The first free spot of a page, left to right and top to bottom, or null when it is full.
     * Whole cells come first; with subgrid positioning, half cells are tried after them.
     */
    fun firstFreeCell(page: Int): Cell? {
        val p = pages.getOrNull(page) ?: DesktopPage()
        for (stride in listOf(span, 1).distinct()) {
            for (row in 0 until stepRows step stride) for (column in 0 until stepColumns step stride) {
                val cell = Cell(column, row)
                if (p.itemCovering(cell, span) == null) return cell
            }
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
        // With half cells, a drop that overlaps an icon lands on that icon.
        val target = layout.pages[page].itemCovering(cell, span)
        val at = target?.cell ?: cell
        val replacement: List<DesktopItem> = when (target) {
            null -> listOf(DesktopItem.App(id, cell, key))
            is DesktopItem.App ->
                if (target.key == key) {
                    listOf(target)
                } else {
                    listOf(DesktopItem.Folder(id, at, folderName.trim(), listOf(target.key, key)))
                }
            is DesktopItem.Folder -> listOf(if (key in target.apps) target else target.copy(apps = target.apps + key))
            // An app dropped on a widget does not land.
            is DesktopItem.Widget -> return this
        }
        return layout.replaceAt(page, at, replacement)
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
        val removed = withPage.withRemoved(id, cleanUp = false)
        // Checked without the icon itself, which may overlap its own new spot by half a cell.
        val target = removed.pages[page].itemCovering(cell, span)
        if (target != null && item is DesktopItem.Folder) return this
        // Icons do not land on widgets; they stay where they were.
        if (target is DesktopItem.Widget && item !is DesktopItem.Widget) return this
        if (item is DesktopItem.Widget && (!removed.fits(cell, item.width, item.height) ||
                !removed.pages[page].isFree(cell, item.width, item.height, span))
        ) {
            return this
        }
        val moved = when (item) {
            is DesktopItem.App -> removed.withAppDropped(page, cell, item.key, item.id, folderName)
            is DesktopItem.Folder -> removed.replaceAt(page, cell, listOf(item.copy(cell = cell)))
            is DesktopItem.Widget -> removed.withPageItems(page) { it + item.copy(cell = cell) }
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
        val updated = withLeftFolder(folderId, key)
        val free = updated.firstFreeCell(page)
        return if (free != null) {
            updated.replaceAt(page, free, listOf(DesktopItem.App(newId, free, key)))
        } else {
            updated.copy(pages = updated.pages + DesktopPage(listOf(DesktopItem.App(newId, Cell(0, 0), key))))
        }
    }

    /**
     * Takes [key] out of folder [folderId] without placing it anywhere, as when it goes to the
     * dock or is dragged off the desktop. A folder left with one app turns back into that app.
     */
    fun withLeftFolder(folderId: String, key: AppKey): DesktopLayout {
        val (page, item) = item(folderId) ?: return this
        val folder = item as? DesktopItem.Folder ?: return this
        if (key !in folder.apps) return this
        val rest = folder.apps - key
        val remaining: DesktopItem = if (rest.size == 1) DesktopItem.App(folder.id, folder.cell, rest[0]) else folder.copy(apps = rest)
        return replaceAt(page, folder.cell, listOf(remaining))
    }

    /**
     * Drags [key] out of folder [folderId] onto [cell] of [page], where it lands like any dropped
     * app: on an empty cell, on another app (a new folder) or in another folder. Dropped back on
     * its own folder, nothing changes.
     */
    fun withTakenFromFolder(folderId: String, key: AppKey, page: Int, cell: Cell, newId: String, folderName: String): DesktopLayout {
        val folder = item(folderId)?.second as? DesktopItem.Folder ?: return this
        if (key !in folder.apps || !inGrid(cell) || page < 0 || page > pages.size) return this
        if (itemCovering(page, cell)?.id == folderId) return this
        if (itemCovering(page, cell) is DesktopItem.Widget) return this
        return withLeftFolder(folderId, key).withAppDropped(page, cell, key, newId, folderName)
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
     * Changes the grid size. Icons that no longer fit move to a free spot on their page,
     * or to a new page when their page is full.
     */
    fun withGrid(columns: Int, rows: Int): DesktopLayout =
        rearranged(columns.coerceIn(MIN_SIZE, MAX_COLUMNS), rows.coerceIn(MIN_SIZE, MAX_ROWS), subgrid) { it }

    /**
     * Turns subgrid positioning on or off. Turning it on keeps every icon where it is;
     * turning it off moves icons on half cells to the whole cell at their top left, or to a
     * free spot when that one is taken.
     */
    fun withSubgrid(on: Boolean): DesktopLayout = when {
        on == subgrid -> this
        on -> rearranged(columns, rows, true) { Cell(it.column * 2, it.row * 2) }
        else -> rearranged(columns, rows, false) { Cell(it.column / 2, it.row / 2) }
    }

    /** Builds the layout for a new grid, with each icon at [place] of its spot when that fits. */
    private fun rearranged(columns: Int, rows: Int, subgrid: Boolean, place: (Cell) -> Cell): DesktopLayout {
        var layout = DesktopLayout(columns, rows, pages.map { DesktopPage() }, subgrid)
        val overflow = mutableListOf<Pair<Int, DesktopItem>>()
        pages.forEachIndexed { index, page ->
            page.items.forEach { item ->
                val cell = place(item.cell)
                if (item is DesktopItem.Widget) {
                    // Widgets keep their size when it still fits, and find another spot otherwise.
                    layout = layout.withWidget(index, item.copy(cell = cell))
                    return@forEach
                }
                if (layout.inGrid(cell) && layout.itemCovering(index, cell) == null) {
                    layout = layout.replaceAt(index, cell, listOf(moveTo(item, cell)))
                } else {
                    overflow += index to item
                }
            }
        }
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
                        is DesktopItem.Widget -> item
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
        is DesktopItem.Widget -> item.copy(cell = cell)
    }

    // Storage: one record per line, fields separated by tabs.

    fun serialize(): String = buildString {
        appendLine("grid\t$columns\t$rows\t${pages.size}\t${if (subgrid) 1 else 0}")
        pages.forEachIndexed { index, page ->
            page.items.forEach { item ->
                val base = listOf(index.toString(), item.cell.column.toString(), item.cell.row.toString(), item.id)
                val fields = when (item) {
                    is DesktopItem.App -> listOf("app") + base + item.key.serialize()
                    is DesktopItem.Folder -> listOf("folder") + base + item.name + item.apps.joinToString(",") { it.serialize() }
                    is DesktopItem.Widget -> listOf("widget") + base + item.width.toString() + item.height.toString() + item.kind.serialize()
                }
                appendLine(fields.joinToString("\t") { it.replace("\t", " ").replace("\n", " ") })
            }
        }
    }

    companion object {
        const val DEFAULT_COLUMNS = 4
        const val DEFAULT_ROWS = 6
        const val MIN_SIZE = 3
        const val MAX_COLUMNS = 8
        const val MAX_ROWS = 10

        /** Reads [serialize] output; broken lines and icons outside the grid or on a taken cell are skipped. */
        fun parse(text: String?): DesktopLayout {
            var columns = DEFAULT_COLUMNS
            var rows = DEFAULT_ROWS
            var pageCount = 1
            var subgrid = false
            val items = mutableListOf<Pair<Int, DesktopItem>>()
            text.orEmpty().lineSequence().forEach { line ->
                val f = line.split('\t')
                when (f.firstOrNull()) {
                    "grid" -> if (f.size >= 4) {
                        columns = f[1].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_COLUMNS) ?: columns
                        rows = f[2].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_ROWS) ?: rows
                        pageCount = f[3].toIntOrNull()?.coerceIn(1, MAX_PAGES) ?: pageCount
                        subgrid = f.getOrNull(4) == "1"
                    }
                    "app" -> if (f.size >= 6) {
                        val page = f[1].toIntOrNull()
                        val cell = cellOf(f[2], f[3])
                        val key = AppKey.parse(f[5])
                        if (page != null && cell != null && key != null && f[4].isNotEmpty()) {
                            items += page to DesktopItem.App(f[4], cell, key)
                        }
                    }
                    "widget" -> if (f.size >= 8) {
                        val page = f[1].toIntOrNull()
                        val cell = cellOf(f[2], f[3])
                        val w = f[5].toIntOrNull()
                        val h = f[6].toIntOrNull()
                        val kind = WidgetKind.parse(f[7])
                        if (page != null && cell != null && w != null && h != null && kind != null && f[4].isNotEmpty()) {
                            items += page to DesktopItem.Widget(f[4], cell, w, h, kind)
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
            val grid = DesktopLayout(columns, rows, subgrid = subgrid)
            val pages = (0 until pageCount).map { index ->
                var page = DesktopPage()
                items.forEach { (p, item) ->
                    if (p != index) return@forEach
                    val ok = if (item is DesktopItem.Widget) {
                        grid.fits(item.cell, item.width, item.height) && page.isFree(item.cell, item.width, item.height, grid.span)
                    } else {
                        grid.inGrid(item.cell) && page.itemCovering(item.cell, grid.span) == null
                    }
                    if (ok) page = DesktopPage(page.items + item)
                }
                page
            }
            return grid.copy(pages = pages)
        }

        private const val MAX_PAGES = 20

        private fun cellOf(column: String, row: String): Cell? {
            val c = column.toIntOrNull() ?: return null
            val r = row.toIntOrNull() ?: return null
            return if (c >= 0 && r >= 0) Cell(c, r) else null
        }
    }
}
