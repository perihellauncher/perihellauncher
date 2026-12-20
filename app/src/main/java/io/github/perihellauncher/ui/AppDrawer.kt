// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper
import kotlinx.coroutines.launch

/**
 * The app drawer: a vertical A-Z list with letter headers and an alphabet bar
 * on the right edge to jump to a letter.
 *
 * The drawer is always composed and never faded in or out, so it cannot end up
 * invisible after opening it a few times, a bug seen in other launchers.
 */
@Composable
fun AppDrawer(
    sections: List<DrawerSection>,
    gridState: LazyGridState,
    onLaunch: (LoadedApp) -> Unit,
    actionsFor: (LoadedApp) -> List<IconAction>,
    modifier: Modifier = Modifier,
    columns: Int = 4,
) {
    // Index of each header in the grid, for the alphabet bar.
    val headerIndex = remember(sections) {
        var index = 0
        sections.associate { section ->
            val at = index
            index += 1 + section.apps.size
            section.letter to at
        }
    }
    val bars = WindowInsets.systemBars.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = SCRIM_ALPHA))
            .testTag("drawer"),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = 12.dp + bars.calculateStartPadding(layoutDirection),
                end = ALPHABET_BAR_WIDTH + bars.calculateEndPadding(layoutDirection),
                top = 16.dp + bars.calculateTopPadding(),
                bottom = 16.dp + bars.calculateBottomPadding(),
            ),
            modifier = Modifier.fillMaxSize().testTag("drawer_grid"),
        ) {
            sections.forEach { section ->
                item(key = "header_${section.letter}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    Text(
                        text = section.letter,
                        style = OnWallpaper.style(MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)),
                        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(section.apps, key = { it.key.serialize() }, contentType = { "app" }) { app ->
                    AppIcon(
                        app = app,
                        onClick = { onLaunch(app) },
                        actions = { actionsFor(app) },
                        showLabel = true,
                        dragSource = DragSource.DRAWER,
                        modifier = Modifier.testTag("app_tile"),
                    )
                }
            }
        }

        if (sections.isNotEmpty()) {
            AlphabetBar(
                letters = sections.map { it.letter },
                gridState = gridState,
                headerIndex = headerIndex,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = 16.dp + bars.calculateTopPadding(),
                        bottom = 16.dp + bars.calculateBottomPadding(),
                        end = bars.calculateEndPadding(layoutDirection),
                    )
                    .fillMaxHeight()
                    .width(ALPHABET_BAR_WIDTH),
            )
        }
    }
}

/** Tap or slide along the letters to jump through the list. */
@Composable
private fun AlphabetBar(
    letters: List<String>,
    gridState: LazyGridState,
    headerIndex: Map<String, Int>,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var heightPx by remember { mutableIntStateOf(1) }
    // The letter whose section is at the top of the list right now.
    val current by remember(headerIndex) {
        derivedStateOf {
            val first = gridState.firstVisibleItemIndex
            headerIndex.entries.lastOrNull { it.value <= first }?.key
        }
    }

    fun jumpTo(y: Float) {
        val i = (y / heightPx * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val target = headerIndex[letters[i]] ?: return
        scope.launch { gridState.scrollToItem(target) }
    }

    val description = stringResource(R.string.alphabet_index)
    Column(
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .testTag("alphabet_bar")
            .semantics { contentDescription = description }
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(letters) { detectTapGestures { jumpTo(it.y) } }
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { jumpTo(it.y) },
                    onVerticalDrag = { change, _ -> jumpTo(change.position.y) },
                )
            },
    ) {
        letters.forEach { letter ->
            val active = letter == current
            Text(
                text = letter,
                style = OnWallpaper.style(
                    MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    ),
                ),
                color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified,
            )
        }
    }
}

private const val SCRIM_ALPHA = 0.62f
private val ALPHABET_BAR_WIDTH = 28.dp
