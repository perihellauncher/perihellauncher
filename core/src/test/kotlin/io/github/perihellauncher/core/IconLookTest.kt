// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals

class IconLookTest {
    private val a = AppKey("com.example.a", "com.example.a.Main", 0)

    @Test
    fun sizesSurviveSerialize() {
        val look = IconLook().withSize(IconPlace.DOCK, 120).withSize(IconPlace.DRAWER, 80)
        assertEquals(look.sizes, IconLook.parseSizes(IconLook.serializeSizes(look.sizes)))
    }

    @Test
    fun sizesStayInRange() {
        val look = IconLook().withSize(IconPlace.DOCK, 400).withSize(IconPlace.SEARCH, 10)
        assertEquals(IconLook.MAX_SIZE, look.size(IconPlace.DOCK))
        assertEquals(IconLook.MIN_SIZE, look.size(IconPlace.SEARCH))
        assertEquals(mapOf(IconPlace.DESKTOP to 150), IconLook.parseSizes("DESKTOP=900,NOPE=80,DRAWER"))
    }

    @Test
    fun defaultSizeIsNotStored() {
        val look = IconLook().withSize(IconPlace.DOCK, 120).withSize(IconPlace.DOCK, 100)
        assertEquals(emptyMap(), look.sizes)
        assertEquals(100, look.largestSize)
    }

    @Test
    fun appSizesSurviveSerialize() {
        val sizes = AppIconSizes().with(a, 180)
        assertEquals(sizes, AppIconSizes.parse(sizes.serialize()))
        assertEquals(180, sizes[a])
        assertEquals(100, sizes.with(a, 100)[a])
        assertEquals(AppIconSizes.MAX, AppIconSizes().with(a, 999)[a])
    }
}
