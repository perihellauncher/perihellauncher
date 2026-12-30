// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.data.AutoBackup
import io.github.perihellauncher.data.AutoBackupConfig
import io.github.perihellauncher.data.Backup
import io.github.perihellauncher.data.BackupFile
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Make, restore and automate backups. */
@Composable
internal fun ColumnScope.BackupPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val backupScope = rememberCoroutineScope()
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    val backupSaved = stringResource(R.string.backup_saved)
    val backupFailed = stringResource(R.string.backup_failed)
    val restored = stringResource(R.string.backup_restored)
    val restoreFailed = stringResource(R.string.backup_restore_failed)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            backupScope.launch {
                val ok = runCatching { Backup.export(context, uri) }.isSuccess
                Toast.makeText(context, if (ok) backupSaved else backupFailed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreFrom = uri
    }
    val autoBackup by remember { AutoBackup.config(context) }.collectAsStateWithLifecycle(AutoBackupConfig())
    var autoBackupOpen by remember { mutableStateOf(false) }
    var restoreList by remember { mutableStateOf<List<BackupFile>?>(null) }
    val restoreTypes = arrayOf("application/json", "application/octet-stream", "text/plain")
    if (autoBackupOpen) AutoBackupDialog(autoBackup) { autoBackupOpen = false }
    restoreList?.let { files ->
        RestoreListDialog(
            files = files,
            onPick = {
                restoreList = null
                restoreFrom = it.uri
            },
            onOther = {
                restoreList = null
                importLauncher.launch(restoreTypes)
            },
            onDismiss = { restoreList = null },
        )
    }
    restoreFrom?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreFrom = null },
            title = { Text(stringResource(R.string.backup_restore)) },
            text = { Text(stringResource(R.string.backup_restore_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        restoreFrom = null
                        backupScope.launch {
                            val ok = runCatching { Backup.restore(context, uri) }.isSuccess
                            Toast.makeText(context, if (ok) restored else restoreFailed, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.testTag("backup_restore_confirm"),
                ) { Text(stringResource(R.string.backup_restore_replace)) }
            },
            dismissButton = { TextButton(onClick = { restoreFrom = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    SettingsPage(stringResource(R.string.settings_backup), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.backup_make),
                summary = stringResource(R.string.backup_make_summary),
                onClick = { exportLauncher.launch("perihel-backup-${LocalDate.now()}.json") },
                modifier = Modifier.testTag("backup_make"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.backup_restore),
                summary = stringResource(R.string.backup_restore_summary),
                onClick = {
                    // With a backup folder, its backups come first, newest on top.
                    val folder = autoBackup.target?.takeIf { autoBackup.folder }
                    if (folder == null) {
                        importLauncher.launch(restoreTypes)
                    } else {
                        backupScope.launch {
                            val files = withContext(Dispatchers.IO) { runCatching { AutoBackup.list(context, folder) }.getOrDefault(emptyList()) }
                            if (files.isEmpty()) importLauncher.launch(restoreTypes) else restoreList = files
                        }
                    }
                },
                modifier = Modifier.testTag("backup_restore"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.auto_backup),
                summary = autoBackupSummary(autoBackup),
                onClick = { autoBackupOpen = true },
                modifier = Modifier.testTag("auto_backup"),
                chevron = true,
            )
        }
    }
}
