// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.util.Locale

/** One letter group in the app drawer, such as "A" with all apps starting with A. */
data class AppSection(
    val letter: String,
    val apps: List<AppEntry>,
)

/** Sorts apps and groups them under letter headers for the A-Z drawer. */
object AlphabetIndex {
    /** Header used for apps that start with a digit or a symbol. */
    const val OTHER = "#"

    /** The header an app belongs under. */
    fun sectionOf(entry: AppEntry): String = sectionOfNormalized(entry.normalizedLabel)

    /** The header for a label that went through [TextNormalizer.normalize]. */
    fun sectionOfNormalized(normalized: String): String {
        val first = normalized.firstOrNull() ?: return OTHER
        return if (first.isLetter()) first.toString().uppercase(Locale.ROOT) else OTHER
    }

    /** Apps in drawer order: by label ignoring case and accents, then by profile. */
    fun sort(apps: List<AppEntry>): List<AppEntry> =
        apps.sortedWith(
            compareBy<AppEntry>(
                { sectionRank(sectionOf(it)) },
                { it.normalizedLabel },
                { it.label },
                { it.isWorkProfile },
                { it.key.packageName },
                { it.key.className },
            ),
        )

    /** Groups sorted apps under headers. "#" comes first, then the letters. */
    fun sections(apps: List<AppEntry>): List<AppSection> =
        sort(apps)
            .groupBy { sectionOf(it) }
            .map { (letter, list) -> AppSection(letter, list) }

    internal fun sectionRank(letter: String): Int = if (letter == OTHER) 0 else 1
}
