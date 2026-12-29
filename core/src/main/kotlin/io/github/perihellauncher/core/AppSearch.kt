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
     * and finally the query anywhere in the name. A nickname counts the same as the name.
     */
    fun search(apps: List<AppEntry>, query: String, limit: Int = Int.MAX_VALUE): List<AppEntry> {
        val q = TextNormalizer.normalize(query)
        if (q.isEmpty()) return emptyList()
        return apps
            .mapNotNull { app ->
                (listOf(app.normalizedLabel) + app.normalizedNicknames).mapNotNull { score(it, q) }.minOrNull()?.let { app to it }
            }
            .sortedWith(compareBy({ it.second }, { it.first.normalizedLabel }, { it.first.isWorkProfile }))
            .take(limit)
            .map { it.first }
    }

    /**
     * How well [text] matches [query], both as typed (case and accents don't count).
     * Lower is better; null means no match. The same ranking as for apps.
     */
    fun matchScore(text: String, query: String): Int? {
        val q = TextNormalizer.normalize(query)
        if (q.isEmpty()) return null
        return score(TextNormalizer.normalize(text), q)
    }

    /**
     * The [items] that match [query] on their name ([label]) or on one of their [keywords],
     * best first. A keyword match ranks just below the same kind of match on the name.
     */
    fun <T> searchBy(items: List<T>, query: String, label: (T) -> String, keywords: (T) -> List<String> = { emptyList() }): List<T> {
        val q = TextNormalizer.normalize(query)
        if (q.isEmpty()) return emptyList()
        return items.mapNotNull { item ->
            val onName = score(TextNormalizer.normalize(label(item)), q)?.let { it * 2 }
            val onWord = keywords(item).mapNotNull { score(TextNormalizer.normalize(it), q) }.minOrNull()?.let { it * 2 + 1 }
            listOfNotNull(onName, onWord).minOrNull()?.let { item to it }
        }
            .sortedWith(compareBy({ it.second }, { TextNormalizer.normalize(label(it.first)) }))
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
