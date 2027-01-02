// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.UserHandle
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import io.github.perihellauncher.R
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.settings.SettingsActivity
import io.github.perihellauncher.settings.SettingsIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An appointment that matched: its title, when it starts, and whether it lasts all day. */
data class CalendarHit(val eventId: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String?)

/** A photo, video, song or download that matched, by its name. */
data class FileHit(val uri: Uri, val name: String, val mime: String?, val kind: FileKind, val modified: Long)

enum class FileKind { IMAGE, VIDEO, AUDIO, DOWNLOAD }

/** A shortcut of an app that matched, such as "New message". */
data class ShortcutHit(val app: LoadedApp, val label: String, val info: ShortcutInfo) {
    /** A shortcut to a conversation or a contact, such as one a messaging app makes per person. */
    val aboutPeople: Boolean
        get() = info.categories?.any { it == ShortcutInfo.SHORTCUT_CATEGORY_CONVERSATION || it.contains("person", ignoreCase = true) || it.contains("contact", ignoreCase = true) } == true
}

/** A page of Android's settings, or of Perihel's, that matched. */
data class SettingHit(val page: SettingsPage, val label: String)

/**
 * One of Perihel's own settings that matched: [where] it is, and the [page] it opens. [byName] is
 * false when only its explanation matched.
 */
data class PerihelHit(val label: String, val where: String?, val page: String, val byName: Boolean) {
    fun intent(context: Context): Intent = SettingsActivity.intent(context, page)
}

/** An app store on the phone that can search for what was typed. */
data class StoreHit(val packageName: String, val label: String, val icon: Drawable?)

/**
 * A settings page the search knows: its name, extra words it is found by (both translated),
 * and how to open it. Pages the phone does not have are left out.
 */
