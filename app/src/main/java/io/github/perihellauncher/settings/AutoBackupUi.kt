// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.AutoBackup
import io.github.perihellauncher.data.AutoBackupConfig
import io.github.perihellauncher.data.BackupError
import io.github.perihellauncher.data.BackupEvery
import io.github.perihellauncher.data.BackupFile
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun everyLabel(every: BackupEvery): String = stringResource(
    when (every) {
        BackupEvery.OFF -> R.string.backup_every_off
        BackupEvery.DAILY -> R.string.backup_every_daily
        BackupEvery.WEEKLY -> R.string.backup_every_weekly
    },
)

private fun timeText(millis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** How the last automatic backup went, for the settings. */
@Composable
internal fun autoBackupStatus(config: AutoBackupConfig): String = when {
    config.target == null -> stringResource(R.string.auto_backup_pick_first)
    config.lastError != null -> stringResource(
        R.string.auto_backup_last_failed,
        timeText(config.lastTime),
        stringResource(
            when (config.lastError ?: BackupError.OTHER) {
                BackupError.MISSING -> R.string.auto_backup_error_missing
                BackupError.ACCESS -> R.string.auto_backup_error_access
                BackupError.OTHER -> R.string.backup_failed
            },
        ),
    )
    config.lastTime > 0 -> stringResource(R.string.auto_backup_last, timeText(config.lastTime))
    else -> stringResource(R.string.auto_backup_never)
}

@Composable
internal fun autoBackupSummary(config: AutoBackupConfig): String =
    if (config.every == BackupEvery.OFF) {
        stringResource(R.string.auto_backup_off_summary)
    } else {
        everyLabel(config.every) + " · " + autoBackupStatus(config)
    }

/** Sets up the automatic backup: how often, where to, how many to keep, and how the last one went. */
@Composable
internal fun AutoBackupDialog(config: AutoBackupConfig, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.backup_saved)
    val failed = stringResource(R.string.backup_failed)
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { AutoBackup.setTarget(context, uri, folder = true) }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { AutoBackup.setTarget(context, uri, folder = false) }
    }
    // Asked only when the automatic backup is turned on: the one notification is a failed backup.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var keep by remember(config.keep) { mutableFloatStateOf(config.keep.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auto_backup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.auto_backup_every), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackupEvery.entries.forEach { every ->
                        FilterChip(
                            selected = config.every == every,
                            onClick = {
                                scope.launch { AutoBackup.setEvery(context, every) }
                                val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                if (every != BackupEvery.OFF && needsAsk) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            label = { Text(everyLabel(every)) },
                            modifier = Modifier.testTag("backup_every_${every.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    stringResource(R.string.auto_backup_when),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.auto_backup_where), style = MaterialTheme.typography.titleSmall)
                Text(
                    config.target?.let { AutoBackup.targetName(context, it, config.folder) } ?: stringResource(R.string.auto_backup_none),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.testTag("backup_pick_folder")) {
                        Text(stringResource(R.string.auto_backup_folder))
                    }
                    OutlinedButton(onClick = { filePicker.launch("perihel-backup.json") }, modifier = Modifier.testTag("backup_pick_file")) {
                        Text(stringResource(R.string.auto_backup_file))
                    }
                }
                Text(
                    stringResource(R.string.auto_backup_folder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (config.target != null && config.folder) {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.auto_backup_keep, keep.toInt()), style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = keep,
                        onValueChange = { keep = it },
                        onValueChangeFinished = { scope.launch { AutoBackup.setKeep(context, keep.toInt()) } },
                        valueRange = 1f..AutoBackup.MAX_KEEP.toFloat(),
                        steps = AutoBackup.MAX_KEEP - 2,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    autoBackupStatus(config),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (config.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("backup_status"),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            TextButton(
                enabled = config.target != null,
                onClick = {
                    scope.launch {
                        val ok = AutoBackup.run(context, force = true)
                        Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.testTag("backup_now"),
            ) { Text(stringResource(R.string.auto_backup_now)) }
        },
    )
}

/** The backups in the chosen folder, newest first, and a way to pick any other file. */
@Composable
internal fun RestoreListDialog(files: List<BackupFile>, onPick: (BackupFile) -> Unit, onOther: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_pick)) },
        text = {
            LazyColumn {
                items(files, key = { it.uri.toString() }) { file ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(file) }
                            .padding(vertical = 10.dp)
                            .testTag("backup_file"),
                    ) {
                        Text(file.name, style = MaterialTheme.typography.bodyLarge)
                        if (file.modified > 0) {
                            Text(timeText(file.modified), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onOther) { Text(stringResource(R.string.backup_other_file)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
