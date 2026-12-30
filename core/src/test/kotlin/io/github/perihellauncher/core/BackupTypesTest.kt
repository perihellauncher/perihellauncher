// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackupTypesTest {
    @Test
    fun `every screen position has the kind of portrait`() {
        assertEquals(BackupTypes.INT, BackupTypes.expected("dock", "slots"))
        assertEquals(BackupTypes.INT, BackupTypes.expected("dock", "slots_land"))
        assertEquals(BackupTypes.INT, BackupTypes.expected("drawer", "columns_unfold"))
        assertEquals(BackupTypes.TEXT, BackupTypes.expected("desktop", "layout_land"))
        assertEquals(BackupTypes.TEXT, BackupTypes.expected("options", "not_there"))
    }

    /** Reads the app's own source: a setting added without its kind here would no longer restore. */
    @Test
    fun `the list matches the settings in the app`() {
        val app = File("../app/src/main/java/io/github/perihellauncher")
        val files = mapOf(
            "dock" to "data/DockStore.kt",
            "desktop" to "data/DesktopStore.kt",
            "drawer" to "data/DrawerStore.kt",
            "gestures" to "data/GestureStore.kt",
            "options" to "data/OptionsStore.kt",
            "wallpaper" to "wallpaper/SunWallpaper.kt",
        )
        val kinds = mapOf(
            "boolean" to BackupTypes.BOOLEAN, "int" to BackupTypes.INT, "long" to BackupTypes.LONG,
            "float" to BackupTypes.FLOAT, "string" to BackupTypes.TEXT, "stringSet" to BackupTypes.TEXT_SET,
        )
        val declared = Regex("""\b(boolean|int|long|float|double|string|stringSet)PreferencesKey\((.+)\)""")
        val names = Regex("\"([^\"]+)\"")
        var seen = 0
        files.forEach { (store, path) ->
            File(app, path).readLines().filterNot { it.startsWith("import") }.forEach { line ->
                val match = declared.find(line) ?: return@forEach
                val (kind, argument) = match.destructured
                val found = names.findAll(argument).map { it.groupValues[1] }.toList()
                assertTrue(found.isNotEmpty(), "No name in: $line")
                found.forEachIndexed { i, name ->
                    // The second name of a wallpaper look is the lock screen's, with its prefix.
                    val key = if (i == 1 && "n(" in argument) "lock_$name" else name
                    assertEquals(kinds.getValue(kind), BackupTypes.expected(store, key), "$store/$key")
                    seen++
                }
            }
        }
        assertTrue(seen > 80, "Only $seen settings found")
    }
}
