// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.WidgetConfirm
import io.github.perihellauncher.widget.PerihelWidgetView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** True when widgets that ask for a confirmation show a small lock. */
val LocalWidgetLockBadge = compositionLocalOf { true }

/** The way from a tile to the widget view it shows, to send the confirmed tap on. */
class WidgetGate {
    var view: PerihelWidgetView? = null

    fun open(x: Float, y: Float) {
        view?.open(x, y)
    }
}

/** The small lock in the corner of a widget that asks first. */
@Composable
fun LockBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(6.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            .padding(3.dp)
            .testTag("widget_lock_badge"),
    ) {
        Icon(painterResource(R.drawable.ic_lock), contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
}

/**
 * What a locked widget shows after a tap at [at] (in the tile), in the way [confirm] says.
 * [onConfirmed] lets the tap through; [onCancel] leaves the widget shut.
 */
@Composable
fun ConfirmOverlay(confirm: WidgetConfirm, at: Offset, name: String, onConfirmed: () -> Unit, onCancel: () -> Unit) {
    when (confirm) {
        WidgetConfirm.OFF -> LaunchedEffect(Unit) { onConfirmed() }
        WidgetConfirm.HOLD -> HoldRing(at, onConfirmed, onCancel)
        WidgetConfirm.SLIDE -> SlideBar(onConfirmed, onCancel)
        WidgetConfirm.ASK -> AskDialog(name, onConfirmed, onCancel)
        WidgetConfirm.BIOMETRIC -> BiometricCheck(name, onConfirmed, onCancel)
    }
}

/** A ring on the tapped spot that fills while it is held; letting go early starts again. */
@Composable
private fun HoldRing(at: Offset, onConfirmed: () -> Unit, onCancel: () -> Unit) {
    val confirmed by rememberUpdatedState(onConfirmed)
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val ring = 72.dp
    val ringPx = with(LocalDensity.current) { ring.toPx() }
    val color = MaterialTheme.colorScheme.primary
    LaunchedEffect(Unit) {
        delay(WidgetConfirm.ASK_MS)
        // Never while the finger is on it.
        if (progress.value == 0f) onCancel()
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            // A tap next to the ring is a no.
            .pointerInput(Unit) { detectTapGestures { onCancel() } }
            .testTag("confirm_hold"),
    ) {
        val maxX = (constraints.maxWidth - ringPx).coerceAtLeast(0f)
        val maxY = (constraints.maxHeight - ringPx).coerceAtLeast(0f)
        val x = (at.x - ringPx / 2).coerceIn(0f, maxX)
        val y = (at.y - ringPx / 2).coerceIn(0f, maxY)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(ring)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        // The tap goes through once the finger lifts from a full ring: sent while the
                        // finger is still down, the widget did not take it as a tap.
                        val fill = scope.launch {
                            progress.animateTo(1f, tween(WidgetConfirm.HOLD_MS.toInt(), easing = LinearEasing))
                        }
                        // Until the finger lifts. A tremble over the edge is fine; sliding off the ring is a no.
                        val slack = RING_SLACK.toPx()
                        var left = false
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            val off = event.changes.any { c ->
                                c.pressed && (c.position.x < -slack || c.position.y < -slack || c.position.x > size.width + slack || c.position.y > size.height + slack)
                            }
                            if (off && !left && progress.value < 1f) {
                                left = true
                                fill.cancel()
                                scope.launch { progress.animateTo(0f, tween(150)) }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!left && progress.value >= 1f) {
                            confirmed()
                        } else if (!left) {
                            fill.cancel()
                            scope.launch { progress.animateTo(0f, tween(150)) }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                drawCircle(Color.Black.copy(alpha = 0.55f))
                drawCircle(Color.White.copy(alpha = 0.35f), radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.value,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke),
                )
            }
            Icon(painterResource(R.drawable.ic_lock), contentDescription = stringResource(R.string.widget_confirm_hold_hint), tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

/** A bar over the widget with a knob that is slid to the end. */
@Composable
private fun SlideBar(onConfirmed: () -> Unit, onCancel: () -> Unit) {
    val knob = 44.dp
    val knobPx = with(LocalDensity.current) { knob.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var sliding by remember { mutableStateOf(false) }
    LaunchedEffect(sliding) {
        if (!sliding) {
            delay(WidgetConfirm.ASK_MS)
            if (offset.value == 0f) onCancel()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .pointerInput(Unit) { detectTapGestures { onCancel() } }
            .testTag("confirm_slide"),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(knob + 8.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)),
        ) {
            val end = (constraints.maxWidth - knobPx - with(LocalDensity.current) { 8.dp.toPx() }).coerceAtLeast(1f)
            Text(
                stringResource(R.string.widget_confirm_slide_hint),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(start = knob + 8.dp, end = 8.dp),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(4.dp)
                    .offset { IntOffset(offset.value.roundToInt(), 0) }
                    .size(knob)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .pointerInput(end) {
                        detectHorizontalDragGestures(
                            onDragStart = { sliding = true },
                            onDragEnd = {
                                sliding = false
                                if (offset.value >= end * SLIDE_DONE) {
                                    onConfirmed()
                                } else {
                                    scope.launch { offset.animateTo(0f) }
                                }
                            },
                            onDragCancel = {
                                sliding = false
                                scope.launch { offset.animateTo(0f) }
                            },
                        ) { change, amount ->
                            change.consume()
                            scope.launch { offset.snapTo((offset.value + amount).coerceIn(0f, end)) }
                        }
                    },
            ) {
                Icon(painterResource(R.drawable.ic_lock_open), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun AskDialog(name: String, onConfirmed: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.widget_confirm_question, name)) },
        confirmButton = { TextButton(onClick = onConfirmed, modifier = Modifier.testTag("confirm_yes")) { Text(stringResource(R.string.widget_confirm_yes)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.widget_confirm_no)) } },
    )
}

/**
 * Android's own question for a fingerprint or face, with the screen lock as the way back.
 * A phone without any of these asks Yes or No instead.
 */
@Composable
fun BiometricCheck(name: String, onConfirmed: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val confirmed by rememberUpdatedState(onConfirmed)
    val cancel by rememberUpdatedState(onCancel)
    val title = stringResource(R.string.widget_confirm_biometric_title, name)
    val ways = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val possible = remember {
        context.getSystemService(BiometricManager::class.java)?.canAuthenticate(ways) == BiometricManager.BIOMETRIC_SUCCESS
    }
    if (!possible) {
        AskDialog(name, onConfirmed, onCancel)
        return
    }
    LaunchedEffect(Unit) {
        val signal = CancellationSignal()
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(ways)
            .build()
            .authenticate(
                signal,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = confirmed()
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = cancel()
                },
            )
    }
}

/** The choice of how a widget asks first, from its long-press menu. */
@Composable
fun ConfirmChoiceDialog(current: WidgetConfirm, onPick: (WidgetConfirm) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        WidgetConfirm.OFF to (R.string.widget_confirm_off to R.string.widget_confirm_off_summary),
        WidgetConfirm.HOLD to (R.string.widget_confirm_hold to R.string.widget_confirm_hold_summary),
        WidgetConfirm.SLIDE to (R.string.widget_confirm_slide to R.string.widget_confirm_slide_summary),
        WidgetConfirm.ASK to (R.string.widget_confirm_ask to R.string.widget_confirm_ask_summary),
        WidgetConfirm.BIOMETRIC to (R.string.widget_confirm_biometric to R.string.widget_confirm_biometric_summary),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.widget_confirm_title)) },
        text = {
            Column(Modifier.testTag("confirm_dialog")) {
                options.forEach { (confirm, texts) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(confirm) }
                            .padding(vertical = 4.dp)
                            .testTag("confirm_${confirm.code}"),
                    ) {
                        RadioButton(selected = confirm == current, onClick = { onPick(confirm) })
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(stringResource(texts.first), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(texts.second), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** How far the knob must go, of the whole bar. */
private const val SLIDE_DONE = 0.9f

/** How far a finger may tremble past the edge of the hold ring before the hold no longer counts. */
private val RING_SLACK = 12.dp
