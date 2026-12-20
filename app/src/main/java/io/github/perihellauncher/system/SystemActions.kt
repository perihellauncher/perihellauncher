// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.util.Log
import android.widget.Toast
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp

/** Everything that hands control to the system or another app. */
object SystemActions {
    private const val TAG = "PerihelSystem"

    fun launch(context: Context, app: LoadedApp, sourceBounds: Rect? = null) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startMainActivity(app.component, app.user, sourceBounds, null)
        } catch (e: RuntimeException) {
            // App removed meanwhile, disabled, or its work profile is paused.
            Log.w(TAG, "Cannot launch ${app.component}", e)
            Toast.makeText(context, R.string.app_not_available, Toast.LENGTH_SHORT).show()
        }
    }

    fun openAppInfo(context: Context, app: LoadedApp) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startAppDetailsActivity(app.component, app.user, null, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot open app info for ${app.component}", e)
        }
    }

    fun uninstall(context: Context, app: LoadedApp) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null))
            .putExtra(Intent.EXTRA_USER, app.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafely(context, intent)
    }

    fun openAlarms(context: Context) {
        startSafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openCalendar(context: Context) {
        val uri = ContentUris.appendId(
            CalendarContract.CONTENT_URI.buildUpon().appendPath("time"),
            System.currentTimeMillis(),
        ).build()
        startSafely(context, Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Pulls down the notification shade. Android has no public API for this;
     * every launcher uses StatusBarManager.expandNotificationsPanel through
     * reflection, which the system allows for apps with EXPAND_STATUS_BAR.
     */
    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        try {
            val service = context.getSystemService("statusbar") ?: return
            Class.forName("android.app.StatusBarManager")
                .getMethod("expandNotificationsPanel")
                .invoke(service)
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "Cannot open notification shade", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot open notification shade", e)
        }
    }

    private fun startSafely(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app for $intent", e)
            Toast.makeText(context, R.string.app_not_available, Toast.LENGTH_SHORT).show()
        }
    }
}
