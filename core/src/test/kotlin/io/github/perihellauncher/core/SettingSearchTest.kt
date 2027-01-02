// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingSearchTest {
    private data class Setting(val name: String, val page: String, val summary: String? = null)

    private val settings = listOf(
        Setting("Plaatsen in het dock", "Dock"),
        Setting("Eindeloos bladeren", "Dock", "Na de laatste pagina komt de eerste"),
        Setting("Achtergrond", "Achtergrond"),
        Setting("Gekoppelde diensten", "Zoeken", "Spotify, GitHub en meer"),
        Setting("Dock", "Dock"),
    )

    private fun search(query: String) = SettingSearch.find(settings, query, { it.name }, { it.page }, { it.summary })
    private fun names(query: String) = search(query).map { it.item.name }

    @Test
    fun nameBeforePage() {
        assertEquals(listOf("Plaatsen in het dock", "Dock", "Eindeloos bladeren"), names("dock"))
    }

    @Test
    fun everyWordCounts() {
        assertEquals(listOf("Eindeloos bladeren"), names("dock eindel"))
        assertEquals(emptyList(), names("dock zzz"))
    }

    @Test
    fun insideANameOnlyFromThreeLetters() {
        assertEquals(listOf("Achtergrond"), names("grond"))
        assertEquals(emptyList(), names("nd"))
    }

    @Test
    fun explanationMatchesAreMarked() {
        assertEquals(listOf(false), search("spotify").map { it.byName })
        assertEquals(listOf(true), search("gekop").map { it.byName })
    }

    @Test
    fun oneLetterOrNothingFindsNothing() {
        assertEquals(emptyList(), names("d"))
        assertEquals(emptyList(), names("  "))
        assertEquals(emptyList(), names("+*"))
    }
}
