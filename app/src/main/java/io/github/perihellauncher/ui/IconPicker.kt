// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.perihellauncher.R
import io.github.perihellauncher.core.IconChoice
import io.github.perihellauncher.icons.IconPackInfo
import io.github.perihellauncher.icons.IconPacks
import io.github.perihellauncher.icons.LoadedIconPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Picks another icon for one app: any drawable from an installed icon pack, the app's own
 * icon, or back to what the icon pack gives ([onPick] with null).
 */
@Composable
fun IconPickerDialog(
    iconPack: String?,
    onPick: (IconChoice?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val packs by produceState<List<IconPackInfo>?>(null) {
        value = withContext(Dispatchers.IO) { IconPacks.installed(context) }
    }
    var chosen by remember { mutableStateOf<String?>(null) }
    val current = chosen ?: packs?.let { list -> list.firstOrNull { it.packageName == iconPack } ?: list.firstOrNull() }?.packageName
    val pack by produceState<LoadedIconPack?>(null, current) {
        value = current?.let { withContext(Dispatchers.IO) { IconPacks.load(context, it) } }
    }
    var filter by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.icon_pick_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onPick(null) }, modifier = Modifier.testTag("icon_follow_pack")) {
                    Text(stringResource(R.string.icon_follow_pack))
                }
                TextButton(onClick = { onPick(IconChoice.Own) }, modifier = Modifier.testTag("icon_own")) {
                    Text(stringResource(R.string.icon_own))
                }
                val list = packs
                when {
                    list == null -> Unit
                    list.isEmpty() -> Text(
                        stringResource(R.string.icon_pack_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> {
                        if (list.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(list, key = { it.packageName }) { info ->
                                    FilterChip(
                                        selected = info.packageName == current,
                                        onClick = { chosen = info.packageName },
                                        label = { Text(info.label) },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = filter,
                            onValueChange = { filter = it },
                            label = { Text(stringResource(R.string.icon_search)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("icon_search"),
                        )
                        val loaded = pack
                        if (loaded != null) {
                            val words = filter.trim().lowercase().replace(' ', '_')
                            val names = remember(loaded, words) { loaded.drawables.filter { words.isEmpty() || words in it.lowercase() } }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(56.dp),
                                modifier = Modifier.heightIn(max = 320.dp).testTag("icon_grid"),
                            ) {
                                items(names, key = { it }) { name ->
                                    PackIcon(loaded, name) { onPick(IconChoice.Pack(loaded.packageName, name)) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** One drawable of the pack, read when it scrolls into view. */
@Composable
private fun PackIcon(pack: LoadedIconPack, name: String, onClick: () -> Unit) {
    val sizePx = with(LocalDensity.current) { 48.dp.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, pack, name) {
        value = withContext(Dispatchers.IO) {
            runCatching { pack.drawable(name)?.toBitmap(sizePx, sizePx)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            // Many packs draw white line icons: a dark tile keeps them visible on a light dialog.
            .background(Color(0xFF2B2B2B))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        bitmap?.let { Image(bitmap = it, contentDescription = name.replace('_', ' '), modifier = Modifier.size(48.dp)) }
    }
}
