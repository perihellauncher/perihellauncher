// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IconChoiceTest {
    private val a = AppKey("com.example.a", "com.example.a.Main", 0)
    private val b = AppKey("com.example.b", "com.example.b.Main", 10)

    @Test
    fun choicesSurviveSerialize() {
        val choices = IconChoices()
            .with(a, IconChoice.Own)
            .with(b, IconChoice.Pack("com.example.pack", "camera_alt"))
        assertEquals(choices, IconChoices.parse(choices.serialize()))
    }

    @Test
    fun nullGoesBackToThePack() {
        val choices = IconChoices().with(a, IconChoice.Own).with(a, null)
        assertNull(choices[a])
    }

    @Test
    fun brokenLinesAreSkipped() {
        val text = "nonsense\n${a.serialize()}\town\n${b.serialize()}\tpack-only"
        assertEquals(IconChoices(mapOf(a to IconChoice.Own)), IconChoices.parse(text))
    }

    @Test
    fun appfilterComponents() {
        assertEquals("com.x" to "com.x.Main", IconPackFilter.component("ComponentInfo{com.x/com.x.Main}"))
        assertEquals("com.x" to "com.x.Main", IconPackFilter.component("ComponentInfo{com.x/.Main}"))
        assertNull(IconPackFilter.component("com.x/com.x.Main"))
        assertNull(IconPackFilter.component("ComponentInfo{com.x}"))
    }
}
