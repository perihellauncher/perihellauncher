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
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.DocumentsContract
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
import io.github.perihellauncher.core.Backdrop
import io.github.perihellauncher.core.Sun
import io.github.perihellauncher.core.SunSource
import io.github.perihellauncher.core.SunSpot
import io.github.perihellauncher.core.SunWavelength
import io.github.perihellauncher.core.WallpaperMode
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

/**
 * Perihel's wallpaper as the user set it up: where it comes from ([mode]), the sun's look, the
 * photo or folder, the blur and dim on the home and lock screen, and how the last sun image came in.
 * Blur and dim are percentages; [accent] is the main colour of the picture last set.
 */
data class SunSetup(
    val mode: WallpaperMode = WallpaperMode.OFF,
    val wavelength: SunWavelength = SunWavelength.GOLD,
    val spot: SunSpot = SunSpot.TOP_LEFT,
    val zoom: Float = Sun.DEFAULT_ZOOM,
    val source: SunSource = SunSource.NEWEST,
    val hours: Int = Sun.DEFAULT_HOURS,
    val wifiOnly: Boolean = true,
    val lockScreen: Boolean = false,
    val blur: Int = 0,
    val dim: Int = 0,
    val lockBlur: Int = 0,
    val lockDim: Int = 0,
    val photoX: Float = 0.5f,
    val photoY: Float = 0.5f,
    val photoTime: Long = 0L,
    val folder: String? = null,
    val folderName: String? = null,
    val folderSkip: Int = 0,
    val shownName: String? = null,
    val shownDay: Long = 0L,
    val accent: Int? = null,
    val lastTime: Long = 0L,
    val lastSource: String? = null,
    val lastFailed: Boolean = false,
) {
    /** Perihel sets the wallpaper (any source but Off). */
    val enabled: Boolean get() = mode != WallpaperMode.OFF

    /** The home screen picture is blurred or dimmed, so showing it sharp does something. */
    val softened: Boolean get() = enabled && (blur > 0 || dim > 0)
}

