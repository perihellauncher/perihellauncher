// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred

/**
 * Asks Android for a new widget: an id, the user's permission to show widgets of that app
 * (asked once per app), and the widget's own setup screen when it has one.
 * Made by the launcher activity before it starts.
 */
class WidgetBinder(private val activity: ComponentActivity) {
    private var bindResult: CompletableDeferred<Boolean>? = null
    private var configureResult: CompletableDeferred<Boolean>? = null

    private val bindLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        bindResult?.complete(it.resultCode == Activity.RESULT_OK)
    }

    /** Returns the id of the new widget, or null when the user said no or cancelled its setup. */
    suspend fun create(info: AppWidgetProviderInfo): Int? {
        val host = Widgets.host(activity)
        val manager = Widgets.manager(activity)
        val id = host.allocateAppWidgetId()
        val bound = manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) || run {
            val wait = CompletableDeferred<Boolean>().also { bindResult = it }
            bindLauncher.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
            )
            wait.await()
        }
        if (!bound) {
            host.deleteAppWidgetId(id)
            return null
        }
        // A widget whose setup may be skipped is placed right away and can be set up later.
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure != null && !optional && !configure(id)) {
            host.deleteAppWidgetId(id)
            return null
        }
        return id
    }

    /** Opens the widget's own setup screen; true when the user finished it. */
    suspend fun configure(id: Int): Boolean {
        val wait = CompletableDeferred<Boolean>().also { configureResult = it }
        return try {
            Widgets.host(activity).startAppWidgetConfigureActivityForResult(activity, id, 0, REQUEST_CONFIGURE, null)
            wait.await()
        } catch (_: Exception) {
            // The setup screen could not be opened (not exported, removed): place the widget as it is.
            true
        } finally {
            configureResult = null
        }
    }

    /** Called by the activity with the result of the setup screen. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_CONFIGURE) return false
        configureResult?.complete(resultCode == Activity.RESULT_OK)
        return true
    }

    companion object {
        private const val REQUEST_CONFIGURE = 0x5046
    }
}
