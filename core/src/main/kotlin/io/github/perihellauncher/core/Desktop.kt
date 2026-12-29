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

    /**
     * A widget, or a stack of widgets of the same size on one spot: [kind] is the first,
     * [more] the others, in order. A stack is swiped through, [vertical]ly or sideways.
     * A [bare] widget is drawn a little bigger than its cells, over the margin widgets keep.
     * [locks] says which widgets of it ask for a confirmation first, and how.
     */
    data class Widget(
        override val id: String,
        override val cell: Cell,
        override val width: Int,
        override val height: Int,
        val kind: WidgetKind,
        val more: List<WidgetKind> = emptyList(),
        val vertical: Boolean = true,
        val bare: Boolean = false,
        val locks: Map<WidgetKind, WidgetConfirm> = emptyMap(),
    ) : DesktopItem {
        /** Every widget of the stack, the first one first. */
        val kinds: List<WidgetKind> get() = listOf(kind) + more

        val isStack: Boolean get() = more.isNotEmpty()

        /** How [kind] asks before a tap reaches it. */
        fun confirmOf(kind: WidgetKind): WidgetConfirm = locks[kind] ?: WidgetConfirm.OFF

        /** The same spot and size with [kinds] (at least one) in it; [added] brings their locks along. */
        fun withKinds(kinds: List<WidgetKind>, added: Map<WidgetKind, WidgetConfirm> = emptyMap()): Widget =
            copy(kind = kinds.first(), more = kinds.drop(1), locks = (locks + added).filterKeys { it in kinds })

        /** Just widget [kind] of it, alone, with its own lock. */
        fun single(newId: String, kind: WidgetKind): Widget =
            Widget(newId, cell, width, height, kind, locks = locks.filterKeys { it == kind })
    }
}

