// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher

import androidx.compose.ui.test.assertIsDisplayed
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
                // Swipe on the open middle screen, left of the dock, like a thumb would.
                rule.onNodeWithTag("pager").performTouchInput {
                    swipeLeft(startX = left + width * 0.7f, endX = left + width * 0.05f)
                }
            }
            rule.waitForIdle()
            rule.waitUntil(LOAD_TIMEOUT_MS) {
                rule.onAllNodesWithTag("app_tile").fetchSemanticsNodes().isNotEmpty()
            }
            check(displayedCount("drawer_grid") >= 1) { "Drawer not on screen in round $round" }
            rule.onAllNodesWithTag("app_tile")[0].assertIsDisplayed()

            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            check(displayedCount("drawer_grid") == 0) { "Drawer still on screen in round $round" }
            rule.onNodeWithTag("center_screen").assertIsDisplayed()
        }
    }

    /** Tabs next to the one on screen are composed too, so count only the grids really shown. */
    private fun displayedCount(tag: String): Int {
        val nodes = rule.onAllNodesWithTag(tag)
        return (0 until nodes.fetchSemanticsNodes().size).count { i ->
            runCatching { nodes[i].assertIsDisplayed() }.isSuccess
        }
    }

    private companion object {
        const val REPEATS = 100
        const val LOAD_TIMEOUT_MS = 10_000L
    }
}
