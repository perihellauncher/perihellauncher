// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.perihellauncher.R
import io.github.perihellauncher.system.SystemActions
import io.github.perihellauncher.ui.theme.PerihelTheme

/**
 * Opened from the Perihel icon in the app drawer. For now it shows whether
 * Perihel is the default home app and links to app info (to uninstall);
 * the real settings come in later versions.
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PerihelTheme {
                SettingsScreen()
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(SystemActions.isDefaultHome(context)) }
    // Checked again when coming back from the system settings.
    LifecycleResumeEffect(Unit) {
        isDefault = SystemActions.isDefaultHome(context)
        onPauseOrDispose { }
    }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.systemBarsPadding().padding(vertical = 16.dp)) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
            SettingRow(
                title = stringResource(R.string.settings_default_home),
                summary = stringResource(if (isDefault) R.string.settings_default_yes else R.string.settings_default_no),
                highlight = !isDefault,
                onClick = { SystemActions.openHomeSettings(context) },
                modifier = Modifier.testTag("setting_default_home"),
            )
            HorizontalDivider()
            SettingRow(
                title = stringResource(R.string.app_info),
                summary = stringResource(R.string.settings_version, version),
                onClick = { SystemActions.openOwnAppInfo(context) },
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_more_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
