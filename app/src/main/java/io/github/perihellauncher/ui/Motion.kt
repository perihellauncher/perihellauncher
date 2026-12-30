// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Fades in, and grows from [fromScale], the first time it is shown. Compose follows Android's
 * animation scale, so with "Remove animations" on it simply appears.
 */
@Composable
fun Modifier.appearing(fromScale: Float = 1f, durationMs: Int = APPEAR_MS): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        val t = shown.value
        alpha = t
        val scale = fromScale + (1f - fromScale) * t
        scaleX = scale
        scaleY = scale
    }
}

private const val APPEAR_MS = 200
