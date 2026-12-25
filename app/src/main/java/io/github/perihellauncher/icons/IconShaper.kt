// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.github.perihellauncher.icons

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.material3.MaterialShapes
import androidx.core.graphics.createBitmap
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import io.github.perihellauncher.core.IconLook
import io.github.perihellauncher.core.IconShape

/**
 * Draws app icons in the chosen [IconShape]: adaptive icons are cut into the shape, old-style
 * icons can be put on a white background in it, and icons from an icon pack keep their own
 * outline unless [IconLook.shapePacks] is on. An optional soft shadow goes under the icon.
 */
object IconShaper {
    /** [drawable] as a bitmap of [sizePx] square, in the look of [look]. */
    fun render(drawable: Drawable, look: IconLook, fromPack: Boolean, sizePx: Int): Bitmap {
        val margin = if (look.shadow) (sizePx * SHADOW_MARGIN).toInt() else 0
        val inner = sizePx - 2 * margin
        val content = createBitmap(sizePx, sizePx)
        val canvas = Canvas(content)
        canvas.translate(margin.toFloat(), margin.toFloat())
        val mask = path(look, inner) ?: systemMask(inner)
        val adaptive = drawable as? AdaptiveIconDrawable
        when {
            adaptive != null && (!fromPack || look.shapePacks) -> {
                adaptive.setBounds(0, 0, inner, inner)
                if (look.shape == IconShape.SYSTEM) {
                    adaptive.draw(canvas)
                } else {
                    canvas.save()
                    canvas.clipPath(mask)
                    adaptive.background?.draw(canvas)
                    adaptive.foreground?.draw(canvas)
                    canvas.restore()
                }
            }
            fromPack && look.shapePacks -> {
                canvas.save()
                canvas.clipPath(mask)
                drawable.setBounds(0, 0, inner, inner)
                drawable.draw(canvas)
                canvas.restore()
            }
            !fromPack && adaptive == null && look.reshapeLegacy -> {
                // An old icon on a white tile in the shape, a little smaller so its edges show.
                canvas.drawPath(mask, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                canvas.save()
                canvas.clipPath(mask)
                val inset = (inner * LEGACY_INSET).toInt()
                drawable.setBounds(inset, inset, inner - inset, inner - inset)
                drawable.draw(canvas)
                canvas.restore()
            }
            else -> {
                drawable.setBounds(0, 0, inner, inner)
                drawable.draw(canvas)
            }
        }
        return if (look.shadow) withShadow(content, sizePx) else content
    }

    /** The outline of [look]'s shape filling [sizePx], or null for the phone's own shape. */
    fun path(look: IconLook, sizePx: Int): Path? {
        val polygon = polygon(look) ?: return null
        val path = polygon.toPath()
        // Scale to fit the square, keeping the proportions, and center it.
        val bounds = RectF()
        @Suppress("DEPRECATION")
        path.computeBounds(bounds, true)
        if (bounds.width() <= 0f || bounds.height() <= 0f) return null
        val scale = sizePx / maxOf(bounds.width(), bounds.height())
        val matrix = Matrix().apply {
            postTranslate(-bounds.centerX(), -bounds.centerY())
            postScale(scale, scale)
            postTranslate(sizePx / 2f, sizePx / 2f)
        }
        path.transform(matrix)
        return path
    }

    /** The phone's own icon shape, filling [sizePx]. */
    private fun systemMask(sizePx: Int): Path =
        AdaptiveIconDrawable(ColorDrawable(Color.WHITE), null).apply { setBounds(0, 0, sizePx, sizePx) }.iconMask

    private fun polygon(look: IconLook): RoundedPolygon? = when (look.shape) {
        IconShape.SYSTEM -> null
        // A sun with many small rays: a nod to Perihel's name.
        IconShape.SUN -> RoundedPolygon.star(
            numVerticesPerRadius = 18,
            innerRadius = 0.86f,
            rounding = CornerRounding(0.05f),
            innerRounding = CornerRounding(0.05f),
        )
        IconShape.CIRCLE -> MaterialShapes.Circle
        IconShape.SQUIRCLE -> RoundedPolygon.rectangle(rounding = CornerRounding(0.9f, smoothing = 1f))
        IconShape.ROUNDED -> RoundedPolygon.rectangle(rounding = CornerRounding(look.corner.coerceIn(0, 100) / 100f))
        IconShape.SQUARE -> RoundedPolygon.rectangle()
        IconShape.SLANTED -> MaterialShapes.Slanted
        IconShape.ARCH -> MaterialShapes.Arch
        IconShape.PILL -> MaterialShapes.Pill
        IconShape.DIAMOND -> MaterialShapes.Diamond
        IconShape.PENTAGON -> MaterialShapes.Pentagon
        IconShape.GEM -> MaterialShapes.Gem
        IconShape.COOKIE_4 -> MaterialShapes.Cookie4Sided
        IconShape.COOKIE_6 -> MaterialShapes.Cookie6Sided
        IconShape.COOKIE_9 -> MaterialShapes.Cookie9Sided
        IconShape.COOKIE_12 -> MaterialShapes.Cookie12Sided
        IconShape.SUNNY -> MaterialShapes.Sunny
        IconShape.SOFT_STAR -> MaterialShapes.SoftBurst
        IconShape.CLOVER -> MaterialShapes.Clover4Leaf
        IconShape.FLOWER -> MaterialShapes.Flower
        IconShape.CLOUD -> MaterialShapes.Puffy
        IconShape.HEART -> MaterialShapes.Heart
        IconShape.GHOST -> MaterialShapes.Ghostish
        IconShape.PIXEL_CIRCLE -> MaterialShapes.PixelCircle
    }

    /** [content] with a soft shadow a little below it. */
    private fun withShadow(content: Bitmap, sizePx: Int): Bitmap {
        val out = createBitmap(sizePx, sizePx)
        val canvas = Canvas(out)
        val blur = Paint().apply { maskFilter = BlurMaskFilter(sizePx * SHADOW_BLUR, BlurMaskFilter.Blur.NORMAL) }
        val offset = IntArray(2)
        val alpha = content.extractAlpha(blur, offset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SHADOW_COLOR }
        canvas.drawBitmap(alpha, offset[0].toFloat(), offset[1] + sizePx * SHADOW_DROP, paint)
        canvas.drawBitmap(content, 0f, 0f, null)
        alpha.recycle()
        return out
    }

    private const val SHADOW_MARGIN = 0.03f
    private const val SHADOW_BLUR = 0.025f
    private const val SHADOW_DROP = 0.012f
    private const val SHADOW_COLOR = 0x99000000.toInt()
    private const val LEGACY_INSET = 0.16f
}
