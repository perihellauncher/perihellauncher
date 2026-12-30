// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrivateAppsTest {
    private val mail = AppKey("org.mail", "org.mail.Main", 0)
    private val maps = AppKey("org.maps", "org.maps.Main", 0)
    private val work = AppKey("org.mail", "org.mail.Main", 10)
    private val secret = AppKey("org.secret", "org.secret.Main", 11)
    private val space = PrivateApps(setOf(11L))

    @Test
    fun `lists and counts lose only the private app`() {
        val keys = AppKeyList.serialize(listOf(mail, secret, work))
        assertEquals(listOf(mail, work), AppKeyList.parse(space.strip(keys)))
        val usage = UsageCounts(mapOf(mail to 3, secret to 9))
        assertEquals(mapOf(mail to 3), UsageCounts.parse(space.strip(usage.serialize())).counts)
    }

    @Test
    fun `the drawer keeps its tabs and loses private names`() {
        val config = DrawerConfig(
            tabs = listOf(DrawerTab("t", "Tools", setOf(mail, secret))),
            folders = listOf(
                DrawerFolder("f", "t", "Three", listOf(mail, maps, secret)),
                DrawerFolder("g", "t", "Two", listOf(mail, secret)),
            ),
            hidden = setOf(secret),
            renamed = mapOf(secret to "Hush", mail to "Post"),
        )
        val text = space.strip(config.serialize())
        assertFalse("secret" in text || "Hush" in text)
        val read = DrawerConfig.parse(text)
        assertEquals(setOf(mail), read.tabs.single().apps)
        assertEquals(listOf(mail, maps), read.folders.single().apps)
        assertEquals(mapOf(mail to "Post"), read.renamed)
    }

    @Test
    fun `desktop icons folders and widgets`() {
        val text = listOf(
            "grid\t4\t6\t1\t0\t0",
            "app\t0\t0\t0\ta1\t${secret.serialize()}",
            "app\t0\t1\t0\ta2\t${mail.serialize()}",
            "folder\t0\t2\t0\tf1\tMine\t${maps.serialize()},${secret.serialize()}",
            "widget\t0\t0\t1\tw1\t2\t1\tsys:5:11:org.secret/.W\t\tv\t0\t",
            "widget\t0\t0\t2\tw2\t2\t1\tsys:6:0:org.mail/.W\t\tv\t0\t",
        ).joinToString("\n")
        assertEquals(setOf("a1"), space.iconIds(text))
        val stripped = space.strip(text)
        assertFalse("secret" in stripped)
        val items = DesktopLayout.parse(stripped).pages.single().items
        assertEquals(setOf("a2", "f1", "w2"), items.map { it.id }.toSet())
        assertEquals(maps, (items.first { it.id == "f1" } as DesktopItem.App).key)
    }

    @Test
    fun `swipes on and to private apps go`() {
        val gestures = IconGestures.EMPTY
            .with("a1", Swipe.UP, GestureAction.Shortcut("new", "Secret chat"))
            .with("a2", Swipe.UP, GestureAction.OpenApp(secret))
            .with(IconGestures.dockTarget(secret), Swipe.UP, GestureAction.Nothing)
            .with(IconGestures.dockTarget(mail), Swipe.UP, GestureAction.OpenApp(maps))
        val text = space.strip(gestures.serialize(), ids = setOf("a1"))
        assertFalse("ecret" in text)
        assertTrue(IconGestures.dockTarget(mail) in text)
    }

    @Test
    fun `without a private space nothing changes`() {
        val text = "tab\tx\t${secret.serialize()}\n"
        assertEquals(text, PrivateApps(emptySet()).strip(text))
    }
}
