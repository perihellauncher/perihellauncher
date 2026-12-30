// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import androidx.compose.ui.res.pluralStringResource
import io.github.perihellauncher.core.DrawerGrid
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.ui.GridEditorDialog
import io.github.perihellauncher.ui.GridChoice
import io.github.perihellauncher.ui.PositionChoices
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.ScreenPositions
import androidx.compose.ui.platform.LocalConfiguration
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.perihellauncher.MainActivity
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.data.PhoneSearch
import io.github.perihellauncher.core.LeftPart
import io.github.perihellauncher.core.LeftPartSetting
import io.github.perihellauncher.ai.AiSorter
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.ScreenGesture
import io.github.perihellauncher.core.DrawerTab
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import io.github.perihellauncher.data.AutoBackup
import io.github.perihellauncher.data.AutoBackupConfig
import io.github.perihellauncher.data.Backup
import io.github.perihellauncher.wallpaper.SunSetup
import io.github.perihellauncher.wallpaper.SunWallpaper
import io.github.perihellauncher.data.BackupFile
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import io.github.perihellauncher.core.AppCategory
import io.github.perihellauncher.data.BadgeCorner
import io.github.perihellauncher.data.BadgeStyle
import io.github.perihellauncher.data.ThemeMode
import io.github.perihellauncher.data.ScrubFocus
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.system.Badges
import io.github.perihellauncher.system.SystemActions
import io.github.perihellauncher.ui.NameDialog
import io.github.perihellauncher.ui.theme.PerihelTheme

/**
 * Behind the Perihel icon. Tapped inside Perihel, it shows the settings: the
 * default home app, the drawer tabs and options, and hidden apps. Tapped in any
 * other launcher, it just opens Perihel itself.
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (!intent.getBooleanExtra(EXTRA_FROM_PERIHEL, false)) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        setContent {
            PerihelTheme {
                SettingsRoot()
            }
        }
    }

    companion object {
        /** Set when Perihel opens this screen from its own icon. */
        const val EXTRA_FROM_PERIHEL = "io.github.perihellauncher.extra.FROM_PERIHEL"

        fun intent(context: Context): Intent =
            Intent(context, SettingsActivity::class.java)
                .putExtra(EXTRA_FROM_PERIHEL, true)
                // Reuse a settings screen that is still open instead of stacking a second one.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

/** Which settings page is open: main, tabs, tab:<id> or hidden. */
private object Screen {
    const val MAIN = "main"
    const val TABS = "tabs"
    const val HIDDEN = "hidden"
    const val ICONS = "icons"
    const val FONTS = "fonts"
    const val SUN = "sun"
    const val TAB_PREFIX = "tab:"
}

@Composable
private fun SettingsRoot(viewModel: SettingsViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    BackHandler(enabled = screen != Screen.MAIN) {
        screen = if (screen.startsWith(Screen.TAB_PREFIX)) Screen.TABS else Screen.MAIN
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.systemBarsPadding()) {
            when {
                screen == Screen.TABS -> TabsScreen(
                    viewModel = viewModel,
                    onBack = { screen = Screen.MAIN },
                    onOpenTab = { screen = Screen.TAB_PREFIX + it },
                )
                screen == Screen.HIDDEN -> HiddenAppsScreen(viewModel, onBack = { screen = Screen.MAIN })
                screen == Screen.ICONS -> IconsScreen(viewModel, onBack = { screen = Screen.MAIN })
                screen == Screen.FONTS -> FontsScreen(viewModel, onBack = { screen = Screen.MAIN })
                screen == Screen.SUN -> SunScreen(onBack = { screen = Screen.MAIN })
                screen.startsWith(Screen.TAB_PREFIX) -> TabAppsScreen(
                    viewModel = viewModel,
                    tabId = screen.removePrefix(Screen.TAB_PREFIX),
                    onBack = { screen = Screen.TABS },
                )
                else -> MainScreen(
                    viewModel = viewModel,
                    onOpenTabs = { screen = Screen.TABS },
                    onOpenHidden = { screen = Screen.HIDDEN },
                    onOpenIcons = { screen = Screen.ICONS },
                    onOpenFonts = { screen = Screen.FONTS },
                    onOpenSun = { screen = Screen.SUN },
                )
            }
        }
    }
}

