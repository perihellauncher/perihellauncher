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
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.WindowManager
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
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

/** The "Sun of today" wallpaper as the user set it up, and how the last image came in. */
data class SunSetup(
    val enabled: Boolean = false,
    val wavelength: SunWavelength = SunWavelength.GOLD,
    val spot: SunSpot = SunSpot.TOP_LEFT,
    val zoom: Float = Sun.DEFAULT_ZOOM,
    val source: SunSource = SunSource.NEWEST,
    val hours: Int = Sun.DEFAULT_HOURS,
    val wifiOnly: Boolean = true,
    val lockScreen: Boolean = false,
    val lastTime: Long = 0L,
    val lastSource: String? = null,
    val lastFailed: Boolean = false,
)

internal val Context.wallpaperDataStore by preferencesDataStore(name = "wallpaper")

/**
 * "Sun of today": Perihel draws the sun on black, partly outside the screen or in the middle,
 * and sets that as the wallpaper through Android. The full edition fetches a fresh image from
 * NASA or NOAA every few hours; the standard edition, without internet, uses the images that
 * come with Perihel.
 */
object SunWallpaper {
    private const val JOB_ID = 7_000

    /** How much of an image's width the sun's disk takes, per kind of image. */
    private const val BUNDLED_DISK = 0.72f
    private const val SDO_DISK = 0.79f
    private const val SDO_VISIBLE_DISK = 0.94f
    private const val SUVI_DISK = 0.62f

    private val enabledKey = booleanPreferencesKey("sun_enabled")
    private val wavelengthKey = stringPreferencesKey("sun_wavelength")
    private val spotKey = stringPreferencesKey("sun_spot")
    private val zoomKey = floatPreferencesKey("sun_zoom")
    private val sourceKey = stringPreferencesKey("sun_source")
    private val hoursKey = intPreferencesKey("sun_hours")
    private val wifiKey = booleanPreferencesKey("sun_wifi_only")
    private val lockKey = booleanPreferencesKey("sun_lock_screen")
    private val lastTimeKey = longPreferencesKey("sun_last_time")
    private val lastSourceKey = stringPreferencesKey("sun_last_source")
    private val lastFailedKey = booleanPreferencesKey("sun_last_failed")

    fun setup(context: Context): Flow<SunSetup> = context.wallpaperDataStore.data.map { p ->
        SunSetup(
            enabled = p[enabledKey] ?: false,
            wavelength = SunWavelength.entries.firstOrNull { it.name == p[wavelengthKey] } ?: SunWavelength.GOLD,
            spot = SunSpot.entries.firstOrNull { it.name == p[spotKey] } ?: SunSpot.TOP_LEFT,
            zoom = p[zoomKey] ?: Sun.DEFAULT_ZOOM,
            source = SunSource.entries.firstOrNull { it.name == p[sourceKey] } ?: SunSource.NEWEST,
            hours = p[hoursKey]?.takeIf { it in Sun.refreshHours } ?: Sun.DEFAULT_HOURS,
            wifiOnly = p[wifiKey] ?: true,
            lockScreen = p[lockKey] ?: false,
            lastTime = p[lastTimeKey] ?: 0L,
            lastSource = p[lastSourceKey],
            lastFailed = p[lastFailedKey] ?: false,
        )
    }.distinctUntilChanged()

    /** Changes the setup, schedules the fetching and puts the new look on the screen. */
    suspend fun change(context: Context, change: (SunSetup) -> SunSetup) {
        val before = setup(context).first()
        val after = change(before)
        context.wallpaperDataStore.edit { p ->
            p[enabledKey] = after.enabled
            p[wavelengthKey] = after.wavelength.name
            p[spotKey] = after.spot.name
            p[zoomKey] = after.zoom.coerceIn(Sun.MIN_ZOOM, Sun.MAX_ZOOM)
            p[sourceKey] = after.source.name
            p[hoursKey] = after.hours
            p[wifiKey] = after.wifiOnly
            p[lockKey] = after.lockScreen
        }
        schedule(context, after)
        if (!after.enabled) return
        // A new colour or source needs a new image; the rest only draws the one there is again.
        val fetch = BuildConfig.FULL_EDITION &&
            (!before.enabled || before.wavelength != after.wavelength || before.source != after.source || cached(context) == null)
        if (fetch) refresh(context) else apply(context)
    }

    /** The job is there when it should be, after an update or a restore. */
    suspend fun ensureScheduled(context: Context) {
        runCatching { schedule(context, setup(context).first()) }
    }

    private fun schedule(context: Context, setup: SunSetup) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (!setup.enabled || !BuildConfig.FULL_EDITION) {
            scheduler.cancel(JOB_ID)
            return
        }
        val period = setup.hours * HOUR_MS
        val network = if (setup.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
        val wanted = JobInfo.Builder(JOB_ID, ComponentName(context, SunJob::class.java))
            .setPeriodic(period, minOf(period / 2, FLEX_MS))
            .setRequiredNetworkType(network)
            .setPersisted(true)
            .build()
        val pending = scheduler.getPendingJob(JOB_ID)
        // A failed schedule (a permission missing on some phone) must never stop the launcher.
        if (pending == null || pending.intervalMillis != period || pending.networkType != network) runCatching { scheduler.schedule(wanted) }
    }

