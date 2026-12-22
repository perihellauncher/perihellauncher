// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * The apps on one dock page, in order from top to bottom, with room for [slots] apps.
 */
data class DockPage(val apps: List<AppKey>, val slots: Int = MAX_APPS) {
    val isFull: Boolean get() = apps.size >= slots

    /** Adds [key] at the end. Does nothing if it is already there or the page is full. */
    fun withAdded(key: AppKey): DockPage =
        if (key in apps || isFull) this else copy(apps = apps + key)

    fun withRemoved(key: AppKey): DockPage = copy(apps = apps - key)

    /**
     * Changes the number of places. Apps below the last place leave the dock; they stay
     * in the drawer like every app.
     */
    fun withSlots(count: Int): DockPage {
        val n = count.coerceIn(MIN_SLOTS, MAX_APPS)
        return DockPage(apps.take(n), n)
    }

    /**
     * Puts [key] at [index], as when an icon is dropped on the dock. An app that is
     * already in the dock moves there; a new app is refused when the page is full.
     */
    fun withInserted(key: AppKey, index: Int): DockPage {
        val rest = apps - key
        if (key !in apps && isFull) return this
        val list = rest.toMutableList()
        list.add(index.coerceIn(0, list.size), key)
        return copy(apps = list)
    }

    /** Moves the app at [from] to position [to]. Out-of-range positions are clamped. */
    fun withMoved(from: Int, to: Int): DockPage {
        if (from !in apps.indices) return this
        val list = apps.toMutableList()
        val item = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), item)
        return copy(apps = list)
    }

    /** Drops apps that are no longer installed. */
    fun keepOnly(installed: Set<AppKey>): DockPage = copy(apps = apps.filter { it in installed })

    /** One key per line, so it can be saved as a single setting. The places are saved apart. */
    fun serialize(): String = apps.joinToString("\n") { it.serialize() }

    companion object {
        /** The most places: 9 fits a S25 in portrait. */
        const val MAX_APPS = 9
        const val MIN_SLOTS = 4
        const val DEFAULT_SLOTS = 5

        val EMPTY = DockPage(emptyList(), DEFAULT_SLOTS)

        /**
         * Reads [serialize] output. Without saved [slots] (a dock from before the setting
         * existed) the dock gets the default, or more when it already holds more apps, so
         * an update never pushes apps out.
         */
        fun parse(text: String?, slots: Int? = null): DockPage {
            val apps = text.orEmpty()
                .lineSequence()
                .mapNotNull { AppKey.parse(it.trim()) }
                .distinct()
                .take(MAX_APPS)
                .toList()
            val n = (slots ?: maxOf(DEFAULT_SLOTS, apps.size)).coerceIn(MIN_SLOTS, MAX_APPS)
            return DockPage(apps.take(n), n)
        }
    }
}
