// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private fun key(name: String) = AppKey(name, "$name.Main", 0)

class DesktopLayoutTest {
    private val a = key("a")
    private val b = key("b")
    private val c = key("c")

    @Test
    fun dropOnEmptyCellThenOnAppMakesFolder() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(1, 2), a, "1", "Folder")
            .withAppDropped(0, Cell(1, 2), b, "2", "Folder")
        val folder = assertIs<DesktopItem.Folder>(layout.pages[0].itemAt(Cell(1, 2)))
        assertEquals(listOf(a, b), folder.apps)
        val more = layout.withAppDropped(0, Cell(1, 2), c, "3", "Folder")
        assertEquals(listOf(a, b, c), (more.pages[0].itemAt(Cell(1, 2)) as DesktopItem.Folder).apps)
    }

    @Test
    fun droppingPastTheLastPageAddsAPage() {
        val layout = DesktopLayout().withAppDropped(0, Cell(0, 0), a, "1", "F").withAppDropped(1, Cell(0, 0), b, "2", "F")
        assertEquals(2, layout.pages.size)
        assertEquals(layout, layout.withAppDropped(5, Cell(0, 0), c, "3", "F"))
    }

    @Test
    fun moveLeavesNoEmptyPages() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(1, Cell(0, 0), b, "2", "F")
            .withMoved("2", 0, Cell(3, 5), "F")
        assertEquals(1, layout.pages.size)
        assertEquals(b, (layout.pages[0].itemAt(Cell(3, 5)) as DesktopItem.App).key)
    }

    @Test
    fun movingAnAppOntoAnAppMakesAFolderAndAFolderCannotLandOnAnIcon() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(0, Cell(1, 0), b, "2", "F")
            .withMoved("2", 0, Cell(0, 0), "F")
        assertIs<DesktopItem.Folder>(layout.pages[0].itemAt(Cell(0, 0)))
        assertNull(layout.pages[0].itemAt(Cell(1, 0)))
        val withC = layout.withAppDropped(0, Cell(2, 2), c, "3", "F")
        val folderId = withC.pages[0].itemAt(Cell(0, 0))!!.id
        assertEquals(withC, withC.withMoved(folderId, 0, Cell(2, 2), "F"))
    }

    @Test
    fun takingAnAppOutOfATwoAppFolderLeavesAnApp() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(0, Cell(0, 0), b, "2", "F")
        val folderId = layout.pages[0].itemAt(Cell(0, 0))!!.id
        val out = layout.withRemovedFromFolder(folderId, a, "9")
        assertEquals(b, (out.pages[0].itemAt(Cell(0, 0)) as DesktopItem.App).key)
        assertEquals(a, (out.pages[0].itemAt(Cell(1, 0)) as DesktopItem.App).key)
    }

    @Test
    fun dragOutOfFolderLandsOnTheCell() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(0, Cell(0, 0), b, "2", "F")
            .withAppDropped(0, Cell(0, 0), c, "3", "F")
        val folderId = layout.pages[0].itemAt(Cell(0, 0))!!.id
        val out = layout.withTakenFromFolder(folderId, a, 0, Cell(3, 4), "9", "F")
        assertEquals(listOf(b, c), (out.pages[0].itemAt(Cell(0, 0)) as DesktopItem.Folder).apps)
        assertEquals(a, (out.pages[0].itemAt(Cell(3, 4)) as DesktopItem.App).key)
        // Back on its own folder: nothing changes.
        assertEquals(layout, layout.withTakenFromFolder(folderId, a, 0, Cell(0, 0), "9", "F"))
        // The second-last app out: the folder turns back into the last app.
        val two = out.withTakenFromFolder(folderId, b, 0, Cell(1, 1), "8", "F")
        assertEquals(c, (two.pages[0].itemAt(Cell(0, 0)) as DesktopItem.App).key)
        assertEquals(b, (two.pages[0].itemAt(Cell(1, 1)) as DesktopItem.App).key)
        // Off the desktop: the app leaves the folder and goes nowhere.
        val left = layout.withLeftFolder(folderId, a)
        assertEquals(listOf(b, c), (left.pages[0].itemAt(Cell(0, 0)) as DesktopItem.Folder).apps)
        assertEquals(1, left.pages[0].items.size)
    }

    @Test
    fun dissolveSpreadsTheApps() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(2, 2), a, "1", "F")
            .withAppDropped(0, Cell(2, 2), b, "2", "F")
            .withAppDropped(0, Cell(2, 2), c, "3", "F")
        val folderId = layout.pages[0].itemAt(Cell(2, 2))!!.id
        val out = layout.withFolderDissolved(folderId) { "n$it" }
        assertEquals(setOf(a, b, c), out.pages[0].items.map { (it as DesktopItem.App).key }.toSet())
        assertEquals(a, (out.pages[0].itemAt(Cell(2, 2)) as DesktopItem.App).key)
    }

    @Test
    fun smallerGridMovesIconsInside() {
        val layout = DesktopLayout().withAppDropped(0, Cell(3, 5), a, "1", "F").withGrid(3, 4)
        val item = layout.pages[0].items.single()
        assertEquals(Cell(0, 0), item.cell)
        assertEquals(3, layout.columns)
        assertEquals(4, layout.rows)
    }

    @Test
    fun uninstalledAppsDisappear() {
        val layout = DesktopLayout()
            .withAppDropped(0, Cell(0, 0), a, "1", "F")
            .withAppDropped(0, Cell(0, 0), b, "2", "F")
            .withAppDropped(0, Cell(1, 1), c, "3", "F")
            .keepOnly(setOf(a))
        assertEquals(listOf<DesktopItem>(DesktopItem.App("2", Cell(0, 0), a)), layout.pages[0].items)
    }

    @Test
    fun pagesAddAndRemove() {
        val layout = DesktopLayout().withPageAdded().withPageAdded()
        assertEquals(3, layout.pages.size)
        assertEquals(1, layout.withPageRemoved(0).withPageRemoved(0).withPageRemoved(0).pages.size)
        assertEquals(1, layout.withoutEmptyPages().pages.size)
    }

    @Test
    fun storageRoundTrip() {
        val layout = DesktopLayout(5, 7)
            .withAppDropped(0, Cell(4, 6), a, "1", "F")
            .withAppDropped(1, Cell(0, 0), b, "2", "My\tfolder")
            .withAppDropped(1, Cell(0, 0), c, "3", "My\tfolder")
            .withPageAdded()
        val parsed = DesktopLayout.parse(layout.serialize())
        assertEquals(layout.copy(pages = layout.pages.map { p -> p.copy(items = p.items.map { if (it is DesktopItem.Folder) it.copy(name = "My folder") else it }) }), parsed)
        assertEquals(DesktopLayout(), DesktopLayout.parse("garbage\napp\t0"))
    }

    @Test
    fun subgridKeepsIconsAndAllowsHalfCells() {
        val layout = DesktopLayout().withAppDropped(0, Cell(1, 2), a, "1", "F").withSubgrid(true)
        assertEquals(Cell(2, 4), layout.pages[0].items.single().cell)
        assertEquals(7, layout.stepColumns)
        // Half a cell to the right of a: still free, since icons cover two half steps.
        val moved = layout.withAppDropped(0, Cell(4, 4), b, "2", "F")
        assertEquals(2, moved.pages[0].items.size)
        // Overlapping a by half a cell lands on a and makes a folder there.
        val folder = moved.withAppDropped(0, Cell(3, 5), c, "3", "F")
        assertIs<DesktopItem.Folder>(folder.pages[0].itemAt(Cell(2, 4)))
    }

    @Test
    fun movingAnIconHalfACellIsNotADropOnItself() {
        val layout = DesktopLayout(subgrid = true).withAppDropped(0, Cell(0, 0), a, "1", "F")
        val moved = layout.withMoved("1", 0, Cell(1, 0), "F")
        assertEquals(Cell(1, 0), moved.pages[0].items.single().cell)
        assertIs<DesktopItem.App>(moved.pages[0].items.single())
    }

    @Test
    fun subgridOffSnapsAndResolvesClashes() {
        val layout = DesktopLayout(subgrid = true)
            .withAppDropped(0, Cell(1, 0), a, "1", "F")
            .withAppDropped(0, Cell(3, 0), b, "2", "F")
            .withSubgrid(false)
        val cells = layout.pages[0].items.associate { it.id to it.cell }
        assertEquals(Cell(0, 0), cells["1"])
        assertEquals(Cell(1, 0), cells["2"])
    }

    @Test
    fun subgridSurvivesSaving() {
        val layout = DesktopLayout(5, 7, subgrid = true).withAppDropped(0, Cell(3, 1), a, "1", "F")
        val back = DesktopLayout.parse(layout.serialize())
        assertEquals(layout, back)
        // Older saves have no subgrid field.
        assertEquals(false, DesktopLayout.parse("grid\t4\t6\t1").subgrid)
    }

    @Test
    fun gridGoesUpToEightByTen() {
        val layout = DesktopLayout().withGrid(12, 12)
        assertEquals(8, layout.columns)
        assertEquals(10, layout.rows)
    }
}
