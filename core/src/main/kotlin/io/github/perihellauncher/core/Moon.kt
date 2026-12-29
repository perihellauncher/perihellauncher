// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The eight phases the moon is named by. */
enum class MoonPhase { NEW, WAXING_CRESCENT, FIRST_QUARTER, WAXING_GIBBOUS, FULL, WANING_GIBBOUS, LAST_QUARTER, WANING_CRESCENT }

/**
 * The moon as seen from the earth at one moment.
 * [phase] runs from 0 (new) over 0.25 (first quarter), 0.5 (full) and 0.75 (last quarter) back to 1;
 * [lit] is the part of the disk in sunlight (0 to 1); [brightLimb] is the direction of the sunlit
 * edge, as an angle from north towards east (radians); [phaseAngle] is the angle sun-moon-earth
 * (0 at full moon, pi at new moon); [distanceKm] is the distance from the earth.
 */
data class MoonState(val phase: Double, val lit: Double, val brightLimb: Double, val phaseAngle: Double, val distanceKm: Double) {
    val name: MoonPhase
        get() = when {
            phase < 0.03 || phase >= 0.97 -> MoonPhase.NEW
            phase < 0.22 -> MoonPhase.WAXING_CRESCENT
            phase < 0.28 -> MoonPhase.FIRST_QUARTER
            phase < 0.47 -> MoonPhase.WAXING_GIBBOUS
            phase < 0.53 -> MoonPhase.FULL
            phase < 0.72 -> MoonPhase.WANING_GIBBOUS
            phase < 0.78 -> MoonPhase.LAST_QUARTER
            else -> MoonPhase.WANING_CRESCENT
        }
}

/**
 * Where the moon and the sun are, after the shortened formulas in Jean Meeus, "Astronomical
 * Algorithms": good to a fraction of a degree, which is plenty for a picture and for sunrise.
 */
object Moon {
    private const val RAD = PI / 180
    private const val DAY_MS = 86_400_000.0
    private const val J1970 = 2_440_588.0
    private const val J2000 = 2_451_545.0
    private const val OBLIQUITY = 23.4397 * RAD
    private const val SUN_KM = 149_598_000.0

    /** The mean distance in km, at which the moon has its usual size. */
    const val MEAN_KM = 385_000.0

    const val MIN_ZOOM = 0.3f
    const val MAX_ZOOM = 1f
    const val DEFAULT_ZOOM = 0.6f

    /** How much of the width of NASA's hourly 730-pixel picture the moon takes at the mean distance. */
    private const val NASA_SHARE = 0.8935

    /** NASA's "Moon Phase and Libration" pages, per year: one picture per hour, north up. */
    private val nasaYears = mapOf(2026 to "a005500/a005587", 2027 to "a005600/a005691")

    /**
     * NASA's picture for the hour of [millis], or null for a year Perihel does not know. The
     * picture's number is the hour of the year (UTC), counted from 1.
     */
    fun nasaUrl(millis: Long): String? {
        val time = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC)
        val dir = nasaYears[time.year] ?: return null
        val start = time.toLocalDate().withDayOfYear(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val frame = (millis - start) / HOUR_MS + 1
        return "https://svs.gsfc.nasa.gov/vis/a000000/$dir/frames/730x730_1x1_30p/moon.%04d.jpg".format(frame)
    }

    /** How much of the width of NASA's picture the moon takes at [distanceKm]. */
    fun nasaShare(distanceKm: Double): Float = (NASA_SHARE * MEAN_KM / distanceKm).toFloat()