/** What "About the wallpaper" tells: when the picture is from, what it is and where it comes from. */
data class WallpaperInfo(val mode: WallpaperMode, val time: Long, val what: String?, val source: String?, val bundled: Boolean)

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
    private val modeKey = stringPreferencesKey("wall_mode")
    private val blurKey = intPreferencesKey("wall_blur")
    private val dimKey = intPreferencesKey("wall_dim")
    private val lockBlurKey = intPreferencesKey("wall_lock_blur")
    private val lockDimKey = intPreferencesKey("wall_lock_dim")
    private val photoXKey = floatPreferencesKey("wall_photo_x")
    private val photoYKey = floatPreferencesKey("wall_photo_y")
    private val photoTimeKey = longPreferencesKey("wall_photo_time")
    private val folderKey = stringPreferencesKey("wall_folder")
    private val folderNameKey = stringPreferencesKey("wall_folder_name")
    private val folderSkipKey = intPreferencesKey("wall_folder_skip")
    private val shownNameKey = stringPreferencesKey("wall_shown_name")
    private val shownDayKey = longPreferencesKey("wall_shown_day")
    private val accentKey = intPreferencesKey("wall_accent")
    private val lastTimeKey = longPreferencesKey("sun_last_time")
    private val lastSourceKey = stringPreferencesKey("sun_last_source")
    private val lastFailedKey = booleanPreferencesKey("sun_last_failed")

    fun setup(context: Context): Flow<SunSetup> = context.wallpaperDataStore.data.map { p ->
        SunSetup(
            // Before 0.7.1 there was only the sun, on or off.
            mode = WallpaperMode.entries.firstOrNull { it.name == p[modeKey] }
                ?: if (p[enabledKey] == true) WallpaperMode.SUN else WallpaperMode.OFF,
            wavelength = SunWavelength.entries.firstOrNull { it.name == p[wavelengthKey] } ?: SunWavelength.GOLD,
            spot = SunSpot.entries.firstOrNull { it.name == p[spotKey] } ?: SunSpot.TOP_LEFT,
            zoom = p[zoomKey] ?: Sun.DEFAULT_ZOOM,
            source = SunSource.entries.firstOrNull { it.name == p[sourceKey] } ?: SunSource.NEWEST,
            hours = p[hoursKey]?.takeIf { it in Sun.refreshHours } ?: Sun.DEFAULT_HOURS,
            wifiOnly = p[wifiKey] ?: true,
            lockScreen = p[lockKey] ?: false,
            blur = (p[blurKey] ?: 0).coerceIn(0, 100),
            dim = (p[dimKey] ?: 0).coerceIn(0, 100),
            lockBlur = (p[lockBlurKey] ?: 0).coerceIn(0, 100),
            lockDim = (p[lockDimKey] ?: 0).coerceIn(0, 100),
            photoX = p[photoXKey] ?: 0.5f,
            photoY = p[photoYKey] ?: 0.5f,
            photoTime = p[photoTimeKey] ?: 0L,
            folder = p[folderKey],
            folderName = p[folderNameKey],
            folderSkip = p[folderSkipKey] ?: 0,
            shownName = p[shownNameKey],
            shownDay = p[shownDayKey] ?: 0L,
            accent = p[accentKey],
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
            p[modeKey] = after.mode.name
            p[enabledKey] = after.mode == WallpaperMode.SUN
            p[wavelengthKey] = after.wavelength.name
            p[spotKey] = after.spot.name
            p[zoomKey] = after.zoom.coerceIn(Sun.MIN_ZOOM, Sun.MAX_ZOOM)
            p[sourceKey] = after.source.name
            p[hoursKey] = after.hours
            p[wifiKey] = after.wifiOnly
            p[lockKey] = after.lockScreen
            p[blurKey] = after.blur.coerceIn(0, 100)
            p[dimKey] = after.dim.coerceIn(0, 100)
            p[lockBlurKey] = after.lockBlur.coerceIn(0, 100)
            p[lockDimKey] = after.lockDim.coerceIn(0, 100)
            p[photoXKey] = after.photoX.coerceIn(0f, 1f)
            p[photoYKey] = after.photoY.coerceIn(0f, 1f)
            p[photoTimeKey] = after.photoTime
            after.folder?.let { p[folderKey] = it } ?: p.remove(folderKey)
            after.folderName?.let { p[folderNameKey] = it } ?: p.remove(folderNameKey)
            p[folderSkipKey] = after.folderSkip
        }
        schedule(context, after)
        if (!after.enabled) return
        // A new colour or source of the sun needs a new image; the rest only draws again.
        val sunNew = after.mode == WallpaperMode.SUN &&
            (before.mode != WallpaperMode.SUN || before.wavelength != after.wavelength || before.source != after.source || cached(context) == null)
        if (BuildConfig.FULL_EDITION && sunNew) refresh(context) else apply(context)
    }

    /** Takes the picked photo in (a copy, so it stays when the original moves) and shows it. */
    suspend fun setPhoto(context: Context, uri: Uri) {
        withContext(Dispatchers.IO) {
            val target = File(own(context), PHOTO)
            context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: error("Cannot read $uri")
        }
        change(context) { it.copy(mode = WallpaperMode.PHOTO, photoX = 0.5f, photoY = 0.5f, photoTime = System.currentTimeMillis()) }
    }

    /** The picked photo, if there is one. */
    fun photo(context: Context): File? = File(own(context), PHOTO).takeIf { it.exists() }

    /** Remembers the picked folder (and the right to read it after a restart) and shows today's photo from it. */
    suspend fun setFolder(context: Context, tree: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = withContext(Dispatchers.IO) {
            runCatching {
                val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()
        }
        change(context) { it.copy(mode = WallpaperMode.FOLDER, folder = tree.toString(), folderName = name, folderSkip = 0) }
    }

    /** What "About the wallpaper" shows for the picture on the screen now. */
    suspend fun info(context: Context): WallpaperInfo {
        val setup = setup(context).first()
        return when (setup.mode) {
            WallpaperMode.SUN -> {
                val fetched = cached(context)?.takeIf { it.wavelength == setup.wavelength && setup.lastTime > 0 }
                WallpaperInfo(setup.mode, if (fetched != null) setup.lastTime else 0L, null, if (fetched != null) setup.lastSource else "NASA/SDO", fetched == null)
            }
            WallpaperMode.PHOTO -> WallpaperInfo(setup.mode, setup.photoTime, null, null, false)
            WallpaperMode.FOLDER -> WallpaperInfo(setup.mode, 0L, setup.shownName, setup.folderName, false)
            WallpaperMode.OFF -> WallpaperInfo(setup.mode, 0L, null, null, false)
        }
    }

    /**
     * "Next picture": the full edition fetches the sun now, the standard edition goes to the next
     * colour, a folder goes to its next photo. False when nothing new could be shown.
     */
    suspend fun next(context: Context): Boolean {
        val setup = setup(context).first()
        return when (setup.mode) {
            WallpaperMode.SUN -> if (BuildConfig.FULL_EDITION) {
                refresh(context)
            } else {
                val all = SunWavelength.entries
                change(context) { it.copy(wavelength = all[(all.indexOf(it.wavelength) + 1) % all.size]) }
                true
            }
            WallpaperMode.FOLDER -> {
                change(context) { it.copy(folderSkip = it.folderSkip + 1) }
                true
            }
            else -> false
        }
    }

    /** A folder shows another photo each day: when the day changed since the last one, the next one is set. */
    suspend fun catchUp(context: Context) {
        val setup = setup(context).first()
        if (setup.mode == WallpaperMode.FOLDER && setup.shownDay != LocalDate.now().toEpochDay()) runCatching { apply(context) }
    }

    /** The job is there when it should be, after an update or a restore. */
    suspend fun ensureScheduled(context: Context) {
        runCatching { schedule(context, setup(context).first()) }
    }

    private fun schedule(context: Context, setup: SunSetup) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val builder = JobInfo.Builder(JOB_ID, ComponentName(context, SunJob::class.java)).setPersisted(true)
        val wanted = when {
            // The sun is fetched every few hours (full edition, which has internet).
            setup.mode == WallpaperMode.SUN && BuildConfig.FULL_EDITION -> {
                val period = setup.hours * HOUR_MS
                builder.setPeriodic(period, minOf(period / 2, FLEX_MS))
                    .setRequiredNetworkType(if (setup.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                    .build()
            }
            // A folder looks a few times a day whether the day changed; no internet needed.
            setup.mode == WallpaperMode.FOLDER -> builder.setPeriodic(FOLDER_MS, FLEX_MS).setRequiresBatteryNotLow(true).build()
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
     * Fetches the newest image (full edition) and sets the wallpaper. Without internet, or when
     * fetching fails, the last image or the one that comes with Perihel is used.
     */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val setup = setup(context).first()
        if (setup.mode != WallpaperMode.SUN) {
            if (setup.enabled) apply(context)
            return@withContext true
        }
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

    /**
     * Draws the picture with the current setup and sets it as the wallpaper of the home screen
     * (and the lock screen when asked), with the blur and dim baked in. The sharp picture is kept
     * for "show the wallpaper sharp", and its main colour for the launcher's colours.
     */
    suspend fun apply(context: Context) = withContext(Dispatchers.Default) {
        val setup = setup(context).first()
        if (!setup.enabled) return@withContext
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val short = minOf(bounds.width(), bounds.height())
        val long = maxOf(bounds.width(), bounds.height())
        val sideways = landscape
        val shown = if (setup.mode == WallpaperMode.FOLDER) folderPhoto(context, setup) else null
        val base = (if (sideways) base(context, setup, long, short, shown) else base(context, setup, short, long, shown))
            ?: return@withContext
        val home = soften(base, setup.blur, setup.dim)
        val manager = WallpaperManager.getInstance(context)
        manager.setBitmap(home, null, true, WallpaperManager.FLAG_SYSTEM)
        // The lock screen gets the upright picture: phones show it upright.
        if (setup.lockScreen) {
            val upright = if (sideways) base(context, setup, short, long, shown) ?: base else base
            val lock = soften(upright, setup.lockBlur, setup.lockDim)
            manager.setBitmap(lock, null, true, WallpaperManager.FLAG_LOCK)
            if (lock !== home && lock !== base) lock.recycle()
            if (upright !== base) upright.recycle()
        }
        val sharp = File(own(context), SHARP)
        withContext(Dispatchers.IO) {
            if (home !== base) sharp.outputStream().use { base.compress(Bitmap.CompressFormat.JPEG, 92, it) } else sharp.delete()
        }
        val accent = mainColour(base)
        context.wallpaperDataStore.edit { p ->
            accent?.let { p[accentKey] = it } ?: p.remove(accentKey)
            if (setup.mode == WallpaperMode.FOLDER) {
                shown?.name?.let { p[shownNameKey] = it } ?: p.remove(shownNameKey)
                p[shownDayKey] = LocalDate.now().toEpochDay()
            }
        }
        if (home !== base) home.recycle()
        base.recycle()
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

    /** The picture as the home screen shows it, at [width] by [height] pixels, for the preview in the settings. */
    fun render(context: Context, setup: SunSetup, width: Int, height: Int, lock: Boolean = false): Bitmap {
        val shown = if (setup.mode == WallpaperMode.FOLDER) folderPhoto(context, setup) else null
        val base = base(context, setup, width, height, shown) ?: return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val out = if (lock) soften(base, setup.lockBlur, setup.lockDim) else soften(base, setup.blur, setup.dim)
        if (out !== base) base.recycle()
        return out
    }

    /** The sharp picture for [setup], or null when there is none (no photo picked, an empty folder). */
    private fun base(context: Context, setup: SunSetup, width: Int, height: Int, shown: FolderPhoto?): Bitmap? = when (setup.mode) {
        WallpaperMode.SUN, WallpaperMode.OFF -> renderSun(context, setup, width, height)
        WallpaperMode.PHOTO -> photo(context)?.let { fill(ImageDecoder.createSource(it), width, height, setup.photoX, setup.photoY) }
        WallpaperMode.FOLDER -> shown?.let { fill(ImageDecoder.createSource(context.contentResolver, it.uri), width, height, 0.5f, 0.5f) }
    }

    /** A photo cut to fill [width] by [height], around the chosen centre; decoded no bigger than needed. */
    private fun fill(source: ImageDecoder.Source, width: Int, height: Int, centerX: Float, centerY: Float): Bitmap? = runCatching {
        var crop: io.github.perihellauncher.core.Crop? = null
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
    private fun folderPhoto(context: Context, setup: SunSetup): FolderPhoto? = runCatching {
        val tree = Uri.parse(setup.folder ?: return null)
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
        photos.getOrNull(Backdrop.folderIndex(LocalDate.now().toEpochDay(), setup.folderSkip, photos.size))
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
    private fun renderSun(context: Context, setup: SunSetup, width: Int, height: Int): Bitmap {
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

    /** Where the photo and the sharp picture are kept. */
    private fun own(context: Context) = File(context.filesDir, "wallpaper").apply { mkdirs() }
    private const val PHOTO = "photo.img"
    private const val SHARP = "sharp.jpg"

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
    private const val FOLDER_MS = 3 * HOUR_MS
}

/** Fetches a fresh sun when Android's job scheduler says it is time (full edition). */
class SunJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    // The job only runs in the full edition, whose manifest asks for ACCESS_NETWORK_STATE.
    @SuppressLint("MissingPermission")
    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            val setup = SunWallpaper.setup(applicationContext).first()
            if (setup.mode == WallpaperMode.FOLDER) {
                SunWallpaper.catchUp(applicationContext)
                jobFinished(params, false)
                return@launch
            }
            // "Only on Wi-Fi" holds even when the job is started by hand.
            val wifiOnly = setup.wifiOnly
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
