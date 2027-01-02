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
import android.content.Context
import android.content.Intent
import io.github.perihellauncher.data.CalendarHit
import java.util.Formatter
import java.util.Locale
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.graphics.drawable.toBitmap
import io.github.perihellauncher.data.FileKind
import io.github.perihellauncher.data.PhoneSearch
import io.github.perihellauncher.data.ShortcutHit
import io.github.perihellauncher.data.StoreHit
import io.github.perihellauncher.data.ServiceHit
import io.github.perihellauncher.ui.theme.LocalLook
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.data.Contact
import io.github.perihellauncher.data.MessageHit
import io.github.perihellauncher.ui.theme.OnWallpaper
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

/**
 * Search over the apps on this phone. The field sits at the bottom, near the thumb,
 * and the best match is the one closest to it. "Enter" opens the best match.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchOverlay(
    query: String,
    results: List<LoadedApp>,
    others: OtherResults,
    answer: SearchAnswer?,
    serviceHits: List<ServiceHit>,
    recent: List<LoadedApp>,
    autoOpen: Boolean,
    onQueryChange: (String) -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (LoadedApp) -> List<IconAction>,
    onOpenContact: (Contact) -> Unit,
    onCall: (Contact) -> Unit,
    onMessage: (number: String) -> Unit,
    onShortcut: (ShortcutHit) -> Unit,
    onOpen: (Intent) -> Unit,
    phoneSearch: PhoneSearch,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    // While a result is dragged to the dock, the search turns invisible but stays
    // in place, so the drag keeps going.
    val drag = LocalDragController.current
    val hidden = drag?.isDragging == true && drag.source == DragSource.SEARCH
    LaunchedEffect(Unit) { focus.requestFocus() }
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP
    // Only one app left, and nothing else: open it once the other sources had time to answer.
    val single = results.singleOrNull()?.takeIf { autoOpen && query.trim().length >= AUTO_OPEN_MIN && answer == null }
    val latestOthers by rememberUpdatedState(others)
    val latestServices by rememberUpdatedState(serviceHits)
    val latestLaunch by rememberUpdatedState(onLaunch)
    LaunchedEffect(single?.key, query) {
        if (single == null) return@LaunchedEffect
        delay(AUTO_OPEN_WAIT_MS)
        if (latestOthers.leavesAppAlone && latestServices.isEmpty()) latestLaunch(single)
    }

    Box(
        modifier
            .fillMaxSize()
            .appearing(fromScale = 0.97f)
            .alpha(if (hidden) 0f else 1f)
            .background(Color.Black.copy(alpha = LocalLook.current.panelAlpha.coerceAtLeast(MIN_SCRIM)))
            .testTag("search_overlay")
            .combinedClickable(onClick = onDismiss, indication = null, interactionSource = null)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
            val nothing = query.isNotBlank() && results.isEmpty() && others.isEmpty && answer == null && serviceHits.isEmpty()
            if (nothing) {
                Text(
                    text = stringResource(R.string.search_no_results),
                    style = OnWallpaper.style(MaterialTheme.typography.bodyLarge),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
                )
                if (others.stores.isNotEmpty()) StoreButtons(others.stores, onClick = { onOpen(phoneSearch.openStore(it, query)) })
            }
            // With more than one kind of result, each shows its first few, and "More" shows the rest.
            val groups = listOf(results.isNotEmpty(), others.contacts.isNotEmpty(), others.shortcuts.isNotEmpty(), others.settings.isNotEmpty(), others.perihel.isNotEmpty(), others.calendar.isNotEmpty(), others.messages.isNotEmpty(), others.files.isNotEmpty())
            val byService = serviceHits.groupBy { it.service }
            val several = groups.count { it } + byService.size > 1
            val open = remember(query.isBlank()) { mutableStateMapOf<String, Boolean>() }
            fun <T> List<T>.shown(group: String): List<T> = if (several && open[group] != true) take(GROUP_FIRST) else this
            LazyColumn(
                reverseLayout = true,
                modifier = Modifier.weight(1f, fill = false).testTag("search_results"),
            ) {
                // Reversed: the first item sits at the bottom, next to the field, and a header
                // comes after the items it stands above.
                fun more(group: String, size: Int) {
                    if (several && size > GROUP_FIRST && open[group] != true) {
                        item(key = "more_$group") { MoreRow(size - GROUP_FIRST) { open[group] = true } }
                    }
                }
                fun header(group: String, size: Int, @StringRes title: Int) {
                    if (several && size > 0) item(key = "h_$group") { ResultHeader(stringResource(title)) }
                }
                items(results.shown("apps"), key = { it.key.serialize() }) { app ->
                    SearchResultRow(
                        app = app,
                        onClick = { onLaunch(app) },
                        actions = { appActions(app) },
                        onHideKeyboard = { keyboard?.hide() },
                    )
                }
                more("apps", results.size)
                header("apps", results.size, R.string.search_apps)
                items(others.contacts.shown("contacts"), key = { "c" + it.id }) { contact ->
                    ContactRow(
                        contact = contact,
                        onOpen = { onOpenContact(contact) },
                        onCall = { onCall(contact) },
                        onMessage = { contact.number?.let(onMessage) },
                    )
                }
                more("contacts", others.contacts.size)
                header("contacts", others.contacts.size, R.string.search_contacts)
                items(others.shortcuts.shown("shortcuts"), key = { "s" + it.app.key.serialize() + it.info.id }) { hit ->
                    IconTextRow(
                        title = hit.label,
                        subtitle = hit.app.label,
                        onClick = { onShortcut(hit) },
                        tag = "shortcut_row",
                    ) { AppIconImage(hit.app, 36.dp) }
                }
                more("shortcuts", others.shortcuts.size)
                header("shortcuts", others.shortcuts.size, R.string.search_shortcuts)
                items(others.settings.shown("settings"), key = { "p" + it.page.name }) { hit ->
                    IconTextRow(title = hit.label, subtitle = null, onClick = { onOpen(hit.page.intent(context)) }, tag = "setting_row") {
                        SmallIcon(R.drawable.ic_settings)
                    }
                }
                more("settings", others.settings.size)
                header("settings", others.settings.size, R.string.search_settings)
                items(others.perihel.shown("perihel"), key = { "o" + it.page + "_" + it.label }) { hit ->
                    IconTextRow(title = hit.label, subtitle = hit.where, onClick = { onOpen(hit.intent(context)) }, tag = "perihel_row") {
                        SmallIcon(R.drawable.ic_settings)
                    }
                }
                more("perihel", others.perihel.size)
                // Always with its header: "Theme" alone could be the phone's.
                if (others.perihel.isNotEmpty()) item(key = "h_perihel") { ResultHeader(stringResource(R.string.settings_title)) }
                items(others.calendar.shown("calendar"), key = { "e" + it.eventId + "_" + it.begin }) { hit ->
                    val `when` = whenText(context, hit)
                    IconTextRow(
                        title = hit.title,
                        subtitle = listOfNotNull(`when`, hit.location).joinToString(" · "),
                        onClick = { onOpen(phoneSearch.openEvent(hit)) },
                        tag = "calendar_row",
                    ) { SmallIcon(R.drawable.ic_event) }
                }
                more("calendar", others.calendar.size)
                header("calendar", others.calendar.size, R.string.search_calendar)
                items(others.messages.shown("messages"), key = { "m" + it.id }) { hit -> MessageRow(hit, onClick = { onMessage(hit.address) }) }
                more("messages", others.messages.size)
                header("messages", others.messages.size, R.string.search_messages)
                items(others.files.shown("files"), key = { "f" + it.uri }) { hit ->
                    IconTextRow(
                        title = hit.name,
                        subtitle = DateUtils.formatDateTime(context, hit.modified * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                        onClick = { onOpen(phoneSearch.openFile(hit)) },
                        tag = "file_row",
                    ) {
                        SmallIcon(
                            when (hit.kind) {
                                FileKind.IMAGE -> R.drawable.ic_image
                                FileKind.VIDEO -> R.drawable.ic_movie
                                FileKind.AUDIO -> R.drawable.ic_music
                                FileKind.DOWNLOAD -> R.drawable.ic_download
                            },
                        )
                    }
                }
                more("files", others.files.size)
                header("files", others.files.size, R.string.search_files)
                byService.forEach { (service, hits) ->
                    val group = "svc_" + service.name
                    items(hits.shown(group), key = { "w" + service.name + it.url }) { hit ->
                        IconTextRow(
                            title = hit.title,
                            subtitle = hit.subtitle,
                            onClick = { onOpen(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(hit.url))) },
                            tag = "service_row",
                        ) { SmallIcon(R.drawable.ic_cloud) }
                    }
                    more(group, hits.size)
                    if (several) item(key = "h_$group") { ResultHeader(service.label) }
                }
                // Reversed: last here is at the top, above every other result.
                answer?.let { a -> item(key = "answer") { AnswerRow(a) } }
            }
            if (query.isBlank() && recent.isNotEmpty() && !compact) RecentRow(recent, onLaunch)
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
                    // Landscape with the keyboard up leaves little height: every row of it goes to results.
                    .padding(horizontal = 16.dp, vertical = if (compact) 2.dp else 16.dp)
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

/** When an appointment starts, in the phone's language; an all-day one is stored in UTC. */
private fun whenText(context: Context, hit: CalendarHit): String {
    val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL or
        (if (hit.allDay) 0 else DateUtils.FORMAT_SHOW_TIME)
    return if (hit.allDay) {
        DateUtils.formatDateRange(context, Formatter(StringBuilder(), Locale.getDefault()), hit.begin, hit.begin, flags, "UTC").toString()
    } else {
        DateUtils.formatDateTime(context, hit.begin, flags)
    }
}