    /**
     * The moon's disk on a screen of [width] by [height] pixels, always whole: at zoom 1 as wide as
     * the narrow side less a margin, in the corner, at the edge or in the middle of [spot].
     */
    fun circle(width: Int, height: Int, spot: SunSpot, zoom: Float, scale: Float = 1f): SunCircle {
        // Android shows the home wallpaper up to SYSTEM_ZOOM larger, around the middle of the
        // screen, so the moon is placed in that smaller frame and stays whole either way.
        val w = width / SYSTEM_ZOOM
        val h = height / SYSTEM_ZOOM
        val short = minOf(w, h)
        val margin = short * 0.06f
        // [scale] is the moon's distance; near the earth it grows, but never past the margin.
        val radius = ((short / 2f - margin) * zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) * scale).coerceAtMost(short / 2f - margin)
        // At the top it stays clear of the status bar and the clock, but never lower than the middle.
        val top = (h * 0.1f + radius).coerceAtMost(h / 2f)
        fun along(f: Float, size: Float, low: Float) = when (f) {
            0f -> low
            1f -> size - margin - radius
            else -> size / 2f
        }
        val left = (width - w) / 2f
        val up = (height - h) / 2f
        return SunCircle(left + along(spot.x, w, margin + radius), up + along(spot.y, h, top), radius)
    }

    /** How much larger Android may show the home wallpaper than the screen. */
    const val SYSTEM_ZOOM = 1.1f

    private fun days(millis: Long) = millis / DAY_MS - 0.5 + J1970 - J2000

    private fun rightAscension(l: Double, b: Double) = atan2(sin(l) * cos(OBLIQUITY) - tan(b) * sin(OBLIQUITY), cos(l))
    private fun declination(l: Double, b: Double) = asin(sin(b) * cos(OBLIQUITY) + cos(b) * sin(OBLIQUITY) * sin(l))

    private fun sunAnomaly(d: Double) = RAD * (357.5291 + 0.98560028 * d)
    private fun eclipticLongitude(m: Double): Double {
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        return m + c + RAD * 102.9372 + PI
    }

    private class Sky(val ra: Double, val dec: Double, val km: Double)

    private fun sun(d: Double): Sky {
        val l = eclipticLongitude(sunAnomaly(d))
        return Sky(rightAscension(l, 0.0), declination(l, 0.0), SUN_KM)
    }

    private fun moon(d: Double): Sky {
        val l = RAD * (218.316 + 13.176396 * d)
        val m = RAD * (134.963 + 13.064993 * d)
        val f = RAD * (93.272 + 13.229350 * d)
        val e = RAD * (297.8502 + 12.190749 * d)
        val ms = sunAnomaly(d)
        // The largest periodic terms: the equation of the centre, evection, variation, the annual equation.
        val longitude = l + RAD * (
            6.289 * sin(m) + 1.274 * sin(2 * e - m) + 0.658 * sin(2 * e) + 0.214 * sin(2 * m) -
                0.186 * sin(ms) - 0.114 * sin(2 * f)
            )
        val latitude = RAD * (5.128 * sin(f) + 0.281 * sin(m + f) + 0.278 * sin(m - f) + 0.173 * sin(2 * e - f))
        val km = 385_001.0 - 20_905.0 * cos(m) - 3_699.0 * cos(2 * e - m) - 2_956.0 * cos(2 * e)
        return Sky(rightAscension(longitude, latitude), declination(longitude, latitude), km)
    }

    /** The moon at [millis] (milliseconds since 1970, UTC). */
    fun at(millis: Long): MoonState {
        val d = days(millis)
        val s = sun(d)
        val m = moon(d)
        val elongation = acos((sin(s.dec) * sin(m.dec) + cos(s.dec) * cos(m.dec) * cos(s.ra - m.ra)).coerceIn(-1.0, 1.0))
        val phaseAngle = atan2(s.km * sin(elongation), m.km - s.km * cos(elongation))
        val limb = atan2(cos(s.dec) * sin(s.ra - m.ra), sin(s.dec) * cos(m.dec) - cos(s.dec) * sin(m.dec) * cos(s.ra - m.ra))
        val phase = 0.5 + 0.5 * phaseAngle * (if (limb < 0) -1.0 else 1.0) / PI
        return MoonState(
            phase = ((phase % 1.0) + 1.0) % 1.0,
            lit = (1 + cos(phaseAngle)) / 2,
            brightLimb = limb,
            phaseAngle = phaseAngle,
            distanceKm = m.km,
        )
    }

    /** The first full moon after [millis], to within an hour. */
    fun nextFull(millis: Long): Long {
        var t = millis
        var before = at(t).phase
        repeat(24 * 31) {
            val next = t + HOUR_MS
            val after = at(next).phase
            if (before < 0.5 && after >= 0.5) return if (0.5 - before < after - 0.5) t else next
            t = next
            before = after
        }
        return t
    }

    /**
     * Sunrise and sunset on the day around [noonMillis] at latitude [lat] and longitude [lon]
     * (degrees, east positive). Null for a sun that does not rise or set that day (polar day or night).
     */
    fun sunTimes(noonMillis: Long, lat: Double, lon: Double): Pair<Long, Long>? {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = days(noonMillis)
        val n = kotlin.math.round(d - J0 - lw / (2 * PI))
        val ds = J0 + lw / (2 * PI) + n
        val m = sunAnomaly(ds)
        val l = eclipticLongitude(m)
        val dec = declination(l, 0.0)
        val transit = J2000 + ds + 0.0053 * sin(m) - 0.0069 * sin(2 * l)
        val h0 = -0.833 * RAD
        val cosW = (sin(h0) - sin(phi) * sin(dec)) / (cos(phi) * cos(dec))
        if (cosW < -1 || cosW > 1) return null
        val w = acos(cosW)
        val set = J2000 + J0 + (w + lw) / (2 * PI) + n + 0.0053 * sin(m) - 0.0069 * sin(2 * l)
        val rise = transit - (set - transit)
        return julianToMillis(rise) to julianToMillis(set)
    }

    private const val J0 = 0.0009
    private const val HOUR_MS = 3_600_000L

    private fun julianToMillis(j: Double): Long = ((j + 0.5 - J1970) * DAY_MS).toLong()

    /**
     * Shades a picture of the full moon to [state] in place: [pixels] is [width] by [height] ARGB,
     * the disk has its centre at ([cx], [cy]) and radius [radius], north up. The night side keeps a
     * trace of earthshine. With [southUp] the light comes from the other side, as the picture is
     * turned upside down afterwards.
     */
    fun shade(pixels: IntArray, width: Int, height: Int, cx: Float, cy: Float, radius: Float, state: MoonState, southUp: Boolean = false) {
        // Towards the bright limb on the picture: north is up, east is left.
        val limb = state.brightLimb
        var bx = -sin(limb)
        var by = cos(limb)
        if (southUp) { bx = -bx; by = -by }
        val si = sin(state.phaseAngle)
        val sx = si * bx
        val sy = si * by
        val sz = cos(state.phaseAngle)
        val soft = 0.04
        val top = max(0, (cy - radius - 1).toInt())
        val bottom = min(height - 1, (cy + radius + 1).toInt())
        val left = max(0, (cx - radius - 1).toInt())
        val right = min(width - 1, (cx + radius + 1).toInt())
        for (y in top..bottom) {
            val ny = -(y + 0.5 - cy) / radius
            for (x in left..right) {
                val nx = (x + 0.5 - cx) / radius
                val rr = nx * nx + ny * ny
                if (rr > 1.0) continue
                val nz = sqrt(1.0 - rr)
                val light = nx * sx + ny * sy + nz * sz
                val t = ((light + soft) / (2 * soft)).coerceIn(0.0, 1.0)
                val k = EARTHSHINE + (1 - EARTHSHINE) * t * t * (3 - 2 * t)
                val i = y * width + x
                val p = pixels[i]
                val r = (((p shr 16) and 0xFF) * k).roundToInt()
                val g = (((p shr 8) and 0xFF) * k).roundToInt()
                val b = ((p and 0xFF) * k).roundToInt()
                pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private const val EARTHSHINE = 0.05

    /**
     * Whether the sun is up at [millis] at latitude [lat] and longitude [lon], with [noonMillis]
     * the local noon of that day. In polar day or night it is the season that decides.
     */
    fun isDay(millis: Long, noonMillis: Long, lat: Double, lon: Double): Boolean {
        val times = sunTimes(noonMillis, lat, lon)
        if (times == null) {
            val dec = declination(eclipticLongitude(sunAnomaly(days(millis))), 0.0)
            return sign(dec) == sign(lat)
        }
        return millis >= times.first && millis < times.second
    }
}
