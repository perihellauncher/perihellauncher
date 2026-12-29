// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * Identifies one launchable activity for one user profile.
 *
 * The same app can be installed in the personal and the work profile, so the
 * profile is part of the key.
 */
data class AppKey(
    val packageName: String,
    val className: String,
    val userSerial: Long,
) {
    /** Stable text form, used to store keys in settings. */
    fun serialize(): String = "$packageName/$className#$userSerial"

    companion object {
        /** Parses [serialize] output. Returns null for anything malformed. */
        fun parse(text: String): AppKey? {
            val slash = text.indexOf('/')
            val hash = text.lastIndexOf('#')
            if (slash <= 0 || hash <= slash + 1 || hash == text.lastIndex) return null
            val user = text.substring(hash + 1).toLongOrNull() ?: return null
            return AppKey(
                packageName = text.substring(0, slash),
                className = text.substring(slash + 1, hash),
                userSerial = user,
            )
        }
    }
}

/** An app as the launcher shows it. Icons live in the Android layer. */
data class AppEntry(
    val key: AppKey,
    val label: String,
    val isWorkProfile: Boolean = false,
    /** In the private space ("Secure" tab), which the user can lock. */
    val isPrivate: Boolean = false,
    /** The kind of app the app itself declares ([AppCategory]), or [AppCategory.NONE]. */
    val category: Int = AppCategory.NONE,
    /** The user's own extra search words for the app ("b" for the bank), found like the name. */
    val nicknames: List<String> = emptyList(),
) {
    /** The label in a form that ignores case and accents, for sorting and search. */
    val normalizedLabel: String = TextNormalizer.normalize(label)

    val normalizedNicknames: List<String> = nicknames.map(TextNormalizer::normalize).filter(String::isNotEmpty)
}

/**
 * The kinds of app Android knows (the values of ApplicationInfo.category). Many apps declare
 * none; those never land in an automatic tab.
 */
object AppCategory {
    const val NONE = -1
    const val GAME = 0
    const val AUDIO = 1
    const val VIDEO = 2
    const val IMAGE = 3
    const val SOCIAL = 4
    const val NEWS = 5
    const val MAPS = 6
    const val PRODUCTIVITY = 7

    /** In the order the automatic tabs are made. */
    val ALL = listOf(SOCIAL, PRODUCTIVITY, IMAGE, VIDEO, AUDIO, NEWS, MAPS, GAME)
}
