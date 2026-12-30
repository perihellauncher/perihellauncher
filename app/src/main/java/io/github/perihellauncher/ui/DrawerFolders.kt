// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import io.github.perihellauncher.core.IconPlace
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.ui.theme.OnWallpaper

/**
 * A folder in the drawer: up to four small icons in a rounded square, with the
 * folder name under it. Tap opens it, long press shows its menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: UiItem.Folder,
    onClick: () -> Unit,
    actions: () -> List<IconAction>,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box(modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .dropHighlight(highlighted)
                .semantics { contentDescription = folder.folder.name }
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                )
                .padding(vertical = 6.dp),
        ) {
            FolderPreview(folder.apps, Modifier.size(52.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text = folder.folder.name,
                style = OnWallpaper.style(MaterialTheme.typography.labelMedium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            )
        }
        if (menuOpen) {
            ButtonPopup(actions = actions(), onDismiss = { menuOpen = false })
        }
    }
}

@Composable
fun FolderPreview(apps: List<LoadedApp>, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f),
            RoundedCornerShape(16.dp),
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            apps.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { Image(bitmap = it.icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
                    if (row.size == 1) Spacer(Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * An open folder: its apps in a card over the drawer. Tap outside or press back
 * to close it. Tapping the name renames the folder. Drag an app out to put it
 * loose in the tab, on another app or folder, or via the Dock button on the dock.
 */
@Composable
fun FolderOverlay(
    name: String,
    apps: List<LoadedApp>,
    onDismiss: () -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    actionsFor: (LoadedApp) -> List<IconAction>,
    onRename: () -> Unit,
    hidden: Boolean = false,
    dragSource: DragSource? = DragSource.FOLDER,
    itemId: String? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .appearing()
            // While an app is dragged out, the folder stays (the drag lives in it) but is invisible.
            .alpha(if (hidden) 0f else 1f)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .testTag("folder_overlay"),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = LocalLook.current.panelAlpha),
            tonalElevation = 3.dp,
            modifier = Modifier
                .padding(24.dp)
                .appearing(fromScale = 0.9f)
                .widthIn(max = 360.dp)
                // Taps inside the card must not close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRename)
                        .padding(8.dp),
                )
                apps.chunked(FOLDER_COLUMNS).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            AppIcon(
                                app = app,
                                onClick = { onLaunch(app) },
                                actions = { actionsFor(app) },
                                showLabel = true,
                                plainLabel = true,
                                dragSource = dragSource,
                                place = IconPlace.FOLDER,
                                itemId = itemId,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(FOLDER_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private const val FOLDER_COLUMNS = 4
