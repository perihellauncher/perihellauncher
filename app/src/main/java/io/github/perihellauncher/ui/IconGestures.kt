// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.GestureAction
import io.github.perihellauncher.core.Swipe
import io.github.perihellauncher.data.AppShortcut
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.data.Shortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Gives icons their swipes. [handlers] returns what each swipe on an icon does: for an app
 * pass the app, for a folder its apps. [showDots] marks icons that have a swipe.
 */
class IconSwipes(
    val showDots: Boolean,
    /** With the dock on the left, a dock icon's side swipe goes to the right. */
    val sideToRight: Boolean = false,
    val handlers: (target: String, app: LoadedApp?, folderApps: List<LoadedApp>?) -> Map<Swipe, () -> Unit>,
)

val LocalIconSwipes = compositionLocalOf<IconSwipes?> { null }

/** True while the layout is locked: desktop and dock icons can then not be dragged. */
val LocalLayoutLocked = compositionLocalOf { false }

/** The swipes of one icon, or none when the icon has no place that keeps swipes. */
@Composable
fun swipesFor(target: String?, app: LoadedApp?, folderApps: List<LoadedApp>? = null): Map<Swipe, () -> Unit> {
    val provider = LocalIconSwipes.current ?: return emptyMap()
    if (target == null) return emptyMap()
    return provider.handlers(target, app, folderApps)
}

/**
 * Runs a swipe on an icon. Only directions in [handlers] are taken; any other swipe is
 * left to the screen below, so swiping down on a desktop icon without a swipe still
 * closes the desktops. [Swipe.SIDE] is a swipe towards the middle of the screen: to the left,
 * or to the right when the dock is on the left.
 */
@Composable
fun Modifier.iconSwipes(handlers: Map<Swipe, () -> Unit>): Modifier {
    if (handlers.isEmpty()) return this
    val current by rememberUpdatedState(handlers)
    val minPx = with(LocalDensity.current) { ICON_SWIPE.toPx() }
    val toRight by rememberUpdatedState(LocalIconSwipes.current?.sideToRight == true)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var total = Offset.Zero
            var claimed: Swipe? = null
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    val swipe = claimed
                    val far = when (swipe) {
                        Swipe.UP -> total.y < -minPx
                        Swipe.DOWN -> total.y > minPx
                        Swipe.SIDE -> if (toRight) total.x > minPx else total.x < -minPx
                        null -> false
                    }
                    if (swipe != null && far) current[swipe]?.invoke()
                    break
                }
                if (change.isConsumed && claimed == null) break
                total += change.position - change.previousPosition
                if (claimed == null && total.getDistance() > viewConfiguration.touchSlop) {
                    val direction = when {
                        abs(total.y) >= abs(total.x) -> if (total.y < 0) Swipe.UP else Swipe.DOWN
                        (total.x > 0) == toRight -> Swipe.SIDE
                        else -> null
                    }
                    if (direction == null || direction !in current) break
                    claimed = direction
                }
                if (claimed != null) change.consume()
            }
        }
    }
}

/** The small dot under an icon that has a swipe, when the option is on. */
@Composable
fun GestureDot(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    Box(
        modifier
            .size(5.dp)
            .background(Color.White.copy(alpha = 0.9f), CircleShape)
            .testTag("gesture_dot"),
    )
}

/** What a swipe shows in the settings of an icon. */
@Composable
fun gestureSummary(action: GestureAction?, isFolder: Boolean, appFor: (AppKey) -> LoadedApp?): String = when (action) {
    null -> if (isFolder) stringResource(R.string.gesture_first_app) else stringResource(R.string.gesture_nothing)
    GestureAction.Nothing -> stringResource(R.string.gesture_nothing)
    GestureAction.FirstApp -> stringResource(R.string.gesture_first_app)
    is GestureAction.OpenApp -> appFor(action.key)?.label ?: stringResource(R.string.gesture_nothing)
    is GestureAction.Shortcut -> action.label
    is GestureAction.HiddenFolder -> pluralStringResource(R.plurals.gesture_hidden_folder_summary, action.apps.size, action.apps.size)
}

private sealed interface GestureScreen {
    data object Directions : GestureScreen
    data class Choose(val swipe: Swipe) : GestureScreen
    data class PickApp(val swipe: Swipe) : GestureScreen
    data class PickFolder(val swipe: Swipe) : GestureScreen
}

/**
 * The "Gestures" item of an icon's menu: per swipe direction, pick what it does.
 * [app] is the icon's app (null for a folder); its own shortcuts are offered.
 */
