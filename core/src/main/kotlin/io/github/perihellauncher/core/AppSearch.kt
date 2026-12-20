// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** Finds apps by name. Works offline and ignores case and accents. */
object AppSearch {
    private val wordSplit = Regex("[\\s\\-_.:]+")

    /**
     * Returns matching apps, best match first.
     *
     * Ranking: exact name, name starts with the query, a word starts with the
     * query, the initials start with the query ("gm" finds "Google Maps"),
     * and finally the query anywhere in the name.
     */
    fun search(apps: List<AppEntry>, query: String, limit: Int = Int.MAX_VALUE): List<AppEntry> {
        val q = TextNormalizer.normalize(query)
        if (q.isEmpty()) return emptyList()
        return apps
            .mapNotNull { app -> score(app.normalizedLabel, q)?.let { app to it } }
            .sortedWith(compareBy({ it.second }, { it.first.normalizedLabel }, { it.first.isWorkProfile }))
            .take(limit)
            .map { it.first }
    }

    /** Lower is better; null means no match. */
    internal fun score(label: String, query: String): Int? {
        val words = label.split(wordSplit).filter { it.isNotEmpty() }
        return when {
            label == query -> 0
            label.startsWith(query) -> 1
            words.any { it.startsWith(query) } -> 2
            words.size > 1 && words.joinToString("") { it.take(1) }.startsWith(query) -> 3
            label.contains(query) -> 4
            else -> null
        }
    }
}
