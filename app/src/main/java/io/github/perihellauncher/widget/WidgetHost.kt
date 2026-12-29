// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.os.UserHandle
import android.os.UserManager
import android.view.MotionEvent
import android.view.ViewConfiguration
import io.github.perihellauncher.core.WidgetConfirm
import io.github.perihellauncher.core.WidgetKind
import kotlin.math.abs

/**
 * Perihel's link to the widgets of other apps: one [AppWidgetHost] for the whole app, which
 * listens while the launcher is on screen.
 */
object Widgets {
    internal const val HOST_ID = 0x5045

    @Volatile private var host: PerihelWidgetHost? = null

    fun host(context: Context): AppWidgetHost =
        host ?: synchronized(this) { host ?: PerihelWidgetHost(context.applicationContext).also { host = it } }

    fun manager(context: Context): AppWidgetManager = AppWidgetManager.getInstance(context)

    /** The provider info of a placed widget, or null when the widget is gone (app removed, restored backup). */
    fun info(context: Context, kind: WidgetKind.System): AppWidgetProviderInfo? =
        manager(context).getAppWidgetInfo(kind.widgetId)

    /** Every widget the apps on the phone offer, in the personal and the work profile. */
    fun providers(context: Context): List<AppWidgetProviderInfo> {
        val users = context.getSystemService(UserManager::class.java).userProfiles
        return users.flatMap { user -> runCatching { manager(context).getInstalledProvidersForProfile(user) }.getOrDefault(emptyList()) }
    }

    /** The widget [kind] was made from, when its app is still on the phone; also for a widget whose id is gone. */
    fun providerOf(context: Context, kind: WidgetKind.System): AppWidgetProviderInfo? =
        providers(context).firstOrNull { flatten(it.provider) == kind.provider && serialOf(context, it.profile) == kind.userSerial }

    /** True when the widget must be set up before it can be placed. */
    fun needsSetup(info: AppWidgetProviderInfo): Boolean =
        info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0

    fun serialOf(context: Context, user: UserHandle): Long =
        context.getSystemService(UserManager::class.java).getSerialNumberForUser(user)

    fun flatten(provider: ComponentName): String = provider.flattenToString()

    /** Frees widget ids that no page uses any more, such as from an add that was cancelled. */
    fun releaseUnused(context: Context, used: Set<Int>) {
        val h = host(context)
        h.appWidgetIds.filter { it !in used }.forEach { h.deleteAppWidgetId(it) }
    }
}

private class PerihelWidgetHost(context: Context) : AppWidgetHost(context, Widgets.HOST_ID) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        PerihelWidgetView(context)
}

/**
 * A widget on screen. The widget gets every touch as usual, except a long press: moving the
 * finger after it reports the drag ([onDragMove], [onDragEnd]) instead of passing it to the
 * widget, and letting go without moving opens Perihel's menu for it ([onLongPress]). The menu
 * waits for the finger to lift, because a menu window would take the touch away.
 *
 * A [locked] widget gets no touch at all until it is confirmed: a tap asks [onConfirmNeeded],
 * and [open] then sends that tap on to the same spot and lets touches through for a while.
 * The long press, the drag and the swipe of a stack stay Perihel's, as always.
 */
