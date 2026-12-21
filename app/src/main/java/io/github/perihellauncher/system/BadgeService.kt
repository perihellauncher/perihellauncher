// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.system

import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An app in a profile, as notifications name it. */
data class BadgeKey(val packageName: String, val user: UserHandle)

/** The number of notifications per app, kept by [BadgeService] while it runs. */
object Badges {
    private val _counts = MutableStateFlow<Map<BadgeKey, Int>>(emptyMap())
    val counts: StateFlow<Map<BadgeKey, Int>> = _counts.asStateFlow()

    internal fun set(counts: Map<BadgeKey, Int>) {
        _counts.value = counts
    }

    /** True when the user gave Perihel access to notifications. */
    fun hasAccess(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        val me = ComponentName(context, BadgeService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}

/**
 * Reads which apps have notifications, to show badges on their icons. Only counts are
 * kept, never the content, and only in memory. Android starts this service once the
 * user allows "notification access" for Perihel.
 */
class BadgeService : NotificationListenerService() {
    override fun onListenerConnected() = refresh()

    override fun onListenerDisconnected() = Badges.set(emptyMap())

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = refresh()

    private fun refresh() {
        val active = try {
            activeNotifications.orEmpty()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot read notifications", e)
            return
        }
        val ranking = currentRanking
        val counts = mutableMapOf<BadgeKey, Int>()
        val wanted = Ranking()
        for (sbn in active) {
            // Group summaries repeat their children, and ongoing ones (music, navigation) are no news.
            if (sbn.notification.group != null && (sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) continue
            if (sbn.isOngoing) continue
            if (ranking != null && ranking.getRanking(sbn.key, wanted) && !wanted.canShowBadge()) continue
            val key = BadgeKey(sbn.packageName, sbn.user)
            val number = sbn.notification.number.takeIf { it > 0 } ?: 1
            counts[key] = (counts[key] ?: 0) + number
        }
        Badges.set(counts)
    }

    private companion object {
        const val TAG = "PerihelBadges"
    }
}