/** True when [kind] may be part of a stack; the drawer button belongs in the dock. */
fun WidgetKind.stackable(): Boolean = this != WidgetKind.DrawerButton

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

    /**
     * True when an area of [width] by [height] cells at [cell] overlaps nothing but [except].
     * With [overWidgets], a widget there may lie over other widgets (but never over icons).
     */
    fun isFree(cell: Cell, width: Int, height: Int, span: Int, except: String? = null, overWidgets: Boolean = false): Boolean =
        items.none { it.id != except && !(overWidgets && it is DesktopItem.Widget) && it.overlaps(cell, width * span, height * span, span) }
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
    /** Widgets may lie over each other; the one placed last lies on top. */
    val overlap: Boolean = false,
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

    /** True when a widget of [width] by [height] cells may lie at [cell] of [page]. */
    fun widgetFits(page: Int, cell: Cell, width: Int, height: Int, except: String? = null): Boolean =
        fits(cell, width, height) && (pages.getOrNull(page) ?: DesktopPage()).isFree(cell, width, height, span, except, overlap)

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
     * The widget on [page] that a widget of [width] by [height] cells dropped at [cell] stacks
     * onto: one of exactly that spot and size. Never [except] itself or the drawer button.
     */
    fun stackTarget(page: Int, cell: Cell, width: Int, height: Int, except: String? = null): DesktopItem.Widget? =
        pages.getOrNull(page)?.items?.lastOrNull {
            it is DesktopItem.Widget && it.id != except && it.cell == cell && it.width == width && it.height == height &&
                it.kinds.all { k -> k.stackable() }
        } as? DesktopItem.Widget

    /** Adds [kinds] at the end of the stack [targetId] (a single widget becomes a stack). */
    fun withStacked(targetId: String, kinds: List<WidgetKind>, locks: Map<WidgetKind, WidgetConfirm> = emptyMap()): DesktopLayout {
        if (kinds.isEmpty() || kinds.any { !it.stackable() }) return this
        return withWidgetChanged(targetId) { if (it.kinds.all { k -> k.stackable() }) it.withKinds(it.kinds + kinds, locks) else it }
    }

    /** Moves widget (or stack) [id] onto the stack [targetId], on the same layout. */
    fun withMovedOntoStack(id: String, targetId: String): DesktopLayout {
        if (id == targetId) return this
        val moving = item(id)?.second as? DesktopItem.Widget ?: return this
        if (item(targetId)?.second !is DesktopItem.Widget || moving.kinds.any { !it.stackable() }) return this
        return withRemoved(id, cleanUp = false).withStacked(targetId, moving.kinds, moving.locks).withoutEmptyPages()
    }

    /**
     * Takes widget [index] out of stack [id] and puts it on the first free area of that page
     * (or a new page) as widget [newId]. A stack left with one widget is a plain widget again.
     */
    fun withTakenFromStack(id: String, index: Int, newId: String): DesktopLayout {
        val (page, stack) = item(id) ?: return this
        if (stack !is DesktopItem.Widget || !stack.isStack || index !in stack.kinds.indices) return this
        val kinds = stack.kinds
        val updated = withWidgetChanged(id) { it.withKinds(kinds.filterIndexed { i, _ -> i != index }) }
        return updated.withWidgetElsewhere(page, stack.single(newId, kinds[index]))
    }

    /** Splits stack [id] into single widgets: the first stays, the others go to free areas. */
    fun withStackDissolved(id: String, newId: (Int) -> String): DesktopLayout {
        val (page, stack) = item(id) ?: return this
        if (stack !is DesktopItem.Widget || !stack.isStack) return this
        var layout = withWidgetChanged(id) { it.withKinds(listOf(it.kind)) }
        stack.more.forEachIndexed { i, kind ->
            layout = layout.withWidgetElsewhere(page, stack.single(newId(i), kind))
        }
        return layout
    }

    /** Moves widget [from] of stack [id] to place [to] in it. */
    fun withStackReordered(id: String, from: Int, to: Int): DesktopLayout = withWidgetChanged(id) { stack ->
        val kinds = stack.kinds.toMutableList()
        if (from !in kinds.indices || to !in kinds.indices) return@withWidgetChanged stack
        kinds.add(to, kinds.removeAt(from))
        stack.withKinds(kinds)
    }

    fun withStackVertical(id: String, vertical: Boolean): DesktopLayout = withWidgetChanged(id) { it.copy(vertical = vertical) }

    fun withWidgetBare(id: String, bare: Boolean): DesktopLayout = withWidgetChanged(id) { it.copy(bare = bare) }

    /** Sets how widget [kind] of widget (or stack) [id] asks before a tap reaches it. */
    fun withWidgetConfirm(id: String, kind: WidgetKind, confirm: WidgetConfirm): DesktopLayout = withWidgetChanged(id) {
        if (kind !in it.kinds) it else it.copy(locks = if (confirm == WidgetConfirm.OFF) it.locks - kind else it.locks + (kind to confirm))
    }

    /**
     * Lets widgets lie over each other, or not. Turned off, a widget that lies over another
     * moves to a free spot of its page, or to a new page: no widget is lost.
     */
    fun withOverlap(on: Boolean): DesktopLayout = when {
        on == overlap -> this
        on -> copy(overlap = true)
        else -> copy(overlap = false).rearranged(columns, rows, subgrid) { it }
    }

    private fun withWidgetChanged(id: String, change: (DesktopItem.Widget) -> DesktopItem.Widget): DesktopLayout {
        val (page, item) = item(id) ?: return this
        if (item !is DesktopItem.Widget) return this
        return withPageItems(page) { items -> items.map { if (it.id == id) change(item) else it } }
    }

    /** Puts [widget] on the first free area of [page] (never on its own spot), or on a new page. */
    private fun withWidgetElsewhere(page: Int, widget: DesktopItem.Widget): DesktopLayout {
        val free = firstFreeArea(page, widget.width, widget.height)
        return if (free != null) {
            withPageItems(page) { it + widget.copy(cell = free) }
        } else {
            copy(pages = pages + DesktopPage(listOf(widget.copy(cell = Cell(0, 0)))))
        }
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
        val at = widget.cell.takeIf { layout.widgetFits(target, it, w, h) }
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
        if (!widgetFits(page, cell, width, height, except = id)) return this
        return withPageItems(page) { items -> items.map { if (it.id == id) item.copy(cell = cell, width = width, height = height) else it } }
    }

    /** Puts [new] in place of [old] wherever it is, alone or in a stack; a widget that got a new Android id. */
    fun withWidgetKindReplaced(old: WidgetKind, new: WidgetKind): DesktopLayout = copy(
        pages = pages.map { page ->
            page.copy(
                items = page.items.map { item ->
                    if (item is DesktopItem.Widget && old in item.kinds) {
                        val lock = item.locks[old]
                        item.withKinds(item.kinds.map { if (it == old) new else it }, if (lock != null) mapOf(new to lock) else emptyMap())
                    } else {
                        item
                    }
                },
            )
        },
    )

    /**
     * The same icons and widgets as [source], each where this layout already has it: another
     * screen position has its own arrangement but always the same content. Gone items leave,
     * changed ones (a folder's apps, a stack) take the new content on their own spot, and new
     * ones go to their spot in [source] when that is free here, else to the first free spot.
     */
    fun withContentOf(source: DesktopLayout): DesktopLayout {
        val wanted = source.pages.flatMap { it.items }.associateBy { it.id }
        var layout = (if (overlap == source.overlap) this else withOverlap(source.overlap)).let { base ->
            base.copy(
                pages = base.pages.map { page ->
                    page.copy(
                        items = page.items.mapNotNull { item ->
                            val new = wanted[item.id] ?: return@mapNotNull null
                            when (new) {
                                is DesktopItem.Widget -> new.copy(cell = item.cell, width = item.width, height = item.height)
                                else -> moveTo(new, item.cell)
                            }
                        },
                    )
                },
            )
        }
        // Pages emptied by items that left disappear; pages that were empty stay.
        layout = layout.copy(
            pages = layout.pages.filterIndexed { index, page -> page.items.isNotEmpty() || pages[index].items.isEmpty() }
                .ifEmpty { listOf(DesktopPage()) },
        )
        val have = layout.pages.flatMap { it.items }.map { it.id }.toSet()
        source.pages.forEachIndexed { sourcePage, page ->
            page.items.filter { it.id !in have }.forEach { item ->
                layout = layout.withPlaced(sourcePage.coerceAtMost(layout.pages.size), item)
            }
        }
        return layout
    }

    /** Puts [item] at its own cell on [page] when free, else on the first free spot from there on, else on a new page. */
    private fun withPlaced(page: Int, item: DesktopItem): DesktopLayout {
        if (item is DesktopItem.Widget) {
            val target = (page until pages.size).firstOrNull { firstFreeArea(it, item.width.coerceAtMost(columns), item.height.coerceAtMost(rows)) != null } ?: pages.size
            return withWidget(target, item)
        }
        val cell = item.cell
        if (page < pages.size && inGrid(cell) && pages[page].itemCovering(cell, span) == null) {
            return replaceAt(page, cell, listOf(moveTo(item, cell)))
        }
        for (p in page until pages.size) {
            val free = firstFreeCell(p) ?: continue
            return replaceAt(p, free, listOf(moveTo(item, free)))
        }
        return copy(pages = pages + DesktopPage(listOf(moveTo(item, Cell(0, 0)))))
    }

    /** The Android widget ids in use, to free the ones that are no longer on any page. */
    fun systemWidgetIds(): Set<Int> = pages.flatMap { it.items }
        .flatMap { (it as? DesktopItem.Widget)?.kinds.orEmpty() }
        .mapNotNull { (it as? WidgetKind.System)?.widgetId }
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
        if (item is DesktopItem.Widget && !removed.widgetFits(page, cell, item.width, item.height)) return this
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
        var layout = DesktopLayout(columns, rows, pages.map { DesktopPage() }, subgrid, overlap)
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
        appendLine("grid\t$columns\t$rows\t${pages.size}\t${if (subgrid) 1 else 0}\t${if (overlap) 1 else 0}")
        pages.forEachIndexed { index, page ->
            page.items.forEach { item ->
                val base = listOf(index.toString(), item.cell.column.toString(), item.cell.row.toString(), item.id)
                val fields = when (item) {
                    is DesktopItem.App -> listOf("app") + base + item.key.serialize()
                    is DesktopItem.Folder -> listOf("folder") + base + item.name + item.apps.joinToString(",") { it.serialize() }
                    is DesktopItem.Widget -> listOf("widget") + base + item.width.toString() + item.height.toString() +
                        item.kind.serialize() + item.more.joinToString(STACK_SEPARATOR) { it.serialize() } +
                        (if (item.vertical) "v" else "h") + (if (item.bare) "1" else "0") +
                        item.locks.entries.joinToString(STACK_SEPARATOR) { (kind, confirm) -> confirm.code + LOCK_SEPARATOR + kind.serialize() }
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
            var overlap = false
            val items = mutableListOf<Pair<Int, DesktopItem>>()
            text.orEmpty().lineSequence().forEach { line ->
                val f = line.split('\t')
                when (f.firstOrNull()) {
                    "grid" -> if (f.size >= 4) {
                        columns = f[1].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_COLUMNS) ?: columns
                        rows = f[2].toIntOrNull()?.coerceIn(MIN_SIZE, MAX_ROWS) ?: rows
                        pageCount = f[3].toIntOrNull()?.coerceIn(1, MAX_PAGES) ?: pageCount
                        subgrid = f.getOrNull(4) == "1"
                        overlap = f.getOrNull(5) == "1"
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
                        // Stacks and their look came in 0.6.3; older lines have none of it.
                        val more = f.getOrNull(8).orEmpty().split(STACK_SEPARATOR).filter { it.isNotEmpty() }.mapNotNull(WidgetKind::parse)
                        val vertical = f.getOrNull(9) != "h"
                        val bare = f.getOrNull(10) == "1"
                        // Locks came in 0.8.
                        val locks = f.getOrNull(11).orEmpty().split(STACK_SEPARATOR).mapNotNull { entry ->
                            val confirm = WidgetConfirm.parse(entry.substringBefore(LOCK_SEPARATOR, ""))
                            val locked = WidgetKind.parse(entry.substringAfter(LOCK_SEPARATOR, ""))
                            if (confirm != null && confirm != WidgetConfirm.OFF && locked != null) locked to confirm else null
                        }.toMap()
                        if (page != null && cell != null && w != null && h != null && kind != null && f[4].isNotEmpty()) {
                            items += page to DesktopItem.Widget(f[4], cell, w, h, kind, more, vertical, bare)
                                .let { it.copy(locks = locks.filterKeys { k -> k in it.kinds }) }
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
            val grid = DesktopLayout(columns, rows, subgrid = subgrid, overlap = overlap)
            // A widget on a taken spot is not dropped: it finds a free one afterwards.
            val homeless = mutableListOf<Pair<Int, DesktopItem.Widget>>()
            val pages = (0 until pageCount).map { index ->
                var page = DesktopPage()
                items.forEach { (p, item) ->
                    if (p != index) return@forEach
                    val ok = if (item is DesktopItem.Widget) {
                        grid.fits(item.cell, item.width, item.height) &&
                            page.isFree(item.cell, item.width, item.height, grid.span, overWidgets = overlap)
                    } else {
                        grid.inGrid(item.cell) && page.itemCovering(item.cell, grid.span) == null
                    }
                    if (ok) {
                        page = DesktopPage(page.items + item)
                    } else if (item is DesktopItem.Widget) {
                        homeless += index to item
                    }
                }
                page
            }
            var layout = grid.copy(pages = pages)
            homeless.forEach { (page, widget) -> layout = layout.withWidget(page, widget) }
            return layout
        }

        private const val MAX_PAGES = 20

        /** Between the widgets of a stack; widget kinds never hold it. */
        private const val STACK_SEPARATOR = "|"
        private const val LOCK_SEPARATOR = "@"

        private fun cellOf(column: String, row: String): Cell? {
            val c = column.toIntOrNull() ?: return null
            val r = row.toIntOrNull() ?: return null
            return if (c >= 0 && r >= 0) Cell(c, r) else null
        }
    }
}