@Composable
fun GestureDialog(
    title: String,
    app: LoadedApp?,
    swipes: List<Swipe>,
    current: Map<Swipe, GestureAction>,
    allApps: List<LoadedApp>,
    appFor: (AppKey) -> LoadedApp?,
    onSet: (Swipe, GestureAction?) -> Unit,
    onDismiss: () -> Unit,
) {
    val isFolder = app == null
    var screen by remember { mutableStateOf<GestureScreen>(if (swipes.size == 1) GestureScreen.Choose(swipes[0]) else GestureScreen.Directions) }
    val context = LocalContext.current
    var shortcuts by remember(app?.key) { mutableStateOf<List<AppShortcut>>(emptyList()) }
    LaunchedEffect(app?.key) {
        if (app != null) shortcuts = withContext(Dispatchers.IO) { Shortcuts.load(context, app, limit = SHORTCUT_LIMIT).shortcuts }
    }
    fun back() {
        when (val s = screen) {
            is GestureScreen.PickApp -> screen = GestureScreen.Choose(s.swipe)
            is GestureScreen.PickFolder -> screen = GestureScreen.Choose(s.swipe)
            is GestureScreen.Choose -> if (swipes.size == 1) onDismiss() else screen = GestureScreen.Directions
            GestureScreen.Directions -> onDismiss()
        }
    }
    fun set(swipe: Swipe, action: GestureAction?) {
        onSet(swipe, action)
        if (swipes.size == 1) onDismiss() else screen = GestureScreen.Directions
    }

    when (val s = screen) {
        GestureScreen.Directions -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Column {
                    swipes.forEach { swipe ->
                        ChoiceRow(
                            label = stringResource(directionLabel(swipe)),
                            summary = gestureSummary(current[swipe], isFolder && swipe == Swipe.UP, appFor),
                            onClick = { screen = GestureScreen.Choose(swipe) },
                            modifier = Modifier.testTag("gesture_${swipe.name.lowercase()}"),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        )

        is GestureScreen.Choose -> {
            val set = current[s.swipe]
            val folderUp = isFolder && s.swipe == Swipe.UP
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(directionLabel(s.swipe))) },
                text = {
                    Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                        if (folderUp) {
                            RadioChoice(stringResource(R.string.gesture_first_app), set == null || set == GestureAction.FirstApp, "gesture_choice_first") {
                                set(s.swipe, null)
                            }
                        } else if (isFolder) {
                            RadioChoice(stringResource(R.string.gesture_first_app), set == GestureAction.FirstApp, "gesture_choice_first") {
                                set(s.swipe, GestureAction.FirstApp)
                            }
                        }
                        RadioChoice(
                            stringResource(R.string.gesture_nothing),
                            if (folderUp) set == GestureAction.Nothing else set == null || set == GestureAction.Nothing,
                            "gesture_choice_nothing",
                        ) { set(s.swipe, if (folderUp) GestureAction.Nothing else null) }
                        RadioChoice(
                            label = stringResource(R.string.gesture_other_app) +
                                ((set as? GestureAction.OpenApp)?.let { appFor(it.key)?.label }?.let { ": $it" } ?: ""),
                            selected = set is GestureAction.OpenApp,
                            tag = "gesture_choice_app",
                        ) { screen = GestureScreen.PickApp(s.swipe) }
                        if (!isFolder) {
                            RadioChoice(
                                label = stringResource(R.string.gesture_hidden_folder) +
                                    ((set as? GestureAction.HiddenFolder)?.let { " (${it.apps.size})" } ?: ""),
                                selected = set is GestureAction.HiddenFolder,
                                tag = "gesture_choice_folder",
                            ) { screen = GestureScreen.PickFolder(s.swipe) }
                            if (shortcuts.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.gesture_shortcuts),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                )
                            }
                            shortcuts.forEach { shortcut ->
                                RadioChoice(
                                    label = shortcut.label,
                                    selected = (set as? GestureAction.Shortcut)?.id == shortcut.info.id,
                                    tag = "gesture_choice_shortcut",
                                ) { set(s.swipe, GestureAction.Shortcut(shortcut.info.id, shortcut.label)) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = ::back) { Text(stringResource(R.string.cancel)) } },
            )
        }

        is GestureScreen.PickApp -> AppPickerDialog(
            title = stringResource(R.string.gesture_other_app),
            apps = allApps,
            initial = setOfNotNull((current[s.swipe] as? GestureAction.OpenApp)?.key),
            multiple = false,
            onConfirm = { keys -> keys.firstOrNull()?.let { set(s.swipe, GestureAction.OpenApp(it)) } },
            onDismiss = ::back,
        )

        is GestureScreen.PickFolder -> AppPickerDialog(
            title = stringResource(R.string.gesture_hidden_folder),
            apps = allApps,
            initial = (current[s.swipe] as? GestureAction.HiddenFolder)?.apps?.toSet().orEmpty(),
            multiple = true,
            onConfirm = { keys -> set(s.swipe, if (keys.isEmpty()) null else GestureAction.HiddenFolder(keys)) },
            onDismiss = ::back,
        )
    }
}

/** A list of apps to pick one or more from, with a filter on top. Picked apps keep the order they were picked in. */
@Composable
internal fun AppPickerDialog(
    title: String,
    apps: List<LoadedApp>,
    initial: Set<AppKey>,
    multiple: Boolean,
    onConfirm: (List<AppKey>) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(apps.map { it.key }.filter { it in initial }) }
    val shown = remember(apps, filter) {
        if (filter.isBlank()) apps else apps.filter { it.label.contains(filter.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text(stringResource(R.string.gesture_filter)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("gesture_filter"),
                )
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(shown, key = { it.key.serialize() }) { app ->
                        val selected = app.key in picked
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (multiple) {
                                        picked = if (selected) picked - app.key else picked + app.key
                                    } else {
                                        onConfirm(listOf(app.key))
                                    }
                                }
                                .padding(vertical = 6.dp)
                                .testTag("gesture_pick_app"),
                        ) {
                            if (multiple) Checkbox(checked = selected, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (multiple) {
                TextButton(onClick = { onConfirm(picked) }, modifier = Modifier.testTag("gesture_pick_ok")) {
                    Text(stringResource(R.string.ok))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ChoiceRow(label: String, summary: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RadioChoice(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun directionLabel(swipe: Swipe): Int = when (swipe) {
    Swipe.UP -> R.string.gesture_up
    Swipe.DOWN -> R.string.gesture_down
    Swipe.SIDE -> R.string.gesture_side
}

private val ICON_SWIPE = 32.dp
private const val SHORTCUT_LIMIT = 10
