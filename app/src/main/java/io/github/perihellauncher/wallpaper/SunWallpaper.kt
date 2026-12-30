// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.wallpaper

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.DocumentsContract
import android.view.WindowManager
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Backdrop
import io.github.perihellauncher.core.Crop
import io.github.perihellauncher.core.LockMode
import io.github.perihellauncher.core.Moon
import io.github.perihellauncher.core.MoonState
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
import io.github.perihellauncher.core.WallpaperMode
import io.github.perihellauncher.core.Zones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The home screen or the lock screen. */
enum class Screen { HOME, LOCK }

/**
 * What one screen shows: where the picture comes from ([mode]), the sun's colour and place, the
 * moon's place, the photo and its crop, the folder and the photo it shows now, and the blur and
 * dim (percentages) baked into it.
 */
data class Look(
    val mode: WallpaperMode = WallpaperMode.OFF,
    val wavelength: SunWavelength = SunWavelength.GOLD,
    val spot: SunSpot = SunSpot.TOP_LEFT,
    val zoom: Float = Sun.DEFAULT_ZOOM,
    val moonSpot: SunSpot = SunSpot.TOP,
    val moonZoom: Float = Moon.DEFAULT_ZOOM,
    val photoX: Float = 0.5f,
    val photoY: Float = 0.5f,
    val photoTime: Long = 0L,
    val folder: String? = null,
    val folderName: String? = null,
    val folderSkip: Int = 0,
    val shownName: String? = null,
    val shownDay: Long = 0L,
    val blur: Int = 0,
    val dim: Int = 0,
) {
    val usesSun: Boolean get() = mode == WallpaperMode.SUN || mode == WallpaperMode.SKY
    val usesMoon: Boolean get() = mode == WallpaperMode.MOON || mode == WallpaperMode.SKY
}

/**
 * Perihel's wallpaper as the user set it up: the home screen's [home] look, what the lock screen
 * does ([lockMode]; with [LockMode.OWN] it shows [lock], with [LockMode.SAME] the home picture with
 * the blur and dim of [lock]), how the sun is fetched, the moon's orientation, when day turns to
 * night for "sun and moon", and how the last image came in. [accent] is the main colour of the
 * home picture last set.
 */
data class SunSetup(
    val home: Look = Look(),
    val lockMode: LockMode = LockMode.OFF,
    val lock: Look = Look(mode = WallpaperMode.SUN),
    val source: SunSource = SunSource.NEWEST,
    val hours: Int = Sun.DEFAULT_HOURS,
    val wifiOnly: Boolean = true,
    val southUp: Boolean = false,
    val dayByClock: Boolean = false,
    val dayStart: Int = 7,
    val nightStart: Int = 20,
    val accent: Int? = null,
    val lastTime: Long = 0L,
    val lastSource: String? = null,
    val lastFailed: Boolean = false,
    val appliedHour: Long = 0L,
    val appliedDay: Boolean = true,
) {
    /** Perihel sets the home screen's wallpaper (any source but Off). */
    val enabled: Boolean get() = home.mode != WallpaperMode.OFF

    /** The home screen picture is blurred or dimmed, so showing it sharp does something. */
    val softened: Boolean get() = enabled && (home.blur > 0 || home.dim > 0)

    /** What the lock screen shows, or null when Perihel leaves it alone. */
    val lockLook: Look?
        get() = when (lockMode) {
            LockMode.OFF -> null
            LockMode.SAME -> if (enabled) home.copy(blur = lock.blur, dim = lock.dim) else null
            LockMode.OWN -> lock.takeIf { it.mode != WallpaperMode.OFF }
        }

    /** The looks Perihel draws: the home screen's and the lock screen's own. */
    val drawn: List<Look> get() = listOfNotNull(home.takeIf { enabled }, lock.takeIf { lockMode == LockMode.OWN && it.mode != WallpaperMode.OFF })
}

/**
 * What "About the wallpaper" tells: what the picture is ([mode]: the sun or the moon also with
 * "sun and moon"), when it is from, where from, and for the moon its phase and the next full moon.
 */
data class WallpaperInfo(
    val mode: WallpaperMode,
    val time: Long,
    val what: String?,
    val source: String?,
    val bundled: Boolean,
    val moon: MoonState? = null,
    val nextFull: Long = 0L,
)

internal val Context.wallpaperDataStore by preferencesDataStore(name = "wallpaper")

/** The keys one [Look] is saved under. */
private class LookKeys(private val prefix: String, private val old: Boolean) {
    // The home screen keeps the names it had before the lock screen had a look of its own.
    private fun n(oldName: String, name: String) = if (old) oldName else prefix + name
    val mode = stringPreferencesKey(n("wall_mode", "source"))
    val wavelength = stringPreferencesKey(n("sun_wavelength", "wavelength"))
    val spot = stringPreferencesKey(n("sun_spot", "spot"))
    val zoom = floatPreferencesKey(n("sun_zoom", "zoom"))
    val moonSpot = stringPreferencesKey(n("moon_spot", "moon_spot"))
    val moonZoom = floatPreferencesKey(n("moon_zoom", "moon_zoom"))
    val photoX = floatPreferencesKey(n("wall_photo_x", "photo_x"))
    val photoY = floatPreferencesKey(n("wall_photo_y", "photo_y"))
    val photoTime = longPreferencesKey(n("wall_photo_time", "photo_time"))
    val folder = stringPreferencesKey(n("wall_folder", "folder"))
    val folderName = stringPreferencesKey(n("wall_folder_name", "folder_name"))
    val folderSkip = intPreferencesKey(n("wall_folder_skip", "folder_skip"))
    val shownName = stringPreferencesKey(n("wall_shown_name", "shown_name"))
    val shownDay = longPreferencesKey(n("wall_shown_day", "shown_day"))
    val blur = intPreferencesKey(if (old) "wall_blur" else "wall_lock_blur")
    val dim = intPreferencesKey(if (old) "wall_dim" else "wall_lock_dim")

