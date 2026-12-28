// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
import io.github.perihellauncher.wallpaper.SunSetup
import io.github.perihellauncher.wallpaper.SunWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val PREVIEW_WIDTH = 270
private const val PREVIEW_HEIGHT = 600

@Composable
private fun wavelengthLabel(wavelength: SunWavelength): String = stringResource(
    when (wavelength) {
        SunWavelength.GOLD -> R.string.sun_gold
        SunWavelength.RED -> R.string.sun_red
        SunWavelength.BRONZE -> R.string.sun_bronze
        SunWavelength.PURPLE -> R.string.sun_purple
        SunWavelength.VISIBLE -> R.string.sun_visible
    },
)

@Composable
internal fun sunSummary(setup: SunSetup): String =
    if (setup.enabled) wavelengthLabel(setup.wavelength) else stringResource(R.string.sun_off_summary)

/** "Sun of today": colour, place, zoom and (full edition) source and refresh, with a preview. */
@Composable
internal fun SunScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setup by remember { SunWallpaper.setup(context) }.collectAsStateWithLifecycle(SunSetup())
    val refreshed = stringResource(R.string.sun_refreshed)
    val refreshFailed = stringResource(R.string.sun_refresh_failed)
    fun change(edit: (SunSetup) -> SunSetup) {
        scope.launch { runCatching { SunWallpaper.change(context, edit) } }
    }
    var zoom by remember(setup.zoom) { mutableFloatStateOf(setup.zoom) }
    val preview by produceState<android.graphics.Bitmap?>(null, setup.wavelength, setup.spot, zoom, setup.lastTime) {
        value = withContext(Dispatchers.Default) {
            SunWallpaper.render(context, setup.copy(zoom = zoom), PREVIEW_WIDTH, PREVIEW_HEIGHT)
        }
    }

    TopBar(stringResource(R.string.sun_title), onBack)
    LazyColumn(Modifier.testTag("sun_screen")) {
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 135.dp, height = 300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                ) {
                    preview?.let {
                        Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
                    }
                }
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.sun_enable),
                summary = stringResource(if (BuildConfig.FULL_EDITION) R.string.sun_enable_summary_full else R.string.sun_enable_summary_standard),
                checked = setup.enabled,
                onChange = { on -> change { it.copy(enabled = on) } },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.sun_lock_screen),
                summary = stringResource(R.string.sun_lock_screen_summary),
                checked = setup.lockScreen,
                onChange = { on -> change { it.copy(lockScreen = on) } },
            )
        }
        item { SubTitle(stringResource(R.string.sun_colour)) }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                SunWavelength.entries.forEach { w ->
                    FilterChip(
                        selected = setup.wavelength == w,
                        onClick = { change { it.copy(wavelength = w) } },
                        label = { Text(wavelengthLabel(w)) },
                        modifier = Modifier.testTag("sun_colour_${w.name.lowercase()}"),
                    )
                }
            }
        }
        item { SubTitle(stringResource(R.string.sun_place)) }
        item { SpotPicker(setup.spot) { spot -> change { it.copy(spot = spot) } } }
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.sun_zoom, (zoom * 100).toInt()), style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    onValueChangeFinished = { change { it.copy(zoom = zoom) } },
                    valueRange = Sun.MIN_ZOOM..Sun.MAX_ZOOM,
                    modifier = Modifier.testTag("sun_zoom"),
                )
            }
        }
        if (BuildConfig.FULL_EDITION) {
            item { SubTitle(stringResource(R.string.sun_source)) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 24.dp)) {
                    SunSource.entries.forEach { s ->
                        FilterChip(
                            selected = setup.source == s,
                            onClick = { change { it.copy(source = s) } },
                            label = {
                                Text(
                                    stringResource(
                                        when (s) {
                                            SunSource.NEWEST -> R.string.sun_source_newest
                                            SunSource.NASA -> R.string.sun_source_nasa
                                            SunSource.NOAA -> R.string.sun_source_noaa
                                        },
                                    ),
                                )
                            },
                        )
                    }
                }
            }
            item { SubTitle(stringResource(R.string.sun_every)) }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                ) {
                    Sun.refreshHours.forEach { h ->
                        FilterChip(
                            selected = setup.hours == h,
                            onClick = { change { it.copy(hours = h) } },
                            label = { Text(stringResource(R.string.sun_hours, h)) },
                        )
                    }
                }
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.sun_wifi_only),
                    summary = stringResource(R.string.sun_wifi_only_summary),
                    checked = setup.wifiOnly,
                    onChange = { on -> change { it.copy(wifiOnly = on) } },
                )
            }
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(
                        when {
                            setup.lastTime > 0 -> stringResource(
                                R.string.sun_last,
                                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                                    .format(Instant.ofEpochMilli(setup.lastTime).atZone(ZoneId.systemDefault())),
                                setup.lastSource ?: "",
                            )
                            else -> stringResource(R.string.sun_never)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (setup.lastFailed) {
                        Text(stringResource(R.string.sun_last_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(
                        enabled = setup.enabled,
                        onClick = {
                            scope.launch {
                                val ok = runCatching { SunWallpaper.refresh(context) }.getOrDefault(false)
                                Toast.makeText(context, if (ok) refreshed else refreshFailed, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp).testTag("sun_refresh"),
                    ) { Text(stringResource(R.string.sun_refresh)) }
                }
            }
        }
        if (Sun.nearPerihelion(LocalDate.now())) {
            item {
                Text(
                    stringResource(R.string.sun_perihelion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
        item {
            Text(
                stringResource(R.string.sun_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

/** Nine spots in a small screen: the corners and edges, where the sun is partly outside, and the middle. */
@Composable
private fun SpotPicker(selected: SunSpot, onPick: (SunSpot) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .size(width = 96.dp, height = 168.dp)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp)),
        ) {
            SunSpot.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { spot ->
                        val on = spot == selected
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { onPick(spot) }
                                .testTag("sun_spot_${spot.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(if (on) 20.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                            )
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.height(4.dp))
}
