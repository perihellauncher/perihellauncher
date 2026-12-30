// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.DeviceCode
import io.github.perihellauncher.data.Service
import io.github.perihellauncher.data.SignIn
import io.github.perihellauncher.data.Services
import io.github.perihellauncher.ui.theme.PerihelTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sign in to and out of the services the search can look in. Full edition only. */
class ServicesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PerihelTheme {
                BarsFollowTheme()
                ServicesScreen(onBack = ::finish)
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, ServicesActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

@Composable
private fun ServicesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val services = remember { Services(context) }
    val scope = rememberCoroutineScope()
    val accounts by services.accounts.collectAsState(initial = emptyList())
    val ownIds by services.ownIds.collectAsState(initial = emptyMap())
    var device by remember { mutableStateOf<Pair<Service, DeviceCode>?>(null) }

    fun failed() = Toast.makeText(context, R.string.services_sign_in_failed, Toast.LENGTH_LONG).show()

    fun signIn(service: Service) {
        scope.launch {
            when (service.signIn) {
                SignIn.DEVICE_CODE -> services.startDeviceCode(service)?.let { device = service to it } ?: failed()
                SignIn.BROWSER -> services.browserSignIn(service)?.let { uri ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { failed() }
                } ?: failed()
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding()) {
            TopBar(stringResource(R.string.services_title), onBack)
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.services_intro), style = MaterialTheme.typography.bodyMedium)
                Service.offered().forEach { service ->
                    val account = accounts.firstOrNull { it.service == service }
                    Column(Modifier.fillMaxWidth().testTag("service_${service.name.lowercase()}")) {
                        Text(service.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(serviceWhat(service)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (service.ownId && account == null) {
                            // What is typed wins over what was saved, so saving does not reset the field mid-word.
                            var typed by remember(service) { mutableStateOf<String?>(null) }
                            val id = typed ?: ownIds[service].orEmpty()
                            OutlinedTextField(
                                value = id,
                                onValueChange = {
                                    typed = it
                                    scope.launch { services.setOwnId(service, it) }
                                },
                                label = { Text(stringResource(R.string.services_client_id)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                            val helpUrl = stringResource(R.string.services_spotify_help_url)
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(helpUrl))) }
                            }) { Text(stringResource(R.string.services_client_id_help)) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            if (account != null) {
                                Text(
                                    text = stringResource(R.string.services_signed_in_as, account.name),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(onClick = { scope.launch { services.signOut(service) } }) { Text(stringResource(R.string.services_sign_out)) }
                            } else {
                                Button(
                                    onClick = { signIn(service) },
                                    enabled = !service.ownId || ownIds[service].orEmpty().isNotBlank(),
                                ) { Text(stringResource(R.string.services_sign_in)) }
                            }
                        }
                    }
                }
                Text(stringResource(R.string.services_not_possible), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    device?.let { (service, code) ->
        val signedInText = stringResource(R.string.services_signed_in, service.label)
        LaunchedEffect(code.deviceCode) {
            while (true) {
                delay(code.interval * 1000)
                when (services.pollDeviceCode(service, code)) {
                    true -> {
                        Toast.makeText(context, signedInText, Toast.LENGTH_LONG).show()
                        device = null
                        return@LaunchedEffect
                    }
                    null -> {
                        failed()
                        device = null
                        return@LaunchedEffect
                    }
                    false -> Unit
                }
            }
        }
        AlertDialog(
            onDismissRequest = { device = null },
            title = { Text(stringResource(R.string.services_device_title, service.label)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.services_device_text))
                    Text(
                        text = code.userCode,
                        fontSize = 32.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().testTag("device_code"),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(service.label, code.userCode))
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code.verificationUrl))) }
                }) { Text(stringResource(R.string.services_device_open)) }
            },
            dismissButton = { TextButton(onClick = { device = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun serviceWhat(service: Service): Int = when (service) {
    Service.GITHUB -> R.string.services_what_github
    Service.TWITCH -> R.string.services_what_twitch
    Service.DROPBOX -> R.string.services_what_dropbox
    Service.ONEDRIVE -> R.string.services_what_onedrive
    Service.SLACK -> R.string.services_what_slack
    Service.SPOTIFY -> R.string.services_what_spotify
}