enum class SettingsPage(@StringRes val label: Int, @StringRes val keywords: Int, val action: String?) {
    WIFI(R.string.setting_page_wifi, R.string.setting_page_wifi_words, Settings.ACTION_WIFI_SETTINGS),
    BLUETOOTH(R.string.setting_page_bluetooth, R.string.setting_page_bluetooth_words, Settings.ACTION_BLUETOOTH_SETTINGS),
    NETWORK(R.string.setting_page_network, R.string.setting_page_network_words, Settings.ACTION_WIRELESS_SETTINGS),
    MOBILE_DATA(R.string.setting_page_data, R.string.setting_page_data_words, Settings.ACTION_DATA_USAGE_SETTINGS),
    AIRPLANE(R.string.setting_page_airplane, R.string.setting_page_airplane_words, Settings.ACTION_AIRPLANE_MODE_SETTINGS),
    NFC(R.string.setting_page_nfc, R.string.setting_page_nfc_words, Settings.ACTION_NFC_SETTINGS),
    CAST(R.string.setting_page_cast, R.string.setting_page_cast_words, Settings.ACTION_CAST_SETTINGS),
    VPN(R.string.setting_page_vpn, R.string.setting_page_vpn_words, Settings.ACTION_VPN_SETTINGS),
    DISPLAY(R.string.setting_page_display, R.string.setting_page_display_words, Settings.ACTION_DISPLAY_SETTINGS),
    NIGHT_LIGHT(R.string.setting_page_night_light, R.string.setting_page_night_light_words, Settings.ACTION_NIGHT_DISPLAY_SETTINGS),
    SOUND(R.string.setting_page_sound, R.string.setting_page_sound_words, Settings.ACTION_SOUND_SETTINGS),
    DO_NOT_DISTURB(R.string.setting_page_dnd, R.string.setting_page_dnd_words, "android.settings.ZEN_MODE_SETTINGS"),
    NOTIFICATIONS(R.string.setting_page_notifications, R.string.setting_page_notifications_words, "android.settings.NOTIFICATION_SETTINGS"),
    BATTERY(R.string.setting_page_battery, R.string.setting_page_battery_words, Intent.ACTION_POWER_USAGE_SUMMARY),
    BATTERY_SAVER(R.string.setting_page_battery_saver, R.string.setting_page_battery_saver_words, Settings.ACTION_BATTERY_SAVER_SETTINGS),
    STORAGE(R.string.setting_page_storage, R.string.setting_page_storage_words, Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    APPS(R.string.setting_page_apps, R.string.setting_page_apps_words, Settings.ACTION_APPLICATION_SETTINGS),
    DEFAULT_APPS(R.string.setting_page_default_apps, R.string.setting_page_default_apps_words, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    HOME_APP(R.string.setting_page_home, R.string.setting_page_home_words, Settings.ACTION_HOME_SETTINGS),
    LOCATION(R.string.setting_page_location, R.string.setting_page_location_words, Settings.ACTION_LOCATION_SOURCE_SETTINGS),
    SECURITY(R.string.setting_page_security, R.string.setting_page_security_words, Settings.ACTION_SECURITY_SETTINGS),
    PRIVACY(R.string.setting_page_privacy, R.string.setting_page_privacy_words, Settings.ACTION_PRIVACY_SETTINGS),
    ACCOUNTS(R.string.setting_page_accounts, R.string.setting_page_accounts_words, Settings.ACTION_SYNC_SETTINGS),
    ACCESSIBILITY(R.string.setting_page_accessibility, R.string.setting_page_accessibility_words, Settings.ACTION_ACCESSIBILITY_SETTINGS),
    LANGUAGE(R.string.setting_page_language, R.string.setting_page_language_words, Settings.ACTION_LOCALE_SETTINGS),
    KEYBOARD(R.string.setting_page_keyboard, R.string.setting_page_keyboard_words, Settings.ACTION_INPUT_METHOD_SETTINGS),
    DATE_TIME(R.string.setting_page_date, R.string.setting_page_date_words, Settings.ACTION_DATE_SETTINGS),
    SCREEN_SAVER(R.string.setting_page_dream, R.string.setting_page_dream_words, Settings.ACTION_DREAM_SETTINGS),
    ABOUT(R.string.setting_page_about, R.string.setting_page_about_words, Settings.ACTION_DEVICE_INFO_SETTINGS),
    ALL(R.string.setting_page_all, R.string.setting_page_all_words, Settings.ACTION_SETTINGS),

    /** Perihel's own settings. */
    PERIHEL(R.string.setting_page_perihel, R.string.setting_page_perihel_words, null),
    ;

    fun intent(context: Context): Intent =
        if (action == null) SettingsActivity.intent(context) else Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/**
 * The search in the phone's own content besides apps, contacts and messages: appointments,
 * files, app shortcuts, settings pages, and the app stores for what was not found.
 * Everything stays on the phone.
 */
class PhoneSearch(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver

    fun canReadCalendar(): Boolean = granted(Manifest.permission.READ_CALENDAR)

    /** True when at least one kind of media may be read. */
    fun canReadFiles(): Boolean = filePermissions().any(::granted)

    private fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Appointments from now to a year ahead whose title, place or notes hold [query], soonest first. */
    suspend fun searchCalendar(query: String, limit: Int): List<CalendarHit> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !canReadCalendar()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_SEARCH_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath((now + YEAR_MS).toString())
            .appendPath(query.trim())
            .build()
        val hits = mutableListOf<CalendarHit>()
        try {
            resolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.EVENT_LOCATION,
                ),
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext() && hits.size < limit) {
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    hits += CalendarHit(c.getLong(0), title, c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getString(5)?.takeIf { it.isNotBlank() })
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read the calendar", e)
            return@withContext emptyList()
        }
        hits
    }

    fun openEvent(hit: CalendarHit): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, hit.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, hit.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, hit.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Photos, videos, songs and downloads whose name holds [query], newest first. */
    suspend fun searchFiles(query: String, limit: Int): List<FileHit> = withContext(Dispatchers.IO) {
        if (query.isBlank() || !canReadFiles()) return@withContext emptyList()
        val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val sources = buildList {
            if (canRead(FileKind.IMAGE)) add(FileKind.IMAGE to MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
            if (canRead(FileKind.VIDEO)) add(FileKind.VIDEO to MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
            if (canRead(FileKind.AUDIO)) add(FileKind.AUDIO to MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
            add(FileKind.DOWNLOAD to MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL))
        }
        val hits = mutableListOf<FileHit>()
        val seen = mutableSetOf<String>()
        sources.forEach { (kind, base) ->
            try {
                resolver.query(
                    base,
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_MODIFIED),
                    "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
                    arrayOf("%$escaped%"),
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
                )?.use { c ->
                    var taken = 0
                    while (c.moveToNext() && taken < limit) {
                        val name = c.getString(1) ?: continue
                        val uri = ContentUris.withAppendedId(base, c.getLong(0))
                        // A photo in Downloads shows up twice; once is enough.
                        if (!seen.add(name + c.getLong(3))) continue
                        hits += FileHit(uri, name, c.getString(2), kind, c.getLong(3))
                        taken++
                    }
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Cannot read $kind", e)
            }
        }
        hits.sortedByDescending { it.modified }.take(limit)
    }

    private fun canRead(kind: FileKind): Boolean = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        kind == FileKind.IMAGE -> granted(Manifest.permission.READ_MEDIA_IMAGES)
        kind == FileKind.VIDEO -> granted(Manifest.permission.READ_MEDIA_VIDEO)
        kind == FileKind.AUDIO -> granted(Manifest.permission.READ_MEDIA_AUDIO)
        else -> true
    }

    fun openFile(hit: FileHit): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(hit.uri, hit.mime ?: "*/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** The shortcuts of [apps] whose name holds [query]. Only the default launcher may read them. */
    suspend fun searchShortcuts(apps: List<LoadedApp>, query: String, limit: Int, people: Boolean): List<ShortcutHit> = withContext(Dispatchers.Default) {
        if (query.isBlank()) return@withContext emptyList()
        // Shortcuts to a chat or a person carry names of contacts: only with the contacts search on.
        val all = shortcuts(apps).filter { people || !it.aboutPeople }
        AppSearch.searchBy(all, query, { it.label }).take(limit)
    }

    // Read once per search: going through every app's shortcuts at each letter is too slow.
    @Volatile private var cached: Pair<List<LoadedApp>, List<ShortcutHit>>? = null

    /** Forgets the shortcuts read for the last search, so the next search reads them again. */
    fun forgetShortcuts() {
        cached = null
    }

    private fun shortcuts(apps: List<LoadedApp>): List<ShortcutHit> {
        cached?.takeIf { it.first === apps }?.let { return it.second }
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val byPackage = apps.groupBy { it.component.packageName to it.user }
        val flags = LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
        val list = apps.map { it.user }.distinct().flatMap { user: UserHandle ->
            try {
                launcherApps.getShortcuts(LauncherApps.ShortcutQuery().setQueryFlags(flags), user).orEmpty()
            } catch (e: RuntimeException) {
                // A paused work profile, or no access.
                Log.w(TAG, "No shortcuts for $user", e)
                emptyList()
            }
        }
            .filter { it.isEnabled }
            .mapNotNull { info ->
                val app = byPackage[info.`package` to info.userHandle]?.firstOrNull() ?: return@mapNotNull null
                val label = (info.shortLabel ?: info.longLabel)?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ShortcutHit(app, label, info)
            }
        cached = apps to list
        return list
    }

    fun startShortcut(hit: ShortcutHit): Boolean = Shortcuts.start(context, hit.app, hit.info.id)

    /** The settings pages whose name or words hold [query], that this phone can open. */
    fun searchSettings(query: String, limit: Int): List<SettingHit> {
        if (query.isBlank()) return emptyList()
        val res = context.resources
        val pages = SettingsPage.entries.map { page ->
            Triple(page, res.getString(page.label), res.getString(page.keywords).split(',').map { it.trim() }.filter { it.isNotEmpty() })
        }
        return AppSearch.searchBy(pages, query, { it.second }, { it.third })
            .filter { (page) -> page.action == null || Intent(page.action).resolveActivity(context.packageManager) != null }
            .take(limit)
            .map { SettingHit(it.first, it.second) }
    }

    /** Perihel's own settings that match [query], best first. */
    fun searchPerihel(query: String, limit: Int): List<PerihelHit> {
        val res = context.resources
        return SettingsIndex.searchFromHome(query) { res.getString(it) }.take(limit).map { (entry, byName) ->
            val label = res.getString(entry.title)
            // A whole page says what is on it; a setting says which page it is on.
            val where = res.getString(SettingsIndex.pageTitle(entry.page)).takeIf { it != label } ?: entry.summary?.let { res.getString(it) }
            PerihelHit(label, where, entry.page, byName)
        }
    }

    /** The app stores on the phone that can search for [query]: their own search page opens. */
    fun stores(query: String): List<StoreHit> {
        if (query.isBlank()) return emptyList()
        val pm = context.packageManager
        return try {
            pm.queryIntentActivities(storeIntent(query), PackageManager.MATCH_DEFAULT_ONLY)
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName != context.packageName }
                .map { StoreHit(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
                .sortedBy { it.label.lowercase() }
        } catch (e: RuntimeException) {
            emptyList()
        }
    }

    fun openStore(store: StoreHit, query: String): Intent =
        storeIntent(query).setPackage(store.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun storeIntent(query: String) = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query.trim())))

    companion object {
        private const val TAG = "PerihelPhoneSearch"
        private const val YEAR_MS = 366L * 24 * 60 * 60 * 1000

        /** What Android asks for, to read photos, videos and music. */
        fun filePermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}
