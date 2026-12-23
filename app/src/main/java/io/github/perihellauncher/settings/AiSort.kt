// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.R
import io.github.perihellauncher.ai.SuggestedTab
import io.github.perihellauncher.data.LoadedApp
import kotlinx.coroutines.launch
import java.util.Locale

/** Where the AI sorting is: asking for the key, showing what is sent, waiting, or showing the result. */
private sealed interface AiStep {
    data object Key : AiStep
    data class Confirm(val apps: List<LoadedApp>) : AiStep
    data object Waiting : AiStep
    data class Preview(val tabs: List<SuggestedTab>, val apps: List<LoadedApp>) : AiStep
    data object Failed : AiStep
}

/** The "Sort with AI" button and its dialogs (full edition only). */
@Composable
fun AiSortButton(viewModel: SettingsViewModel) {
    val key by viewModel.claudeKey.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf<AiStep?>(null) }
    val scope = rememberCoroutineScope()

    Column {
        TextButton(
            onClick = { step = if (key.isBlank()) AiStep.Key else AiStep.Confirm(viewModel.aiCandidates()) },
            modifier = Modifier.padding(horizontal = 16.dp).testTag("ai_sort"),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ai_sort))
        }
        Text(
            text = stringResource(R.string.ai_sort_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        if (key.isNotBlank()) {
            TextButton(onClick = { step = AiStep.Key }, modifier = Modifier.padding(horizontal = 16.dp).testTag("ai_key_change")) {
                Text(stringResource(R.string.ai_key_change))
            }
        }
    }

    val language = LocalConfiguration.current.locales[0].getDisplayLanguage(Locale.ENGLISH)
    when (val current = step) {
        null -> Unit
        AiStep.Key -> {
            var typed by remember { mutableStateOf(key) }
            AlertDialog(
                onDismissRequest = { step = null },
                title = { Text(stringResource(R.string.ai_key)) },
                text = {
                    Column {
                        Text(stringResource(R.string.ai_key_hint), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.size(12.dp))
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.ai_key)) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth().testTag("ai_key_field"),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.setClaudeKey(typed)
                        step = if (typed.isBlank()) null else AiStep.Confirm(viewModel.aiCandidates())
                    }) { Text(stringResource(R.string.save)) }
                },
                dismissButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is AiStep.Confirm -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(stringResource(R.string.ai_confirm_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.ai_confirm_text, current.apps.size), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(8.dp))
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(current.apps) { app ->
                            Text(app.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = current.apps.isNotEmpty(),
                    onClick = {
                        step = AiStep.Waiting
                        scope.launch {
                            val tabs = viewModel.aiSort(current.apps, language)
                            step = if (tabs.isNullOrEmpty()) AiStep.Failed else AiStep.Preview(tabs, current.apps)
                        }
                    },
                    modifier = Modifier.testTag("ai_send"),
                ) { Text(stringResource(R.string.ai_send)) }
            },
            dismissButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.cancel)) } },
        )
        AiStep.Waiting -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.ai_waiting)) },
            text = { CircularProgressIndicator() },
            confirmButton = {},
        )
        is AiStep.Preview -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(stringResource(R.string.ai_preview_title)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(current.tabs) { tab ->
                        Text(tab.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        Text(
                            tab.apps.mapNotNull { current.apps.getOrNull(it)?.label }.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.applyAiTabs(current.tabs, current.apps)
                    step = null
                }, modifier = Modifier.testTag("ai_apply")) { Text(stringResource(R.string.ai_apply)) }
            },
            dismissButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.cancel)) } },
        )
        AiStep.Failed -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(stringResource(R.string.ai_failed_title)) },
            text = { Text(stringResource(R.string.ai_failed)) },
            confirmButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}
