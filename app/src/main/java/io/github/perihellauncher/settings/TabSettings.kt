// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.ai.AiSorter
import io.github.perihellauncher.core.AppCategory
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.DrawerTab
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.ui.NameDialog

/** Make, rename, order and delete the own drawer tabs. */
@Composable
internal fun ColumnScope.TabsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onOpenTab: (String) -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    // Count only apps that are still installed: a removed app stays listed in its tab.
    val installed = remember(apps) { apps.map { it.key }.toSet() }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<DrawerTab?>(null) }
    var deleting by remember { mutableStateOf<DrawerTab?>(null) }
    var coloring by remember { mutableStateOf<DrawerTab?>(null) }
    val context = LocalContext.current
    val categoryNames = mapOf(
        AppCategory.SOCIAL to stringResource(R.string.category_social),
        AppCategory.PRODUCTIVITY to stringResource(R.string.category_productivity),
        AppCategory.IMAGE to stringResource(R.string.category_image),
        AppCategory.VIDEO to stringResource(R.string.category_video),
        AppCategory.AUDIO to stringResource(R.string.category_audio),
        AppCategory.NEWS to stringResource(R.string.category_news),
        AppCategory.MAPS to stringResource(R.string.category_maps),
        AppCategory.GAME to stringResource(R.string.category_game),
    )

    TopBar(stringResource(R.string.settings_tabs), onBack)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        if (config.tabs.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.no_tabs_yet),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        itemsIndexed(config.tabs, key = { _, tab -> tab.id }) { index, tab ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTab(tab.id) }
                    .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("tab_row"),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tab.name, style = MaterialTheme.typography.titleMedium)
                    val count = stringResource(R.string.tab_app_count, tab.apps.count { it in installed })
                    Text(
                        text = if (tab.category != null) stringResource(R.string.tab_automatic, count) else count,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButtonRes(R.drawable.ic_arrow_up, stringResource(R.string.move_up), enabled = index > 0) {
                    viewModel.moveTab(index, index - 1)
                }
                IconButtonRes(R.drawable.ic_arrow_down, stringResource(R.string.move_down), enabled = index < config.tabs.lastIndex) {
                    viewModel.moveTab(index, index + 1)
                }
                // The tab's colour: a filled dot, or an outline for none.
                val colorLabel = stringResource(R.string.tab_color)
                Box(
                    Modifier
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(tab.color?.let { Color(it) } ?: Color.Transparent)
                        .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { coloring = tab }
                        .semantics { contentDescription = colorLabel }
                        .testTag("tab_color"),
                )
                IconButtonRes(R.drawable.ic_edit, stringResource(R.string.rename_tab)) { renaming = tab }
                IconButtonRes(R.drawable.ic_delete, stringResource(R.string.delete_tab)) { deleting = tab }
            }
        }
        item {
            TextButton(
                onClick = { adding = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("add_tab"),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.new_tab))
            }
        }
        item {
            val resources = LocalResources.current
            TextButton(
                onClick = {
                    viewModel.makeAutoTabs(categoryNames) { made ->
                        val text = if (made > 0) {
                            resources.getQuantityString(R.plurals.auto_tabs_made, made, made)
                        } else {
                            resources.getString(R.string.auto_tabs_none)
                        }
                        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp).testTag("auto_tabs"),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.auto_tabs))
            }
        }
        item {
            Text(
                text = stringResource(R.string.auto_tabs_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        if (AiSorter.AVAILABLE) {
            item { AiSortButton(viewModel) }
        }
        item { ManualAiSortButton(viewModel) }
    }

    coloring?.let { tab ->
        AlertDialog(
            onDismissRequest = { coloring = null },
            title = { Text(stringResource(R.string.tab_color)) },
            text = {
                ColorSwatches(selected = tab.color, withNone = true) { color ->
                    viewModel.setTabColor(tab.id, color)
                    coloring = null
                }
            },
            confirmButton = { TextButton(onClick = { coloring = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (adding) {
        NameDialog(
            title = stringResource(R.string.new_tab),
            initial = "",
            label = stringResource(R.string.tab_name),
            onConfirm = viewModel::addTab,
            onDismiss = { adding = false },
        )
    }
    renaming?.let { tab ->
        NameDialog(
            title = stringResource(R.string.rename_tab),
            initial = tab.name,
            label = stringResource(R.string.tab_name),
            onConfirm = { viewModel.renameTab(tab.id, it) },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { tab ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_tab)) },
            text = { Text(stringResource(R.string.delete_tab_confirm, tab.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeTab(tab.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Tick the apps that belong in one tab. */
@Composable
internal fun ColumnScope.TabAppsScreen(viewModel: SettingsViewModel, tabId: String, onBack: () -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val tab = config.tab(tabId)
    if (tab == null) {
        // The tab was deleted meanwhile.
        LaunchedEffect(Unit) { onBack() }
        return
    }
    TopBar(stringResource(R.string.tab_apps_title, tab.name), onBack)
    AppChecklist(
        apps = apps.filter { it.key !in config.hidden },
        isChecked = { it.key in tab.apps },
        onToggle = { app, checked -> viewModel.setTabApp(tabId, app.key, checked) },
    )
}

/** Tick the apps to hide from the drawer and from search. */
@Composable
internal fun ColumnScope.HiddenAppsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    TopBar(stringResource(R.string.settings_hidden), onBack)
    Text(
        text = stringResource(R.string.settings_hidden_info),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
    AppChecklist(
        apps = apps,
        isChecked = { it.key in config.hidden },
        onToggle = { app, checked -> viewModel.setHidden(app.key, checked) },
    )
}

/** All apps with a checkbox each, and a filter field on top. */
@Composable
private fun ColumnScope.AppChecklist(
    apps: List<LoadedApp>,
    isChecked: (LoadedApp) -> Boolean,
    onToggle: (LoadedApp, Boolean) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, filter) {
        if (filter.isBlank()) {
            apps
        } else {
            val byKey = apps.associateBy { it.key }
            AppSearch.search(apps.map { it.entry }, filter).mapNotNull { byKey[it.key] }
        }
    }
    OutlinedTextField(
        value = filter,
        onValueChange = { filter = it },
        placeholder = { Text(stringResource(R.string.filter_apps)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("filter_field"),
    )
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(shown, key = { it.key.serialize() }) { app ->
            val checked = isChecked(app)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(app, !checked) }
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .testTag("app_check_row"),
            ) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    text = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Checkbox(checked = checked, onCheckedChange = null)
            }
        }
    }
}
