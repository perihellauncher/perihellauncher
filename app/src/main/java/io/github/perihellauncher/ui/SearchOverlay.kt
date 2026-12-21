// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper

/**
 * Search over the apps on this phone. The field sits at the bottom, near the thumb,
 * and the best match is the one closest to it. "Enter" opens the best match.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchOverlay(
    query: String,
    results: List<LoadedApp>,
    onQueryChange: (String) -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // While a result is dragged to the dock, the search turns invisible but stays
    // in place, so the drag keeps going.
    val drag = LocalDragController.current
    val hidden = drag?.isDragging == true && drag.source == DragSource.SEARCH
    LaunchedEffect(Unit) { focus.requestFocus() }

    Box(
        modifier
            .fillMaxSize()
            .alpha(if (hidden) 0f else 1f)
            .background(Color.Black.copy(alpha = 0.72f))
            .testTag("search_overlay")
            .combinedClickable(onClick = onDismiss, indication = null, interactionSource = null)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            if (query.isNotBlank() && results.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_no_results),
                    style = OnWallpaper.style(MaterialTheme.typography.bodyLarge),
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                reverseLayout = true,
                modifier = Modifier.weight(1f, fill = false).testTag("search_results"),
            ) {
                items(results, key = { it.key.serialize() }) { app ->
                    SearchResultRow(app = app, onClick = { onLaunch(app) }, onDragStarted = { keyboard?.hide() })
                }
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = {
                    Image(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { results.firstOrNull()?.let(onLaunch) }),
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .focusRequester(focus)
                    .testTag("search_field"),
            )
        }
    }
}

@Composable
private fun SearchResultRow(app: LoadedApp, onClick: () -> Unit, onDragStarted: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .appDrag(app = app, source = DragSource.SEARCH, onDragStarted = onDragStarted)
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(44.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            text = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label,
            style = OnWallpaper.style(MaterialTheme.typography.titleMedium),
        )
    }
}
