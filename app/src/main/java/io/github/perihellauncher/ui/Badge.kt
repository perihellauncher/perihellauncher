// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.perihellauncher.data.BadgeCorner
import io.github.perihellauncher.data.BadgeOptions
import io.github.perihellauncher.data.BadgeStyle
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.system.BadgeKey

/** The badge options and the notification count per app, for every icon on screen. */
data class BadgeState(val options: BadgeOptions = BadgeOptions(), val counts: Map<BadgeKey, Int> = emptyMap()) {
    fun countFor(app: LoadedApp): Int =
        if (!options.enabled) 0 else counts[BadgeKey(app.component.packageName, app.user)] ?: 0
}

val LocalBadges = compositionLocalOf { BadgeState() }

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * An app's icon with its notification badge in the chosen corner. Apps of a paused
 * work profile are shown grey.
 */
@Composable
fun AppIconImage(app: LoadedApp, size: Dp, modifier: Modifier = Modifier) {
    val badges = LocalBadges.current
    val count = badges.countFor(app)
    Box(modifier.size(size)) {
        Image(
            bitmap = app.icon,
            contentDescription = null,
            colorFilter = if (app.paused) grayscale else null,
            modifier = Modifier.size(size).alpha(if (app.paused) PAUSED_ALPHA else 1f),
        )
        if (count > 0) {
            val alignment = when (badges.options.corner) {
                BadgeCorner.TOP_END -> Alignment.TopEnd
                BadgeCorner.TOP_START -> Alignment.TopStart
                BadgeCorner.BOTTOM_END -> Alignment.BottomEnd
                BadgeCorner.BOTTOM_START -> Alignment.BottomStart
            }
            NotificationBadge(
                count = count,
                style = badges.options.style,
                modifier = Modifier.align(alignment).testTag("badge"),
            )
        }
    }
}

@Composable
private fun NotificationBadge(count: Int, style: BadgeStyle, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.error
    when (style) {
        BadgeStyle.DOT -> Box(modifier.size(12.dp).background(color, CircleShape))
        BadgeStyle.COUNT -> Text(
            text = if (count > MAX_SHOWN) "$MAX_SHOWN+" else count.toString(),
            color = MaterialTheme.colorScheme.onError,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = modifier
                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                .background(color, CircleShape)
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private const val PAUSED_ALPHA = 0.5f
private const val MAX_SHOWN = 99
