// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.MoonPhase
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.WallpaperMode
import io.github.perihellauncher.settings.modeLabel
import io.github.perihellauncher.settings.wavelengthLabel
import io.github.perihellauncher.wallpaper.SunSetup
import io.github.perihellauncher.wallpaper.SunWallpaper
import io.github.perihellauncher.wallpaper.WallpaperInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val SHARP_MS = 3_000L

/**
 * The wallpaper without blur and dim, over everything, for a few seconds: it fades in, stays
 * three seconds (or until the screen is touched) and fades softly back.
 */
@Composable
internal fun SharpWallpaper(image: ImageBitmap, onDone: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) {
        if (!leaving) {
            alpha.animateTo(1f, tween(300))
            delay(SHARP_MS)
            leaving = true
        } else {
            alpha.animateTo(0f, tween(600))
            onDone()
        }
    }
    Image(
        image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    leaving = true
                }
            }
            .testTag("sharp_wallpaper"),
    )
}

/** "About the wallpaper": what the picture is, when it is from and where from, with "Next picture". */
@Composable
internal fun AboutWallpaperDialog(setup: SunSetup, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val info by produceState<WallpaperInfo?>(null, round, setup) { value = SunWallpaper.info(context) }
    val failed = stringResource(R.string.sun_refresh_failed)
    fun time(millis: Long) = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wall_about)) },
        text = {
            val i = info ?: return@AlertDialog
            Column(Modifier.testTag("wall_about")) {
                val lines = buildList {
                    when (i.mode) {
                        WallpaperMode.SUN -> {
                            add(modeLabel(i.mode) + ", " + wavelengthLabel(setup.home.wavelength))
                            add(if (i.bundled) stringResource(R.string.wall_about_bundled) else stringResource(R.string.wall_about_time, time(i.time)))
                            i.source?.let { add(stringResource(R.string.wall_about_source, it)) }
                        }
                        WallpaperMode.MOON -> {
                            val moon = i.moon
                            add(modeLabel(i.mode) + (moon?.let { ", " + moonPhaseLabel(it.name) } ?: ""))
                            moon?.let { add(stringResource(R.string.moon_about_lit, (it.lit * 100).roundToInt())) }
                            if (i.nextFull > 0) {
                                add(stringResource(R.string.moon_about_next_full, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(i.nextFull).atZone(ZoneId.systemDefault()))))
                            }
                            add(
                                if (i.bundled) stringResource(R.string.moon_about_drawn) else stringResource(R.string.wall_about_time, time(i.time)) + ", " +
                                    stringResource(R.string.wall_about_source, i.source ?: ""),
                            )
                        }
                        WallpaperMode.PHOTO -> {
                            add(modeLabel(i.mode))
                            if (i.time > 0) add(stringResource(R.string.wall_about_picked, time(i.time)))
                        }
                        WallpaperMode.FOLDER -> {
                            add(modeLabel(i.mode))
                            add(i.what?.let { stringResource(R.string.wall_folder_shown, it, i.source ?: "") } ?: stringResource(R.string.wall_folder_empty))
                        }
                        else -> add(stringResource(R.string.sun_off_summary))
                    }
                    if (setup.home.mode == WallpaperMode.SKY) add(stringResource(R.string.sky_about))
                }
                lines.forEach { Text(it, modifier = Modifier.padding(bottom = 4.dp)) }
                if (i.mode == WallpaperMode.SUN && Sun.nearPerihelion(LocalDate.now())) {
                    Text(
                        stringResource(R.string.sun_perihelion),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (SunWallpaper.hasNext(setup)) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val ok = runCatching { SunWallpaper.next(context) }.getOrDefault(false)
                            if (!ok && BuildConfig.FULL_EDITION) Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                            busy = false
                            round++
                        }
                    },
                    modifier = Modifier.testTag("wall_about_next"),
                ) { Text(stringResource(R.string.wall_next)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
internal fun moonPhaseLabel(phase: MoonPhase): String = stringResource(
    when (phase) {
        MoonPhase.NEW -> R.string.moon_new
        MoonPhase.WAXING_CRESCENT -> R.string.moon_waxing_crescent
        MoonPhase.FIRST_QUARTER -> R.string.moon_first_quarter
        MoonPhase.WAXING_GIBBOUS -> R.string.moon_waxing_gibbous
        MoonPhase.FULL -> R.string.moon_full
        MoonPhase.WANING_GIBBOUS -> R.string.moon_waning_gibbous
        MoonPhase.LAST_QUARTER -> R.string.moon_last_quarter
        MoonPhase.WANING_CRESCENT -> R.string.moon_waning_crescent
    },
)
