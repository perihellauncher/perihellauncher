// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ai

/** The standard edition has no internet access, so no AI sorting. */
object AiSorter {
    const val AVAILABLE = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun sort(settings: AiSettings, names: List<String>, language: String): List<SuggestedTab> =
        throw AiSortException("not in this edition")
}
