// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/** Which font a part of Perihel uses. */
sealed interface FontChoice {
    /** The phone's own font, for example the font style chosen on a Samsung. */
    data object System : FontChoice

    /** One of the fonts that ship with Perihel, by its id. */
    data class Bundled(val id: String) : FontChoice

    /** A font file kept in Perihel's own storage: loaded by the user or from the catalogue. */
    data class File(val name: String) : FontChoice

    fun serialize(): String = when (this) {
        System -> SYSTEM
        is Bundled -> "$BUNDLED$id"
        is File -> "$FILE$name"
    }

    companion object {
        private const val SYSTEM = "system"
        private const val BUNDLED = "bundled:"
        private const val FILE = "file:"

        fun parse(text: String?): FontChoice? = when {
            text == null -> null
            text == SYSTEM -> System
            text.startsWith(BUNDLED) && text.length > BUNDLED.length -> Bundled(text.removePrefix(BUNDLED))
            text.startsWith(FILE) && FontFiles.isSafeName(text.removePrefix(FILE)) -> File(text.removePrefix(FILE))
            else -> null
        }
    }
}

/** How thick text is drawn. */
enum class FontWeightChoice { LIGHT, NORMAL, BOLD }

/**
 * The fonts: one for everything, optionally another for the clock, and the size and weight of
 * the labels and of the clock. [labelSize] is in percent.
 */
data class FontSetup(
    val main: FontChoice = FontChoice.System,
    /** Null: the clock uses [main]. */
    val clock: FontChoice? = null,
    val labelSize: Int = DEFAULT_SIZE,
    val labelWeight: FontWeightChoice = FontWeightChoice.NORMAL,
    val clockWeight: FontWeightChoice = FontWeightChoice.LIGHT,
) {
    val clockFont: FontChoice get() = clock ?: main

    companion object {
        const val DEFAULT_SIZE = 100
        const val MIN_SIZE = 80
        const val MAX_SIZE = 130
    }
}

/** Names of font files in Perihel's storage. */
object FontFiles {
    private val allowed = Regex("[A-Za-z0-9._ -]{1,80}")

    /** A plain file name ending in .ttf or .otf, without folders. */
    fun isSafeName(name: String): Boolean =
        allowed.matches(name) && !name.startsWith(".") && (name.endsWith(".ttf", true) || name.endsWith(".otf", true))

    /** A safe name for a file the user picked, keeping its own name where it can. */
    fun nameFor(original: String?): String {
        val base = original.orEmpty().substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_").trimStart('.')
        val withExt = if (base.endsWith(".ttf", true) || base.endsWith(".otf", true)) base else "$base.ttf"
        val name = if (withExt.length > 80) withExt.takeLast(80) else withExt
        return if (isSafeName(name)) name else "font.ttf"
    }
}
