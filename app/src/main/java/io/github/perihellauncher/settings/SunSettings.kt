// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Backdrop
import io.github.perihellauncher.core.LockMode
import io.github.perihellauncher.core.Moon
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
import io.github.perihellauncher.core.WallpaperMode
import io.github.perihellauncher.wallpaper.Look
import io.github.perihellauncher.wallpaper.Screen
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
internal fun wavelengthLabel(wavelength: SunWavelength): String = stringResource(
    when (wavelength) {
        SunWavelength.GOLD -> R.string.sun_gold
        SunWavelength.RED -> R.string.sun_red
        SunWavelength.BRONZE -> R.string.sun_bronze
        SunWavelength.PURPLE -> R.string.sun_purple
        SunWavelength.VISIBLE -> R.string.sun_visible
    },
)

@Composable
internal fun modeLabel(mode: WallpaperMode): String = stringResource(
    when (mode) {
        WallpaperMode.SUN -> R.string.wall_mode_sun
        WallpaperMode.MOON -> R.string.wall_mode_moon
        WallpaperMode.SKY -> R.string.wall_mode_sky
        WallpaperMode.PHOTO -> R.string.wall_mode_photo
        WallpaperMode.FOLDER -> R.string.wall_mode_folder
        WallpaperMode.OFF -> R.string.wall_mode_off
    },
)

@Composable
internal fun sunSummary(setup: SunSetup): String = when (setup.home.mode) {
    WallpaperMode.SUN -> modeLabel(setup.home.mode) + ", " + wavelengthLabel(setup.home.wavelength)
    WallpaperMode.OFF -> stringResource(R.string.sun_off_summary)
    else -> modeLabel(setup.home.mode)
}

