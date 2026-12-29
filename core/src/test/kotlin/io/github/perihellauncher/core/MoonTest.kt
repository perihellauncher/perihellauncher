// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MoonTest {
    private fun utc(text: String) = Instant.parse(text).toEpochMilli()

    @Test
    fun knownPhases() {
        // Full moon 25 January 2024 17:54 UTC, new moon 11 January 2024 11:57 UTC.
        val full = Moon.at(utc("2024-01-25T17:54:00Z"))
        assertTrue(full.lit > 0.99, "full ${full.lit}")
        assertEquals(MoonPhase.FULL, full.name)
        val new = Moon.at(utc("2024-01-11T11:57:00Z"))
        assertTrue(new.lit < 0.01, "new ${new.lit}")
        assertEquals(MoonPhase.NEW, new.name)
        // First quarter 18 January 2024 03:53 UTC: half lit, waxing.
        val quarter = Moon.at(utc("2024-01-18T03:53:00Z"))
        assertTrue(abs(quarter.lit - 0.5) < 0.03, "quarter ${quarter.lit}")
        assertEquals(MoonPhase.FIRST_QUARTER, quarter.name)
    }

    @Test
    fun waxingMoonIsLitOnTheWest() {
        // Seen from the north, a waxing moon is lit on the right: the bright limb points west (angle near 270°).
        val waxing = Moon.at(utc("2024-01-15T12:00:00Z"))
        val degrees = Math.toDegrees(waxing.brightLimb).let { (it + 360) % 360 }
        assertTrue(degrees in 200.0..340.0, "limb $degrees")
    }

    @Test
    fun nextFullMoon() {
        val next = Moon.nextFull(utc("2024-01-12T00:00:00Z"))
        assertTrue(abs(next - utc("2024-01-25T17:54:00Z")) < 3 * 3_600_000L, Instant.ofEpochMilli(next).toString())
    }

    @Test
    fun sunriseInBrussels() {
        val zone = ZoneId.of("Europe/Brussels")
        val place = assertNotNull(Zones.place("Europe/Brussels"))
        val noon = ZonedDateTime.of(LocalDate.of(2024, 6, 21), LocalTime.NOON, zone).toInstant().toEpochMilli()
        val (rise, set) = assertNotNull(Moon.sunTimes(noon, place.first, place.second))
        val riseLocal = Instant.ofEpochMilli(rise).atZone(zone).toLocalTime()
        val setLocal = Instant.ofEpochMilli(set).atZone(zone).toLocalTime()
        // About 05:29 and 22:00 that day.
        assertTrue(abs(riseLocal.toSecondOfDay() - LocalTime.of(5, 29).toSecondOfDay()) < 600, riseLocal.toString())
        assertTrue(abs(setLocal.toSecondOfDay() - LocalTime.of(22, 0).toSecondOfDay()) < 600, setLocal.toString())
        assertTrue(Moon.isDay(noon, noon, place.first, place.second))
        assertTrue(!Moon.isDay(noon + 12 * 3_600_000L, noon, place.first, place.second))
        // Midsummer at the North Cape: the sun never sets.
        assertTrue(Moon.isDay(noon + 12 * 3_600_000L, noon, 71.0, 25.8))
    }

    @Test
    fun shadeDarkensTheNightSide() {
        val size = 101
        val pixels = IntArray(size * size) { 0xFFC8C8C8.toInt() }
        Moon.shade(pixels, size, size, 50.5f, 50.5f, 50f, Moon.at(utc("2024-01-18T03:53:00Z")))
        val west = pixels[50 * size + 90] and 0xFF
        val east = pixels[50 * size + 10] and 0xFF
        assertTrue(west > 150 && east < 30, "west $west east $east")
    }

    @Test
    fun nasaPictureOfTheHour() {
        assertEquals(
            "https://svs.gsfc.nasa.gov/vis/a000000/a005500/a005587/frames/730x730_1x1_30p/moon.8570.jpg",
            Moon.nasaUrl(utc("2026-12-24T01:30:00Z")),
        )
        assertEquals(
            "https://svs.gsfc.nasa.gov/vis/a000000/a005600/a005691/frames/730x730_1x1_30p/moon.0001.jpg",
            Moon.nasaUrl(utc("2027-01-01T00:10:00Z")),
        )
        assertEquals(null, Moon.nasaUrl(utc("2031-05-01T00:00:00Z")))
    }

    @Test
    fun moonStaysOnTheScreen() {
        for (spot in SunSpot.entries) {
            for (scale in listOf(1f, 1.08f)) for ((w, h) in listOf(1080 to 2400, 2400 to 1080)) {
                val c = Moon.circle(w, h, spot, Moon.MAX_ZOOM, scale)
                // Also when Android shows it larger around the middle.
                val z = Moon.SYSTEM_ZOOM
                val x0 = w / 2f + (c.x - c.radius - w / 2f) * z
                val x1 = w / 2f + (c.x + c.radius - w / 2f) * z
                val y0 = h / 2f + (c.y - c.radius - h / 2f) * z
                val y1 = h / 2f + (c.y + c.radius - h / 2f) * z
                assertTrue(x0 >= 0 && x1 <= w && y0 >= 0 && y1 <= h, "${spot.name} $w $scale")
            }
        }
    }

    @Test
    fun topIsNeverBelowTheMiddle() {
        for ((w, h) in listOf(1080 to 2400, 2400 to 1080)) {
            val top = Moon.circle(w, h, SunSpot.entries.first { it.x == 0.5f && it.y == 0f }, Moon.MAX_ZOOM)
            val middle = Moon.circle(w, h, SunSpot.entries.first { it.x == 0.5f && it.y == 0.5f }, Moon.MAX_ZOOM)
            assertTrue(top.y <= middle.y, "$w")
        }
    }
}