    fun read(p: Preferences, defaultMode: WallpaperMode): Look = Look(
        mode = WallpaperMode.entries.firstOrNull { it.name == p[mode] } ?: defaultMode,
        wavelength = SunWavelength.entries.firstOrNull { it.name == p[wavelength] } ?: SunWavelength.GOLD,
        spot = SunSpot.entries.firstOrNull { it.name == p[spot] } ?: SunSpot.TOP_LEFT,
        zoom = (p[zoom] ?: Sun.DEFAULT_ZOOM).coerceIn(Sun.MIN_ZOOM, Sun.MAX_ZOOM),
        moonSpot = SunSpot.entries.firstOrNull { it.name == p[moonSpot] } ?: SunSpot.TOP,
        moonZoom = (p[moonZoom] ?: Moon.DEFAULT_ZOOM).coerceIn(Moon.MIN_ZOOM, Moon.MAX_ZOOM),
        photoX = (p[photoX] ?: 0.5f).coerceIn(0f, 1f),
        photoY = (p[photoY] ?: 0.5f).coerceIn(0f, 1f),
        photoTime = p[photoTime] ?: 0L,
        folder = p[folder],
        folderName = p[folderName],
        folderSkip = p[folderSkip] ?: 0,
        shownName = p[shownName],
        shownDay = p[shownDay] ?: 0L,
        blur = (p[blur] ?: 0).coerceIn(0, 100),
        dim = (p[dim] ?: 0).coerceIn(0, 100),
    )

    fun write(p: MutablePreferences, look: Look) {
        p[mode] = look.mode.name
        p[wavelength] = look.wavelength.name
        p[spot] = look.spot.name
        p[zoom] = look.zoom.coerceIn(Sun.MIN_ZOOM, Sun.MAX_ZOOM)
        p[moonSpot] = look.moonSpot.name
        p[moonZoom] = look.moonZoom.coerceIn(Moon.MIN_ZOOM, Moon.MAX_ZOOM)
        p[photoX] = look.photoX.coerceIn(0f, 1f)
        p[photoY] = look.photoY.coerceIn(0f, 1f)
        p[photoTime] = look.photoTime
        look.folder?.let { p[folder] = it } ?: p.remove(folder)
        look.folderName?.let { p[folderName] = it } ?: p.remove(folderName)
        p[folderSkip] = look.folderSkip
        p[blur] = look.blur.coerceIn(0, 100)
        p[dim] = look.dim.coerceIn(0, 100)
    }

    fun shown(p: MutablePreferences, name: String?, day: Long) {
        name?.let { p[shownName] = it } ?: p.remove(shownName)
        p[shownDay] = day
    }
}

/**
 * Perihel's own wallpapers: the sun on black ("Sun of today"), the moon in its phase of the hour
 * ("Moon of today"), the sun by day and the moon by night, a photo or a folder of photos, set
 * through Android on the home screen and, if asked, the lock screen. The full edition fetches
 * fresh images of the sun from NASA or NOAA and NASA's picture of the moon for the hour; without
 * them, the sun pictures that come with Perihel are used, and the moon is drawn from a NASA
 * picture of the full moon.
 */
object SunWallpaper {
    private const val JOB_ID = 7_000

    /** How much of an image's width the sun's disk takes, per kind of image. */
    private const val BUNDLED_DISK = 0.72f
    private const val SDO_DISK = 0.79f
    private const val SDO_VISIBLE_DISK = 0.94f
    private const val SUVI_DISK = 0.62f

    private val homeKeys = LookKeys("", old = true)
    private val lockKeys = LookKeys("lock_", old = false)
    private val enabledKey = booleanPreferencesKey("sun_enabled")
    private val sourceKey = stringPreferencesKey("sun_source")
    private val hoursKey = intPreferencesKey("sun_hours")
    private val wifiKey = booleanPreferencesKey("sun_wifi_only")
    private val oldLockKey = booleanPreferencesKey("sun_lock_screen")
    private val lockModeKey = stringPreferencesKey("lock_mode")
    private val southKey = booleanPreferencesKey("moon_south_up")
    private val dayByClockKey = booleanPreferencesKey("sky_by_clock")
    private val dayStartKey = intPreferencesKey("sky_day_start")
    private val nightStartKey = intPreferencesKey("sky_night_start")
    private val accentKey = intPreferencesKey("wall_accent")
    private val lastTimeKey = longPreferencesKey("sun_last_time")
    private val lastSourceKey = stringPreferencesKey("sun_last_source")
    private val lastFailedKey = booleanPreferencesKey("sun_last_failed")
    private val appliedHourKey = longPreferencesKey("wall_applied_hour")
    private val appliedDayKey = booleanPreferencesKey("wall_applied_day")

