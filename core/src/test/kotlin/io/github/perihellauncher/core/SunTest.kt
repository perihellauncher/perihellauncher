// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SunTest {
    @Test
    fun cornerPutsTheCentreOnTheCorner() {
        val c = Sun.circle(1080, 2400, SunSpot.TOP_LEFT, 1f)
        assertEquals(0f, c.x)
        assertEquals(0f, c.y)
        assertEquals(540f, c.radius)
    }

    @Test
    fun middleAndEdges() {
        assertEquals(SunCircle(540f, 1200f, 270f), Sun.circle(1080, 2400, SunSpot.CENTER, 0.5f))
        assertEquals(SunCircle(1080f, 1200f, 540f), Sun.circle(1080, 2400, SunSpot.RIGHT, 1f))
        assertEquals(SunCircle(540f, 2400f, 540f), Sun.circle(1080, 2400, SunSpot.BOTTOM, 1f))
    }

    @Test
    fun zoomStaysInItsRange() {
        assertEquals(1080f * 1.5f, Sun.circle(1080, 2400, SunSpot.CENTER, 9f).radius)
        assertEquals(540f * 0.5f, Sun.circle(1080, 2400, SunSpot.CENTER, 0f).radius)
    }

    @Test
    fun perihelionDays() {
        assertTrue(Sun.nearPerihelion(LocalDate.of(2027, 1, 3)))
        assertFalse(Sun.nearPerihelion(LocalDate.of(2027, 1, 9)))
        assertFalse(Sun.nearPerihelion(LocalDate.of(2026, 12, 30)))
    }

    @Test
    fun urlsAndSizes() {
        assertEquals("https://sdo.gsfc.nasa.gov/assets/img/latest/latest_2048_0171.jpg", Sun.sdoUrl(SunWavelength.GOLD, 2048))
        assertEquals("https://services.swpc.noaa.gov/images/animations/suvi/primary/195/latest.png", Sun.suviUrl(SunWavelength.BRONZE))
        assertNull(Sun.suviUrl(SunWavelength.VISIBLE))
        assertEquals(2048, Sun.sdoSize(1080f, 0.8f))
        assertEquals(4096, Sun.sdoSize(5000f, 0.8f))
    }
}
