// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** The shape app icons are cut into. [SUN] is the default; [SYSTEM] keeps the shape the phone gives them. */
enum class IconShape {
    SUN,
    SYSTEM,
    CIRCLE,
    SQUIRCLE,
    ROUNDED,
    SQUARE,
    SLANTED,
    ARCH,
    PILL,
    DIAMOND,
    PENTAGON,
    GEM,
    COOKIE_4,
    COOKIE_6,
    COOKIE_9,
    COOKIE_12,
    SUNNY,
    SOFT_STAR,
    CLOVER,
    FLOWER,
    CLOUD,
    HEART,
    GHOST,
    PIXEL_CIRCLE,
    ;

    /** The group the shape is listed under in the settings. */
    val group: Group
        get() = when (this) {
            SUN, SYSTEM, CIRCLE, SQUIRCLE, ROUNDED, SQUARE, SLANTED, ARCH, PILL -> Group.CLASSIC
            DIAMOND, PENTAGON, GEM -> Group.ANGULAR
            COOKIE_4, COOKIE_6, COOKIE_9, COOKIE_12, SUNNY, SOFT_STAR -> Group.WAVY
            CLOVER, FLOWER, CLOUD, HEART, GHOST, PIXEL_CIRCLE -> Group.PLAYFUL
        }

    enum class Group { CLASSIC, ANGULAR, WAVY, PLAYFUL }
}

/** Where an icon is shown; each place has its own icon size. */
enum class IconPlace { DOCK, DESKTOP, DRAWER, FOLDER, QUICK, SEARCH }

/**
 * How app icons look. [corner] is the rounding of [IconShape.ROUNDED] in percent; [sizes] holds
 * the size per place in percent, for places that differ from 100.
 */
data class IconLook(
    val shape: IconShape = IconShape.SUN,
    val corner: Int = DEFAULT_CORNER,
    val reshapeLegacy: Boolean = true,
    val shapePacks: Boolean = false,
    val shadow: Boolean = false,
    val wiggle: Boolean = true,
    val sizes: Map<IconPlace, Int> = emptyMap(),
) {
    /** The size at [place] in percent. */
    fun size(place: IconPlace): Int = (sizes[place] ?: DEFAULT_SIZE).coerceIn(MIN_SIZE, MAX_SIZE)

    fun withSize(place: IconPlace, percent: Int): IconLook {
        val value = percent.coerceIn(MIN_SIZE, MAX_SIZE)
        return copy(sizes = if (value == DEFAULT_SIZE) sizes - place else sizes + (place to value))
    }

    /** The largest size of any place, so icons are drawn sharp enough for it. */
    val largestSize: Int get() = IconPlace.entries.maxOf(::size)

    companion object {
        const val DEFAULT_SIZE = 100
        const val MIN_SIZE = 50
        const val MAX_SIZE = 150
        const val DEFAULT_CORNER = 35

        /** "DOCK=120,DRAWER=90": the places whose size is not 100. */
        fun serializeSizes(sizes: Map<IconPlace, Int>): String =
            sizes.entries.sortedBy { it.key.ordinal }.joinToString(",") { "${it.key.name}=${it.value}" }

        fun parseSizes(text: String?): Map<IconPlace, Int> {
            if (text.isNullOrBlank()) return emptyMap()
            return text.split(',').mapNotNull { part ->
                val (name, value) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                val place = IconPlace.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                val percent = value.toIntOrNull()?.coerceIn(MIN_SIZE, MAX_SIZE) ?: return@mapNotNull null
                place to percent
            }.toMap()
        }
    }
}

/** The extra size of single icons, in percent on top of the size of their place. */
data class AppIconSizes(val sizes: Map<AppKey, Int> = emptyMap()) {
    /** The size of [key] in percent; 100 when it has none of its own. */
    operator fun get(key: AppKey): Int = sizes[key] ?: DEFAULT

    fun with(key: AppKey, percent: Int): AppIconSizes {
        val value = percent.coerceIn(MIN, MAX)
        return AppIconSizes(if (value == DEFAULT) sizes - key else sizes + (key to value))
    }

    /** One line per app: the key and the size, split by a tab. */
    fun serialize(): String = sizes.entries.joinToString("\n") { (key, value) -> "${key.serialize()}\t$value" }

    companion object {
        const val DEFAULT = 100
        const val MIN = 50
        const val MAX = 200

        fun parse(text: String?): AppIconSizes {
            if (text.isNullOrBlank()) return AppIconSizes()
            val map = text.lines().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != 2) return@mapNotNull null
                val key = AppKey.parse(parts[0]) ?: return@mapNotNull null
                val value = parts[1].toIntOrNull()?.coerceIn(MIN, MAX) ?: return@mapNotNull null
                key to value
            }.toMap()
            return AppIconSizes(map)
        }
    }
}
