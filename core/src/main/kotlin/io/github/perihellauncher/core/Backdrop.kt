// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the wallpaper comes from: the sun, the moon, the sun by day and the moon by night ([SKY]),
 * one photo, a folder of photos, or not from Perihel at all.
 */
enum class WallpaperMode { SUN, MOON, SKY, PHOTO, FOLDER, OFF }

/** The lock screen: left alone, the same picture as the home screen, or one of its own. */
enum class LockMode { OFF, SAME, OWN }

/** The part of an image that is shown, in image pixels. */
data class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** The sums behind Perihel's own wallpapers: cutting a photo to the screen, blur, the folder's photo of the day, the main colour. */
object Backdrop {

    /**
     * The part of an [imageWidth] by [imageHeight] image that fills a [width] by [height] screen,
     * as close as it can get to having ([centerX], [centerY]) (fractions of the image) in the middle.
     */
    fun crop(imageWidth: Int, imageHeight: Int, width: Int, height: Int, centerX: Float, centerY: Float): Crop {
        val scale = max(width.toFloat() / imageWidth, height.toFloat() / imageHeight)
        val w = min(imageWidth, (width / scale).roundToInt()).coerceAtLeast(1)
        val h = min(imageHeight, (height / scale).roundToInt()).coerceAtLeast(1)
        val left = (centerX.coerceIn(0f, 1f) * imageWidth - w / 2f).roundToInt().coerceIn(0, imageWidth - w)
        val top = (centerY.coerceIn(0f, 1f) * imageHeight - h / 2f).roundToInt().coerceIn(0, imageHeight - h)
        return Crop(left, top, left + w, top + h)
    }

    /** Which of [count] photos (sorted by name) is shown on [epochDay]; "next picture" adds to [skip]. */
    fun folderIndex(epochDay: Long, skip: Int, count: Int): Int =
        if (count <= 0) -1 else Math.floorMod(epochDay + skip, count.toLong()).toInt()

    /** The blur radius in pixels for a picture [width] pixels wide: 0 at 0 %, an eighth of the width at 100 %. */
    fun blurRadius(percent: Int, width: Int): Int = (percent.coerceIn(0, 100) / 100f * width / 8f).roundToInt()

    /** Blurs [pixels] (ARGB, [width] by [height]) in place with three box blurs, which comes close to a Gaussian blur. */
    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        if (radius < 1) return
        val r = min(radius, max(width, height))
        val tmp = IntArray(pixels.size)
        repeat(3) {
            boxPass(pixels, tmp, width, height, r, horizontal = true)
            boxPass(tmp, pixels, width, height, r, horizontal = false)
        }
    }

    private fun boxPass(src: IntArray, dst: IntArray, width: Int, height: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) height else width
        val length = if (horizontal) width else height
        val window = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val c = i.coerceIn(0, length - 1)
                return if (horizontal) line * width + c else c * width + line
            }
            var a = 0; var red = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val p = src[at(i)]
                a += p ushr 24; red += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            for (i in 0 until length) {
                dst[at(i)] = ((a / window) shl 24) or ((red / window) shl 16) or ((g / window) shl 8) or (b / window)
                val out = src[at(i - r)]
                val inn = src[at(i + r + 1)]
                a += (inn ushr 24) - (out ushr 24)
                red += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    /**
     * The main colour of a picture: the hue that covers the most of it, counted by how bright and
     * how colourful each pixel is, so black space and grey clouds do not count. Null for a picture
     * without colour.
     */
    fun mainColour(pixels: IntArray): Int? {
        val buckets = 24
        val weight = DoubleArray(buckets)
        val sumR = DoubleArray(buckets)
        val sumG = DoubleArray(buckets)
        val sumB = DoubleArray(buckets)
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val hi = max(r, max(g, b))
            val lo = min(r, min(g, b))
            if (hi < 40) continue
            val saturation = (hi - lo) / hi.toDouble()
            if (saturation < 0.2) continue
            val w = saturation * hi / 255.0
            val hue = hue(r, g, b, hi, lo)
            val bucket = ((hue / 360.0) * buckets).toInt().coerceIn(0, buckets - 1)
            weight[bucket] += w
            sumR[bucket] += r * w
            sumG[bucket] += g * w
            sumB[bucket] += b * w
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: return null
        if (weight[best] < pixels.size * 0.002) return null
        val w = weight[best]
        return (0xFF shl 24) or ((sumR[best] / w).roundToInt() shl 16) or ((sumG[best] / w).roundToInt() shl 8) or (sumB[best] / w).roundToInt()
    }

    private fun hue(r: Int, g: Int, b: Int, hi: Int, lo: Int): Double {
        val d = (hi - lo).toDouble()
        val h = when (hi) {
            r -> ((g - b) / d) % 6
            g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        } * 60
        return if (h < 0) h + 360 else h
    }
}
