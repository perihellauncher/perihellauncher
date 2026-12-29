// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

/**
 * How a widget asks before a tap reaches it, for switches you don't want to hit by accident.
 * [OFF] lets every tap through, as usual.
 */
enum class WidgetConfirm(val code: String) {
    OFF("off"),

    /** The tap shows a ring on that spot; hold it for [HOLD_MS]. */
    HOLD("hold"),

    /** A bar over the widget, slid to the end. */
    SLIDE("slide"),

    /** A question with Yes and No. */
    ASK("ask"),

    /** Fingerprint or face, with the screen lock as the way back. */
    BIOMETRIC("bio");

    companion object {
        /** How long the ring is held. */
        const val HOLD_MS = 1_000L

        /** How long a widget stays open after a confirmation or its last tap. */
        const val OPEN_MS = 5_000L

        /** How long the ring or the bar waits for you before it goes away. */
        const val ASK_MS = 4_000L

        fun parse(code: String?): WidgetConfirm? = entries.firstOrNull { it.code == code }
    }
}
