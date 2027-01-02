// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** The three parts of the Favourites page (the page beside the middle screen). */
enum class LeftPart(val maxRows: Int, val defaultRows: Int) {
    CONTACTS(maxRows = 12, defaultRows = 4),
    PINNED(maxRows = 6, defaultRows = 1),
    MOST_USED(maxRows = 6, defaultRows = 3),
}

/** One part: shown or not, how many rows high, and whether it is folded to just its header. */
data class LeftPartSetting(
    val part: LeftPart,
    val shown: Boolean = true,
    val rows: Int = part.defaultRows,
    val collapsed: Boolean = false,
)

/**
 * Which parts the Favourites page shows, in which order from top to bottom, and how high.
 * Always holds each part exactly once.
 */
data class LeftPageSetup(val parts: List<LeftPartSetting> = DEFAULT) {
    val shown: List<LeftPartSetting> get() = parts.filter { it.shown }

    fun rows(part: LeftPart): Int = parts.first { it.part == part }.rows

    fun withShown(part: LeftPart, shown: Boolean) = change(part) { it.copy(shown = shown) }

    fun withRows(part: LeftPart, rows: Int) = change(part) { it.copy(rows = rows.coerceIn(1, part.maxRows)) }

    fun withCollapsed(part: LeftPart, collapsed: Boolean) = change(part) { it.copy(collapsed = collapsed) }

    /** Moves [part] one place up (-1) or down (+1). */
    fun moved(part: LeftPart, by: Int): LeftPageSetup {
        val from = parts.indexOfFirst { it.part == part }
        val to = (from + by).coerceIn(0, parts.lastIndex)
        if (from == to) return this
        val list = parts.toMutableList()
        list.add(to, list.removeAt(from))
        return LeftPageSetup(list)
    }

    private fun change(part: LeftPart, how: (LeftPartSetting) -> LeftPartSetting) =
        LeftPageSetup(parts.map { if (it.part == part) how(it) else it })

    /** "CONTACTS:1:4:0,PINNED:1:1:1,MOST_USED:0:3:0": part, shown, rows, collapsed (since 0.9.2). */
    fun serialize(): String = parts.joinToString(",") {
        "${it.part.name}:${if (it.shown) 1 else 0}:${it.rows}:${if (it.collapsed) 1 else 0}"
    }

    companion object {
        val DEFAULT = listOf(
            LeftPartSetting(LeftPart.CONTACTS),
            LeftPartSetting(LeftPart.PINNED),
            LeftPartSetting(LeftPart.MOST_USED),
        )

        /**
         * Reads [serialize]. Without it, follows the older choice of four ([legacy]:
         * CONTACTS_FIRST, APPS_FIRST, CONTACTS_ONLY, APPS_ONLY). A part that is missing
         * comes back at the end with its defaults.
         */
        fun parse(text: String?, legacy: String? = null): LeftPageSetup {
            if (text.isNullOrBlank()) return fromLegacy(legacy)
            val read = text.split(',').mapNotNull { field ->
                val bits = field.split(':')
                val part = LeftPart.entries.firstOrNull { it.name == bits.getOrNull(0) } ?: return@mapNotNull null
                LeftPartSetting(
                    part = part,
                    shown = bits.getOrNull(1) != "0",
                    rows = (bits.getOrNull(2)?.toIntOrNull() ?: part.defaultRows).coerceIn(1, part.maxRows),
                    collapsed = bits.getOrNull(3) == "1",
                )
            }.distinctBy { it.part }
            val missing = LeftPart.entries.filter { p -> read.none { it.part == p } }.map { LeftPartSetting(it) }
            return LeftPageSetup(read + missing)
        }

        private fun fromLegacy(name: String?): LeftPageSetup {
            val contacts = LeftPartSetting(LeftPart.CONTACTS)
            val pinned = LeftPartSetting(LeftPart.PINNED)
            val used = LeftPartSetting(LeftPart.MOST_USED)
            return when (name) {
                "APPS_FIRST" -> LeftPageSetup(listOf(pinned, used, contacts))
                "CONTACTS_ONLY" -> LeftPageSetup(listOf(contacts, pinned.copy(shown = false), used.copy(shown = false)))
                "APPS_ONLY" -> LeftPageSetup(listOf(contacts.copy(shown = false), pinned, used))
                else -> LeftPageSetup()
            }
        }
    }
}

/** Reads and writes a list of app keys, one per line. */
object AppKeyList {
    fun parse(text: String?): List<AppKey> =
        text.orEmpty().lineSequence().mapNotNull { AppKey.parse(it.trim()) }.distinct().toList()

    fun serialize(keys: List<AppKey>): String = keys.joinToString("\n") { it.serialize() }

    /** [keys] with [key] moved to [index] (clamped). */
    fun moved(keys: List<AppKey>, key: AppKey, index: Int): List<AppKey> {
        if (key !in keys) return keys
        val list = keys - key
        return list.toMutableList().apply { add(index.coerceIn(0, list.size), key) }
    }
}