@Composable
private fun MainScreen(
    viewModel: SettingsViewModel,
    onOpenTabs: () -> Unit,
    onOpenHidden: () -> Unit,
    onOpenIcons: () -> Unit,
    onOpenFonts: () -> Unit,
    onOpenSun: () -> Unit,
) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(SystemActions.isDefaultHome(context)) }
    // Checked again when coming back from the system settings.
    LifecycleResumeEffect(Unit) {
        isDefault = SystemActions.isDefaultHome(context)
        onPauseOrDispose { }
    }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val config by viewModel.config.collectAsStateWithLifecycle()
    val showUnsorted by viewModel.showUnsorted.collectAsStateWithLifecycle()
    val showAll by viewModel.showAll.collectAsStateWithLifecycle()
    val openOnLast by viewModel.openOnLastTab.collectAsStateWithLifecycle()
    val scrollHaptics by viewModel.scrollHaptics.collectAsStateWithLifecycle()
    val drawerReachable by viewModel.drawerReachable.collectAsStateWithLifecycle()
    val scrubFocus by viewModel.scrubFocus.collectAsStateWithLifecycle()
    val drawerFoldersLocked by viewModel.drawerFoldersLocked.collectAsStateWithLifecycle()
    val grid by viewModel.desktopGrid.collectAsStateWithLifecycle()
    val drawerColumns by viewModel.drawerColumns.collectAsStateWithLifecycle()
    val dockSlots by viewModel.dockSlots.collectAsStateWithLifecycle()
    val desktopGrids by viewModel.desktopGrids.collectAsStateWithLifecycle()
    val drawerColumnsAll by viewModel.drawerColumnsAll.collectAsStateWithLifecycle()
    val dockSlotsAll by viewModel.dockSlotsAll.collectAsStateWithLifecycle()
    // The grid editor opens on the position the phone is held in now.
    val position = ScreenPositions.of(LocalConfiguration.current)
    val dockEndless by viewModel.dockEndless.collectAsStateWithLifecycle()
    val desktopEndless by viewModel.desktopEndless.collectAsStateWithLifecycle()
    val dockLeft by viewModel.dockLeft.collectAsStateWithLifecycle()
    val mirrored by viewModel.mirrored.collectAsStateWithLifecycle()
    val backupScope = rememberCoroutineScope()
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    val backupSaved = stringResource(R.string.backup_saved)
    val backupFailed = stringResource(R.string.backup_failed)
    val restored = stringResource(R.string.backup_restored)
    val restoreFailed = stringResource(R.string.backup_restore_failed)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            backupScope.launch {
                val ok = runCatching { Backup.export(context, uri) }.isSuccess
                Toast.makeText(context, if (ok) backupSaved else backupFailed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreFrom = uri
    }
    val autoBackup by remember { AutoBackup.config(context) }.collectAsStateWithLifecycle(AutoBackupConfig())
    var autoBackupOpen by remember { mutableStateOf(false) }
    var restoreList by remember { mutableStateOf<List<BackupFile>?>(null) }
    val restoreTypes = arrayOf("application/json", "application/octet-stream", "text/plain")
    if (autoBackupOpen) AutoBackupDialog(autoBackup) { autoBackupOpen = false }
    restoreList?.let { files ->
        RestoreListDialog(
            files = files,
            onPick = {
                restoreList = null
                restoreFrom = it.uri
            },
            onOther = {
                restoreList = null
                importLauncher.launch(restoreTypes)
            },
            onDismiss = { restoreList = null },
        )
    }
    restoreFrom?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreFrom = null },
            title = { Text(stringResource(R.string.backup_restore)) },
            text = { Text(stringResource(R.string.backup_restore_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        restoreFrom = null
                        backupScope.launch {
                            val ok = runCatching { Backup.restore(context, uri) }.isSuccess
                            Toast.makeText(context, if (ok) restored else restoreFailed, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.testTag("backup_restore_confirm"),
                ) { Text(stringResource(R.string.backup_restore_replace)) }
            },
            dismissButton = { TextButton(onClick = { restoreFrom = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val gestureDots by viewModel.gestureDots.collectAsStateWithLifecycle()
    val screenGestures by viewModel.screenGestures.collectAsStateWithLifecycle()
    val dockSwipe by viewModel.dockSwipe.collectAsStateWithLifecycle()
    val layoutLocked by viewModel.layoutLocked.collectAsStateWithLifecycle()
    val widgetOverlap by viewModel.widgetOverlap.collectAsStateWithLifecycle()
    val allowRotation by viewModel.allowRotation.collectAsStateWithLifecycle()
    val widgetLockBadge by viewModel.widgetLockBadge.collectAsStateWithLifecycle()
    val allApps by viewModel.apps.collectAsStateWithLifecycle()
    var editingScreenGesture by remember { mutableStateOf<ScreenGesture?>(null) }
    var editingDockSwipe by remember { mutableStateOf(false) }
    var editingGrid by remember { mutableStateOf<GridKind?>(null) }
    val sources by viewModel.searchSources.collectAsStateWithLifecycle()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val leftSetup by viewModel.leftSetup.collectAsStateWithLifecycle()
    val iconPacks by viewModel.iconPacks.collectAsStateWithLifecycle()
    val iconPack by viewModel.iconPack.collectAsStateWithLifecycle()
    var choosingIconPack by remember { mutableStateOf(false) }
    if (choosingIconPack) {
        IconPackDialog(
            packs = iconPacks,
            selected = iconPack,
            // The dialog stays open on a pick, so the new icons show behind it; OK closes it.
            onPick = viewModel::setIconPack,
            onDismiss = { choosingIconPack = false },
        )
    }
    var badgeAccess by remember { mutableStateOf(Badges.hasAccess(context)) }
    LifecycleResumeEffect(Unit) {
        badgeAccess = Badges.hasAccess(context)
        onPauseOrDispose { }
    }
    // A source that needs a permission is only turned on once Android grants it.
    val deniedText = stringResource(R.string.permission_denied)
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchContacts(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    val messagesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchMessages(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) viewModel.setSearchCalendar(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    // Photos, videos and music are asked for together; any one of them is enough to start.
    val filesPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it } || PhoneSearch.filePermissions().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) viewModel.setSearchFiles(true) else Toast.makeText(context, deniedText, Toast.LENGTH_LONG).show()
    }
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    when (editingGrid) {
        GridKind.DESKTOP -> GridEditorDialog(
            title = stringResource(R.string.grid_desktops),
            initial = grid,
            columnRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_COLUMNS,
            rowRange = DesktopLayout.MIN_SIZE..DesktopLayout.MAX_ROWS,
            showSubgrid = true,
            onConfirm = viewModel::setDesktopGrid,
            onDismiss = { editingGrid = null },
            positions = PositionChoices(position, desktopGrids, viewModel::setDesktopGrid, showAlign = true),
        )
        GridKind.DRAWER -> GridEditorDialog(
            title = stringResource(R.string.grid_drawer),
            initial = GridChoice(drawerColumns, DRAWER_PREVIEW_ROWS),
            columnRange = DrawerGrid.MIN_COLUMNS..DrawerGrid.MAX_COLUMNS,
            rowRange = null,
            showSubgrid = false,
            onConfirm = {},
            onDismiss = { editingGrid = null },
            positions = PositionChoices(
                position,
                drawerColumnsAll.mapValues { (_, c) -> GridChoice(c, DRAWER_PREVIEW_ROWS) },
                { p, c -> viewModel.setDrawerColumns(p, c.columns) },
            ),
        )
        GridKind.DOCK -> GridEditorDialog(
            title = stringResource(R.string.grid_dock),
            initial = GridChoice(1, dockSlots),
            columnRange = null,
            rowRange = DockPage.MIN_SLOTS..DockPage.MAX_APPS,
            showSubgrid = false,
            onConfirm = {},
            onDismiss = { editingGrid = null },
            positions = PositionChoices(
                position,
                dockSlotsAll.mapValues { (_, n) -> GridChoice(1, n) },
                { p, c -> viewModel.setDockSlots(p, c.rows) },
                rowRange = { p -> DockPage.MIN_SLOTS..DockStore.maxSlots(p) },
                // Sideways: two columns, with the drawer button in the last place.
                preview = { p, c -> if (DockStore.twoColumns(p)) GridChoice(2, (c.rows + 2) / 2) else c },
            ),
            rowsLabel = stringResource(R.string.grid_places_label),
        )
        null -> Unit
    }
    editingScreenGesture?.let { gesture ->
        ScreenActionDialog(
            gesture = gesture,
            current = screenGestures.action(gesture),
            apps = allApps,
            onPick = { viewModel.setScreenGesture(gesture, it) },
            onDismiss = { editingScreenGesture = null },
        )
    }
    if (editingDockSwipe) {
        DockSwipeDialog(
            current = dockSwipe,
            onPick = { value ->
                viewModel.setDockSwipe(value)
                // Brightness needs "Modify system settings"; asked for only now that it is chosen.
                if (value == DockSwipe.BRIGHTNESS && !SystemActions.canChangeBrightness(context)) {
                    SystemActions.openWriteSettings(context)
                }
            },
            onDismiss = { editingDockSwipe = false },
        )
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_default_home),
                summary = stringResource(if (isDefault) R.string.settings_default_yes else R.string.settings_default_no),
                highlight = !isDefault,
                onClick = { SystemActions.openHomeSettings(context) },
                modifier = Modifier.testTag("setting_default_home"),
            )
        }
        item { SectionHeader(stringResource(R.string.settings_appearance)) }
        item { SubTitle(stringResource(R.string.settings_theme_mode)) }
        val modes = listOf(
            ThemeMode.SYSTEM to R.string.theme_system,
            ThemeMode.LIGHT to R.string.theme_light,
            ThemeMode.DARK to R.string.theme_dark,
        )
        modes.forEach { (mode, label) ->
            item { RadioRow(stringResource(label), theme.mode == mode) { viewModel.setThemeMode(mode) } }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_amoled),
                summary = stringResource(R.string.settings_amoled_summary),
                checked = theme.amoled,
                onChange = viewModel::setAmoled,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_summary),
                checked = theme.dynamicColor,
                onChange = viewModel::setDynamicColor,
            )
        }
        if (!theme.dynamicColor) {
            item {
                AccentPicker(
                    selected = theme.accent.takeUnless { theme.accentFromWallpaper },
                    fromWallpaper = theme.accentFromWallpaper,
                    onFromWallpaper = { viewModel.setAccentFromWallpaper(true) },
                    onPick = viewModel::setAccent,
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_icons),
                summary = stringResource(R.string.settings_icons_summary),
                onClick = onOpenIcons,
                chevron = true,
                modifier = Modifier.testTag("setting_icons"),
            )
        }
        item {
            val sun by remember { SunWallpaper.setup(context) }.collectAsStateWithLifecycle(SunSetup())
            SettingRow(
                title = stringResource(R.string.sun_title),
                summary = sunSummary(sun),
                onClick = onOpenSun,
                chevron = true,
                modifier = Modifier.testTag("setting_sun"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_fonts),
                summary = stringResource(R.string.settings_fonts_summary),
                onClick = onOpenFonts,
                chevron = true,
                modifier = Modifier.testTag("setting_fonts"),
            )
        }
        item {
            val own = stringResource(R.string.icon_pack_none)
            SettingRow(
                title = stringResource(R.string.settings_icon_pack),
                summary = iconPacks.firstOrNull { it.packageName == iconPack }?.label ?: own,
                onClick = { choosingIconPack = true },
                modifier = Modifier.testTag("setting_icon_pack"),
            )
        }
        item {
            SliderRow(stringResource(R.string.settings_dock_transparency), theme.dockTransparency, viewModel::setDockTransparency)
        }
        item {
            SliderRow(stringResource(R.string.settings_drawer_transparency), theme.drawerTransparency, viewModel::setDrawerTransparency)
        }
        item {
            SliderRow(stringResource(R.string.settings_panel_transparency), theme.panelTransparency, viewModel::setPanelTransparency)
        }
        item {
            SliderRow(
                title = stringResource(R.string.settings_blur),
                value = theme.blur,
                onChange = viewModel::setBlur,
                summary = stringResource(R.string.settings_blur_summary),
                offAtZero = true,
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.grid_desktops),
                summary = stringResource(R.string.grid_size, grid.columns, grid.rows) +
                    if (grid.subgrid) " · " + stringResource(R.string.grid_subgrid) else "",
                onClick = { editingGrid = GridKind.DESKTOP },
                chevron = true,
                modifier = Modifier.testTag("setting_desktop_grid"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.grid_drawer),
                summary = pluralStringResource(R.plurals.grid_columns, drawerColumns, drawerColumns),
                onClick = { editingGrid = GridKind.DRAWER },
                chevron = true,
                modifier = Modifier.testTag("setting_drawer_grid"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.grid_dock),
                summary = pluralStringResource(R.plurals.grid_places, dockSlots, dockSlots),
                onClick = { editingGrid = GridKind.DOCK },
                chevron = true,
                modifier = Modifier.testTag("setting_dock_grid"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_dock_endless),
                summary = stringResource(R.string.setting_dock_endless_summary),
                checked = dockEndless,
                onChange = viewModel::setDockEndless,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_desktop_endless),
                summary = stringResource(R.string.setting_desktop_endless_summary),
                checked = desktopEndless,
                onChange = viewModel::setDesktopEndless,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_dock_left),
                summary = stringResource(R.string.setting_dock_left_summary),
                checked = dockLeft,
                onChange = viewModel::setDockLeft,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_mirrored),
                summary = stringResource(R.string.setting_mirrored_summary),
                checked = mirrored,
                onChange = viewModel::setMirrored,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_gesture_dots),
                summary = stringResource(R.string.setting_gesture_dots_summary),
                checked = gestureDots,
                onChange = viewModel::setGestureDots,
            )
        }
        item { SectionHeader(stringResource(R.string.settings_gestures)) }
        ScreenGesture.entries.forEach { gesture ->
            item {
                SettingRow(
                    title = screenGestureLabel(gesture),
                    summary = screenActionLabel(screenGestures.action(gesture)) { key -> allApps.firstOrNull { it.key == key } },
                    onClick = { editingScreenGesture = gesture },
                    chevron = true,
                    modifier = Modifier.testTag("setting_screen_${gesture.name.lowercase()}"),
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.setting_dock_swipe),
                summary = dockSwipeLabel(dockSwipe),
                onClick = { editingDockSwipe = true },
                chevron = true,
                modifier = Modifier.testTag("setting_dock_swipe"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_layout_locked),
                summary = stringResource(R.string.setting_layout_locked_summary),
                checked = layoutLocked,
                onChange = viewModel::setLayoutLocked,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_widget_overlap),
                summary = stringResource(R.string.setting_widget_overlap_summary),
                checked = widgetOverlap,
                onChange = viewModel::setWidgetOverlap,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_widget_lock_badge),
                summary = stringResource(R.string.setting_widget_lock_badge_summary),
                checked = widgetLockBadge,
                onChange = viewModel::setWidgetLockBadge,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_rotation),
                summary = stringResource(R.string.setting_rotation_summary),
                checked = allowRotation,
                onChange = viewModel::setAllowRotation,
            )
        }
        item { SectionHeader(stringResource(R.string.settings_drawer)) }
        item {
            SettingRow(
                title = stringResource(R.string.settings_tabs),
                summary = if (config.tabs.isEmpty()) {
                    stringResource(R.string.settings_tabs_summary)
                } else {
                    config.tabs.joinToString(", ") { it.name }
                },
                onClick = onOpenTabs,
                chevron = true,
                modifier = Modifier.testTag("setting_tabs"),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_show_unsorted),
                summary = stringResource(R.string.settings_show_unsorted_summary),
                checked = showUnsorted,
                onChange = viewModel::setShowUnsorted,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_show_all),
                summary = stringResource(R.string.settings_show_all_summary),
                checked = showAll,
                onChange = viewModel::setShowAll,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_drawer_reachable),
                summary = stringResource(R.string.setting_drawer_reachable_summary),
                checked = drawerReachable,
                onChange = viewModel::setDrawerReachable,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_scroll_haptics),
                summary = stringResource(R.string.setting_scroll_haptics_summary),
                checked = scrollHaptics,
                onChange = viewModel::setScrollHaptics,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.setting_drawer_folders_locked),
                summary = stringResource(R.string.setting_drawer_folders_locked_summary),
                checked = drawerFoldersLocked,
                onChange = viewModel::setDrawerFoldersLocked,
            )
        }
        item { SubTitle(stringResource(R.string.setting_scrub_focus)) }
        item {
            RadioRow(stringResource(R.string.scrub_focus_dim), scrubFocus == ScrubFocus.DIM) { viewModel.setScrubFocus(ScrubFocus.DIM) }
        }
        item {
            RadioRow(stringResource(R.string.scrub_focus_dim_blur), scrubFocus == ScrubFocus.DIM_BLUR) {
                viewModel.setScrubFocus(ScrubFocus.DIM_BLUR)
            }
        }
        item {
            RadioRow(stringResource(R.string.scrub_focus_off), scrubFocus == ScrubFocus.OFF) { viewModel.setScrubFocus(ScrubFocus.OFF) }
        }
        item {
            Text(
                text = stringResource(R.string.settings_open_on),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
        }
        item {
            RadioRow(stringResource(R.string.open_on_last), openOnLast) { viewModel.setOpenOnLastTab(true) }
        }
        item {
            RadioRow(stringResource(R.string.open_on_first), !openOnLast) { viewModel.setOpenOnLastTab(false) }
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_hidden),
                summary = stringResource(R.string.settings_hidden_summary, config.hidden.size),
                onClick = onOpenHidden,
                chevron = true,
                modifier = Modifier.testTag("setting_hidden"),
            )
        }
        item { SectionHeader(stringResource(R.string.settings_left_page)) }
        leftSetup.parts.forEachIndexed { index, part ->
            item(key = "quick_${part.part.name}") {
                QuickPartRow(
                    part = part,
                    first = index == 0,
                    last = index == leftSetup.parts.lastIndex,
                    onShown = { viewModel.setQuickPartShown(part.part, it) },
                    onMove = { viewModel.moveQuickPart(part.part, it) },
                    onRows = { viewModel.setQuickPartRows(part.part, it) },
                )
            }
        }
        item {
            var asking by remember { mutableStateOf(false) }
            SettingRow(
                title = stringResource(R.string.reset_most_used),
                summary = stringResource(R.string.reset_most_used_summary),
                onClick = { asking = true },
                modifier = Modifier.testTag("reset_most_used"),
            )
            if (asking) {
                AlertDialog(
                    onDismissRequest = { asking = false },
                    title = { Text(stringResource(R.string.reset_most_used)) },
                    text = { Text(stringResource(R.string.reset_most_used_confirm)) },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.resetMostUsed()
                            asking = false
                        }) { Text(stringResource(R.string.reset)) }
                    },
                    dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
        item { SectionHeader(stringResource(R.string.settings_search)) }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_apps),
                summary = stringResource(R.string.settings_search_apps_summary),
                checked = sources.apps,
                onChange = viewModel::setSearchApps,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_contacts),
                summary = stringResource(R.string.settings_search_contacts_summary),
                checked = sources.contacts,
                onChange = { on ->
                    when {
                        !on -> viewModel.setSearchContacts(false)
                        granted(Manifest.permission.READ_CONTACTS) -> viewModel.setSearchContacts(true)
                        else -> contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                    }
                },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_shortcuts),
                summary = stringResource(R.string.settings_search_shortcuts_summary),
                checked = sources.shortcuts,
                onChange = viewModel::setSearchShortcuts,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_settings),
                summary = stringResource(R.string.settings_search_settings_summary),
                checked = sources.settings,
                onChange = viewModel::setSearchSettings,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_calendar),
                summary = stringResource(R.string.settings_search_calendar_summary),
                checked = sources.calendar,
                onChange = { on ->
                    when {
                        !on -> viewModel.setSearchCalendar(false)
                        granted(Manifest.permission.READ_CALENDAR) -> viewModel.setSearchCalendar(true)
                        else -> calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_files),
                summary = stringResource(R.string.settings_search_files_summary),
                checked = sources.files,
                onChange = { on ->
                    val wanted = PhoneSearch.filePermissions()
                    val missing = wanted.filterNot(::granted)
                    when {
                        !on -> viewModel.setSearchFiles(false)
                        missing.isEmpty() -> viewModel.setSearchFiles(true)
                        // Asks again for what is still missing; what was given before counts too.
                        else -> filesPermission.launch(missing.toTypedArray())
                    }
                },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_calculator),
                summary = stringResource(R.string.settings_search_calculator_summary),
                checked = sources.calculator,
                onChange = viewModel::setSearchCalculator,
            )
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                val date = viewModel.ratesDate.collectAsStateWithLifecycle().value
                SwitchRow(
                    title = stringResource(R.string.settings_search_currency),
                    summary = stringResource(R.string.settings_search_currency_summary) +
                        if (sources.currency && date != null) "\n" + stringResource(R.string.settings_search_currency_date, date) else "",
                    checked = sources.currency,
                    onChange = viewModel::setSearchCurrency,
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_recent),
                summary = stringResource(R.string.settings_search_recent_summary),
                checked = sources.recent,
                onChange = viewModel::setSearchRecent,
            )
        }
        if (sources.recent) {
            item {
                SettingRow(
                    title = stringResource(R.string.settings_search_recent_clear),
                    summary = stringResource(R.string.settings_search_recent_clear_summary),
                    onClick = {
                        viewModel.clearRecentSearches()
                        Toast.makeText(context, R.string.settings_search_recent_cleared, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                SettingRow(
                    title = stringResource(R.string.services_title),
                    summary = stringResource(R.string.services_row_summary),
                    onClick = { context.startActivity(ServicesActivity.intent(context)) },
                    chevron = true,
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_auto_open),
                summary = stringResource(R.string.settings_search_auto_open_summary),
                checked = sources.autoOpen,
                onChange = viewModel::setSearchAutoOpen,
            )
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_search_messages),
                    summary = stringResource(R.string.settings_search_messages_summary),
                    checked = sources.messages,
                    onChange = { on ->
                        when {
                            !on -> viewModel.setSearchMessages(false)
                            granted(Manifest.permission.READ_SMS) -> viewModel.setSearchMessages(true)
                            else -> messagesPermission.launch(Manifest.permission.READ_SMS)
                        }
                    },
                )
            }
            item { SectionHeader(stringResource(R.string.settings_badges)) }
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_badges_on),
                    summary = stringResource(R.string.settings_badges_on_summary),
                    checked = badges.enabled,
                    onChange = { on ->
                        viewModel.setBadges(on)
                        if (on && !badgeAccess) SystemActions.openNotificationAccess(context)
                    },
                )
            }
            if (badges.enabled && !badgeAccess) {
                item {
                    SettingRow(
                        title = stringResource(R.string.settings_badges_access),
                        summary = stringResource(R.string.settings_badges_access_summary),
                        onClick = { SystemActions.openNotificationAccess(context) },
                        highlight = true,
                        chevron = true,
                    )
                }
            }
            if (badges.enabled) {
                item { SubTitle(stringResource(R.string.settings_badge_style)) }
                item { RadioRow(stringResource(R.string.badge_dot), badges.style == BadgeStyle.DOT) { viewModel.setBadgeStyle(BadgeStyle.DOT) } }
                item { RadioRow(stringResource(R.string.badge_count), badges.style == BadgeStyle.COUNT) { viewModel.setBadgeStyle(BadgeStyle.COUNT) } }
                item { SubTitle(stringResource(R.string.settings_badge_corner)) }
                val corners = listOf(
                    BadgeCorner.TOP_END to R.string.corner_top_end,
                    BadgeCorner.TOP_START to R.string.corner_top_start,
                    BadgeCorner.BOTTOM_END to R.string.corner_bottom_end,
                    BadgeCorner.BOTTOM_START to R.string.corner_bottom_start,
                )
                corners.forEach { (corner, label) ->
                    item { RadioRow(stringResource(label), badges.corner == corner) { viewModel.setBadgeCorner(corner) } }
                }
            }
        } else {
            item {
                SettingRow(
                    title = stringResource(R.string.settings_full_edition),
                    summary = stringResource(R.string.settings_full_edition_summary),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(EDITIONS_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    chevron = true,
                )
            }
        }
        item { SectionHeader(stringResource(R.string.settings_backup)) }
        item {
            SettingRow(
                title = stringResource(R.string.backup_make),
                summary = stringResource(R.string.backup_make_summary),
                onClick = { exportLauncher.launch("perihel-backup-${LocalDate.now()}.json") },
                modifier = Modifier.testTag("backup_make"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.backup_restore),
                summary = stringResource(R.string.backup_restore_summary),
                onClick = {
                    // With a backup folder, its backups come first, newest on top.
                    val folder = autoBackup.target?.takeIf { autoBackup.folder }
                    if (folder == null) {
                        importLauncher.launch(restoreTypes)
                    } else {
                        backupScope.launch {
                            val files = withContext(Dispatchers.IO) { runCatching { AutoBackup.list(context, folder) }.getOrDefault(emptyList()) }
                            if (files.isEmpty()) importLauncher.launch(restoreTypes) else restoreList = files
                        }
                    }
                },
                modifier = Modifier.testTag("backup_restore"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.auto_backup),
                summary = autoBackupSummary(autoBackup),
                onClick = { autoBackupOpen = true },
                modifier = Modifier.testTag("auto_backup"),
                chevron = true,
            )
        }
        item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
        item {
            SettingRow(
                title = stringResource(R.string.settings_feedback),
                summary = stringResource(R.string.settings_feedback_summary),
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(FEEDBACK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.app_info),
                summary = stringResource(R.string.settings_version, version),
                onClick = { SystemActions.openOwnAppInfo(context) },
            )
        }
    }
}

