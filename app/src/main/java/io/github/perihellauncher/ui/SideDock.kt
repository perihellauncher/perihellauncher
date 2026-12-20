// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.data.LoadedApp

/**
 * The vertical dock against the right edge, as in Lynx: the dock apps from top to
 * bottom and a nine-dot button at the bottom that opens the app drawer.
 */
@Composable
fun SideDock(
    apps: List<LoadedApp>,
    onLaunch: (LoadedApp) -> Unit,
    actionsFor: (LoadedApp) -> List<IconAction>,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockDescription = stringResource(R.string.dock)
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = DOCK_ALPHA),
        modifier = modifier
            .testTag("dock")
            .semantics { contentDescription = dockDescription },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // Scrolls only when the screen is too short, e.g. in landscape.
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        ) {
            apps.forEach { app ->
                AppIcon(app = app, onClick = { onLaunch(app) }, actions = { actionsFor(app) })
            }
            val drawerLabel = stringResource(R.string.open_app_drawer)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .size(52.dp)
                    .testTag("dock_drawer_button")
                    .semantics { contentDescription = drawerLabel }
                    .clickable(onClick = onOpenDrawer),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

private const val DOCK_ALPHA = 0.88f
