// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher

import io.github.perihellauncher.widget.WidgetBinder
import io.github.perihellauncher.widget.Widgets
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.perihellauncher.data.AutoBackup
import io.github.perihellauncher.data.OptionsStore
import io.github.perihellauncher.wallpaper.SunWallpaper
import io.github.perihellauncher.data.ScreenPositions
import kotlinx.coroutines.launch
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.perihellauncher.ui.LauncherRoot
import io.github.perihellauncher.ui.LauncherViewModel
import io.github.perihellauncher.ui.theme.PerihelTheme
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var widgetBinder: WidgetBinder
    private val homePressed = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        // Light (white) status and navigation bar icons over the wallpaper.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Before the first frame, so the arrangement of the right screen position shows at once.
        ScreenPositions.update(resources.configuration)
        super.onCreate(savedInstanceState)
        widgetBinder = WidgetBinder(this)
        lifecycleScope.launch {
            AutoBackup.ensureScheduled(this@MainActivity)
            SunWallpaper.ensureScheduled(this@MainActivity)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                OptionsStore(this@MainActivity).allowRotation.collect { allowed ->
                    requestedOrientation = if (allowed) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }
        setContent {
            PerihelTheme {
                LauncherRoot(viewModel = viewModel, homePressed = homePressed, onBlur = ::blurWallpaper, widgetBinder = widgetBinder)
            }
        }
    }

    /**
     * Blurs the wallpaper behind Perihel by [radius] pixels (0 = sharp), for the drawer,
     * folders and search. Some phones turn window blur off (battery saver, some settings);
     * then the wallpaper simply stays sharp.
     */
    private fun blurWallpaper(radius: Int) {
        val wanted = if (windowManager.isCrossWindowBlurEnabled) radius.coerceAtLeast(0) else 0
        val current = window.attributes
        val hasFlag = current.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0
        if (wanted == current.blurBehindRadius && hasFlag == (wanted > 0)) return
        // A fresh copy: handing the window its own attributes object back is not seen as a
        // change, and the blur would only show up at the next relayout (such as the keyboard).
        val params = WindowManager.LayoutParams().apply { copyFrom(current) }
        if (wanted > 0) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        params.blurBehindRadius = wanted
        window.attributes = params
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ScreenPositions.update(newConfig)
    }


    override fun onStart() {
        super.onStart()
        // Widgets update only while the launcher can be seen.
        runCatching { Widgets.host(this).startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { Widgets.host(this).stopListening() }
    }

    /** The setup screen of a widget answers here (the widget host only offers this older way). */
    @Deprecated("Widget setup screens only report back through onActivityResult")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgetBinder.onActivityResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }

    /** The home button while the launcher is already open arrives here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePressed.tryEmit(Unit)
        }
    }
}
