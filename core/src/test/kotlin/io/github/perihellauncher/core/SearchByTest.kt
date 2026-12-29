// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchByTest {
    private data class Page(val name: String, val words: List<String>)

    private val pages = listOf(
        Page("Wifi", listOf("internet", "netwerk")),
        Page("Scherm", listOf("helderheid", "donker thema")),
        Page("Batterij", listOf("energie", "opladen")),
        Page("Netwerk en internet", listOf("mobiele data")),
    )

    private fun find(query: String) = AppSearch.searchBy(pages, query, { it.name }, { it.words }).map { it.name }

    @Test
    fun nameBeforeKeyword() {
        // "Netwerk en internet" starts with it; Wifi only has it as a keyword.
        assertEquals(listOf("Netwerk en internet", "Wifi"), find("netw"))
        assertEquals(listOf("Scherm"), find("helder"))
        assertEquals(listOf("Scherm"), find("thema"))
    }

    @Test
    fun accentsAndCaseDoNotCount() {
        assertEquals(listOf("Batterij"), find("BATT"))
        assertEquals(0, AppSearch.matchScore("Écran", "ecran"))
        assertNull(AppSearch.matchScore("Wifi", ""))
        assertEquals(listOf<String>(), find("zzz"))
    }
}
