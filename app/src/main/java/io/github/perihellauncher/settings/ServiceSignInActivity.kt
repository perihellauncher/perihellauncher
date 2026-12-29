// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import io.github.perihellauncher.R
import io.github.perihellauncher.data.Services
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where the browser comes back after signing in to a service (full edition only: only its
 * manifest lists this). Trades the code for tokens, says how it went, and returns to the settings.
 */
class ServiceSignInActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        val app = applicationContext
        // Outlives this screen, which closes at once: the exchange takes a moment.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            val service = uri?.let { withContext(Dispatchers.IO) { Services(app).finishBrowserSignIn(it) } }
            val text = if (service != null) app.getString(R.string.services_signed_in, service.label) else app.getString(R.string.services_sign_in_failed)
            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        }
        startActivity(ServicesActivity.intent(this))
        finish()
    }
}
