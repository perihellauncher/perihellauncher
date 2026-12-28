// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.perihellauncher.R
import io.github.perihellauncher.data.AppShortcut
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.data.Shortcuts
import io.github.perihellauncher.system.SystemActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How many buttons fit in one row of the long-press menu. */
private const val MAX_PER_ROW = 5

/** One button in the top row of the long-press menu. */
data class IconAction(
    val label: String,
    @param:DrawableRes val icon: Int,
    val onClick: () -> Unit,
)

/**
 * The long-press menu: a row of buttons (app info, remove, ...) and
 * under it the app's own shortcuts. It opens beside the icon: to the left of a
 * dock icon, above or below an icon in the drawer.
 */
@Composable
fun IconPopup(
    app: LoadedApp,
    actions: List<IconAction>,
    onDismiss: () -> Unit,
    keepKeyboard: Boolean = false,
) {
    val context = LocalContext.current
    var result by remember(app.key) { mutableStateOf(Shortcuts.Result(emptyList())) }
    LaunchedEffect(app.key) {
        result = withContext(Dispatchers.IO) { Shortcuts.load(context, app) }
    }
    val notice = when (result.problem) {
        Shortcuts.Problem.NOT_DEFAULT_LAUNCHER -> stringResource(R.string.shortcuts_need_default)
        Shortcuts.Problem.ERROR -> stringResource(R.string.shortcuts_unavailable)
        null -> null
    }
    ButtonPopup(
        actions = actions,
        shortcuts = result.shortcuts,
        notice = notice,
        onNoticeClick = if (result.problem == Shortcuts.Problem.NOT_DEFAULT_LAUNCHER) {
            { SystemActions.openHomeSettings(context) }
        } else {
            null
        },
        onShortcut = { Shortcuts.start(context, it) },
        onDismiss = onDismiss,
        keepKeyboard = keepKeyboard,
    )
}

/** The menu itself: buttons on top, optional shortcuts below. */
@Composable
fun ButtonPopup(
    actions: List<IconAction>,
    onDismiss: () -> Unit,
    shortcuts: List<AppShortcut> = emptyList(),
    notice: String? = null,
    onNoticeClick: (() -> Unit)? = null,
    onShortcut: (AppShortcut) -> Unit = {},
    keepKeyboard: Boolean = false,
) {
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(gapPx) { BesideAnchor(gapPx) },
        onDismissRequest = onDismiss,
        // A focused menu would take the focus from the search field and close the keyboard,
        // so over the search it stays unfocused (back is then handled by the search row).
        properties = PopupProperties(focusable = !keepKeyboard),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 300.dp).testTag("icon_menu"),
        ) {
            // As wide as the widest row, so the buttons spread over the shortcut rows.
            Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 8.dp)) {
                // At most five buttons to a row, so a long menu wraps instead of losing its last buttons.
                actions.chunked(MAX_PER_ROW).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    ) {
                        row.forEach { action ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = action.label }
                                    .clickable(role = Role.Button) {
                                        onDismiss()
                                        action.onClick()
                                    },
                            ) {
                                Image(
                                    painter = painterResource(action.icon),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
                if (notice != null) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (onNoticeClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onNoticeClick != null) {
                                    Modifier.clickable {
                                        onDismiss()
                                        onNoticeClick()
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("shortcut_notice"),
                    )
                }
                shortcuts.forEach { shortcut ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onShortcut(shortcut)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        val icon = shortcut.icon
                        if (icon != null) {
                            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(32.dp))
                        } else {
                            Spacer(Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = shortcut.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Icons near the right edge (the dock) get the menu on their left, vertically
 * centred on the icon. Other icons get it above, or below when there is no room.
 */
private class BesideAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val nearRightEdge = anchorBounds.right > windowSize.width * 3 / 4
        val (x, y) = if (nearRightEdge && anchorBounds.left - gap - popupContentSize.width >= 0) {
            (anchorBounds.left - gap - popupContentSize.width) to
                (anchorBounds.center.y - popupContentSize.height / 2)
        } else {
            val above = anchorBounds.top - gap - popupContentSize.height
            (anchorBounds.center.x - popupContentSize.width / 2) to
                (if (above >= 0) above else anchorBounds.bottom + gap)
        }
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}
