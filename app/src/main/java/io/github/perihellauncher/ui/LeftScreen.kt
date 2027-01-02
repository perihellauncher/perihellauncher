// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import io.github.perihellauncher.core.IconPlace
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.LeftPageSetup
import io.github.perihellauncher.core.LeftPart
import io.github.perihellauncher.core.LeftPartSetting
import io.github.perihellauncher.data.Contact
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper

/**
 * The Quick page, beside the middle screen. Its parts sit at the bottom, within reach of the
 * thumb: the starred contacts, the apps pinned here and the most used apps, each under its own
 * line with an icon. A tap on that line folds the part away or opens it again ([onCollapse]),
 * and it stays that way. [setup] picks which parts show, in which order and how many rows high;
 * together they may fill the whole screen. When they don't fit, the contacts give way first.
 */
@Composable
fun LeftScreen(
    setup: LeftPageSetup,
    onCollapse: (LeftPart, Boolean) -> Unit,
    contacts: List<Contact>,
    contactsAllowed: Boolean,
    pinned: List<LoadedApp>,
    mostUsed: List<LoadedApp>,
    onAllowContacts: () -> Unit,
    onOpenContact: (Contact) -> Unit,
    onCall: (Contact) -> Unit,
    onMessage: (Contact) -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    pinnedActions: (LoadedApp) -> List<IconAction>,
    mostUsedActions: (LoadedApp) -> List<IconAction>,
    modifier: Modifier = Modifier,
) {
    // Sideways the parts stand in two columns: the first part left, the others right.
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp && setup.shown.size > 1
    val columns = if (wide) listOf(setup.shown.take(1), setup.shown.drop(1)) else listOf(setup.shown)
    Box(modifier.fillMaxSize().testTag("left_screen").systemBarsPadding()) {
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize()
                .padding(bottom = 16.dp),
        ) {
            val contactsContent: @Composable (Int) -> Unit = { rows ->
                when {
                    !contactsAllowed -> TextButton(onClick = onAllowContacts, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.contacts_allow))
                    }
                    contacts.isEmpty() -> Hint(stringResource(R.string.contacts_none))
                    // Only whole contacts: the list gets the height of as many rows as fit, so
                    // no contact is cut in two by another part or the top of the screen.
                    else -> BoxWithConstraints {
                        val fit = (maxHeight / CONTACT_ROW_HEIGHT).toInt().coerceIn(1, rows)
                        LazyColumn(Modifier.heightIn(max = CONTACT_ROW_HEIGHT * fit).testTag("favourite_contacts")) {
                            items(contacts, key = { it.id }) { contact ->
                                Box(Modifier.height(CONTACT_ROW_HEIGHT), contentAlignment = Alignment.Center) {
                                    ContactRow(
                                        contact = contact,
                                        onOpen = { onOpenContact(contact) },
                                        onCall = { onCall(contact) },
                                        onMessage = { onMessage(contact) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val pinnedContent: @Composable (Int) -> Unit = { rows ->
                if (pinned.isEmpty()) {
                    Hint(stringResource(R.string.pinned_none))
                } else {
                    AppRows(pinned, rows, onLaunch, pinnedActions, DragSource.PINNED, "pinned")
                }
            }
            val usedContent: @Composable (Int) -> Unit = { rows ->
                if (mostUsed.isEmpty()) {
                    Hint(stringResource(R.string.most_used_none))
                } else {
                    AppRows(mostUsed, rows, onLaunch, mostUsedActions, null, "most_used")
                }
            }
            columns.forEachIndexed { column, parts ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("left_column_$column"),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    parts.forEach { part ->
                        val toggle = { onCollapse(part.part, !part.collapsed) }
                        when (part.part) {
                            LeftPart.CONTACTS -> Section(
                                part, R.drawable.ic_person, R.string.favourite_contacts, "contacts", toggle,
                                // The contacts give way first: they get the room the other parts leave.
                                Modifier.weight(1f, fill = false),
                            ) { contactsContent(part.rows) }
                            LeftPart.PINNED -> Section(
                                part, R.drawable.ic_pin, R.string.pinned_apps, "pinned", toggle,
                            ) { pinnedContent(part.rows) }
                            LeftPart.MOST_USED -> Section(
                                part, R.drawable.ic_history, R.string.most_used_apps, "most_used", toggle,
                            ) { usedContent(part.rows) }
                        }
                    }
                }
            }
        }
    }
}

/** A part of the page: its header, and below it the [content] unless the part is folded. */
@Composable
private fun ColumnScope.Section(
    setting: LeftPartSetting,
    icon: Int,
    title: Int,
    tag: String,
    onToggle: () -> Unit,
    contentModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SectionHeader(icon, stringResource(title), setting.collapsed, onToggle, Modifier.testTag("${tag}_header"))
    AnimatedVisibility(visible = !setting.collapsed, modifier = contentModifier) { content() }
}

/**
 * A thin line across the page with an icon in front and an arrow behind it, above the contacts
 * or the apps. The whole line is the button that folds the part: the arrow points down while
 * it is open and aside when it is folded.
 */
@Composable
private fun SectionHeader(
    icon: Int,
    description: String,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val turn by animateFloatAsState(if (collapsed) 0f else 90f, label = "fold arrow")
    val state = stringResource(if (collapsed) R.string.part_collapsed else R.string.part_expanded)
    val action = stringResource(if (collapsed) R.string.part_expand else R.string.part_collapse)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .height(HEADER_HEIGHT)
            .padding(horizontal = 16.dp),
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = description,
            colorFilter = ColorFilter.tint(OnWallpaper.textColor),
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        HorizontalDivider(color = OnWallpaper.textColor.copy(alpha = 0.4f), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Image(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            colorFilter = ColorFilter.tint(OnWallpaper.textColor),
            modifier = Modifier.size(24.dp).rotate(turn),
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = OnWallpaper.style(MaterialTheme.typography.bodyMedium),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

/** A favourite: tap opens the contact; the two buttons call or text the main number. */
@Composable
fun ContactRow(contact: Contact, onOpen: () -> Unit, onCall: () -> Unit, onMessage: () -> Unit) {
    val mirrored = LocalMirrored.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = if (mirrored) 8.dp else 24.dp, end = if (mirrored) 24.dp else 8.dp, top = 6.dp, bottom = 6.dp)
            .testTag("contact_row"),
    ) {
        // Left-handed: the buttons come first, under the thumb.
        if (mirrored && contact.number != null) {
            RoundIconButton(R.drawable.ic_call, stringResource(R.string.call), onCall)
            RoundIconButton(R.drawable.ic_message, stringResource(R.string.send_message), onMessage)
            Spacer(Modifier.width(8.dp))
        }
        ContactPhoto(contact)
        Spacer(Modifier.width(16.dp))
        Text(
            text = contact.name,
            style = OnWallpaper.style(MaterialTheme.typography.titleMedium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!mirrored && contact.number != null) {
            RoundIconButton(R.drawable.ic_call, stringResource(R.string.call), onCall)
            RoundIconButton(R.drawable.ic_message, stringResource(R.string.send_message), onMessage)
        }
    }
}

@Composable
private fun ContactPhoto(contact: Contact) {
    val photo = contact.photo
    if (photo != null) {
        Image(
            bitmap = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(CircleShape),
        )
    } else {
        // No photo: the first letter on a colour that stays the same for this contact.
        val colors = listOf(Color(0xFFE5534B), Color(0xFF3F8CFF), Color(0xFF2DA44E), Color(0xFFBF8700), Color(0xFF8250DF))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).background(colors[Math.floorMod(contact.name.hashCode(), colors.size)], CircleShape),
        ) {
            Text(
                text = contact.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun RoundIconButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(OnWallpaper.textColor),
            modifier = Modifier.size(26.dp),
        )
    }
}

/**
 * Apps in rows of four, at most [rows] rows high; more apps than that scroll. Pinned apps
 * ([dragSource] PINNED) can be dragged to another place among the pinned apps.
 */
@Composable
private fun AppRows(
    apps: List<LoadedApp>,
    rows: Int,
    onLaunch: (LoadedApp) -> Unit,
    actions: (LoadedApp) -> List<IconAction>,
    dragSource: DragSource?,
    tag: String,
) {
    val drag = LocalDragController.current
    if (dragSource == DragSource.PINNED && drag != null) {
        DisposableEffect(drag) { onDispose { drag.pinnedSlots.clear() } }
    }
    val lines = apps.chunked(COLUMNS)
    // More apps than rows scroll, and always stop on a whole row.
    val state = rememberLazyListState()
    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = APP_ROW_HEIGHT * rows)
            .padding(horizontal = 8.dp)
            .testTag(tag),
    ) {
        items(lines) { row ->
            Row(Modifier.fillMaxWidth().height(APP_ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { app ->
                    AppIcon(
                        app = app,
                        onClick = { onLaunch(app) },
                        actions = { actions(app) },
                        showLabel = true,
                        place = IconPlace.QUICK,
                        dragSource = dragSource,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (dragSource == DragSource.PINNED && drag != null) {
                                    Modifier.onGloballyPositioned { drag.pinnedSlots[app.key] = it.boundsInRoot() }
                                } else {
                                    Modifier
                                },
                            )
                            .testTag("${tag}_app"),
                    )
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val COLUMNS = 4

/** A row of apps: a 52 dp icon, its label and some room around them. */
private val APP_ROW_HEIGHT = 88.dp

/** A contact row: 48 dp buttons plus 6 dp above and below. */
private val CONTACT_ROW_HEIGHT = 60.dp

/** The line above a part: high enough to tap, which also keeps the parts apart. */
private val HEADER_HEIGHT = 48.dp
