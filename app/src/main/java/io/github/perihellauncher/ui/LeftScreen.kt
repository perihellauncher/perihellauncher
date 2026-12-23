// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.Contact
import io.github.perihellauncher.data.LeftLayout
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.theme.OnWallpaper

/**
 * The page left of the middle screen. Everything sits in the lower half, within reach
 * of the thumb: the starred contacts and the most used apps (three rows), each under
 * its own line with an icon. [layout] picks the order, or shows only one of the two.
 */
@Composable
fun LeftScreen(
    layout: LeftLayout,
    contacts: List<Contact>,
    contactsAllowed: Boolean,
    mostUsed: List<LoadedApp>,
    onAllowContacts: () -> Unit,
    onOpenContact: (Contact) -> Unit,
    onCall: (Contact) -> Unit,
    onMessage: (Contact) -> Unit,
    onLaunch: (LoadedApp) -> Unit,
    appActions: (LoadedApp) -> List<IconAction>,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().testTag("left_screen").systemBarsPadding()) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // The lower part of the screen, a bit more than half so three rows of apps
                // and a few contacts fit without cutting a contact in two.
                .fillMaxHeight(0.6f)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            val contactsSection: @Composable ColumnScope.() -> Unit = {
                SectionHeader(R.drawable.ic_person, stringResource(R.string.favourite_contacts), Modifier.testTag("contacts_header"))
                when {
                    !contactsAllowed -> TextButton(onClick = onAllowContacts, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.contacts_allow))
                    }
                    contacts.isEmpty() -> Hint(stringResource(R.string.contacts_none))
                    // Only whole contacts: the list gets the height of as many rows as fit, so
                    // no contact is cut in two by the other part or the bottom of the screen.
                    else -> BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                        val rows = (maxHeight / CONTACT_ROW_HEIGHT).toInt().coerceAtLeast(1)
                        LazyColumn(Modifier.heightIn(max = CONTACT_ROW_HEIGHT * rows).testTag("favourite_contacts")) {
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
            val appsSection: @Composable ColumnScope.() -> Unit = {
                SectionHeader(R.drawable.ic_history, stringResource(R.string.most_used_apps), Modifier.testTag("most_used_header"))
                if (mostUsed.isEmpty()) {
                    Hint(stringResource(R.string.most_used_none))
                } else {
                    MostUsedGrid(mostUsed, onLaunch, appActions)
                }
            }
            val sections = buildList {
                if (layout.showContacts) add(contactsSection)
                if (layout.showApps) add(appsSection)
            }.let { if (layout.appsFirst) it.reversed() else it }
            sections.forEachIndexed { index, section ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                section()
            }
        }
    }
}

/** A thin line across the page with an icon in front, above the contacts or the apps. */
@Composable
private fun SectionHeader(icon: Int, description: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = description,
            colorFilter = ColorFilter.tint(OnWallpaper.textColor),
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        HorizontalDivider(color = OnWallpaper.textColor.copy(alpha = 0.4f), modifier = Modifier.weight(1f))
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

/** Up to three rows of four, the most used app first. */
@Composable
private fun MostUsedGrid(apps: List<LoadedApp>, onLaunch: (LoadedApp) -> Unit, appActions: (LoadedApp) -> List<IconAction>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag("most_used")) {
        apps.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app ->
                    AppIcon(
                        app = app,
                        onClick = { onLaunch(app) },
                        actions = { appActions(app) },
                        showLabel = true,
                        modifier = Modifier.weight(1f).testTag("most_used_app"),
                    )
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val COLUMNS = 4

/** A contact row: 48 dp buttons plus 6 dp above and below. */
private val CONTACT_ROW_HEIGHT = 60.dp
