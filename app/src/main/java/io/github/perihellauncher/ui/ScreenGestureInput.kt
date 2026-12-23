// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.core.ScreenGesture
import kotlin.math.abs

/**
 * Two-finger gestures on a screen: pinch, and two fingers up or down. As soon as a second
 * finger touches, the gesture belongs to this screen, so one-finger swipes, the pages and
 * the icons below do not react to it. Double tap is handled with the other taps.
 */
@Composable
fun Modifier.twoFingerGestures(handlers: Map<ScreenGesture, () -> Unit>): Modifier {
    val current by rememberUpdatedState(handlers)
    val swipePx = with(LocalDensity.current) { TWO_FINGER_SWIPE.toPx() }
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var start: Pair<Offset, Float>? = null
            var done = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size >= 2 || start != null) {
                    if (pressed.size >= 2 && !done) {
                        val now = centreAndSpan(pressed)
                        val from = start ?: now.also { start = it }
                        val dy = now.first.y - from.first.y
                        val gesture = when {
                            now.second < from.second * PINCH_RATIO -> ScreenGesture.PINCH
                            abs(now.second - from.second) < from.second * STEADY_RATIO && dy > swipePx -> ScreenGesture.TWO_FINGERS_DOWN
                            abs(now.second - from.second) < from.second * STEADY_RATIO && dy < -swipePx -> ScreenGesture.TWO_FINGERS_UP
                            else -> null
                        }
                        if (gesture != null) {
                            done = true
                            current[gesture]?.invoke()
                        }
                    }
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}

private fun centreAndSpan(pointers: List<PointerInputChange>): Pair<Offset, Float> {
    val centre = pointers.fold(Offset.Zero) { sum, p -> sum + p.position } / pointers.size.toFloat()
    val span = pointers.map { (it.position - centre).getDistance() }.average().toFloat()
    return centre to span
}

private val TWO_FINGER_SWIPE = 56.dp
private const val PINCH_RATIO = 0.7f
private const val STEADY_RATIO = 0.35f

/**
 * Swiping up or down, in steps: [onStep] runs with true (up) or false (down) for every [step]
 * the finger travels, or only for the first step with [once]. Taken only when the finger moves
 * before a long press would start, so holding and dragging an icon keeps working. With
 * [startsAt], only gestures that start where it returns true are taken.
 */
@Composable
fun Modifier.dockSwipeSteps(
    onStep: ((up: Boolean) -> Unit)?,
    paused: Boolean = false,
    step: Dp = DOCK_STEP,
    once: Boolean = false,
    startsAt: ((at: Offset, width: Int) -> Boolean)? = null,
): Modifier {
    if (onStep == null) return this
    val current by rememberUpdatedState(onStep)
    // Read inside the gesture instead of removing the modifier: changing the dock's modifiers
    // while an icon starts dragging would cancel that drag.
    val isPaused by rememberUpdatedState(paused)
    val currentStartsAt by rememberUpdatedState(startsAt)
    val stepPx = with(LocalDensity.current) { step.toPx() }
    return pointerInput(once) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (isPaused) return@awaitEachGesture
            if (currentStartsAt?.invoke(down.position, size.width) == false) return@awaitEachGesture
            var travelled = 0f
            var claimed = false
            var fired = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dy = change.position.y - change.previousPosition.y
                if (!claimed) {
                    if (isPaused) break
                    if (change.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) break
                    val moved = change.position - down.position
                    if (moved.getDistance() > viewConfiguration.touchSlop) {
                        if (abs(moved.y) < abs(moved.x)) break
                        claimed = true
                    }
                } else {
                    travelled += dy
                    while (abs(travelled) >= stepPx && !(once && fired)) {
                        val up = travelled < 0
                        current(up)
                        fired = true
                        travelled += if (up) stepPx else -stepPx
                    }
                }
                if (claimed) change.consume()
            }
        }
    }
}

private val DOCK_STEP = 28.dp
