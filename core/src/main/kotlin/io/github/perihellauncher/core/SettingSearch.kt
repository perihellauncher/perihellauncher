// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * Finds settings from the search bar, where they stand between apps and everything else. So it is
 * stricter than the search inside the settings: what is typed has to start a word, or be a
 * longer piece of the setting's own name.
 */
object SettingSearch {
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** One letter would list half the settings. */
    private const val MIN_QUERY = 2

    /** From here on a piece inside a name counts: "grond" finds "Achtergrond". */
    private const val MIN_INSIDE = 3

    /** A setting that matched; [byName] is false when only the line that explains it did. */
    data class Found<T>(val item: T, val byName: Boolean)

    /**
     * The [items] that hold every word of [query], best first: in the [name], then with the name of
     * the [page] it is on, then with its [summary]. Equal matches keep their order.
     */
    fun <T> find(
        items: List<T>,
        query: String,
        name: (T) -> String,
        page: (T) -> String,
        summary: (T) -> String?,
    ): List<Found<T>> {
        val typed = words(query)
        if (typed.sumOf { it.length } < MIN_QUERY) return emptyList()
        return items.mapNotNull { item ->
            val own = words(name(item))
            val withPage = own + words(page(item))
            val rank = when {
                typed.all { it starts own } -> 0
                typed.all { t -> t starts own || (t.length >= MIN_INSIDE && own.any { t in it }) } -> 1
                typed.all { it starts withPage } -> 2
                typed.any { it.length >= MIN_INSIDE } && typed.all { it starts withPage + words(summary(item).orEmpty()) } -> 3
                else -> null
            }
            rank?.let { it to Found(item, byName = it < 3) }
        }.sortedBy { it.first }.map { it.second }
    }

    private infix fun String.starts(words: List<String>) = words.any { it.startsWith(this) }

    private fun words(text: String) = TextNormalizer.normalize(text).split(separators).filter { it.isNotEmpty() }
}
