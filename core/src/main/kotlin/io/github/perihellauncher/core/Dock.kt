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

/**
 * All dock pages, from the first to the last. Every page has the same number of places, an
 * app is on one page at most, and there is always at least one page (maybe empty).
 */
data class DockLayout(val pages: List<DockPage>) {
    val slots: Int get() = pages.firstOrNull()?.slots ?: DockPage.DEFAULT_SLOTS

    /** Every app in the dock, page after page. */
    val apps: List<AppKey> get() = pages.flatMap { it.apps }

    fun page(index: Int): DockPage = pages.getOrElse(index) { DockPage(emptyList(), slots) }

    /** The page that holds [key], or -1. */
    fun pageOf(key: AppKey): Int = pages.indexOfFirst { key in it.apps }

    /**
     * Puts [key] at [index] on [page]; [page] may be one past the last page, which makes a new
     * page (up to [MAX_PAGES]). An app from another page moves. Returns this when the page is full.
     */
    fun withInserted(page: Int, key: AppKey, index: Int): DockLayout {
        if (page < 0 || page > pages.size || page >= MAX_PAGES) return this
        val target = page(page)
        val inserted = target.withInserted(key, index)
        if (inserted == target && key !in target.apps) return this
        val list = pages.map { it.withRemoved(key) }.toMutableList()
        if (page == pages.size) list.add(inserted) else list[page] = inserted
        return DockLayout(list).withoutEmptyPages()
    }

    fun withRemoved(key: AppKey): DockLayout = DockLayout(pages.map { it.withRemoved(key) }).withoutEmptyPages()

    /** Changes the places on every page; apps below the last place leave the dock. */
    fun withSlots(count: Int): DockLayout = DockLayout(pages.map { it.withSlots(count) }).withoutEmptyPages()

    fun keepOnly(installed: Set<AppKey>): DockLayout = DockLayout(pages.map { it.keepOnly(installed) }).withoutEmptyPages()

    /**
     * The same apps as [source], in this dock's own order and pages: another screen position
     * has its own arrangement. Apps that left are taken out; new apps go to the first page with
     * room, or a new page. When every page is full they are not shown in this position.
     */
    fun withContentOf(source: DockLayout): DockLayout {
        val wanted = source.apps.toSet()
        var layout = DockLayout(pages.map { page -> page.copy(apps = page.apps.filter { it in wanted }) })
        val have = layout.apps.toSet()
        source.apps.filter { it !in have }.forEach { key ->
            val room = layout.pages.indexOfFirst { !it.isFull }
            layout = when {
                room >= 0 -> DockLayout(layout.pages.mapIndexed { i, p -> if (i == room) p.withAdded(key) else p })
                layout.pages.size < MAX_PAGES -> DockLayout(layout.pages + DockPage(listOf(key), slots))
                else -> layout
            }
        }
        return layout.withoutEmptyPages()
    }

    /** The same apps in the same order on pages of [count] places, for a new screen position. */
    fun rechunked(count: Int): DockLayout {
        val n = count.coerceIn(DockPage.MIN_SLOTS, DockPage.MAX_APPS)
        val chunks = apps.chunked(n).take(MAX_PAGES).map { DockPage(it, n) }
        return DockLayout(chunks.ifEmpty { listOf(DockPage(emptyList(), n)) })
    }

    /** Empty pages disappear; one empty page stays when the whole dock is empty. */
    fun withoutEmptyPages(): DockLayout {
        val kept = pages.filter { it.apps.isNotEmpty() }
        return DockLayout(kept.ifEmpty { listOf(DockPage(emptyList(), slots)) })
    }

    /** The page after [from] when swiping, or null at the end; with [endless] it wraps around. */
    fun nextPage(from: Int, forward: Boolean, endless: Boolean): Int? {
        val to = from + if (forward) 1 else -1
        return when {
            to in pages.indices -> to
            endless && pages.size > 1 -> (to + pages.size) % pages.size
            else -> null
        }
    }

    companion object {
        const val MAX_PAGES = 5

        fun of(page: DockPage) = DockLayout(listOf(page))

        /** Reads one [DockPage.serialize] text per page; all pages get the same places. */
        fun parse(texts: List<String>, slots: Int? = null): DockLayout {
            val parsed = texts.take(MAX_PAGES).map { DockPage.parse(it, slots) }
            val n = slots ?: (parsed.maxOfOrNull { it.slots } ?: DockPage.DEFAULT_SLOTS)
            val seen = mutableSetOf<AppKey>()
            // An app is on one page only: the first page that has it keeps it.
            val pages = parsed.map { page -> DockPage(page.apps.filter { seen.add(it) }, n) }
            return DockLayout(pages).withoutEmptyPages()
        }
    }
}
