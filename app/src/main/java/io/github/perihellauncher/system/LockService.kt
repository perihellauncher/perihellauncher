// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Locks the screen for a screen gesture, like the power button, so fingerprint unlock keeps
 * working. It reads nothing on the screen and gets no events. Only the full edition declares
 * it, because Play Protect warns about accessibility services in apps from outside the Play Store.
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        ScreenLock.locker = { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        ScreenLock.locker = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ScreenLock.locker = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
