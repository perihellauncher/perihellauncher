// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import io.github.perihellauncher.core.IconPlace
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.data.Contact
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.data.MessageHit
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
    contacts: List<Contact>,
    messages: List<MessageHit>,
    onQueryChange: (String) -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (LoadedApp) -> List<IconAction>,
    onOpenContact: (Contact) -> Unit,
    onCall: (Contact) -> Unit,
    onMessage: (number: String) -> Unit,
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
            .background(Color.Black.copy(alpha = LocalLook.current.panelAlpha.coerceAtLeast(MIN_SCRIM)))
            .testTag("search_overlay")
            .combinedClickable(onClick = onDismiss, indication = null, interactionSource = null)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            if (query.isNotBlank() && results.isEmpty() && contacts.isEmpty() && messages.isEmpty()) {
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
                // Reversed: the first item sits at the bottom, next to the field, and a header
                // comes after the items it stands above.
                items(results, key = { it.key.serialize() }) { app ->
                    SearchResultRow(
                        app = app,
                        onClick = { onLaunch(app) },
                        actions = { appActions(app) },
                        onHideKeyboard = { keyboard?.hide() },
                    )
                }
                val others = contacts.isNotEmpty() || messages.isNotEmpty()
                if (others && results.isNotEmpty()) item(key = "h_apps") { ResultHeader(stringResource(R.string.search_apps)) }
                items(contacts, key = { "c" + it.id }) { contact ->
                    ContactRow(
                        contact = contact,
                        onOpen = { onOpenContact(contact) },
                        onCall = { onCall(contact) },
                        onMessage = { contact.number?.let(onMessage) },
                    )
                }
                if (contacts.isNotEmpty()) item(key = "h_contacts") { ResultHeader(stringResource(R.string.search_contacts)) }
                items(messages, key = { "m" + it.id }) { hit -> MessageRow(hit, onClick = { onMessage(hit.address) }) }
                if (messages.isNotEmpty()) item(key = "h_messages") { ResultHeader(stringResource(R.string.search_messages)) }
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
private fun SearchResultRow(app: LoadedApp, onClick: () -> Unit, actions: () -> List<IconAction>, onHideKeyboard: () -> Unit) {
    // Long press shows the same menu as in the drawer; moving on drags the app instead.
    var menuOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = menuOpen) { menuOpen = false }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .appDrag(
                app = app,
                source = DragSource.SEARCH,
                // The keyboard stays: closing it would make the list jump under the finger.
                onLongPress = { menuOpen = true },
                onDragStarted = {
                    menuOpen = false
                    onHideKeyboard()
                },
            )
            .testTag("search_result")
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        AppIconImage(app, 44.dp * (LocalIconLook.current.size(IconPlace.SEARCH) / 100f))
        if (menuOpen) IconPopup(app = app, actions = actions(), onDismiss = { menuOpen = false }, keepKeyboard = true)
        Spacer(Modifier.width(16.dp))
        Text(
            text = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label,
            style = OnWallpaper.style(MaterialTheme.typography.titleMedium),
        )
    }
}

@Composable
private fun ResultHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** A text message that matched: who it is with, and the text. Tap opens the conversation. */
@Composable
private fun MessageRow(hit: MessageHit, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag("message_row"),
    ) {
        Text(
            text = hit.name ?: hit.address,
            style = OnWallpaper.style(MaterialTheme.typography.titleSmall),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = hit.body,
            style = OnWallpaper.style(MaterialTheme.typography.bodyMedium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Even fully transparent, the search keeps a light shade, so results stay readable over the clock. */
private const val MIN_SCRIM = 0.35f