    fun setup(context: Context): Flow<SunSetup> = context.wallpaperDataStore.data.map { p ->
        SunSetup(
            // Before 0.7.1 there was only the sun, on or off.
            home = homeKeys.read(p, if (p[enabledKey] == true) WallpaperMode.SUN else WallpaperMode.OFF),
            // Before 0.7.2 the lock screen could only show the same picture, or be left alone.
            lockMode = LockMode.entries.firstOrNull { it.name == p[lockModeKey] }
                ?: if (p[oldLockKey] == true) LockMode.SAME else LockMode.OFF,
            lock = lockKeys.read(p, WallpaperMode.SUN),
            source = SunSource.entries.firstOrNull { it.name == p[sourceKey] } ?: SunSource.NEWEST,
            hours = p[hoursKey]?.takeIf { it in Sun.refreshHours } ?: Sun.DEFAULT_HOURS,
            wifiOnly = p[wifiKey] ?: true,
            southUp = p[southKey] ?: false,
            dayByClock = p[dayByClockKey] ?: false,
            dayStart = (p[dayStartKey] ?: 7).coerceIn(0, 23),
            nightStart = (p[nightStartKey] ?: 20).coerceIn(0, 23),
            accent = p[accentKey],
            lastTime = p[lastTimeKey] ?: 0L,
            lastSource = p[lastSourceKey],
            lastFailed = p[lastFailedKey] ?: false,
            appliedHour = p[appliedHourKey] ?: 0L,
            appliedDay = p[appliedDayKey] ?: true,
        )
    }.distinctUntilChanged()

    /** Changes the setup, schedules the fetching and puts the new look on the screen. */
    suspend fun change(context: Context, change: (SunSetup) -> SunSetup) {
        val before = setup(context).first()
        val after = change(before)
        context.wallpaperDataStore.edit { p ->
            homeKeys.write(p, after.home)
            lockKeys.write(p, after.lock)
            p[enabledKey] = after.home.mode == WallpaperMode.SUN
            p[lockModeKey] = after.lockMode.name
            p[oldLockKey] = after.lockMode != LockMode.OFF
            p[sourceKey] = after.source.name
            p[hoursKey] = after.hours
            p[wifiKey] = after.wifiOnly
            p[southKey] = after.southUp
            p[dayByClockKey] = after.dayByClock
            p[dayStartKey] = after.dayStart
            p[nightStartKey] = after.nightStart
        }
        schedule(context, after)
        if (after.drawn.isEmpty() && after.lockLook == null) return
        // A new colour or source of the sun, or the moon coming in, needs a fresh image; the rest only draws again.
        val fetchNow = BuildConfig.FULL_EDITION && (
            sunColours(after).any { it !in sunColours(before) || cached(context, it) == null } ||
                (before.source != after.source && sunColours(after).isNotEmpty()) ||
                (after.drawn.any { it.usesMoon } && before.drawn.none { it.usesMoon })
            )
        if (fetchNow) refresh(context) else apply(context)
    }

    private fun sunColours(setup: SunSetup): Set<SunWavelength> = setup.drawn.filter { it.usesSun }.map { it.wavelength }.toSet()

    private fun photoName(screen: Screen) = if (screen == Screen.HOME) PHOTO else PHOTO_LOCK

    /** Takes the picked photo in (a copy, so it stays when the original moves) and shows it on [screen]. */
    suspend fun setPhoto(context: Context, uri: Uri, screen: Screen = Screen.HOME) {
        withContext(Dispatchers.IO) {
            val target = File(own(context), photoName(screen))
            context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: error("Cannot read $uri")
        }
        val now = System.currentTimeMillis()
        change(context) { s ->
            when (screen) {
                Screen.HOME -> s.copy(home = s.home.copy(mode = WallpaperMode.PHOTO, photoX = 0.5f, photoY = 0.5f, photoTime = now))
                Screen.LOCK -> s.copy(lockMode = LockMode.OWN, lock = s.lock.copy(mode = WallpaperMode.PHOTO, photoX = 0.5f, photoY = 0.5f, photoTime = now))
            }
        }
    }

    /** The photo picked for [screen], if there is one. */
    fun photo(context: Context, screen: Screen = Screen.HOME): File? = File(own(context), photoName(screen)).takeIf { it.exists() }

