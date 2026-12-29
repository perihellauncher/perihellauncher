// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import kotlin.math.roundToInt
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.Slider
import io.github.perihellauncher.core.AppIconSizes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.DrawerTab
import io.github.perihellauncher.data.LoadedApp

/** Asks for a name, for a new tab or to rename a tab or folder. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    label: String = stringResource(R.string.name_label),
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("name_field"),
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    onConfirm(text.trim())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The pencil in an app's menu: change the name the launcher shows, and tick the
 * tabs the app belongs in. An empty name gives the app its own name back.
 */
@Composable
fun EditAppDialog(
    app: LoadedApp,
    isRenamed: Boolean,
    nicknames: String,
    tabs: List<DrawerTab>,
    onSave: (name: String, nicknames: String, tabIds: Set<String>) -> Unit,
    onDismiss: () -> Unit,
    onChangeIcon: (() -> Unit)? = null,
    iconSize: Int = AppIconSizes.DEFAULT,
    onIconSize: ((Int) -> Unit)? = null,
) {
    var size by remember(app.key) { mutableFloatStateOf(iconSize.toFloat()) }
    var name by remember(app.key) { mutableStateOf(if (isRenamed) app.label else "") }
    var nicks by remember(app.key) { mutableStateOf(nicknames) }
    var selected by remember(app.key) { mutableStateOf(tabs.filter { app.key in it.apps }.map { it.id }.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(48.dp)) },
        title = { Text(stringResource(R.string.edit_app_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    placeholder = { Text(if (isRenamed) "" else app.label) },
                    supportingText = { Text(stringResource(R.string.name_empty_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("app_name_field"),
                )
                OutlinedTextField(
                    value = nicks,
                    onValueChange = { nicks = it },
                    label = { Text(stringResource(R.string.nicknames_label)) },
                    supportingText = { Text(stringResource(R.string.nicknames_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("app_nicknames_field"),
                )
                if (onChangeIcon != null) {
                    TextButton(onClick = onChangeIcon, modifier = Modifier.testTag("edit_icon")) {
                        Text(stringResource(R.string.icon_change))
                    }
                }
                if (onIconSize != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.icon_own_size, size.roundToInt()),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Slider(
                        value = size,
                        onValueChange = { size = (it / 10f).roundToInt() * 10f },
                        onValueChangeFinished = { onIconSize(size.roundToInt()) },
                        valueRange = AppIconSizes.MIN.toFloat()..AppIconSizes.MAX.toFloat(),
                        modifier = Modifier.testTag("edit_icon_size"),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.tabs_label), style = MaterialTheme.typography.titleSmall)
                if (tabs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_own_tabs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                tabs.forEach { tab ->
                    val checked = tab.id in selected
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = if (checked) selected - tab.id else selected + tab.id }
                            .testTag("edit_tab_${tab.id}"),
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tab.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(name, nicks, selected)
                    onDismiss()
                },
                modifier = Modifier.testTag("edit_save"),
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
