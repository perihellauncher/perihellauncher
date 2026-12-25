// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** The icon picked for one app in its Edit dialog, instead of what the icon pack gives. */
sealed interface IconChoice {
    /** The app's own icon, even when an icon pack is on. */
    data object Own : IconChoice

    /** A drawable from an icon pack, by its resource name. */
    data class Pack(val packageName: String, val drawable: String) : IconChoice
}

/** The icons picked per app. Apps not in here follow the icon pack. */
data class IconChoices(val choices: Map<AppKey, IconChoice> = emptyMap()) {
    operator fun get(key: AppKey): IconChoice? = choices[key]

    /** Sets the choice for [key]; null goes back to the icon pack. */
    fun with(key: AppKey, choice: IconChoice?): IconChoices =
        IconChoices(if (choice == null) choices - key else choices + (key to choice))

    /** One line per app: the key, then "own" or the pack and drawable, split by tabs. */
    fun serialize(): String = choices.entries.joinToString("\n") { (key, choice) ->
        val value = when (choice) {
            IconChoice.Own -> OWN
            is IconChoice.Pack -> "${choice.packageName}\t${choice.drawable}"
        }
        "${key.serialize()}\t$value"
    }

    companion object {
        private const val OWN = "own"

        fun parse(text: String?): IconChoices {
            if (text.isNullOrBlank()) return IconChoices()
            val map = text.lines().mapNotNull { line ->
                val parts = line.split('\t')
                val key = parts.firstOrNull()?.let(AppKey::parse) ?: return@mapNotNull null
                val choice = when {
                    parts.size == 2 && parts[1] == OWN -> IconChoice.Own
                    parts.size == 3 && parts[1].isNotEmpty() && parts[2].isNotEmpty() -> IconChoice.Pack(parts[1], parts[2])
                    else -> return@mapNotNull null
                }
                key to choice
            }.toMap()
            return IconChoices(map)
        }
    }
}

/** Icon pack files (appfilter.xml) name apps as "ComponentInfo{package/class}". */
object IconPackFilter {
    /** The package and class in an appfilter component, or null when it is malformed. */
    fun component(text: String): Pair<String, String>? {
        val inner = text.trim().removePrefix("ComponentInfo{").removeSuffix("}")
        if (inner.length == text.trim().length) return null
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.lastIndex) return null
        val pkg = inner.substring(0, slash)
        var cls = inner.substring(slash + 1)
        // A short class name is relative to the package.
        if (cls.startsWith('.')) cls = pkg + cls
        return pkg to cls
    }
}