    /** Remembers the picked folder (and the right to read it after a restart) and shows today's photo from it on [screen]. */
    suspend fun setFolder(context: Context, tree: Uri, screen: Screen = Screen.HOME) {
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = withContext(Dispatchers.IO) {
            runCatching {
                val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
        }
        change(context) { s ->
            when (screen) {
                Screen.HOME -> s.copy(home = s.home.copy(mode = WallpaperMode.FOLDER, folder = tree.toString(), folderName = name, folderSkip = 0))
                Screen.LOCK -> s.copy(lockMode = LockMode.OWN, lock = s.lock.copy(mode = WallpaperMode.FOLDER, folder = tree.toString(), folderName = name, folderSkip = 0))
            }
        }
    }

    /** Whether it is day now, for "sun and moon": by sunrise and sunset where the phone's time zone is, or by the two hours. */
    fun isDay(setup: SunSetup, millis: Long = System.currentTimeMillis()): Boolean {
        val zone = ZoneId.systemDefault()
        val place = if (setup.dayByClock) null else Zones.place(zone.id)
        if (place != null) {
            val noon = ZonedDateTime.of(LocalDate.now(zone), LocalTime.NOON, zone).toInstant().toEpochMilli()
            return Moon.isDay(millis, noon, place.first, place.second)
        }
        val hour = java.time.Instant.ofEpochMilli(millis).atZone(zone).hour
        return if (setup.dayStart <= setup.nightStart) hour in setup.dayStart until setup.nightStart else hour >= setup.dayStart || hour < setup.nightStart
    }

    /** What [look] shows now: the sun or the moon for "sun and moon", else its own source. */
    private fun shownMode(setup: SunSetup, look: Look, millis: Long): WallpaperMode =
        if (look.mode == WallpaperMode.SKY) (if (isDay(setup, millis)) WallpaperMode.SUN else WallpaperMode.MOON) else look.mode

    /** What "About the wallpaper" shows for the picture on the home screen now. */
    suspend fun info(context: Context): WallpaperInfo {
        val setup = setup(context).first()
        val now = System.currentTimeMillis()
        val look = setup.home
        return when (val mode = shownMode(setup, look, now)) {
            WallpaperMode.SUN -> {
                val fetched = cached(context, look.wavelength)?.takeIf { setup.lastTime > 0 }
                WallpaperInfo(mode, if (fetched != null) setup.lastTime else 0L, null, if (fetched != null) setup.lastSource else "NASA/SDO", fetched == null)
            }
            WallpaperMode.MOON -> {
                val nasa = moonCached(context, now)
                WallpaperInfo(
                    mode,
                    time = nasa?.second ?: now,
                    what = null,
                    source = if (nasa != null) "NASA/SVS" else null,
                    bundled = nasa == null,
                    moon = Moon.at(now),
                    nextFull = Moon.nextFull(now),
                )
            }
            WallpaperMode.PHOTO -> WallpaperInfo(mode, look.photoTime, null, null, false)
            WallpaperMode.FOLDER -> WallpaperInfo(mode, 0L, look.shownName, look.folderName, false)
            else -> WallpaperInfo(mode, 0L, null, null, false)
        }
    }

    /** Whether "Next picture" can do something for the home screen now. */
    fun hasNext(setup: SunSetup): Boolean = when (shownMode(setup, setup.home, System.currentTimeMillis())) {
        WallpaperMode.SUN, WallpaperMode.FOLDER -> true
        WallpaperMode.MOON -> BuildConfig.FULL_EDITION
        else -> false
    }

    /**
     * "Next picture" on the home screen: the full edition fetches the sun or the moon now, the
     * standard edition goes to the sun's next colour, a folder goes to its next photo. False when
     * nothing new could be shown.
     */
    suspend fun next(context: Context): Boolean {
        val setup = setup(context).first()
        return when (shownMode(setup, setup.home, System.currentTimeMillis())) {
            WallpaperMode.SUN -> if (BuildConfig.FULL_EDITION) {
                refresh(context)
            } else {
                val all = SunWavelength.entries
                change(context) { it.copy(home = it.home.copy(wavelength = all[(all.indexOf(it.home.wavelength) + 1) % all.size])) }
                true
            }
            WallpaperMode.MOON -> BuildConfig.FULL_EDITION && refresh(context)
            WallpaperMode.FOLDER -> {
                change(context) { it.copy(home = it.home.copy(folderSkip = it.home.folderSkip + 1)) }
                true
            }
            else -> false
        }
    }

    /**
     * Draws again what has gone out of date since the last time: a folder's photo on a new day,
     * the moon in a new hour, the sun or the moon when day turned to night or back.
     */
    suspend fun catchUp(context: Context) {
        val setup = setup(context).first()
        val now = System.currentTimeMillis()
        val looks = setup.drawn + listOfNotNull(setup.lockLook)
        val today = LocalDate.now().toEpochDay()
        val stale = looks.any { it.mode == WallpaperMode.FOLDER && it.shownDay != today } ||
            (looks.any { it.usesMoon } && setup.appliedHour != now / HOUR_MS) ||
            (looks.any { it.mode == WallpaperMode.SKY } && setup.appliedDay != isDay(setup, now))
        if (stale) runCatching { apply(context) }
    }

    /** The job is there when it should be, after an update or a restore. */
    suspend fun ensureScheduled(context: Context) {
        runCatching { schedule(context, setup(context).first()) }
    }

    private fun schedule(context: Context, setup: SunSetup) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val builder = JobInfo.Builder(JOB_ID, ComponentName(context, SunJob::class.java)).setPersisted(true)
        val looks = setup.drawn
        val wanted = when {
            // The moon changes every hour, and "sun and moon" turns at sunrise and sunset. The job
            // itself sees whether it may fetch.
            looks.any { it.usesMoon } -> builder.setPeriodic(HOUR_MS, FLEX_MS).build()
            // The sun is fetched every few hours (full edition, which has internet).
            looks.any { it.usesSun } && BuildConfig.FULL_EDITION -> {
                val period = setup.hours * HOUR_MS
                builder.setPeriodic(period, minOf(period / 2, FLEX_MS))
                    .setRequiredNetworkType(if (setup.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                    .build()
            }
            // A folder looks a few times a day whether the day changed; no internet needed.
            looks.any { it.mode == WallpaperMode.FOLDER } -> builder.setPeriodic(FOLDER_MS, FLEX_MS).setRequiresBatteryNotLow(true).build()
            else -> null
        }
        if (wanted == null) {
            scheduler.cancel(JOB_ID)
            return
        }
        val pending = scheduler.getPendingJob(JOB_ID)
        // A failed schedule (a permission missing on some phone) must never stop the launcher.
        if (pending == null || pending.intervalMillis != wanted.intervalMillis || pending.networkType != wanted.networkType) {
            runCatching { scheduler.schedule(wanted) }
        }
    }

    /**
     * Fetches the newest images (full edition, when [fetch]) and sets the wallpaper. Without
     * internet, or when fetching fails, the last image or the one that comes with Perihel is used.
     */
    suspend fun refresh(context: Context, fetch: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        val setup = setup(context).first()
        val looks = setup.drawn
        if (looks.isEmpty() && setup.lockLook == null) return@withContext true
        var ok = true
        if (BuildConfig.FULL_EDITION && fetch) {
            var fetched: Fetched? = null
            var tried = false
            for (colour in sunColours(setup)) {
                tried = true
                val got = runCatching { fetchSun(context, setup, colour) }.getOrNull()
                if (got == null) ok = false else fetched = got
            }
            if (looks.any { it.usesMoon }) {
                tried = true
                val got = runCatching { fetchMoon(context) }.getOrNull()
                if (got == null) ok = false else if (fetched == null) fetched = got
            }
            if (tried) {
                context.wallpaperDataStore.edit { p ->
                    p[lastFailedKey] = !ok
                    fetched?.let {
                        p[lastTimeKey] = it.time
                        p[lastSourceKey] = it.source
                    }
                }
            }
        }
        apply(context)
        ok
    }

    /**
     * Draws the pictures with the current setup and sets them as the wallpaper of the home screen
     * and the lock screen, as asked, with the blur and dim baked in. The sharp home picture is kept
     * for "show the wallpaper sharp", and its main colour for the launcher's colours.
     */
    suspend fun apply(context: Context) = withContext(Dispatchers.Default) {
        val setup = setup(context).first()
        val lockLook = setup.lockLook
        if (!setup.enabled && lockLook == null) return@withContext
        val now = System.currentTimeMillis()
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val short = minOf(bounds.width(), bounds.height())
        val long = maxOf(bounds.width(), bounds.height())
        val sideways = landscape
        val manager = WallpaperManager.getInstance(context)
        val homeShown = if (setup.home.mode == WallpaperMode.FOLDER) folderPhoto(context, setup.home) else null
        var homeBase: Bitmap? = null
        if (setup.enabled) {
            val base = if (sideways) {
                base(context, setup, setup.home, Screen.HOME, long, short, homeShown, now)
            } else {
                base(context, setup, setup.home, Screen.HOME, short, long, homeShown, now)
            }
            if (base != null) {
                val home = soften(base, setup.home.blur, setup.home.dim)
                manager.setBitmap(home, null, true, WallpaperManager.FLAG_SYSTEM)
                val sharp = File(own(context), SHARP)
                withContext(Dispatchers.IO) {
                    if (home !== base) sharp.outputStream().use { base.compress(Bitmap.CompressFormat.JPEG, 92, it) } else sharp.delete()
                }
                if (home !== base) home.recycle()
                homeBase = base
            }
        }
        var lockShown: FolderPhoto? = null
        if (lockLook != null) {
            // The lock screen gets the upright picture: phones show it upright.
            val same = setup.lockMode == LockMode.SAME
            lockShown = if (same) homeShown else if (lockLook.mode == WallpaperMode.FOLDER) folderPhoto(context, lockLook) else null
            val screen = if (same) Screen.HOME else Screen.LOCK
            val upright = if (same && !sideways && homeBase != null) homeBase else base(context, setup, lockLook, screen, short, long, lockShown, now)
            if (upright != null) {
                val lock = soften(upright, lockLook.blur, lockLook.dim)
                manager.setBitmap(lock, null, true, WallpaperManager.FLAG_LOCK)
                if (lock !== upright) lock.recycle()
                if (upright !== homeBase) upright.recycle()
            }
        }
        val accent = homeBase?.let(::mainColour)
        val today = LocalDate.now().toEpochDay()
        context.wallpaperDataStore.edit { p ->
            if (homeBase != null) accent?.let { p[accentKey] = it } ?: p.remove(accentKey)
            if (setup.enabled && setup.home.mode == WallpaperMode.FOLDER) homeKeys.shown(p, homeShown?.name, today)
            if (setup.lockMode == LockMode.OWN && lockLook?.mode == WallpaperMode.FOLDER) lockKeys.shown(p, lockShown?.name, today)
            p[appliedHourKey] = now / HOUR_MS
            p[appliedDayKey] = isDay(setup, now)
        }
        homeBase?.recycle()
        applied = sideways
    }

    /** The sharp picture last set, when the wallpaper is blurred or dimmed. */
    fun sharp(context: Context): Bitmap? = File(own(context), SHARP).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    @Volatile private var landscape = false
    @Volatile private var applied: Boolean? = null

    /**
     * The launcher turned: Android would only enlarge the upright picture, so it is drawn
     * again for the screen as it is held now, with the sun's corner or edge in the right place.
     */
    suspend fun follow(context: Context, sideways: Boolean) {
        landscape = sideways
        if (applied == sideways) return
        if (!setup(context).first().enabled) return
        runCatching { apply(context) }
    }

    /** The picture [screen] shows, at [width] by [height] pixels, for the previews in the settings. */
    fun render(context: Context, setup: SunSetup, width: Int, height: Int, screen: Screen = Screen.HOME): Bitmap {
        val look = if (screen == Screen.LOCK) setup.lockLook ?: setup.lock else setup.home
        val photoScreen = if (screen == Screen.LOCK && setup.lockMode == LockMode.OWN) Screen.LOCK else Screen.HOME
        val shown = if (look.mode == WallpaperMode.FOLDER) folderPhoto(context, look) else null
        val base = base(context, setup, look, photoScreen, width, height, shown, System.currentTimeMillis())
            ?: return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val out = soften(base, look.blur, look.dim)
        if (out !== base) base.recycle()
        return out
    }

    /** The sharp picture for [look], or null when there is none (no photo picked, an empty folder). */
    private fun base(context: Context, setup: SunSetup, look: Look, screen: Screen, width: Int, height: Int, shown: FolderPhoto?, now: Long): Bitmap? =
        when (shownMode(setup, look, now)) {
            WallpaperMode.SUN, WallpaperMode.OFF, WallpaperMode.SKY -> renderSun(context, look, width, height)
            WallpaperMode.MOON -> renderMoon(context, setup, look, width, height, now)
            WallpaperMode.PHOTO -> photo(context, screen)?.let { fill(ImageDecoder.createSource(it), width, height, look.photoX, look.photoY) }
            WallpaperMode.FOLDER -> shown?.let { fill(ImageDecoder.createSource(context.contentResolver, it.uri), width, height, 0.5f, 0.5f) }
        }

    /** A photo cut to fill [width] by [height], around the chosen centre; decoded no bigger than needed. */
    private fun fill(source: ImageDecoder.Source, width: Int, height: Int, centerX: Float, centerY: Float): Bitmap? = runCatching {
        var crop: Crop? = null
        var fullWidth = 1
        var sample = 1
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val c = Backdrop.crop(info.size.width, info.size.height, width, height, centerX, centerY)
            crop = c
            fullWidth = info.size.width
            while ((c.right - c.left) / (sample * 2) >= width && (c.bottom - c.top) / (sample * 2) >= height) sample *= 2
            decoder.setTargetSampleSize(sample)
        }
        val c = crop ?: return@runCatching null
        // The decoder rounds the sampled size; scale the crop to what came out.
        val fx = decoded.width.toFloat() / fullWidth
        val src = Rect((c.left * fx).toInt(), (c.top * fx).toInt(), (c.right * fx).toInt().coerceAtMost(decoded.width), (c.bottom * fx).toInt().coerceAtMost(decoded.height))
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(decoded, src, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        decoded.recycle()
        out
    }.getOrNull()

    private data class FolderPhoto(val uri: Uri, val name: String)

    /** Today's photo from the chosen folder: another one each day, in name order. */
    private fun folderPhoto(context: Context, look: Look): FolderPhoto? = runCatching {
        val tree = Uri.parse(look.folder ?: return null)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val photos = mutableListOf<FolderPhoto>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(2)?.startsWith("image/") != true) continue
                photos += FolderPhoto(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), c.getString(1) ?: "")
            }
        }
        photos.sortBy { it.name.lowercase() }
        photos.getOrNull(Backdrop.folderIndex(LocalDate.now().toEpochDay(), look.folderSkip, photos.size))
    }.getOrNull()

    /** The picture blurred and dimmed by these percentages; the same bitmap when both are 0. */
    private fun soften(base: Bitmap, blur: Int, dim: Int): Bitmap {
        if (blur <= 0 && dim <= 0) return base
        val out: Bitmap
        if (blur > 0) {
            // Blurring a smaller copy and enlarging it again is quick and adds to the softness.
            val factor = 1f + blur / 100f * 7f
            val w = (base.width / factor).toInt().coerceAtLeast(8)
            val h = (base.height / factor).toInt().coerceAtLeast(8)
            val small = Bitmap.createScaledBitmap(base, w, h, true)
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            Backdrop.blur(pixels, w, h, Backdrop.blurRadius(blur, w))
            if (small !== base) small.recycle()
            val blurred = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            out = Bitmap.createScaledBitmap(blurred, base.width, base.height, true).let { if (it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }
            if (blurred !== out) blurred.recycle()
        } else {
            out = base.copy(Bitmap.Config.ARGB_8888, true)
        }
        // At 100 % a trace of the picture stays.
        if (dim > 0) Canvas(out).drawColor(Color.argb((dim / 100f * 0.9f * 255).toInt(), 0, 0, 0))
        return out
    }

    private fun mainColour(base: Bitmap): Int? {
        val w = 96
        val h = (96f * base.height / base.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(base, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        small.recycle()
        return Backdrop.mainColour(pixels)
    }

    /** The sun on black at [width] by [height] pixels. */
    private fun renderSun(context: Context, look: Look, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val (image, disk) = image(context, look.wavelength) ?: return out
        val circle = Sun.circle(width, height, look.spot, look.zoom)
        // The image is scaled so that its disk gets the radius of the circle.
        val side = circle.radius * 2f / disk
        val dest = RectF(circle.x - side / 2f, circle.y - side / 2f, circle.x + side / 2f, circle.y + side / 2f)
        canvas.drawBitmap(image, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        image.recycle()
        return out
    }

    /**
     * The moon on black at [width] by [height] pixels: NASA's picture of the hour when the full
     * edition has it, else drawn in the phase of [now] from the picture of the full moon that comes
     * with Perihel. Its size follows its distance; with [SunSetup.southUp] it is turned around.
     */
    private fun renderMoon(context: Context, setup: SunSetup, look: Look, width: Int, height: Int, now: Long): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val state = Moon.at(now)
        val circle = Moon.circle(width, height, look.moonSpot, look.moonZoom, (Moon.MEAN_KM / state.distanceKm).toFloat())
        val radius = circle.radius
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (setup.southUp) canvas.rotate(180f, circle.x, circle.y)
        val nasa = if (BuildConfig.FULL_EDITION) moonCached(context, now) else null
        val nasaImage = nasa?.let { BitmapFactory.decodeFile(it.first.path) }
        if (nasaImage != null) {
            // NASA's picture already has the phase and the tilt of the hour.
            val side = radius * 2f / Moon.nasaShare(Moon.at(nasa.second).distanceKm)
            canvas.drawBitmap(nasaImage, null, RectF(circle.x - side / 2f, circle.y - side / 2f, circle.x + side / 2f, circle.y + side / 2f), paint)
            nasaImage.recycle()
            return out
        }
        val texture = BitmapFactory.decodeResource(context.resources, R.drawable.moon_full, BitmapFactory.Options().apply { inScaled = false }) ?: return out
        val d = (radius * 2f).toInt().coerceAtLeast(2)
        val disk = Bitmap.createScaledBitmap(texture, d, d, true)
        if (disk !== texture) texture.recycle()
        val pixels = IntArray(d * d)
        disk.getPixels(pixels, 0, d, 0, 0, d, d)
        disk.recycle()
        // The canvas is already turned for the south: the light is worked out north up.
        Moon.shade(pixels, d, d, d / 2f, d / 2f, d / 2f, state)
        val shaded = Bitmap.createBitmap(pixels, d, d, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(shaded, circle.x - d / 2f, circle.y - d / 2f, paint)
        shaded.recycle()
        return out
    }

    /** The image to draw and how much of its width the disk takes: a fetched one of this colour, or the one that comes along. */
    private fun image(context: Context, wavelength: SunWavelength): Pair<Bitmap, Float>? {
        cached(context, wavelength)?.let { file ->
            BitmapFactory.decodeFile(file.file.path)?.let { return clean(it, file.disk) to file.disk }
        }
        val res = when (wavelength) {
            SunWavelength.GOLD -> R.drawable.sun_gold
            SunWavelength.RED -> R.drawable.sun_red
            SunWavelength.BRONZE -> R.drawable.sun_bronze
            SunWavelength.PURPLE -> R.drawable.sun_purple
            SunWavelength.VISIBLE -> R.drawable.sun_visible
        }
        val bitmap = BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        return bitmap to BUNDLED_DISK
    }

    /**
     * Takes the caption off a fetched image (date and instrument, bottom left) and lets its edges
     * fade to black, so no square shows around the sun.
     */
    private fun clean(raw: Bitmap, disk: Float): Bitmap {
        val size = minOf(raw.width, raw.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(raw, Rect(0, 0, size, size), Rect(0, 0, size, size), null)
        raw.recycle()
        val r = size / 2f
        // NASA's visible-light disk nearly fills the image, its caption sits bottom left: cover it.
        // The other images fade out before their caption at the bottom.
        val fadeStart: Float
        val fadeEnd: Float
        if (disk > 0.9f) {
            canvas.drawRect(0f, size * 0.95f, size * 0.33f, size.toFloat(), Paint().apply { color = Color.BLACK })
            fadeStart = r * disk * 1.03f
            fadeEnd = r * 0.99f
        } else {
            fadeStart = r * 0.83f
            fadeEnd = r * 0.9f
        }
        val fade = Paint().apply {
            shader = RadialGradient(r, r, r, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, fadeStart / r, fadeEnd / r), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), fade)
        return out
    }

    private data class Cached(val file: File, val wavelength: SunWavelength, val disk: Float)

    private fun dir(context: Context) = File(context.filesDir, "sun").apply { mkdirs() }
    private fun moonDir(context: Context) = File(context.filesDir, "moon").apply { mkdirs() }

    /** Where the photos and the sharp picture are kept. */
    private fun own(context: Context) = File(context.filesDir, "wallpaper").apply { mkdirs() }
    private const val PHOTO = "photo.img"
    private const val PHOTO_LOCK = "photo_lock.img"
    private const val SHARP = "sharp.jpg"

    /** The fetched sun of [wavelength], saved as sun_<wavelength>_<disk>.img. */
    private fun cached(context: Context, wavelength: SunWavelength): Cached? {
        val file = dir(context).listFiles()?.firstOrNull { it.name.startsWith("sun_${wavelength.name}_") } ?: return null
        val disk = file.nameWithoutExtension.split('_').getOrNull(2)?.toFloatOrNull() ?: return null
        return Cached(file, wavelength, disk)
    }

    /** NASA's picture of the moon fetched for an hour close to [now] (within three hours), with that hour. */
    private fun moonCached(context: Context, now: Long): Pair<File, Long>? {
        val file = moonDir(context).listFiles()?.firstOrNull { it.name.startsWith("moon_") } ?: return null
        val hour = file.nameWithoutExtension.removePrefix("moon_").toLongOrNull() ?: return null
        val time = hour * HOUR_MS
        return if (kotlin.math.abs(now - time) <= 3 * HOUR_MS) file to time else null
    }

    private data class Fetched(val time: Long, val source: String)

    /** Downloads the newest image of [wavelength]; NOAA where it has that colour, else NASA. */
    private fun fetchSun(context: Context, setup: SunSetup, wavelength: SunWavelength): Fetched {
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val look = setup.drawn.firstOrNull { it.usesSun && it.wavelength == wavelength } ?: setup.home
        val diameter = Sun.circle(bounds.width(), bounds.height(), look.spot, look.zoom).radius * 2f
        val sdoDisk = if (wavelength == SunWavelength.VISIBLE) SDO_VISIBLE_DISK else SDO_DISK
        val nasa = Candidate(Sun.sdoUrl(wavelength, Sun.sdoSize(diameter, sdoDisk).coerceAtMost(2048)), sdoDisk, "NASA/SDO")
        val noaa = Sun.suviUrl(wavelength)?.let { Candidate(it, SUVI_DISK, "NOAA/GOES SUVI") }
        val candidates = when (setup.source) {
            SunSource.NASA -> listOf(nasa)
            SunSource.NOAA -> listOfNotNull(noaa, nasa)
            SunSource.NEWEST -> listOfNotNull(nasa, noaa).sortedByDescending { runCatching { modified(it.url) }.getOrDefault(0L) }
        }
        var last: Throwable? = null
        for (candidate in candidates) {
            try {
                val bytes = download(candidate.url)
                val probe = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Not an image")
                probe.recycle()
                dir(context).listFiles()?.filter { it.name.startsWith("sun_${wavelength.name}_") }?.forEach { it.delete() }
                File(dir(context), "sun_${wavelength.name}_${candidate.disk}.img").writeBytes(bytes)
                return Fetched(System.currentTimeMillis(), candidate.source)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("No source")
    }

    /** Downloads NASA's picture of the moon for this hour, for the years NASA has made one. */
    private fun fetchMoon(context: Context): Fetched {
        val now = System.currentTimeMillis()
        val url = Moon.nasaUrl(now) ?: error("No NASA picture for this year")
        val bytes = download(url)
        val probe = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Not an image")
        probe.recycle()
        moonDir(context).listFiles()?.forEach { it.delete() }
        File(moonDir(context), "moon_${now / HOUR_MS}.img").writeBytes(bytes)
        return Fetched(now, "NASA/SVS")
    }

    private data class Candidate(val url: String, val disk: Float, val source: String)

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PerihelLauncher/${BuildConfig.VERSION_NAME}")
        }

    private fun modified(url: String): Long {
        val connection = open(url, "HEAD")
        return try {
            if (connection.responseCode != 200) 0L else connection.lastModified
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String): ByteArray {
        val connection = open(url, "GET")
        try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private const val HOUR_MS = 60L * 60 * 1000
    private const val FLEX_MS = 30L * 60 * 1000
    private const val FOLDER_MS = 3 * HOUR_MS
}

/**
 * Keeps the wallpaper fresh when Android's job scheduler says it is time: fetches the sun and the
 * moon (full edition), draws the moon of the hour, turns from sun to moon, takes the folder's
 * photo of the day.
 */
class SunJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    // ACCESS_NETWORK_STATE is in the full edition's manifest; the standard edition never fetches.
    @SuppressLint("MissingPermission")
    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            val setup = SunWallpaper.setup(applicationContext).first()
            val looks = setup.drawn
            if (looks.none { it.usesSun || it.usesMoon }) {
                SunWallpaper.catchUp(applicationContext)
                jobFinished(params, false)
                return@launch
            }
            // "Only on Wi-Fi" holds even when the job is started by hand; without a network the
            // moon is still drawn for the hour.
            val fetch = BuildConfig.FULL_EDITION && runCatching {
                val connectivity = getSystemService(ConnectivityManager::class.java)
                connectivity.activeNetwork != null && !(setup.wifiOnly && connectivity.isActiveNetworkMetered)
            }.getOrDefault(false)
            val ok = runCatching { SunWallpaper.refresh(applicationContext, fetch) }.getOrDefault(false)
            jobFinished(params, !ok && looks.none { it.usesMoon })
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
