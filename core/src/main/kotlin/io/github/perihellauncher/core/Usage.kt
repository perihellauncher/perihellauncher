// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * How often each app was opened from Perihel, for the "most used" apps on the left page.
 * Counted by Perihel itself, so no usage-access permission is needed.
 *
 * Older launches weigh less: once the total passes [DECAY_AT], every count is halved,
 * so an app you stopped using drops out after a while.
 */
data class UsageCounts(val counts: Map<AppKey, Int> = emptyMap()) {
    fun withLaunch(key: AppKey): UsageCounts {
        val bumped = counts + (key to (counts[key] ?: 0) + 1)
        if (bumped.values.sum() <= DECAY_AT) return UsageCounts(bumped)
        return UsageCounts(bumped.mapValues { it.value / 2 }.filterValues { it > 0 })
    }

    /** The most used apps among [available], most used first; ties by name. */
    fun top(available: List<AppEntry>, limit: Int): List<AppEntry> =
        available
            .filter { (counts[it.key] ?: 0) > 0 }
            .sortedWith(compareByDescending<AppEntry> { counts[it.key] ?: 0 }.thenBy { it.normalizedLabel })
            .take(limit)

    /** One line per app: key, a tab, the count. */
    fun serialize(): String = counts.entries.joinToString("\n") { "${it.key.serialize()}\t${it.value}" }

    companion object {
        const val DECAY_AT = 500

        fun parse(text: String?): UsageCounts {
            if (text.isNullOrBlank()) return UsageCounts()
            val counts = text.lineSequence().mapNotNull { line ->
                val tab = line.lastIndexOf('\t')
                if (tab <= 0) return@mapNotNull null
                val key = AppKey.parse(line.substring(0, tab)) ?: return@mapNotNull null
                val count = line.substring(tab + 1).toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                key to count
            }.toMap()
            return UsageCounts(counts)
        }
    }
}
