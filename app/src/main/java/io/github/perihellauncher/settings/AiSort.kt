// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.widget.Toast
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.AnnotatedString
import io.github.perihellauncher.ai.AiPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import io.github.perihellauncher.ai.AiProvider
import io.github.perihellauncher.ai.AiSettings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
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
    data class Failed(val reason: String) : AiStep
}

/** The "Sort with AI" button and its dialogs (full edition only). */
@Composable
fun AiSortButton(viewModel: SettingsViewModel) {
    val all by viewModel.aiSettings.collectAsStateWithLifecycle()
    val provider by viewModel.aiProvider.collectAsStateWithLifecycle()
    val current = all[provider] ?: AiSettings(provider)
    var step by remember { mutableStateOf<AiStep?>(null) }
    val scope = rememberCoroutineScope()

    Column {
        TextButton(
            onClick = { step = if (!current.ready) AiStep.Key else AiStep.Confirm(viewModel.aiCandidates()) },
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
        TextButton(onClick = { step = AiStep.Key }, modifier = Modifier.padding(horizontal = 16.dp).testTag("ai_setup")) {
            Text(stringResource(R.string.ai_setup_current, providerName(provider)))
        }
    }

    val language = LocalConfiguration.current.locales[0].getDisplayLanguage(Locale.ENGLISH)
    when (val shown = step) {
        null -> Unit
        AiStep.Key -> AiSetupDialog(
            all = all,
            chosen = provider,
            onSave = { settings ->
                viewModel.saveAi(settings)
                step = if (settings.ready) AiStep.Confirm(viewModel.aiCandidates()) else null
            },
            onDismiss = { step = null },
        )
        is AiStep.Confirm -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(stringResource(R.string.ai_confirm_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.ai_confirm_text, shown.apps.distinctBy { it.label }.size, providerName(provider)), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(8.dp))
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(shown.apps.map { it.label }.distinct()) { label ->
                            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = shown.apps.isNotEmpty(),
                    onClick = {
                        step = AiStep.Waiting
                        scope.launch {
                            val result = viewModel.aiSort(viewModel.aiCurrent(), shown.apps, language)
                            val tabs = result.getOrNull()
                            step = if (tabs.isNullOrEmpty()) {
                                AiStep.Failed(result.exceptionOrNull()?.message ?: "no tabs in the answer")
                            } else {
                                AiStep.Preview(tabs, shown.apps)
                            }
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
            text = {
                // Keep the screen on while waiting: in sleep the phone drops the connection,
                // and a model on a home computer can take minutes.
                val view = LocalView.current
                DisposableEffect(view) {
                    view.keepScreenOn = true
                    onDispose { view.keepScreenOn = false }
                }
                CircularProgressIndicator()
            },
            confirmButton = {},
        )
        is AiStep.Preview -> AiPreviewDialog(
            tabs = shown.tabs,
            apps = shown.apps,
            onApply = {
                viewModel.applyAiTabs(shown.tabs, shown.apps)
                step = null
            },
            onDismiss = { step = null },
        )
        is AiStep.Failed -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text(stringResource(R.string.ai_failed_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.ai_failed))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        shown.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("ai_failed_reason"),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { step = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun providerName(provider: AiProvider): String =
    if (provider == AiProvider.CUSTOM) stringResource(R.string.ai_custom) else provider.label

/** Pick the AI service and fill in its key, and if wanted another model or the server address. */
@Composable
private fun AiSetupDialog(
    all: Map<AiProvider, AiSettings>,
    chosen: AiProvider,
    onSave: (AiSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var provider by remember { mutableStateOf(chosen) }
    // What was typed per provider, so switching back and forth keeps it.
    val typed = remember { mutableStateMapOf<AiProvider, AiSettings>().apply { AiProvider.entries.forEach { put(it, all[it] ?: AiSettings(it)) } } }
    val settings = typed.getValue(provider)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_setup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AiProvider.entries.forEach { p ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = p == provider, role = Role.RadioButton) { provider = p }
                            .testTag("ai_provider_${p.name}"),
                    ) {
                        RadioButton(selected = p == provider, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(providerName(p))
                    }
                }
                Spacer(Modifier.size(8.dp))
                if (provider == AiProvider.CUSTOM) {
                    OutlinedTextField(
                        value = settings.url,
                        onValueChange = { typed[provider] = settings.copy(url = it) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.ai_url)) },
                        placeholder = { Text("http://192.168.1.10:11434/v1") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().testTag("ai_url_field"),
                    )
                }
                OutlinedTextField(
                    value = settings.key,
                    onValueChange = { typed[provider] = settings.copy(key = it) },
                    singleLine = true,
                    label = { Text(stringResource(if (provider.needsKey) R.string.ai_key else R.string.ai_key_optional)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("ai_key_field"),
                )
                OutlinedTextField(
                    value = settings.model,
                    onValueChange = { typed[provider] = settings.copy(model = it) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.ai_model)) },
                    placeholder = { Text(provider.defaultModel) },
                    modifier = Modifier.fillMaxWidth().testTag("ai_model_field"),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.ai_key_hint), style = MaterialTheme.typography.bodySmall)
                val uriHandler = LocalUriHandler.current
                val guide = stringResource(R.string.ai_guide_url)
                TextButton(onClick = { runCatching { uriHandler.openUri(guide) } }, modifier = Modifier.testTag("ai_guide")) {
                    Text(stringResource(R.string.ai_guide))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(settings) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The proposed tabs, with Apply or Cancel. */
@Composable
private fun AiPreviewDialog(tabs: List<SuggestedTab>, apps: List<LoadedApp>, onApply: () -> Unit, onDismiss: () -> Unit) {
    val names = remember(apps) { apps.map { it.label }.distinct() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_preview_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(tabs) { tab ->
                    Text(tab.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        tab.apps.mapNotNull { names.getOrNull(it) }.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onApply, modifier = Modifier.testTag("ai_apply")) { Text(stringResource(R.string.ai_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Sorting through an AI chat of your own (ChatGPT, Gemini, Claude…), in both editions:
 * Perihel copies the question with the app names, the user pastes the answer back.
 * Nothing goes over the internet from Perihel itself.
 */
@Composable
fun ManualAiSortButton(viewModel: SettingsViewModel) {
    var open by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<List<SuggestedTab>, List<LoadedApp>>?>(null) }
    Column {
        TextButton(onClick = { open = true }, modifier = Modifier.padding(horizontal = 16.dp).testTag("ai_manual")) {
            Image(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ai_manual))
        }
        Text(
            text = stringResource(R.string.ai_manual_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
    }
    if (open) {
        // The apps are fixed when the dialog opens, so the numbers in the answer match.
        val apps = remember { viewModel.aiCandidates() }
        val names = remember(apps) { apps.map { it.label }.distinct() }
        val language = LocalConfiguration.current.locales[0].getDisplayLanguage(Locale.ENGLISH)
        val clipboard = LocalClipboardManager.current
        val context = LocalContext.current
        val resources = LocalResources.current
        val copied = stringResource(R.string.ai_manual_copied)
        var answer by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.ai_manual)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.ai_manual_step1, names.size), style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(AiPrompt.prompt(names, language)))
                            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                        },
                        enabled = names.isNotEmpty(),
                        modifier = Modifier.testTag("ai_manual_copy"),
                    ) { Text(stringResource(R.string.ai_manual_copy)) }
                    Text(stringResource(R.string.ai_manual_step2), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(
                        value = answer,
                        onValueChange = {
                            answer = it
                            error = null
                        },
                        label = { Text(stringResource(R.string.ai_manual_answer)) },
                        minLines = 3,
                        maxLines = 8,
                        isError = error != null,
                        supportingText = error?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth().testTag("ai_manual_answer"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = answer.isNotBlank(),
                    onClick = {
                        runCatching { AiPrompt.parse(answer, names.size) }
                            .onSuccess { tabs ->
                                if (tabs.isEmpty()) {
                                    error = resources.getString(R.string.ai_manual_no_tabs)
                                } else {
                                    preview = tabs to apps
                                    open = false
                                }
                            }
                            .onFailure { error = resources.getString(R.string.ai_manual_unreadable) }
                    },
                    modifier = Modifier.testTag("ai_manual_show"),
                ) { Text(stringResource(R.string.ai_manual_show)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    preview?.let { (tabs, apps) ->
        AiPreviewDialog(
            tabs = tabs,
            apps = apps,
            onApply = {
                viewModel.applyAiTabs(tabs, apps)
                preview = null
            },
            onDismiss = { preview = null },
        )
    }
}
