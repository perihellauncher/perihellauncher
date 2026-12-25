// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.DisplayMetrics
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.perihellauncher.core.AppEntry
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.IconChoice
import io.github.perihellauncher.core.IconChoices
import io.github.perihellauncher.icons.IconPacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An installed app with everything the UI needs to draw and open it. */
data class LoadedApp(
    val entry: AppEntry,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    /** True while the work profile this app belongs to is paused. */
    val paused: Boolean = false,
) {
    val key: AppKey get() = entry.key
    val label: String get() = entry.label
}

/** The private space (Android 15+): Android's locked profile, shown in the "Secure" tab. */
data class PrivateSpace(val user: UserHandle, val locked: Boolean)

/**
 * Keeps the list of launchable apps for every profile (personal and work) up to date,
 * using the official LauncherApps API.
 */
class AppRepository(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)
    private val userManager = appContext.getSystemService(UserManager::class.java)
    private val iconSizePx = (ICON_SIZE_DP * appContext.resources.displayMetrics.density).toInt()

    private val _apps = MutableStateFlow<List<LoadedApp>>(emptyList())
    val apps: StateFlow<List<LoadedApp>> = _apps.asStateFlow()

    private val _privateSpace = MutableStateFlow<PrivateSpace?>(null)

    /** The private space, or null when the device has none (or Android is older than 15). */
    val privateSpace: StateFlow<PrivateSpace?> = _privateSpace.asStateFlow()

    private val _loaded = MutableStateFlow(false)

    /** False until the first full load is done, so the UI can tell "empty" from "loading". */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private var reloadJob: Job? = null
    private var iconJob: Job? = null
    private val options = OptionsStore(appContext)

    // The icon pack and the icons picked per app, as last read from the settings.
    @Volatile private var iconPack: String? = null
    @Volatile private var iconChoices = IconChoices()

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            requestReload()

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            requestReload()

        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) = requestReload()
        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) = requestReload()
    }

    /** Work profile added, removed, paused or resumed, or the language changed. */
    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = requestReload()
    }

    /** A package changed: if it is an icon pack, read it again. */
    private fun changed(packageName: String) {
        IconPacks.forget(packageName)
        requestReload()
    }

    fun start() {
        launcherApps.registerCallback(packageCallback, Handler(Looper.getMainLooper()))
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            // Any profile, the private space included, locked, unlocked, added or removed.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                addAction(Intent.ACTION_PROFILE_ADDED)
                addAction(Intent.ACTION_PROFILE_REMOVED)
            }
        }
        appContext.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        // The first load waits for the icon settings; a later change loads the icons again.
        iconJob = scope.launch {
            val settings = combine(options.iconPack, options.iconChoices) { pack, choices -> pack to choices }
            settings.collect { (pack, choices) ->
                val first = reloadJob == null
                iconPack = pack
                iconChoices = choices
                requestReload(debounce = !first)
            }
        }
    }

    fun stop() {
        launcherApps.unregisterCallback(packageCallback)
        appContext.unregisterReceiver(systemReceiver)
        reloadJob?.cancel()
        iconJob?.cancel()
    }

    /** Several package events often arrive together; wait a moment and load once. */
    fun requestReload(debounce: Boolean = true) {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            if (debounce) delay(RELOAD_DEBOUNCE_MS)
            _apps.value = loadAll()
            _loaded.value = true
        }
    }

    fun userFor(key: AppKey): UserHandle? = userManager.getUserForSerialNumber(key.userSerial)

    private suspend fun loadAll(): List<LoadedApp> = withContext(Dispatchers.IO) {
        val me = Process.myUserHandle()
        var privateSpace: PrivateSpace? = null
        val apps = userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            val quiet = user != me && userManager.isQuietModeEnabled(user)
            if (isPrivate(user)) {
                privateSpace = PrivateSpace(user, locked = quiet)
                // A locked private space shows nothing of what is in it.
                if (quiet) return@flatMap emptyList()
                return@flatMap launcherApps.getActivityList(null, user).map { load(it, serial, isWork = false, isPrivate = true) }
            }
            // Perihel itself is listed too: its icon opens the settings.
            launcherApps.getActivityList(null, user)
                .map { load(it, serial, isWork = user != me).copy(paused = quiet) }
        }
        _privateSpace.value = privateSpace
        apps
    }

    private fun isPrivate(user: UserHandle): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            runCatching { launcherApps.getLauncherUserInfo(user)?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE }
                .getOrDefault(false)

    /** Locks or unlocks the private space; unlocking asks for the lock of the space first. */
    fun setPrivateLocked(locked: Boolean) {
        val space = _privateSpace.value ?: return
        try {
            userManager.requestQuietModeEnabled(locked, space.user)
        } catch (e: RuntimeException) {
            android.util.Log.w(TAG, "Cannot ${if (locked) "lock" else "unlock"} the private space", e)
            return
        }
        if (locked) {
            // Hide what is inside at once; Android takes a moment to report the space as locked.
            _apps.value = _apps.value.filterNot { it.entry.isPrivate }
            _privateSpace.value = space.copy(locked = true)
        }
        // Load again once Android is done, also when its profile broadcast does not reach us.
        scope.launch {
            delay(PROFILE_SETTLE_MS)
            requestReload(debounce = false)
        }
    }

    /** Android's settings page of the private space (Android 16+), or null. */
    fun privateSpaceSettings(): android.content.IntentSender? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            runCatching { launcherApps.privateSpaceSettingsIntent }.getOrNull()
        } else {
            null
        }

    private fun load(info: LauncherActivityInfo, serial: Long, isWork: Boolean, isPrivate: Boolean = false): LoadedApp {
        val component = info.componentName
        val key = AppKey(component.packageName, component.className, serial)
        val drawable = packIcon(info, key)
            // getBadgedIcon adds the briefcase to work-profile apps.
            ?: info.getBadgedIcon(DisplayMetrics.DENSITY_XXXHIGH)
        return LoadedApp(
            entry = AppEntry(key, info.label.toString(), isWork, isPrivate, info.applicationInfo.category),
            component = component,
            user = info.user,
            icon = drawable.toBitmap(iconSizePx, iconSizePx).asImageBitmap(),
        )
    }

    /** The icon from the icon pack or the one picked for this app, with the work badge; null for its own. */
    private fun packIcon(info: LauncherActivityInfo, key: AppKey): android.graphics.drawable.Drawable? {
        val drawable = when (val choice = iconChoices[key]) {
            IconChoice.Own -> null
            is IconChoice.Pack -> IconPacks.load(appContext, choice.packageName)?.drawable(choice.drawable)
            null -> iconPack?.let { IconPacks.load(appContext, it) }?.iconFor(info.componentName)
        } ?: return null
        return appContext.packageManager.getUserBadgedIcon(drawable, info.user)
    }

    private companion object {
        const val ICON_SIZE_DP = 56
        const val RELOAD_DEBOUNCE_MS = 300L
        const val PROFILE_SETTLE_MS = 1500L
        const val TAG = "AppRepository"
    }
}
