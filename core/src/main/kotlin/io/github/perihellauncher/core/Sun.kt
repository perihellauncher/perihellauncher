// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.time.LocalDate
import java.time.Month

/**
 * A colour of the sun: one wavelength of NASA's Solar Dynamics Observatory ([sdo], the code in
 * its image names), and the nearest one of NOAA's GOES SUVI ([suvi]), when it has one.
 */
enum class SunWavelength(val sdo: String, val suvi: String?) {
    GOLD("0171", "171"),
    RED("0304", "304"),
    BRONZE("0193", "195"),
    PURPLE("0211", null),
    VISIBLE("HMIIC", null),
}

/** Where the sun lies on the screen: in a corner or at an edge partly outside it, or in the middle. */
enum class SunSpot(val x: Float, val y: Float) {
    TOP_LEFT(0f, 0f), TOP(0.5f, 0f), TOP_RIGHT(1f, 0f),
    LEFT(0f, 0.5f), CENTER(0.5f, 0.5f), RIGHT(1f, 0.5f),
    BOTTOM_LEFT(0f, 1f), BOTTOM(0.5f, 1f), BOTTOM_RIGHT(1f, 1f),
}

/** Where the image comes from: the most recent of both, or one of them. */
enum class SunSource { NEWEST, NASA, NOAA }

/** The sun's disk on a screen: its centre and radius in pixels. */
data class SunCircle(val x: Float, val y: Float, val radius: Float)

object Sun {
    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 3f
    const val DEFAULT_ZOOM = 1.4f
    val refreshHours = listOf(1, 3, 6, 12, 24)
    const val DEFAULT_HOURS = 6

    /**
     * The disk of the sun on a screen of [width] by [height] pixels. At zoom 1 the disk is as wide
     * as the narrow side of the screen; its centre lies on the corner or edge of [spot], so a
     * quarter (corner) or half (edge) is seen, or in the middle, whole when it fits.
     */
    fun circle(width: Int, height: Int, spot: SunSpot, zoom: Float): SunCircle {
        val radius = minOf(width, height) / 2f * zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        return SunCircle(spot.x * width, spot.y * height, radius)
    }

    /** Perihelion, when the earth is closest to the sun, falls around 3 January; a few days around it. */
    fun nearPerihelion(date: LocalDate): Boolean = date.month == Month.JANUARY && date.dayOfMonth in 1..6

    /** The NASA image of [wavelength], [size] pixels wide (512, 1024, 2048 or 4096). */
    fun sdoUrl(wavelength: SunWavelength, size: Int): String =
        "https://sdo.gsfc.nasa.gov/assets/img/latest/latest_${size}_${wavelength.sdo}.jpg"

    /** The NOAA image of [wavelength], when NOAA has that colour. */
    fun suviUrl(wavelength: SunWavelength): String? =
        wavelength.suvi?.let { "https://services.swpc.noaa.gov/images/animations/suvi/primary/$it/latest.png" }

    /** The NASA size that is sharp enough for a disk of [diameter] pixels. */
    fun sdoSize(diameter: Float, diskShare: Float): Int {
        val needed = diameter / diskShare
        return listOf(512, 1024, 2048, 4096).firstOrNull { it >= needed } ?: 4096
    }
}
