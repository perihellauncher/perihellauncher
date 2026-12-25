// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FontChoiceTest {
    @Test
    fun choicesSurviveSerialize() {
        listOf(FontChoice.System, FontChoice.Bundled("inter"), FontChoice.File("My Font.ttf")).forEach {
            assertEquals(it, FontChoice.parse(it.serialize()))
        }
    }

    @Test
    fun unsafeFileNamesAreRefused() {
        assertNull(FontChoice.parse("file:../../secret.ttf"))
        assertNull(FontChoice.parse("file:font.exe"))
        assertNull(FontChoice.parse("nonsense"))
        assertFalse(FontFiles.isSafeName(".hidden.ttf"))
        assertTrue(FontFiles.isSafeName("Inter-Regular.otf"))
    }

    @Test
    fun pickedNamesAreMadeSafe() {
        assertEquals("Fun_Font.ttf", FontFiles.nameFor("Fun/Font.ttf".replace("/", "_")))
        assertEquals("evil.ttf", FontFiles.nameFor("../../evil.ttf"))
        assertEquals("font.ttf", FontFiles.nameFor(null))
        assertEquals("Roboto.otf", FontFiles.nameFor("Roboto.otf"))
    }

    @Test
    fun clockFollowsMainUnlessSet() {
        val setup = FontSetup(main = FontChoice.Bundled("inter"))
        assertEquals(FontChoice.Bundled("inter"), setup.clockFont)
        assertEquals(FontChoice.System, setup.copy(clock = FontChoice.System).clockFont)
    }
}
