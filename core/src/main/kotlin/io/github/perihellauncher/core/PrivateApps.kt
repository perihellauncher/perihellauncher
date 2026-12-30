// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * Takes the apps of the private space out of saved settings, so a backup never tells what is in
 * it. Works on the saved text of the dock, desktops, drawer, gestures and options, which all
 * hold one thing per line with fields between tabs. [serials] are the private profiles.
 */
class PrivateApps(private val serials: Set<Long>) {
    /** Whether [text] is the key of a private app, also as the target of a swipe in the dock. */
    fun isPrivate(text: String): Boolean =
        (AppKey.parse(text.trim()) ?: AppKey.parse(text.substringAfter(':').trim()))?.userSerial in serials

    /** The ids of the desktop icons in [layout] that are private apps: their swipes go too. */
    fun iconIds(layout: String): Set<String> = layout.lineSequence().map { it.split('\t') }
        .filter { it.size >= 6 && it[0] == "app" && isPrivate(it[5]) }
        .map { it[4] }
        .toSet()

    /** [text] without private apps and without the lines about the icons [ids]. */
    fun strip(text: String, ids: Set<String> = emptySet()): String {
        if (serials.isEmpty()) return text
        return text.split('\n').mapNotNull { line(it, ids) }.joinToString("\n")
    }

    private fun line(line: String, ids: Set<String>): String? {
        val f = line.split('\t')
        if (f[0] in ids) return null
        return when {
            f[0] == "tab" && f.size >= 4 -> f.withoutPrivate(3).joinToString("\t")
            f[0] == "folder" && f.size >= 5 -> folder(line, f)
            // A stack with a private widget goes as a whole.
            f.any { isPrivate(it) } || WIDGET.findAll(line).any { it.groupValues[1].toLongOrNull() in serials } -> null
            else -> line
        }
    }

    /** A drawer folder (5 fields) or a desktop folder (7): the apps are the last field. */
    private fun folder(line: String, f: List<String>): String? {
        val left = f.withoutPrivate(f.lastIndex)
        if (left == f) return line
        val apps = left.last().split(',').filter { it.isNotBlank() }
        return when {
            apps.size >= 2 -> left.joinToString("\t")
            // One app left on a desktop: it stays there as an icon. In the drawer it is just loose.
            apps.size == 1 && f.size >= 7 -> (listOf("app") + f.subList(1, 5) + apps).joinToString("\t")
            else -> null
        }
    }

    private fun List<String>.withoutPrivate(index: Int): List<String> {
        val keys = this[index].split(',')
        if (keys.none { isPrivate(it) }) return this
        return toMutableList().also { it[index] = keys.filterNot { k -> isPrivate(k) }.joinToString(",") }
    }

    private companion object {
        /** A widget of an app, as WidgetKind.System saves it: sys:id:profile:provider. */
        val WIDGET = Regex("sys:-?\\d+:(\\d+):")
    }
}
