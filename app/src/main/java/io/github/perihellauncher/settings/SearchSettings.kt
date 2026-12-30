// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.data.PhoneSearch

/** The search: what it looks through, sums, and what it remembers. */
@Composable
internal fun ColumnScope.SearchPage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenSums: () -> Unit,
) {
    val sources by viewModel.searchSources.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SettingsPage(stringResource(R.string.settings_search), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.settings_search_sources),
                summary = stringResource(R.string.settings_search_sources_summary),
                onClick = onOpenSources,
                chevron = true,
                modifier = Modifier.testTag("setting_search_sources"),
            )
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                SettingRow(
                    title = stringResource(R.string.services_title),
                    summary = stringResource(R.string.services_row_summary),
                    onClick = { context.startActivity(ServicesActivity.intent(context)) },
                    chevron = true,
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_search_sums),
                summary = stringResource(R.string.settings_search_sums_summary),
                onClick = onOpenSums,
                chevron = true,
                modifier = Modifier.testTag("setting_search_sums"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_auto_open),
                summary = stringResource(R.string.settings_search_auto_open_summary),
                checked = sources.autoOpen,
                onChange = viewModel::setSearchAutoOpen,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_recent),
                summary = stringResource(R.string.settings_search_recent_summary),
                checked = sources.recent,
                onChange = viewModel::setSearchRecent,
            )
        }
        if (sources.recent) {
            item {
                SettingRow(
                    title = stringResource(R.string.settings_search_recent_clear),
                    summary = stringResource(R.string.settings_search_recent_clear_summary),
                    onClick = {
                        viewModel.clearRecentSearches()
                        Toast.makeText(context, R.string.settings_search_recent_cleared, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }
}

/** What the search looks through. A source that needs a permission asks for it here. */
@Composable
internal fun ColumnScope.SearchSourcesPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val sources by viewModel.searchSources.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // A source that needs a permission is only turned on once Android grants it.
    val deniedText = stringResource(R.string.permission_denied)
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchContacts(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    val messagesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchMessages(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchCalendar(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    // Photos, videos and music are asked for together; any one of them is enough to start.
    val filesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it } || PhoneSearch.filePermissions().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) viewModel.setSearchFiles(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    SettingsPage(stringResource(R.string.settings_search_sources), onBack) {
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_apps),
                summary = stringResource(R.string.settings_search_apps_summary),
                checked = sources.apps,
                onChange = viewModel::setSearchApps,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_contacts),
                summary = stringResource(R.string.settings_search_contacts_summary),
                checked = sources.contacts,
                onChange = { on ->
                    when {
                        !on -> viewModel.setSearchContacts(false)
                        granted(Manifest.permission.READ_CONTACTS) -> viewModel.setSearchContacts(true)
                        else -> contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                    }
                },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_shortcuts),
                summary = stringResource(R.string.settings_search_shortcuts_summary),
                checked = sources.shortcuts,
                onChange = viewModel::setSearchShortcuts,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_settings),
                summary = stringResource(R.string.settings_search_settings_summary),
                checked = sources.settings,
                onChange = viewModel::setSearchSettings,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_calendar),
                summary = stringResource(R.string.settings_search_calendar_summary),
                checked = sources.calendar,
                onChange = { on ->
                    when {
                        !on -> viewModel.setSearchCalendar(false)
                        granted(Manifest.permission.READ_CALENDAR) -> viewModel.setSearchCalendar(true)
                        else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
            )
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_search_messages),
                    summary = stringResource(R.string.settings_search_messages_summary),
                    checked = sources.messages,
                    onChange = { on ->
                        when {
                            !on -> viewModel.setSearchMessages(false)
                            granted(Manifest.permission.READ_SMS) -> viewModel.setSearchMessages(true)
                            else -> messagesPermission.launch(Manifest.permission.READ_SMS)
                        }
                    },
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_files),
                summary = stringResource(R.string.settings_search_files_summary),
                checked = sources.files,
                onChange = { on ->
                    val wanted = PhoneSearch.filePermissions()
                    val missing = wanted.filterNot(::granted)
                    when {
                        !on -> viewModel.setSearchFiles(false)
                        missing.isEmpty() -> viewModel.setSearchFiles(true)
                        // Asks again for what is still missing; what was given before counts too.
                        else -> filesPermission.launch(missing.toTypedArray())
                    }
                },
            )
        }
    }
}

/** Sums, units and currencies in the search. */
@Composable
internal fun ColumnScope.SumsPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val sources by viewModel.searchSources.collectAsStateWithLifecycle()

    SettingsPage(stringResource(R.string.settings_search_sums), onBack) {
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_calculator),
                summary = stringResource(R.string.settings_search_calculator_summary),
                checked = sources.calculator,
                onChange = viewModel::setSearchCalculator,
            )
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                val date = viewModel.ratesDate.collectAsStateWithLifecycle().value
                SwitchRow(
                    title = stringResource(R.string.settings_search_currency),
                    summary = stringResource(R.string.settings_search_currency_summary) +
                        if (sources.currency && date != null) "\n" + stringResource(R.string.settings_search_currency_date, date) else "",
                    checked = sources.currency,
                    onChange = viewModel::setSearchCurrency,
                )
            }
        }
    }
}
