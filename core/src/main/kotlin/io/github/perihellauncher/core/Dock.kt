// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** The apps on one dock page, in order from top to bottom. */
data class DockPage(val apps: List<AppKey>) {
    val isFull: Boolean get() = apps.size >= MAX_APPS

    /** Adds [key] at the end. Does nothing if it is already there or the page is full. */
    fun withAdded(key: AppKey): DockPage =
        if (key in apps || isFull) this else DockPage(apps + key)

    fun withRemoved(key: AppKey): DockPage = DockPage(apps - key)

    /**
     * Puts [key] at [index], as when an icon is dropped on the dock. An app that is
     * already in the dock moves there; a new app is refused when the page is full.
     */
    fun withInserted(key: AppKey, index: Int): DockPage {
        val rest = apps - key
        if (key !in apps && isFull) return this
        val list = rest.toMutableList()
        list.add(index.coerceIn(0, list.size), key)
        return DockPage(list)
    }

    /** Moves the app at [from] to position [to]. Out-of-range positions are clamped. */
    fun withMoved(from: Int, to: Int): DockPage {
        if (from !in apps.indices) return this
        val list = apps.toMutableList()
        val item = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), item)
        return DockPage(list)
    }

    /** Drops apps that are no longer installed. */
    fun keepOnly(installed: Set<AppKey>): DockPage = DockPage(apps.filter { it in installed })

    /** One key per line, so it can be saved as a single setting. */
    fun serialize(): String = apps.joinToString("\n") { it.serialize() }

    companion object {
        /** The design asks for at least 8 to 9 icons; 9 fits a S25 in portrait. */
        const val MAX_APPS = 9

        val EMPTY = DockPage(emptyList())

        fun parse(text: String?): DockPage =
            DockPage(
                text.orEmpty()
                    .lineSequence()
                    .mapNotNull { AppKey.parse(it.trim()) }
                    .distinct()
                    .take(MAX_APPS)
                    .toList(),
            )
    }
}
