// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

/**
 * The bridge to the full edition's accessibility service, which is the only way for an app
 * to lock the screen while keeping fingerprint unlock. The service fills in [locker] while
 * it runs; in the standard edition it stays empty.
 */
object ScreenLock {
    @Volatile
    var locker: (() -> Boolean)? = null

    /** Locks the screen; false when the service is not running. */
    fun lock(): Boolean = locker?.invoke() == true

    val available: Boolean get() = locker != null
}