class PerihelWidgetView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: (() -> Unit)? = null
    var onDragMove: ((rawX: Float, rawY: Float) -> Unit)? = null
    var onDragEnd: ((dropped: Boolean) -> Unit)? = null

    /**
     * In a stack: a swipe along this axis goes to the next or previous widget ([onSwipe] gets
     * true for forward: up or left) instead of reaching the widget. Null outside a stack.
     */
    var swipeVertical: Boolean? = null
    var onSwipe: ((forward: Boolean) -> Unit)? = null
    private var swiping = false

    var locked = false
    var onConfirmNeeded: ((x: Float, y: Float) -> Unit)? = null
    private var openUntil = 0L
    private var replaying = false
    private var wandered = false
    private val shut: Boolean get() = locked && !replaying && SystemClock.uptimeMillis() >= openUntil

    /** After a confirmation: the tap at [x], [y] reaches the widget, and it stays open a while. */
    fun open(x: Float, y: Float) {
        openUntil = SystemClock.uptimeMillis() + WidgetConfirm.OPEN_MS
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        replaying = true
        val time = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(time, time + 1, MotionEvent.ACTION_UP, x, y, 0)
        try {
            dispatchTouchEvent(down)
            dispatchTouchEvent(up)
        } finally {
            down.recycle()
            up.recycle()
            replaying = false
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private var dragging = false
    private val longPress = Runnable {
        longPressed = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        // Keep the pagers around the widget from taking the drag as a page swipe.
        parent?.requestDisallowInterceptTouchEvent(true)
        // From the next event on, onInterceptTouchEvent takes the touch, and the widget
        // itself gets a cancel.
    }
    private var lastSeen = -1L to -1

    // In a stack the swipe must stay ours, also over a part of the widget that asks its parents
    // not to look (a list, a button): the request still goes on to the pages around it.
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (swipeVertical != null) parent?.requestDisallowInterceptTouchEvent(disallowIntercept) else super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        watch(ev)
        // A shut widget's children see nothing, not even the first touch.
        return longPressed || swiping || shut
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        watch(ev)
        // Keep the touch even when no part of the widget takes it, to see a long press.
        return super.onTouchEvent(ev) || longPressed || swiping || ev.actionMasked == MotionEvent.ACTION_DOWN
    }

    private fun watch(ev: MotionEvent) {
        // An event can pass both onInterceptTouchEvent and onTouchEvent; count it once.
        val id = ev.eventTime to ev.actionMasked
        if (id == lastSeen && ev.actionMasked != MotionEvent.ACTION_MOVE) return
        lastSeen = id
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(longPress)
                downX = ev.rawX
                downY = ev.rawY
                longPressed = false
                dragging = false
                swiping = false
                wandered = false
                handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = abs(ev.rawX - downX) > slop || abs(ev.rawY - downY) > slop
                if (!longPressed && moved) handler.removeCallbacks(longPress)
                if (moved) wandered = true
                val vertical = swipeVertical
                if (vertical != null && !longPressed && !swiping) {
                    val along = abs(if (vertical) ev.rawY - downY else ev.rawX - downX)
                    val across = abs(if (vertical) ev.rawX - downX else ev.rawY - downY)
                    // Claimed early, before the pages around it would start to move (they wait
                    // for a full slop), so a calm swipe works as well as a quick one.
                    if (along > slop / 2f && along > across) parent?.requestDisallowInterceptTouchEvent(true)
                    if (along > slop && along > across) {
                        // From now on the swipe is ours: the widget gets a cancel, the pagers nothing.
                        swiping = true
                        handler.removeCallbacks(longPress)
                    }
                }
                if (longPressed && (dragging || abs(ev.rawX - downX) > slop * 2 || abs(ev.rawY - downY) > slop * 2)) {
                    dragging = true
                    onDragMove?.invoke(ev.rawX, ev.rawY)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                if (swiping && ev.actionMasked == MotionEvent.ACTION_UP) {
                    val delta = if (swipeVertical == true) ev.rawY - downY else ev.rawX - downX
                    onSwipe?.invoke(delta < 0)
                }
                swiping = false
                if (dragging) {
                    onDragEnd?.invoke(ev.actionMasked == MotionEvent.ACTION_UP)
                } else if (longPressed && ev.actionMasked == MotionEvent.ACTION_UP) {
                    onLongPress?.invoke()
                } else if (ev.actionMasked == MotionEvent.ACTION_UP && !wandered && !replaying) {
                    if (shut) {
                        onConfirmNeeded?.invoke(ev.x, ev.y)
                    } else if (locked) {
                        // Every tap while open keeps it open a little longer.
                        openUntil = SystemClock.uptimeMillis() + WidgetConfirm.OPEN_MS
                    }
                }
                dragging = false
                if (ev.actionMasked == MotionEvent.ACTION_CANCEL) longPressed = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> handler.removeCallbacks(longPress)
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPress)
        super.onDetachedFromWindow()
    }
}