/** A result with a small picture, a title and an optional second line. */
@Composable
private fun IconTextRow(title: String, subtitle: String?, onClick: () -> Unit, tag: String, icon: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag(tag),
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = OnWallpaper.style(MaterialTheme.typography.titleMedium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = OnWallpaper.style(MaterialTheme.typography.bodySmall), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SmallIcon(@DrawableRes icon: Int) {
    Box(
        Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSecondaryContainer),
            modifier = Modifier.size(22.dp),
        )
    }
}

/** The answer to a sum or a conversion. A tap copies the number. */
@Composable
private fun AnswerRow(answer: SearchAnswer) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText(answer.subtitle, answer.copy))
                // From Android 13 the system says so itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, R.string.search_copied, Toast.LENGTH_SHORT).show()
                }
            })
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .testTag("search_answer"),
    ) {
        Text(answer.subtitle, style = OnWallpaper.style(MaterialTheme.typography.bodyMedium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(answer.title, style = OnWallpaper.style(MaterialTheme.typography.headlineSmall), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.search_tap_to_copy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** The apps last opened from the search, in one row above the field. */
@Composable
private fun RecentRow(apps: List<LoadedApp>, onLaunch: (LoadedApp) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).testTag("search_recent")) {
        Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
        ) {
            apps.forEach { app ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(64.dp)
                        .combinedClickable(onClick = { onLaunch(app) })
                        .testTag("recent_app"),
                ) {
                    AppIconImage(app, 44.dp * (LocalIconLook.current.size(IconPlace.SEARCH) / 100f))
                    Text(
                        text = app.label,
                        style = OnWallpaper.style(MaterialTheme.typography.labelSmall),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** "3 more": shows the rest of a kind of result. */
@Composable
private fun MoreRow(count: Int, onClick: () -> Unit) {
    Text(
        text = stringResource(R.string.search_more, count),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .padding(start = 84.dp, end = 24.dp, top = 6.dp, bottom = 6.dp)
            .testTag("search_more"),
    )
}

/** When nothing is found: a button for each app store on the phone, to look there. */
@Composable
private fun StoreButtons(stores: List<StoreHit>, onClick: (StoreHit) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp).testTag("search_stores")) {
        Text(stringResource(R.string.search_in_store), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
        ) {
            stores.forEach { store ->
                AssistChip(
                    onClick = { onClick(store) },
                    label = { Text(store.label) },
                    leadingIcon = {
                        val icon = remember(store.packageName) { store.icon?.toBitmap(64, 64)?.asImageBitmap() }
                        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.testTag("store_button"),
                )
            }
        }
    }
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

/** Letters to type before an app may open by itself, and how long to wait for the other sources. */
private const val AUTO_OPEN_MIN = 2
private const val AUTO_OPEN_WAIT_MS = 450L

/** Below this screen height (landscape on a phone) the search keeps its field slim. */
private const val COMPACT_HEIGHT_DP = 480

/** How many of each kind of result show before "More". */
private const val GROUP_FIRST = 3
