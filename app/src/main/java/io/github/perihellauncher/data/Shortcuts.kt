// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.util.DisplayMetrics
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** One of an app's own shortcuts, such as "New private tab" in a browser. */
data class AppShortcut(
    val label: String,
    val icon: ImageBitmap?,
    val info: ShortcutInfo,
)

/**
 * Reads and opens app shortcuts. Android only allows this for the default
 * launcher, so the list is empty while Perihel is not the home app.
 */
object Shortcuts {
    private const val TAG = "PerihelShortcuts"
    private const val MAX_SHORTCUTS = 4
    private const val ICON_SIZE_DP = 32

    /** Why no shortcuts could be read, to show in the menu instead of an empty list. */
    enum class Problem { NOT_DEFAULT_LAUNCHER, ERROR }

    data class Result(val shortcuts: List<AppShortcut>, val problem: Problem? = null)

    fun load(context: Context, app: LoadedApp, limit: Int = MAX_SHORTCUTS): Result {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (!launcherApps.hasShortcutHostPermission()) return Result(emptyList(), Problem.NOT_DEFAULT_LAUNCHER)
        val query = LauncherApps.ShortcutQuery()
            // By package, not by activity: many apps start from an activity alias that
            // is not the activity their shortcuts are registered on.
            .setPackage(app.component.packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
            )
        val sizePx = (ICON_SIZE_DP * context.resources.displayMetrics.density).toInt()
        return try {
            val list = launcherApps.getShortcuts(query, app.user).orEmpty()
                .filter { it.isEnabled }
                // Static shortcuts first, then by the order the app asks for.
                .sortedWith(compareBy({ it.isDynamic }, { it.rank }))
                .take(limit)
                .map { info ->
                    val icon = launcherApps.getShortcutIconDrawable(info, DisplayMetrics.DENSITY_XXHIGH)
                        ?.toBitmap(sizePx, sizePx)
                        ?.asImageBitmap()
                    AppShortcut(
                        label = (info.shortLabel ?: info.longLabel ?: "").toString(),
                        icon = icon,
                        info = info,
                    )
                }
            Result(list)
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to shortcuts of ${app.component}", e)
            Result(emptyList(), Problem.ERROR)
        } catch (e: IllegalStateException) {
            // The user is locked, e.g. a paused work profile.
            Log.w(TAG, "Shortcuts unavailable for ${app.component}", e)
            Result(emptyList(), Problem.ERROR)
        }
    }

    /** Starts a shortcut of [app] by its id, as saved for a swipe. Returns false when it is gone. */
    fun start(context: Context, app: LoadedApp, id: String): Boolean = try {
        context.getSystemService(LauncherApps::class.java)
            .startShortcut(app.component.packageName, id, null, null, app.user)
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "Cannot start shortcut $id of ${app.component}", e)
        false
    }

    fun start(context: Context, shortcut: AppShortcut) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startShortcut(shortcut.info, null, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot start shortcut ${shortcut.info.id}", e)
        }
    }
}