    /**
     * Fetches the newest image (full edition) and sets the wallpaper. Without internet, or when
     * fetching fails, the last image or the one that comes with Perihel is used.
     */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val setup = setup(context).first()
        if (!setup.enabled) return@withContext true
        var ok = true
        if (BuildConfig.FULL_EDITION) {
            val fetched = runCatching { fetch(context, setup) }.getOrNull()
            ok = fetched != null
            context.wallpaperDataStore.edit { p ->
                p[lastFailedKey] = !ok
                if (fetched != null) {
                    p[lastTimeKey] = fetched.time
                    p[lastSourceKey] = fetched.source
                }
            }
        }
        apply(context)
        ok
    }

    /** Draws the sun with the current setup and sets it as the wallpaper of the home screen. */
    suspend fun apply(context: Context) = withContext(Dispatchers.Default) {
        val setup = setup(context).first()
        if (!setup.enabled) return@withContext
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val short = minOf(bounds.width(), bounds.height())
        val long = maxOf(bounds.width(), bounds.height())
        val sideways = landscape
        val bitmap = if (sideways) render(context, setup, long, short) else render(context, setup, short, long)
        val manager = WallpaperManager.getInstance(context)
        manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
        // The lock screen gets the upright picture: phones show it upright.
        if (setup.lockScreen) {
            val upright = if (sideways) render(context, setup, short, long) else bitmap
            manager.setBitmap(upright, null, true, WallpaperManager.FLAG_LOCK)
            if (upright !== bitmap) upright.recycle()
        }
        bitmap.recycle()
        applied = sideways
    }

    @Volatile private var landscape = false
    @Volatile private var applied: Boolean? = null

    /**
     * The launcher turned: Android would only enlarge the upright picture, so the sun is drawn
     * again for the screen as it is held now, with its corner or edge in the right place.
     */
    suspend fun follow(context: Context, sideways: Boolean) {
        landscape = sideways
        if (applied == sideways) return
        if (!setup(context).first().enabled) return
        runCatching { apply(context) }
    }

    /** The sun on black at [width] by [height] pixels, also used for the preview in the settings. */
    fun render(context: Context, setup: SunSetup, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val (image, disk) = image(context, setup.wavelength) ?: return out
        val circle = Sun.circle(width, height, setup.spot, setup.zoom)
        // The image is scaled so that its disk gets the radius of the circle.
        val side = circle.radius * 2f / disk
        val dest = RectF(circle.x - side / 2f, circle.y - side / 2f, circle.x + side / 2f, circle.y + side / 2f)
        canvas.drawBitmap(image, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        image.recycle()
        return out
    }

    /** The image to draw and how much of its width the disk takes: a fetched one of this colour, or the one that comes along. */
    private fun image(context: Context, wavelength: SunWavelength): Pair<Bitmap, Float>? {
        cached(context)?.takeIf { it.wavelength == wavelength }?.let { file ->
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

    private fun cached(context: Context): Cached? {
        val file = dir(context).listFiles()?.firstOrNull { it.name.startsWith("sun_") } ?: return null
        // sun_<wavelength>_<disk>.img
        val parts = file.nameWithoutExtension.split('_')
        val wavelength = SunWavelength.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: return null
        val disk = parts.getOrNull(2)?.toFloatOrNull() ?: return null
        return Cached(file, wavelength, disk)
    }

    private data class Fetched(val time: Long, val source: String)

    /** Downloads the newest image of the chosen colour; NOAA where it has that colour, else NASA. */
    private fun fetch(context: Context, setup: SunSetup): Fetched {
        val wavelength = setup.wavelength
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val diameter = Sun.circle(bounds.width(), bounds.height(), setup.spot, setup.zoom).radius * 2f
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
                dir(context).listFiles()?.forEach { it.delete() }
                File(dir(context), "sun_${wavelength.name}_${candidate.disk}.img").writeBytes(bytes)
                return Fetched(System.currentTimeMillis(), candidate.source)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("No source")
    }

    private data class Candidate(val url: String, val disk: Float, val source: String)

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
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
}

/** Fetches a fresh sun when Android's job scheduler says it is time (full edition). */
class SunJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    // The job only runs in the full edition, whose manifest asks for ACCESS_NETWORK_STATE.
    @SuppressLint("MissingPermission")
    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            // "Only on Wi-Fi" holds even when the job is started by hand.
            val wifiOnly = SunWallpaper.setup(applicationContext).first().wifiOnly
            val metered = runCatching { getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered }.getOrDefault(false)
            if (wifiOnly && metered) {
                jobFinished(params, false)
                return@launch
            }
            val ok = runCatching { SunWallpaper.refresh(applicationContext) }.getOrDefault(false)
            jobFinished(params, !ok)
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
