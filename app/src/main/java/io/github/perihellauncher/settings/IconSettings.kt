// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.core.IconLook
import io.github.perihellauncher.core.IconPlace
import io.github.perihellauncher.core.IconShape
import io.github.perihellauncher.icons.IconPackInfo
import io.github.perihellauncher.icons.IconShaper
import kotlin.math.roundToInt

/** Icons: shape, sizes per place with a preview, and the smaller options. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IconsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val look by viewModel.iconLook.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    // The icons in the size previews: a few installed apps, already in the chosen shape.
    val samples = remember(apps) { apps.take(SAMPLE_COUNT).map { it.icon } }
    val tiles = shapeTiles(look)
    val iconPacks by viewModel.iconPacks.collectAsStateWithLifecycle()
    val iconPack by viewModel.iconPack.collectAsStateWithLifecycle()
    var choosingIconPack by remember { mutableStateOf(false) }
    if (choosingIconPack) {
        IconPackDialog(
            packs = iconPacks,
            selected = iconPack,
            // The dialog stays open on a pick, so the new icons show behind it; OK closes it.
            onPick = viewModel::setIconPack,
            onDismiss = { choosingIconPack = false },
        )
    }

    TopBar(stringResource(R.string.settings_icons), onBack)
    LazyColumn(Modifier.testTag("icons_screen")) {
        item {
            SettingRow(
                title = stringResource(R.string.settings_icon_pack),
                summary = iconPacks.firstOrNull { it.packageName == iconPack }?.label ?: stringResource(R.string.icon_pack_none),
                onClick = { choosingIconPack = true },
                chevron = true,
                modifier = Modifier.testTag("setting_icon_pack"),
            )
        }
        item { SubTitle(stringResource(R.string.icons_shape)) }
        IconShape.Group.entries.forEach { group ->
            item {
                Text(
                    text = stringResource(groupName(group)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    IconShape.entries.filter { it.group == group }.forEach { shape ->
                        ShapeTile(
                            image = tiles[shape],
                            label = stringResource(shapeName(shape)),
                            selected = look.shape == shape,
                            onClick = { viewModel.setIconShape(shape) },
                            modifier = Modifier.testTag("icon_shape_${shape.name.lowercase()}"),
                        )
                    }
                }
            }
        }
        if (look.shape == IconShape.ROUNDED) {
            item {
                PercentSlider(
                    title = stringResource(R.string.icons_corner),
                    value = look.corner,
                    range = 0..100,
                    onChange = viewModel::setIconCorner,
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.icons_reshape_legacy),
                summary = stringResource(R.string.icons_reshape_legacy_summary),
                checked = look.reshapeLegacy,
                onChange = viewModel::setIconReshapeLegacy,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.icons_shape_packs),
                summary = stringResource(R.string.icons_shape_packs_summary),
                checked = look.shapePacks,
                onChange = viewModel::setIconShapePacks,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.icons_shadow),
                summary = stringResource(R.string.icons_shadow_summary),
                checked = look.shadow,
                onChange = viewModel::setIconShadow,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.icons_wiggle),
                summary = stringResource(R.string.icons_wiggle_summary),
                checked = look.wiggle,
                onChange = viewModel::setIconWiggle,
            )
        }
        item { SubTitle(stringResource(R.string.icons_size)) }
        item {
            Text(
                text = stringResource(R.string.icons_size_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        IconPlace.entries.forEach { place ->
            item {
                SizeRow(
                    title = stringResource(placeName(place)),
                    value = look.size(place),
                    samples = samples,
                    onChange = { viewModel.setIconSize(place, it) },
                    modifier = Modifier.testTag("icon_size_${place.name.lowercase()}"),
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Every shape drawn on Perihel's own icon, for the shape picker. */
@Composable
private fun shapeTiles(look: IconLook): Map<IconShape, ImageBitmap> {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { TILE_ICON.roundToPx() }
    return remember(look.corner, px) {
        IconShape.entries.associateWith { shape ->
            // A fresh copy each time: drawing changes a drawable's bounds.
            val icon = context.packageManager.getApplicationIcon(context.packageName)
            IconShaper.render(icon, look.copy(shape = shape, shadow = false), fromPack = false, sizePx = px).asImageBitmap()
        }
    }
}