/**
 * The wallpaper: for the home screen and, if wanted, the lock screen, where the picture comes from
 * (the sun, the moon, both, a photo, a folder, or not from Perihel), how it looks, blur and dim;
 * then what the sun and the moon share: fetching, the south, day and night. With previews.
 */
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
    fun changeLook(screen: Screen, edit: (Look) -> Look) = change { s ->
        if (screen == Screen.HOME) s.copy(home = edit(s.home)) else s.copy(lock = edit(s.lock))
    }
    val preview by produceState<Bitmap?>(null, setup) {
        value = withContext(Dispatchers.Default) { SunWallpaper.render(context, setup, PREVIEW_WIDTH, PREVIEW_HEIGHT) }
    }
    val lockPreview by produceState<Bitmap?>(null, setup) {
        value = if (setup.lockLook == null) null else withContext(Dispatchers.Default) {
            SunWallpaper.render(context, setup, PREVIEW_WIDTH, PREVIEW_HEIGHT, Screen.LOCK)
        }
    }
    var pickFor by remember { mutableStateOf(Screen.HOME) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { runCatching { SunWallpaper.setPhoto(context, uri, pickFor) } }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { runCatching { SunWallpaper.setFolder(context, uri, pickFor) } }
    }
    val pickers = Pickers(
        photo = { screen ->
            pickFor = screen
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        folder = { screen ->
            pickFor = screen
            pickFolder.launch(null)
        },
    )
    val looks = setup.drawn + listOfNotNull(setup.lockLook)
    val anySun = looks.any { it.usesSun }
    val anyMoon = looks.any { it.usesMoon }

    TopBar(stringResource(R.string.sun_title), onBack)
    LazyColumn(Modifier.testTag("sun_screen")) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                PreviewBox(preview, if (lockPreview != null) stringResource(R.string.wall_preview_home) else null)
                lockPreview?.let { PreviewBox(it, stringResource(R.string.wall_preview_lock)) }
            }
        }
        // The home screen.
        item { SubTitle(stringResource(R.string.wall_preview_home)) }
        lookItems(setup.home, Screen.HOME, pickers, { edit -> changeLook(Screen.HOME, edit) })

        // The lock screen.
        item { SubTitle(stringResource(R.string.wall_preview_lock)) }
        item {
            Column(Modifier.padding(horizontal = 12.dp)) {
                listOf(
                    LockMode.OFF to R.string.wall_lock_off,
                    LockMode.SAME to R.string.wall_lock_same,
                    LockMode.OWN to R.string.wall_lock_own,
                ).forEach { (mode, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { change { it.copy(lockMode = mode) } }
                            .testTag("wall_lock_${mode.name.lowercase()}"),
                    ) {
                        RadioButton(selected = setup.lockMode == mode, onClick = null, modifier = Modifier.padding(12.dp))
                        Text(stringResource(label))
                    }
                }
                Text(
                    stringResource(
                        when (setup.lockMode) {
                            LockMode.OFF -> R.string.wall_lock_off_summary
                            LockMode.SAME -> R.string.wall_lock_same_summary
                            LockMode.OWN -> R.string.wall_lock_own_summary
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        when (setup.lockMode) {
            LockMode.OFF -> Unit
            LockMode.SAME -> item {
                Effects(setup.lock, "wall_lock") { edit -> changeLook(Screen.LOCK, edit) }
            }
            LockMode.OWN -> lookItems(setup.lock, Screen.LOCK, pickers, { edit -> changeLook(Screen.LOCK, edit) })
        }

        // What the sun and the moon share.
        if (anyMoon) {
            item { SubTitle(stringResource(R.string.moon_title)) }
            item {
                SwitchRow(
                    title = stringResource(R.string.moon_south),
                    summary = stringResource(R.string.moon_south_summary),
                    checked = setup.southUp,
                    onChange = { on -> change { it.copy(southUp = on) } },
                )
            }
        }
        if (looks.any { it.mode == WallpaperMode.SKY }) {
            item { SubTitle(stringResource(R.string.sky_title)) }
            item {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    listOf(false to R.string.sky_by_sun, true to R.string.sky_by_clock).forEach { (byClock, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { change { it.copy(dayByClock = byClock) } },
                        ) {
                            RadioButton(selected = setup.dayByClock == byClock, onClick = null, modifier = Modifier.padding(12.dp))
                            Text(stringResource(label))
                        }
                    }
                }
            }
            if (setup.dayByClock) {
                item {
                    Column {
                        HourSlider({ stringResource(R.string.sky_day_start, it) }, setup.dayStart) { h -> change { it.copy(dayStart = h) } }
                        HourSlider({ stringResource(R.string.sky_night_start, it) }, setup.nightStart) { h -> change { it.copy(nightStart = h) } }
                    }
                }
            }
        }
        if (BuildConfig.FULL_EDITION && (anySun || anyMoon)) {
            if (anySun) {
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
            }
            if (anyMoon) {
                item {
                    Text(
                        stringResource(R.string.moon_fetch_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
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
        if (anySun && Sun.nearPerihelion(LocalDate.now())) {
            item {
                Text(
                    stringResource(R.string.sun_perihelion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
        if (anySun || anyMoon) item {
            Text(
                listOfNotNull(
                    stringResource(R.string.sun_credit).takeIf { anySun },
                    stringResource(R.string.moon_credit).takeIf { anyMoon },
                ).joinToString(" "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

/** How the settings start Android's photo picker and folder picker for a screen. */
private class Pickers(val photo: (Screen) -> Unit, val folder: (Screen) -> Unit)

/**
 * The settings of one screen's look: its source, then the photo's crop, the folder, the sun's
 * colour and place, the moon's place, and blur and dim.
 */
private fun LazyListScope.lookItems(
    look: Look,
    screen: Screen,
    pickers: Pickers,
    changeLook: ((Look) -> Look) -> Unit,
) {
    val tag = if (screen == Screen.HOME) "wall" else "wall_lock"
    item {
        val context = LocalContext.current
        // The lock screen's own look is never "off": that is the lock screen's first choice.
        val modes = if (screen == Screen.HOME) WallpaperMode.entries else WallpaperMode.entries - WallpaperMode.OFF
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        ) {
            modes.forEach { mode ->
                FilterChip(
                    selected = look.mode == mode,
                    onClick = {
                        when {
                            mode == WallpaperMode.PHOTO && SunWallpaper.photo(context, screen) == null -> pickers.photo(screen)
                            mode == WallpaperMode.FOLDER && look.folder == null -> pickers.folder(screen)
                            else -> changeLook { it.copy(mode = mode) }
                        }
                    },
                    label = { Text(modeLabel(mode)) },
                    modifier = Modifier.testTag("${tag}_mode_${mode.name.lowercase()}"),
                )
            }
        }
    }
    item {
        Text(
            stringResource(
                when (look.mode) {
                    WallpaperMode.SUN -> if (BuildConfig.FULL_EDITION) R.string.sun_enable_summary_full else R.string.sun_enable_summary_standard
                    WallpaperMode.MOON -> if (BuildConfig.FULL_EDITION) R.string.moon_summary_full else R.string.moon_summary_standard
                    WallpaperMode.SKY -> R.string.sky_summary
                    WallpaperMode.PHOTO -> R.string.wall_photo_summary
                    WallpaperMode.FOLDER -> R.string.wall_folder_summary
                    WallpaperMode.OFF -> R.string.wall_off_summary
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
    if (look.mode == WallpaperMode.PHOTO) {
        item {
            Column {
                SubTitle(stringResource(R.string.wall_photo_crop))
                CropPicker(look, screen) { x, y -> changeLook { it.copy(photoX = x, photoY = y) } }
                OutlinedButton(onClick = { pickers.photo(screen) }, modifier = Modifier.padding(horizontal = 24.dp).testTag("${tag}_photo_pick")) {
                    Text(stringResource(R.string.wall_photo_pick))
                }
            }
        }
    }
    if (look.mode == WallpaperMode.FOLDER) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    look.shownName?.let { stringResource(R.string.wall_folder_shown, it, look.folderName ?: "") }
                        ?: stringResource(R.string.wall_folder_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(onClick = { changeLook { it.copy(folderSkip = it.folderSkip + 1) } }, modifier = Modifier.testTag("${tag}_next")) {
                        Text(stringResource(R.string.wall_next))
                    }
                    OutlinedButton(onClick = { pickers.folder(screen) }, modifier = Modifier.testTag("${tag}_folder_pick")) {
                        Text(stringResource(R.string.wall_folder_pick))
                    }
                }
            }
        }
    }
    if (look.usesSun) {
        item { SubTitle(stringResource(R.string.sun_colour)) }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                SunWavelength.entries.forEach { w ->
                    FilterChip(
                        selected = look.wavelength == w,
                        onClick = { changeLook { it.copy(wavelength = w) } },
                        label = { Text(wavelengthLabel(w)) },
                        modifier = Modifier.testTag("${tag}_colour_${w.name.lowercase()}"),
                    )
                }
            }
        }
        item { SubTitle(stringResource(if (look.usesMoon) R.string.sun_place_sun else R.string.sun_place)) }
        item { SpotPicker(look.spot) { spot -> changeLook { it.copy(spot = spot) } } }
        item {
            CommitSlider(
                title = { stringResource(R.string.sun_zoom, (it * 100).toInt()) },
                value = look.zoom,
                range = Sun.MIN_ZOOM..Sun.MAX_ZOOM,
                tag = "${tag}_zoom",
            ) { z -> changeLook { it.copy(zoom = z) } }
        }
    }
    if (look.usesMoon) {
        item { SubTitle(stringResource(R.string.moon_place)) }
        item { SpotPicker(look.moonSpot) { spot -> changeLook { it.copy(moonSpot = spot) } } }
        item {
            CommitSlider(
                title = { stringResource(R.string.sun_zoom, (it * 100).toInt()) },
                value = look.moonZoom,
                range = Moon.MIN_ZOOM..Moon.MAX_ZOOM,
                tag = "${tag}_moon_zoom",
            ) { z -> changeLook { it.copy(moonZoom = z) } }
        }
    }
    if (look.mode != WallpaperMode.OFF) {
        item { Effects(look, tag, changeLook) }
    }
}

/** Blur and dim for one screen. */
@Composable
private fun Effects(look: Look, tag: String, changeLook: ((Look) -> Look) -> Unit) {
    Column {
        SubTitle(stringResource(R.string.wall_effects))
        CommitSlider(title = { stringResource(R.string.wall_blur, it.toInt()) }, value = look.blur.toFloat(), range = 0f..100f, tag = "${tag}_blur") { v ->
            changeLook { it.copy(blur = v.toInt()) }
        }
        CommitSlider(title = { stringResource(R.string.wall_dim, it.toInt()) }, value = look.dim.toFloat(), range = 0f..100f, tag = "${tag}_dim") { v ->
            changeLook { it.copy(dim = v.toInt()) }
        }
        if (tag == "wall") {
            Text(
                stringResource(R.string.wall_effects_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

/** A slider that shows its value while it moves and saves it when let go. */
@Composable
private fun CommitSlider(title: @Composable (Float) -> String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onCommit: (Float) -> Unit) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(title(shown), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = shown,
            onValueChange = { shown = it },
            onValueChangeFinished = { onCommit(shown) },
            valueRange = range,
            modifier = Modifier.testTag(tag),
        )
    }
}

/** An hour of the day, 0 to 23. */
@Composable
private fun HourSlider(title: @Composable (Int) -> String, hour: Int, onCommit: (Int) -> Unit) {
    var shown by remember(hour) { mutableFloatStateOf(hour.toFloat()) }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(title(shown.toInt()), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = shown,
            onValueChange = { shown = it },
            onValueChangeFinished = { onCommit(shown.toInt()) },
            valueRange = 0f..23f,
            steps = 22,
        )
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

@Composable
private fun PreviewBox(bitmap: Bitmap?, label: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(width = 135.dp, height = 300.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        ) {
            bitmap?.let {
                Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
            }
        }
        label?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
    }
}


/**
 * The whole photo with a frame on the part that fills the screen: tap or drag to move it.
 * The frame has the shape of the upright screen.
 */
@Composable
private fun CropPicker(look: Look, screen: Screen, onPick: (Float, Float) -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(null, look.photoTime, screen) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = SunWallpaper.photo(context, screen) ?: return@runCatching null
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    var sample = 1
                    while (maxOf(info.size.width, info.size.height) / (sample * 2) >= 600) sample *= 2
                    decoder.setTargetSampleSize(sample)
                }
            }.getOrNull()
        }
    }
    val screen = remember {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        minOf(bounds.width(), bounds.height()) to maxOf(bounds.width(), bounds.height())
    }
    var x by remember(look.photoX) { mutableFloatStateOf(look.photoX) }
    var y by remember(look.photoY) { mutableFloatStateOf(look.photoY) }
    val image = thumb ?: return
    val ratio = image.width.toFloat() / image.height
    val frameColour = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(if (ratio >= 1f) 300.dp else (300f * ratio).dp)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        x = (p.x / size.width).coerceIn(0f, 1f)
                        y = (p.y / size.height).coerceIn(0f, 1f)
                        onPick(x, y)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(onDragEnd = { onPick(x, y) }) { change, drag ->
                        change.consume()
                        x = (x + drag.x / size.width).coerceIn(0f, 1f)
                        y = (y + drag.y / size.height).coerceIn(0f, 1f)
                    }
                }
                .testTag("wall_crop"),
        ) {
            Image(image.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
            Canvas(Modifier.matchParentSize()) {
                val crop = Backdrop.crop(image.width, image.height, screen.first, screen.second, x, y)
                val fx = size.width / image.width
                val fy = size.height / image.height
                val topLeft = Offset(crop.left * fx, crop.top * fy)
                val frame = Size((crop.right - crop.left) * fx, (crop.bottom - crop.top) * fy)
                // Shade what falls outside the screen.
                val shade = Color.Black.copy(alpha = 0.45f)
                drawRect(shade, Offset.Zero, Size(size.width, topLeft.y))
                drawRect(shade, Offset(0f, topLeft.y + frame.height), Size(size.width, size.height - topLeft.y - frame.height))
                drawRect(shade, Offset(0f, topLeft.y), Size(topLeft.x, frame.height))
                drawRect(shade, Offset(topLeft.x + frame.width, topLeft.y), Size(size.width - topLeft.x - frame.width, frame.height))
                drawRect(frameColour, topLeft, frame, style = Stroke(width = 3.dp.toPx()))
            }
        }
    }
    Text(
        stringResource(R.string.wall_photo_crop_summary),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}
