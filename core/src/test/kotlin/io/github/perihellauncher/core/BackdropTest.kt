// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackdropTest {
    @Test
    fun cropFillsTheScreen() {
        // A landscape photo on an upright screen: full height, a slice of the width.
        val middle = Backdrop.crop(4000, 3000, 1000, 2000, 0.5f, 0.5f)
        assertEquals(Crop(1250, 0, 2750, 3000), middle)
        // The slice moves with the chosen centre but never leaves the photo.
        assertEquals(Crop(0, 0, 1500, 3000), Backdrop.crop(4000, 3000, 1000, 2000, 0f, 0.5f))
        assertEquals(Crop(2500, 0, 4000, 3000), Backdrop.crop(4000, 3000, 1000, 2000, 1f, 0.5f))
        assertEquals(Crop(2000, 0, 3500, 3000), Backdrop.crop(4000, 3000, 1000, 2000, 0.6875f, 0.2f))
    }

    @Test
    fun folderTakesAnotherPhotoEachDay() {
        assertEquals(-1, Backdrop.folderIndex(100, 0, 0))
        assertEquals(1, Backdrop.folderIndex(100, 0, 3))
        assertEquals(2, Backdrop.folderIndex(101, 0, 3))
        assertEquals(0, Backdrop.folderIndex(101, 1, 3))
        assertEquals(2, Backdrop.folderIndex(-1, 0, 3))
    }

    @Test
    fun blurSpreadsLight() {
        val w = 21
        val pixels = IntArray(w * w) { 0xFF000000.toInt() }
        pixels[10 * w + 10] = 0xFFFFFFFF.toInt()
        Backdrop.blur(pixels, w, w, 2)
        val centre = pixels[10 * w + 10] and 0xFF
        val near = pixels[10 * w + 12] and 0xFF
        assertTrue(centre in 1..254, "centre $centre")
        assertTrue(near in 1 until centre, "near $near")
        assertEquals(0, pixels[0] and 0xFF)
        assertEquals(0, Backdrop.blurRadius(0, 1000))
        assertEquals(125, Backdrop.blurRadius(100, 1000))
    }

    @Test
    fun mainColourSkipsBlackAndGrey() {
        val sun = IntArray(1000) { if (it < 900) 0xFF000000.toInt() else 0xFFE0A020.toInt() }
        assertEquals(0xFFE0A020.toInt(), Backdrop.mainColour(sun))
        val grey = IntArray(1000) { 0xFF808080.toInt() }
        assertNull(Backdrop.mainColour(grey))
    }
}