@Composable
private fun ShapeTile(image: ImageBitmap?, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val background = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(TILE_WIDTH)
            .background(background, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        if (image != null) Image(bitmap = image, contentDescription = null, modifier = Modifier.size(TILE_ICON))
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** A size slider for one place, with a few icons that grow and shrink with it. */
@Composable
private fun SizeRow(
    title: String,
    value: Int,
    samples: List<ImageBitmap>,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                "${current.roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(PREVIEW_ICON * (IconLook.MAX_SIZE / 100f) + 8.dp).padding(top = 4.dp),
        ) {
            samples.forEach { icon ->
                Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(PREVIEW_ICON * (current / 100f)))
            }
        }
        Slider(
            value = current,
            onValueChange = { current = (it / STEP).roundToInt() * STEP },
            onValueChangeFinished = { onChange(current.roundToInt()) },
            valueRange = IconLook.MIN_SIZE.toFloat()..IconLook.MAX_SIZE.toFloat(),
        )
    }
}

@Composable
private fun PercentSlider(title: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                "${current.roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onChange(current.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@StringRes
private fun groupName(group: IconShape.Group): Int = when (group) {
    IconShape.Group.CLASSIC -> R.string.shape_group_classic
    IconShape.Group.ANGULAR -> R.string.shape_group_angular
    IconShape.Group.WAVY -> R.string.shape_group_wavy
    IconShape.Group.PLAYFUL -> R.string.shape_group_playful
}

@StringRes
private fun shapeName(shape: IconShape): Int = when (shape) {
    IconShape.SUN -> R.string.shape_sun
    IconShape.SYSTEM -> R.string.shape_system
    IconShape.CIRCLE -> R.string.shape_circle
    IconShape.SQUIRCLE -> R.string.shape_squircle
    IconShape.ROUNDED -> R.string.shape_rounded
    IconShape.SQUARE -> R.string.shape_square
    IconShape.SLANTED -> R.string.shape_slanted
    IconShape.ARCH -> R.string.shape_arch
    IconShape.PILL -> R.string.shape_pill
    IconShape.DIAMOND -> R.string.shape_diamond
    IconShape.PENTAGON -> R.string.shape_pentagon
    IconShape.GEM -> R.string.shape_gem
    IconShape.COOKIE_4 -> R.string.shape_cookie_4
    IconShape.COOKIE_6 -> R.string.shape_cookie_6
    IconShape.COOKIE_9 -> R.string.shape_cookie_9
    IconShape.COOKIE_12 -> R.string.shape_cookie_12
    IconShape.SUNNY -> R.string.shape_sunny
    IconShape.SOFT_STAR -> R.string.shape_soft_star
    IconShape.CLOVER -> R.string.shape_clover
    IconShape.FLOWER -> R.string.shape_flower
    IconShape.CLOUD -> R.string.shape_cloud
    IconShape.HEART -> R.string.shape_heart
    IconShape.GHOST -> R.string.shape_ghost
    IconShape.PIXEL_CIRCLE -> R.string.shape_pixel_circle
}

@StringRes
private fun placeName(place: IconPlace): Int = when (place) {
    IconPlace.DOCK -> R.string.icon_place_dock
    IconPlace.DESKTOP -> R.string.icon_place_desktop
    IconPlace.DRAWER -> R.string.icon_place_drawer
    IconPlace.FOLDER -> R.string.icon_place_folder
    IconPlace.QUICK -> R.string.icon_place_quick
    IconPlace.SEARCH -> R.string.icon_place_search
}

private const val SAMPLE_COUNT = 4
private const val STEP = 5f
private val TILE_WIDTH = 76.dp
private val TILE_ICON = 40.dp
private val PREVIEW_ICON: Dp = 40.dp

/** Picks the icon pack, or the apps' own icons. */
@Composable
private fun IconPackDialog(
    packs: List<IconPackInfo>,
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_icon_pack)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RadioRow(stringResource(R.string.icon_pack_none), selected == null) { onPick(null) }
                packs.forEach { pack ->
                    RadioRow(pack.label, selected == pack.packageName) { onPick(pack.packageName) }
                }
                Text(
                    text = stringResource(if (packs.isEmpty()) R.string.icon_pack_empty else R.string.icon_pack_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}
