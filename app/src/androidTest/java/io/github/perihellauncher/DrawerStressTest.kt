// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards against a bug known from other launchers, where the app drawer turned invisible after a few
 * openings: opens and closes the drawer many times, by button and by swipe, and
 * checks every time that the apps are really on screen.
 *
 * Run on the emulator or the S25: ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class DrawerStressTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun drawerStaysVisibleAfterManyOpenings() {
        repeat(REPEATS) { round ->
            if (round % 2 == 0) {
                rule.onNodeWithTag("dock_drawer_button").performClick()
            } else {
                rule.onNodeWithTag("pager").performTouchInput { swipeLeft() }
            }
            rule.waitForIdle()
            rule.waitUntil(LOAD_TIMEOUT_MS) {
                rule.onAllNodesWithTag("app_tile").fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("drawer_grid").assertIsDisplayed()
            rule.onAllNodesWithTag("app_tile")[0].assertIsDisplayed()

            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            rule.onNodeWithTag("drawer_grid").assertIsNotDisplayed()
            rule.onNodeWithTag("center_screen").assertIsDisplayed()
        }
    }

    private companion object {
        const val REPEATS = 100
        const val LOAD_TIMEOUT_MS = 10_000L
    }
}
