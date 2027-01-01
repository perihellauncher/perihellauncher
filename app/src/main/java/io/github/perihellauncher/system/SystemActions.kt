// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.settings.SettingsActivity

/** Everything that hands control to the system or another app. */
object SystemActions {
    private const val TAG = "PerihelSystem"
    private const val RESUME_TRIES = 20
    private const val RESUME_STEP_MS = 250L

    fun launch(context: Context, app: LoadedApp, sourceBounds: Rect? = null) {
        // Perihel's own icon opens its settings.
        if (app.component.packageName == context.packageName && !app.entry.isWorkProfile) {
            context.startActivity(SettingsActivity.intent(context))
            return
        }
        if (app.paused) {
            resumeWorkAndLaunch(context, app, sourceBounds)
            return
        }
        start(context, app, sourceBounds)
    }

    /**
     * A paused work profile: ask Android to turn work apps back on. Without a work lock
     * that happens at once, and the app opens as soon as the profile is ready; with a lock,
     * Android first asks for it and the user taps the app again afterwards.
     */
    private fun resumeWorkAndLaunch(context: Context, app: LoadedApp, sourceBounds: Rect?) {
        val users = context.getSystemService(UserManager::class.java)
        val resumed = try {
            users.requestQuietModeEnabled(false, app.user)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot resume work profile", e)
            Toast.makeText(context, R.string.work_paused, Toast.LENGTH_SHORT).show()
            return
        }
        if (!resumed) return
        val handler = Handler(Looper.getMainLooper())
        var tries = 0
        val check = object : Runnable {
            override fun run() {
                if (!users.isQuietModeEnabled(app.user) && users.isUserUnlocked(app.user)) {
                    start(context, app, sourceBounds)
                } else if (++tries < RESUME_TRIES) {
                    handler.postDelayed(this, RESUME_STEP_MS)
                }
            }
        }
        handler.postDelayed(check, RESUME_STEP_MS)
    }

    private fun start(context: Context, app: LoadedApp, sourceBounds: Rect?) {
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

    /** The contact's page in the contacts app. */
    fun openContact(context: Context, contactUri: Uri) {
        startSafely(context, Intent(Intent.ACTION_VIEW, contactUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens the phone app with [number] filled in; one more tap calls. */
    fun dial(context: Context, number: String) {
        startSafely(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens the conversation with [number] in the messaging app. */
    fun message(context: Context, number: String) {
        startSafely(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The system screen where notification access for Perihel is allowed. */
    fun openNotificationAccess(context: Context) {
        val component = android.content.ComponentName(context, BadgeService::class.java)
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(detail)
        } catch (e: ActivityNotFoundException) {
            startSafely(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /**
     * Opens the alarms in the clock app. Clock apps may guard this screen with a permission
     * (the AOSP clock asks for SET_ALARM); when one still refuses, the app itself opens.
     */
    fun openAlarms(context: Context) {
        val alarms = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(alarms)
            return
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app shows alarms", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "The clock app refuses to show alarms", e)
        }
        openClockApp(context)
    }

    /**
     * Opens the clock app on its own start screen, with its timer and stopwatch at hand. Android
     * has no "clock app" role: it is the app that shows alarms, the chosen one when there are more.
     */
    fun openClockApp(context: Context) {
        val packages = context.packageManager
        val alarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        val found = listOfNotNull(packages.resolveActivity(alarms, PackageManager.MATCH_DEFAULT_ONLY)) +
            packages.queryIntentActivities(alarms, 0)
        val clock = found.firstNotNullOfOrNull { packages.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (clock != null) {
            startSafely(context, clock)
        } else {
            Toast.makeText(context, R.string.app_not_available, Toast.LENGTH_SHORT).show()
        }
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
    fun expandNotifications(context: Context) = statusBar(context, "expandNotificationsPanel")

    /** Pulls down Quick Settings, the same way as [expandNotifications]. */
    fun expandQuickSettings(context: Context) = statusBar(context, "expandSettingsPanel")

    @SuppressLint("WrongConstant")
    private fun statusBar(context: Context, method: String) {
        try {
            val service = context.getSystemService("statusbar") ?: return
            Class.forName("android.app.StatusBarManager")
                .getMethod(method)
                .invoke(service)
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "Cannot call $method", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot call $method", e)
        }
    }

    /**
     * Locks the screen through the full edition's accessibility service. When that service
     * is not on, the accessibility settings open so the user can turn it on.
     */
    fun lockScreen(context: Context) {
        if (ScreenLock.lock()) return
        Toast.makeText(context, R.string.lock_service_needed, Toast.LENGTH_LONG).show()
        startSafely(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** One step of the media volume up or down, with the system's volume bar. */
    fun stepVolume(context: Context, up: Boolean) {
        context.getSystemService(AudioManager::class.java)?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    /** Whether Perihel may change the screen brightness ("Modify system settings"). */
    fun canChangeBrightness(context: Context): Boolean = Settings.System.canWrite(context)

    /** Opens the screen where the user allows Perihel to modify system settings. */
    fun openWriteSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafely(context, intent)
    }

    /**
     * Moves the screen brightness by [steps] of [BRIGHTNESS_STEP] and returns the new level
     * in percent, or null without permission. Adaptive brightness is switched off, as the
     * system would otherwise undo the change.
     */
    fun stepBrightness(context: Context, steps: Int): Int? {
        if (!canChangeBrightness(context)) return null
        val resolver = context.contentResolver
        return try {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            val current = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, MAX_BRIGHTNESS / 2)
            val updated = (current + steps * BRIGHTNESS_STEP).coerceIn(1, MAX_BRIGHTNESS)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, updated)
            updated * 100 / MAX_BRIGHTNESS
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot change brightness", e)
            null
        }
    }

    private const val MAX_BRIGHTNESS = 255
    private const val BRIGHTNESS_STEP = 13

    /** True when Perihel is the phone's default home app. */
    fun isDefaultHome(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

    /** Opens the system screen where the default home app is chosen. */
    fun openHomeSettings(context: Context) {
        val intents = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        )
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No screen for $intent", e)
            }
        }
    }

    /** The system's app info screen for Perihel itself. */
    fun openOwnAppInfo(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafely(context, intent)
    }

    private fun startSafely(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app for $intent", e)
            Toast.makeText(context, R.string.app_not_available, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            // The other app guards this screen with a permission Perihel does not have.
            Log.w(TAG, "Not allowed to open $intent", e)
            Toast.makeText(context, R.string.app_not_available, Toast.LENGTH_SHORT).show()
        }
    }
}
