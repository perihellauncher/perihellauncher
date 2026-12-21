// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.content.Context
import android.content.Intent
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
import io.github.perihellauncher.MainActivity
import io.github.perihellauncher.R
import io.github.perihellauncher.system.SystemActions
import io.github.perihellauncher.ui.theme.PerihelTheme

/**
 * Behind the Perihel icon. Tapped inside Perihel, it shows the settings: for now
 * whether Perihel is the default home app and a link to app info; the real
 * settings come in later versions. Tapped in any other launcher, it just opens
 * Perihel itself.
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (!intent.getBooleanExtra(EXTRA_FROM_PERIHEL, false)) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        setContent {
            PerihelTheme {
                SettingsScreen()
            }
        }
    }

    companion object {
        /** Set when Perihel opens this screen from its own icon. */
        const val EXTRA_FROM_PERIHEL = "io.github.perihellauncher.extra.FROM_PERIHEL"

        fun intent(context: Context): Intent =
            Intent(context, SettingsActivity::class.java)
                .putExtra(EXTRA_FROM_PERIHEL, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
