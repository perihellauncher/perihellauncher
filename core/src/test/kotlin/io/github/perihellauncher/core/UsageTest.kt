// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UsageTest {
    private fun app(name: String) = AppEntry(AppKey(name, "$name.Main", 0), name)

    private val a = app("Alpha")
    private val b = app("Beta")
    private val c = app("Gamma")

    @Test
    fun mostUsedFirstAndUnusedLeftOut() {
        val usage = UsageCounts().withLaunch(b.key).withLaunch(b.key).withLaunch(a.key)
        assertEquals(listOf(b, a), usage.top(listOf(a, b, c), 12))
    }

    @Test
    fun uninstalledAppsAreSkipped() {
        val usage = UsageCounts().withLaunch(c.key).withLaunch(a.key)
        assertEquals(listOf(a), usage.top(listOf(a, b), 12))
    }

    @Test
    fun oldLaunchesFade() {
        var usage = UsageCounts().withLaunch(a.key)
        repeat(UsageCounts.DECAY_AT) { usage = usage.withLaunch(b.key) }
        assertTrue(usage.counts.values.sum() <= UsageCounts.DECAY_AT)
        assertEquals(listOf(b), usage.top(listOf(a, b), 12))
    }

    @Test
    fun roundTripAndGarbage() {
        val usage = UsageCounts().withLaunch(a.key).withLaunch(b.key).withLaunch(b.key)
        assertEquals(usage, UsageCounts.parse(usage.serialize()))
        assertEquals(UsageCounts(), UsageCounts.parse("nonsense\n\tx\nfoo/bar#1\t-3"))
    }
}
