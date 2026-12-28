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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Backdrop
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
import io.github.perihellauncher.core.WallpaperMode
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
        WallpaperMode.PHOTO -> R.string.wall_mode_photo
        WallpaperMode.FOLDER -> R.string.wall_mode_folder
        WallpaperMode.OFF -> R.string.wall_mode_off
    },
)

@Composable
internal fun sunSummary(setup: SunSetup): String = when (setup.mode) {
    WallpaperMode.SUN -> modeLabel(setup.mode) + ", " + wavelengthLabel(setup.wavelength)
    WallpaperMode.PHOTO, WallpaperMode.FOLDER -> modeLabel(setup.mode)
    WallpaperMode.OFF -> stringResource(R.string.sun_off_summary)
}

/**
 * The wallpaper: where it comes from (the sun, a photo, a folder, or not from Perihel), the sun's
 * look or the photo's crop, blur and dim, and the lock screen, with a preview.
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
    var zoom by remember(setup.zoom) { mutableFloatStateOf(setup.zoom) }
    var blur by remember(setup.blur) { mutableIntStateOf(setup.blur) }
    var dim by remember(setup.dim) { mutableIntStateOf(setup.dim) }
    var lockBlur by remember(setup.lockBlur) { mutableIntStateOf(setup.lockBlur) }
    var lockDim by remember(setup.lockDim) { mutableIntStateOf(setup.lockDim) }
    val shown = setup.copy(zoom = zoom, blur = blur, dim = dim, lockBlur = lockBlur, lockDim = lockDim)
    val previewKeys = arrayOf<Any?>(
        setup.mode, setup.wavelength, setup.spot, zoom, setup.lastTime, setup.photoX, setup.photoY, setup.photoTime,
        setup.folder, setup.folderSkip, blur, dim,
    )
    val preview by produceState<Bitmap?>(null, *previewKeys) {
        value = withContext(Dispatchers.Default) { SunWallpaper.render(context, shown, PREVIEW_WIDTH, PREVIEW_HEIGHT) }
    }
    val lockPreview by produceState<Bitmap?>(null, *previewKeys, setup.lockScreen, lockBlur, lockDim) {
        value = if (!setup.lockScreen) null else withContext(Dispatchers.Default) {
            SunWallpaper.render(context, shown, PREVIEW_WIDTH, PREVIEW_HEIGHT, lock = true)
        }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { runCatching { SunWallpaper.setPhoto(context, uri) } }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { runCatching { SunWallpaper.setFolder(context, uri) } }
    }
    fun choosePhoto() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun chooseFolder() = pickFolder.launch(null)
    val sun = setup.mode == WallpaperMode.SUN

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
        item { SubTitle(stringResource(R.string.wall_mode_title)) }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                WallpaperMode.entries.forEach { mode ->
                    FilterChip(
                        selected = setup.mode == mode,
                        onClick = {
                            when {
                                mode == WallpaperMode.PHOTO && SunWallpaper.photo(context) == null -> choosePhoto()
                                mode == WallpaperMode.FOLDER && setup.folder == null -> chooseFolder()
                                else -> change { it.copy(mode = mode) }
                            }
                        },
                        label = { Text(modeLabel(mode)) },
                        modifier = Modifier.testTag("wall_mode_${mode.name.lowercase()}"),
                    )
                }
            }
        }
        item {
            Text(
                stringResource(
                    when (setup.mode) {
                        WallpaperMode.SUN -> if (BuildConfig.FULL_EDITION) R.string.sun_enable_summary_full else R.string.sun_enable_summary_standard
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
        if (setup.mode == WallpaperMode.PHOTO) {
            item { SubTitle(stringResource(R.string.wall_photo_crop)) }
            item {
                Column { CropPicker(setup) { x, y -> change { it.copy(photoX = x, photoY = y) } } }
            }
            item {
                OutlinedButton(onClick = ::choosePhoto, modifier = Modifier.padding(horizontal = 24.dp).testTag("wall_photo_pick")) {
                    Text(stringResource(R.string.wall_photo_pick))
                }
            }
        }
        if (setup.mode == WallpaperMode.FOLDER) {
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(
                        setup.shownName?.let { stringResource(R.string.wall_folder_shown, it, setup.folderName ?: "") }
                            ?: stringResource(R.string.wall_folder_empty),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton(onClick = { scope.launch { runCatching { SunWallpaper.next(context) } } }, modifier = Modifier.testTag("wall_next")) {
                            Text(stringResource(R.string.wall_next))
                        }
                        OutlinedButton(onClick = ::chooseFolder, modifier = Modifier.testTag("wall_folder_pick")) {
                            Text(stringResource(R.string.wall_folder_pick))
                        }
                    }
                }
            }
        }
        if (sun) {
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
        }
        if (setup.enabled) {
            item { SubTitle(stringResource(R.string.wall_effects)) }
            item {
                Column {
                    PercentSlider(stringResource(R.string.wall_blur, blur), blur, { blur = it }, { change { it.copy(blur = blur) } }, "wall_blur")
                    PercentSlider(stringResource(R.string.wall_dim, dim), dim, { dim = it }, { change { it.copy(dim = dim) } }, "wall_dim")
                    Text(
                        stringResource(R.string.wall_effects_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.sun_lock_screen),
                    summary = stringResource(R.string.sun_lock_screen_summary),
                    checked = setup.lockScreen,
                    onChange = { on -> change { it.copy(lockScreen = on) } },
                )
            }
            if (setup.lockScreen) {
                item {
                    Column {
                        PercentSlider(stringResource(R.string.wall_blur, lockBlur), lockBlur, { lockBlur = it }, { change { it.copy(lockBlur = lockBlur) } }, "wall_lock_blur")
                        PercentSlider(stringResource(R.string.wall_dim, lockDim), lockDim, { lockDim = it }, { change { it.copy(lockDim = lockDim) } }, "wall_lock_dim")
                    }
                }
            }
        }
        if (sun && Sun.nearPerihelion(LocalDate.now())) {
            item {
                Text(
                    stringResource(R.string.sun_perihelion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
        if (sun) item {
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

@Composable
private fun PercentSlider(title: String, value: Int, onChange: (Int) -> Unit, onDone: () -> Unit, tag: String) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            onValueChangeFinished = onDone,
            valueRange = 0f..100f,
            modifier = Modifier.testTag(tag),
        )
    }
}

/**
 * The whole photo with a frame on the part that fills the screen: tap or drag to move it.
 * The frame has the shape of the upright screen.
 */
@Composable
private fun CropPicker(setup: SunSetup, onPick: (Float, Float) -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(null, setup.photoTime) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = SunWallpaper.photo(context) ?: return@runCatching null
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
    var x by remember(setup.photoX) { mutableFloatStateOf(setup.photoX) }
    var y by remember(setup.photoY) { mutableFloatStateOf(setup.photoY) }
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
