// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * The directions an icon can be swiped in. [SIDE] is used in the dock, where up and
 * down scroll: it means towards the middle of the screen.
 */
enum class Swipe { UP, DOWN, SIDE }

/** What a swipe on an icon does. */
sealed interface GestureAction {
    /** Opens another app. */
    data class OpenApp(val key: AppKey) : GestureAction

    /** Starts one of the icon's own app shortcuts, such as "New chat". */
    data class Shortcut(val id: String, val label: String) : GestureAction

    /** Opens a folder that is only reachable through this swipe. */
    data class HiddenFolder(val apps: List<AppKey>) : GestureAction

    /** On a desktop folder: opens the folder's first app. */
    data object FirstApp : GestureAction

    /** Does nothing; used to switch off a default, such as [FirstApp] on folders. */
    data object Nothing : GestureAction
}

/**
 * The swipes set on icons, per icon. An icon is named by a target: a desktop item id,
 * or [dockTarget] for an app in the dock.
 */
class IconGestures(private val entries: Map<String, Map<Swipe, GestureAction>> = emptyMap()) {

    /** The swipes set on [target], without defaults. */
    fun of(target: String): Map<Swipe, GestureAction> = entries[target].orEmpty()

    /**
     * What a swipe does, defaults included: swiping up on a folder opens its first app.
     * Null when the swipe does nothing, so the screen below can handle it.
     */
    fun resolve(target: String, swipe: Swipe, isFolder: Boolean): GestureAction? {
        val set = entries[target]?.get(swipe)
        val action = set ?: if (isFolder && swipe == Swipe.UP) GestureAction.FirstApp else null
        return action?.takeUnless { it == GestureAction.Nothing }
    }

    /** Sets [swipe] on [target] to [action]; null removes it, so a default applies again. */
    fun with(target: String, swipe: Swipe, action: GestureAction?): IconGestures {
        val current = entries[target].orEmpty()
        val updated = if (action == null) current - swipe else current + (swipe to action)
        return IconGestures(if (updated.isEmpty()) entries - target else entries + (target to updated))
    }

    /** Gives the swipes of [from] to [to], for an icon that changes place. */
    fun moved(from: String, to: String): IconGestures {
        val set = entries[from] ?: return this
        return IconGestures(entries - from + (to to set))
    }

    /**
     * Drops swipes of icons that no longer exist, and apps that are no longer installed.
     * An empty hidden folder is dropped too.
     */
    fun keepOnly(targets: Set<String>, installed: Set<AppKey>): IconGestures {
        val kept = entries.filterKeys { it in targets }.mapValues { (_, swipes) ->
            swipes.mapNotNull { (swipe, action) ->
                when (action) {
                    is GestureAction.OpenApp -> action.takeIf { it.key in installed }
                    is GestureAction.HiddenFolder ->
                        action.copy(apps = action.apps.filter { it in installed }).takeIf { it.apps.isNotEmpty() }
                    else -> action
                }?.let { swipe to it }
            }.toMap()
        }.filterValues { it.isNotEmpty() }
        return if (kept == entries) this else IconGestures(kept)
    }

    val isEmpty: Boolean get() = entries.isEmpty()

    /** One line per swipe: target, direction, kind and the kind's fields, split by tabs. */
    fun serialize(): String = buildString {
        entries.toSortedMap().forEach { (target, swipes) ->
            swipes.toSortedMap().forEach { (swipe, action) ->
                val fields = when (action) {
                    is GestureAction.OpenApp -> listOf("app", action.key.serialize())
                    is GestureAction.Shortcut -> listOf("shortcut", clean(action.id), clean(action.label))
                    is GestureAction.HiddenFolder -> listOf("folder") + action.apps.map { it.serialize() }
                    GestureAction.FirstApp -> listOf("first")
                    GestureAction.Nothing -> listOf("none")
                }
                append((listOf(clean(target), swipe.name) + fields).joinToString("\t")).append('\n')
            }
        }
    }

    override fun equals(other: Any?): Boolean = other is IconGestures && other.entries == entries
    override fun hashCode(): Int = entries.hashCode()

    companion object {
        val EMPTY = IconGestures()

        private const val DOCK = "dock:"

        fun dockTarget(key: AppKey): String = DOCK + key.serialize()

        fun isDockTarget(target: String): Boolean = target.startsWith(DOCK)

        private fun clean(text: String): String = text.replace('\t', ' ').replace('\n', ' ')

        /** Reads [serialize] output; lines that cannot be read are skipped. */
        fun parse(text: String?): IconGestures {
            if (text.isNullOrBlank()) return EMPTY
            val entries = mutableMapOf<String, MutableMap<Swipe, GestureAction>>()
            text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t')
                if (f.size < 3) return@forEach
                val swipe = Swipe.entries.firstOrNull { it.name == f[1] } ?: return@forEach
                val action = when (f[2]) {
                    "app" -> f.getOrNull(3)?.let(AppKey::parse)?.let { GestureAction.OpenApp(it) }
                    "shortcut" -> if (f.size >= 5 && f[3].isNotEmpty()) GestureAction.Shortcut(f[3], f[4]) else null
                    "folder" -> f.drop(3).mapNotNull(AppKey::parse).takeIf { it.isNotEmpty() }
                        ?.let { GestureAction.HiddenFolder(it) }
                    "first" -> GestureAction.FirstApp
                    "none" -> GestureAction.Nothing
                    else -> null
                } ?: return@forEach
                entries.getOrPut(f[0]) { mutableMapOf() }[swipe] = action
            }
            return IconGestures(entries)
        }
    }
}