/** Make, rename, order and delete the own drawer tabs. */
@Composable
private fun ColumnScope.TabsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onOpenTab: (String) -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    // Count only apps that are still installed: a removed app stays listed in its tab.
    val installed = remember(apps) { apps.map { it.key }.toSet() }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<DrawerTab?>(null) }
    var deleting by remember { mutableStateOf<DrawerTab?>(null) }
    var coloring by remember { mutableStateOf<DrawerTab?>(null) }
    val context = LocalContext.current
    val categoryNames = mapOf(
        AppCategory.SOCIAL to stringResource(R.string.category_social),
        AppCategory.PRODUCTIVITY to stringResource(R.string.category_productivity),
        AppCategory.IMAGE to stringResource(R.string.category_image),
        AppCategory.VIDEO to stringResource(R.string.category_video),
        AppCategory.AUDIO to stringResource(R.string.category_audio),
        AppCategory.NEWS to stringResource(R.string.category_news),
        AppCategory.MAPS to stringResource(R.string.category_maps),
        AppCategory.GAME to stringResource(R.string.category_game),
    )

    TopBar(stringResource(R.string.settings_tabs), onBack)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        if (config.tabs.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.no_tabs_yet),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        itemsIndexed(config.tabs, key = { _, tab -> tab.id }) { index, tab ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTab(tab.id) }
                    .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("tab_row"),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tab.name, style = MaterialTheme.typography.titleMedium)
                    val count = stringResource(R.string.tab_app_count, tab.apps.count { it in installed })
                    Text(
                        text = if (tab.category != null) stringResource(R.string.tab_automatic, count) else count,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButtonRes(R.drawable.ic_arrow_up, stringResource(R.string.move_up), enabled = index > 0) {
                    viewModel.moveTab(index, index - 1)
                }
                IconButtonRes(R.drawable.ic_arrow_down, stringResource(R.string.move_down), enabled = index < config.tabs.lastIndex) {
                    viewModel.moveTab(index, index + 1)
                }
                // The tab's colour: a filled dot, or an outline for none.
                val colorLabel = stringResource(R.string.tab_color)
                Box(
                    Modifier
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(tab.color?.let { Color(it) } ?: Color.Transparent)
                        .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { coloring = tab }
                        .semantics { contentDescription = colorLabel }
                        .testTag("tab_color"),
                )
                IconButtonRes(R.drawable.ic_edit, stringResource(R.string.rename_tab)) { renaming = tab }
                IconButtonRes(R.drawable.ic_delete, stringResource(R.string.delete_tab)) { deleting = tab }
            }
        }
        item {
            TextButton(
                onClick = { adding = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("add_tab"),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.new_tab))
            }
        }
        item {
            val resources = LocalResources.current
            TextButton(
                onClick = {
                    viewModel.makeAutoTabs(categoryNames) { made ->
                        val text = if (made > 0) {
                            resources.getQuantityString(R.plurals.auto_tabs_made, made, made)
                        } else {
                            resources.getString(R.string.auto_tabs_none)
                        }
                        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp).testTag("auto_tabs"),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.auto_tabs))
            }
        }
        item {
            Text(
                text = stringResource(R.string.auto_tabs_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        if (AiSorter.AVAILABLE) {
            item { AiSortButton(viewModel) }
        }
        item { ManualAiSortButton(viewModel) }
    }

    coloring?.let { tab ->
        AlertDialog(
            onDismissRequest = { coloring = null },
            title = { Text(stringResource(R.string.tab_color)) },
            text = {
                ColorSwatches(selected = tab.color, withNone = true) { color ->
                    viewModel.setTabColor(tab.id, color)
                    coloring = null
                }
            },
            confirmButton = { TextButton(onClick = { coloring = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (adding) {
        NameDialog(
            title = stringResource(R.string.new_tab),
            initial = "",
            label = stringResource(R.string.tab_name),
            onConfirm = viewModel::addTab,
            onDismiss = { adding = false },
        )
    }
    renaming?.let { tab ->
        NameDialog(
            title = stringResource(R.string.rename_tab),
            initial = tab.name,
            label = stringResource(R.string.tab_name),
            onConfirm = { viewModel.renameTab(tab.id, it) },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { tab ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_tab)) },
            text = { Text(stringResource(R.string.delete_tab_confirm, tab.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeTab(tab.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Tick the apps that belong in one tab. */
@Composable
private fun ColumnScope.TabAppsScreen(viewModel: SettingsViewModel, tabId: String, onBack: () -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val tab = config.tab(tabId)
    if (tab == null) {
        // The tab was deleted meanwhile.
        LaunchedEffect(Unit) { onBack() }
        return
    }
    TopBar(stringResource(R.string.tab_apps_title, tab.name), onBack)
    AppChecklist(
        apps = apps.filter { it.key !in config.hidden },
        isChecked = { it.key in tab.apps },
        onToggle = { app, checked -> viewModel.setTabApp(tabId, app.key, checked) },
    )
}

/** Tick the apps to hide from the drawer and from search. */
@Composable
private fun ColumnScope.HiddenAppsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    TopBar(stringResource(R.string.settings_hidden), onBack)
    Text(
        text = stringResource(R.string.settings_hidden_info),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
    AppChecklist(
        apps = apps,
        isChecked = { it.key in config.hidden },
        onToggle = { app, checked -> viewModel.setHidden(app.key, checked) },
    )
}

/** All apps with a checkbox each, and a filter field on top. */
@Composable
private fun ColumnScope.AppChecklist(
    apps: List<LoadedApp>,
    isChecked: (LoadedApp) -> Boolean,
    onToggle: (LoadedApp, Boolean) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, filter) {
        if (filter.isBlank()) {
            apps
        } else {
            val byKey = apps.associateBy { it.key }
            AppSearch.search(apps.map { it.entry }, filter).mapNotNull { byKey[it.key] }
        }
    }
    OutlinedTextField(
        value = filter,
        onValueChange = { filter = it },
        placeholder = { Text(stringResource(R.string.filter_apps)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("filter_field"),
    )
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(shown, key = { it.key.serialize() }) { app ->
            val checked = isChecked(app)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(app, !checked) }
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .testTag("app_check_row"),
            ) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    text = if (app.entry.isWorkProfile) stringResource(R.string.work_app, app.label) else app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Checkbox(checked = checked, onCheckedChange = null)
            }
        }
    }
}

@Composable
internal fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        IconButtonRes(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick = onBack)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun IconButtonRes(@DrawableRes icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Image(
            painter = painterResource(icon),
            contentDescription = description,
            colorFilter = ColorFilter.tint(
                if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            ),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    chevron: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (chevron) {
            Image(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
internal fun SwitchRow(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}


/** A percentage from 0 to 100. The value is saved when the finger lets go. */
@Composable
private fun SliderRow(
    title: String,
    value: Int,
    onChange: (Int) -> Unit,
    summary: String? = null,
    offAtZero: Boolean = false,
) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                text = if (offAtZero && current.roundToInt() == 0) stringResource(R.string.off) else "${current.roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (summary != null) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onChange(current.roundToInt()) },
            valueRange = 0f..100f,
            steps = 19,
        )
    }
}

/** A row of colours to pick from, and a field for any colour as a hex code. */
/** The colours offered for the theme and for tabs. */
private val SWATCHES = listOf(
    0xFF3F7FBF, 0xFF1E88E5, 0xFF00897B, 0xFF43A047, 0xFF7CB342, 0xFFFDD835,
    0xFFFB8C00, 0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF5E35B1, 0xFF6D4C41,
).map { it.toInt() }

/** Round colour swatches; with [withNone] the first one means "no colour" (null). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatches(selected: Int?, withNone: Boolean, onPick: (Int?) -> Unit) {
    val noneLabel = stringResource(R.string.no_color)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val options: List<Int?> = (if (withNone) listOf<Int?>(null) else emptyList()) + SWATCHES
        options.forEach { color ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color?.let { Color(it) } ?: Color.Transparent)
                    .border(
                        width = if (color == selected) 3.dp else if (color == null) 1.dp else 0.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = CircleShape,
                    )
                    .clickable { onPick(color) }
                    .then(if (color == null) Modifier.semantics { contentDescription = noneLabel } else Modifier)
                    .testTag("color_swatch"),
            ) {
                if (color == null) Text("—", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(selected: Int?, fromWallpaper: Boolean, onFromWallpaper: () -> Unit, onPick: (Int) -> Unit) {
    val swatches = SWATCHES
    var hex by remember(selected) { mutableStateOf(selected?.let { "%06X".format(it and 0xFFFFFF) } ?: "") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleMedium)
        FilterChip(
            selected = fromWallpaper,
            onClick = onFromWallpaper,
            label = { Text(stringResource(R.string.settings_accent_wallpaper)) },
            modifier = Modifier.padding(top = 8.dp).testTag("accent_wallpaper"),
        )
        if (fromWallpaper) {
            Text(
                stringResource(R.string.settings_accent_wallpaper_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 12.dp),
        ) {
            swatches.forEach { color ->
                val isSelected = color == selected
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (isSelected) 3.dp else 0.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                        )
                        .clickable { onPick(color) }
                        .testTag("accent_swatch"),
                )
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text.removePrefix("#").take(6).uppercase()
                if (hex.length == 6) hex.toIntOrNull(16)?.let { onPick(0xFF000000.toInt() or it) }
            },
            label = { Text(stringResource(R.string.settings_accent_hex)) },
            prefix = { Text("#") },
            singleLine = true,
            modifier = Modifier.testTag("accent_hex"),
        )
    }
}

/** Picks the icon pack, or the apps' own icons. */
@Composable
private fun IconPackDialog(
    packs: List<io.github.perihellauncher.icons.IconPackInfo>,
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_icon_pack)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RadioRow(stringResource(R.string.icon_pack_none), selected == null) { onPick(null) }
                packs.forEach { pack ->
                    RadioRow(pack.label, selected == pack.packageName) { onPick(pack.packageName) }
                }
                Text(
                    text = stringResource(if (packs.isEmpty()) R.string.icon_pack_empty else R.string.icon_pack_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
internal fun SubTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private const val EDITIONS_URL = "https://github.com/perihellauncher/perihellauncher#editions"
private const val FEEDBACK_URL = "https://github.com/perihellauncher/perihellauncher/issues/new/choose"

/** Which grid the editor is open for. */
private enum class GridKind { DESKTOP, DRAWER, DOCK }

/** The drawer scrolls, so its preview just shows a handful of rows. */
private const val DRAWER_PREVIEW_ROWS = 6

/** One part of the Quick page: shown or not, its place, and how many rows high. */
@Composable
private fun QuickPartRow(
    part: LeftPartSetting,
    first: Boolean,
    last: Boolean,
    onShown: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
    onRows: (Int) -> Unit,
) {
    val title = stringResource(
        when (part.part) {
            LeftPart.CONTACTS -> R.string.favourite_contacts
            LeftPart.PINNED -> R.string.pinned_apps
            LeftPart.MOST_USED -> R.string.most_used_apps
        },
    )
    var rows by remember(part.rows) { mutableFloatStateOf(part.rows.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp).testTag("quick_part")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButtonRes(R.drawable.ic_arrow_up, stringResource(R.string.move_up), enabled = !first) { onMove(-1) }
            IconButtonRes(R.drawable.ic_arrow_down, stringResource(R.string.move_down), enabled = !last) { onMove(1) }
            Switch(checked = part.shown, onCheckedChange = onShown, modifier = Modifier.padding(start = 4.dp, end = 12.dp))
        }
        if (part.shown) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 24.dp)) {
                Text(
                    text = pluralStringResource(R.plurals.quick_rows, rows.roundToInt(), rows.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(72.dp),
                )
                Slider(
                    value = rows,
                    onValueChange = { rows = it },
                    onValueChangeFinished = { onRows(rows.roundToInt()) },
                    valueRange = 1f..part.part.maxRows.toFloat(),
                    steps = (part.part.maxRows - 2).coerceAtLeast(0),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
