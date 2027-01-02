// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.util.Consumer
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.MainActivity
import io.github.perihellauncher.R
import io.github.perihellauncher.data.AutoBackup
import io.github.perihellauncher.data.AutoBackupConfig
import io.github.perihellauncher.data.BackupEvery
import io.github.perihellauncher.data.ThemeMode
import io.github.perihellauncher.system.SystemActions
import io.github.perihellauncher.ui.theme.PerihelTheme
import io.github.perihellauncher.wallpaper.SunSetup
import io.github.perihellauncher.wallpaper.SunWallpaper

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
                BarsFollowTheme()
                SettingsRoot(startPage = askedPage(intent))
            }
        }
    }

    companion object {
        /** Set when Perihel opens this screen from its own icon. */
        const val EXTRA_FROM_PERIHEL = "io.github.perihellauncher.extra.FROM_PERIHEL"

        /** The page to open at once, for a setting found from the search bar. */
        private const val EXTRA_PAGE = "io.github.perihellauncher.extra.PAGE"

        /** The page [intent] asks for; null for the menu. Other apps can start this screen too, so only pages that exist. */
        internal fun askedPage(intent: Intent): String? = intent.getStringExtra(EXTRA_PAGE)?.takeIf(SettingsIndex::knows)

        /** Opens the settings, on [page] when a setting was found from the search bar. */
        fun intent(context: Context, page: String? = null): Intent =
            Intent(context, SettingsActivity::class.java)
                .putExtra(EXTRA_FROM_PERIHEL, true)
                .putExtra(EXTRA_PAGE, page)
                // Reuse a settings screen that is still open instead of stacking a second one.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

/** Which settings page is open. Each page but the menu has a page above it, see [above]. */
internal object Page {
    const val MENU = "menu"
    const val THEME = "theme"
    const val TRANSPARENCY = "transparency"
    const val ICONS = "icons"
    const val WALLPAPER = "wallpaper"
    const val FONTS = "fonts"
    const val HOME = "home"
    const val WIDGETS = "widgets"
    const val DOCK = "dock"
    const val DRAWER = "drawer"
    const val TABS = "tabs"
    const val SCROLLING = "scrolling"
    const val HIDDEN = "hidden"
    const val QUICK = "quick"
    const val GESTURES = "gestures"
    const val SEARCH = "search"
    const val SEARCH_SOURCES = "search_sources"
    const val SEARCH_SUMS = "search_sums"
    const val BADGES = "badges"
    const val BACKUP = "backup"
    const val ABOUT = "about"

    /** The apps of one tab: this, then the tab's id. */
    const val TAB_PREFIX = "tab:"

    /** Where back goes from [page]. */
    fun above(page: String): String = when {
        page.startsWith(TAB_PREFIX) -> TABS
        page == TABS || page == SCROLLING || page == HIDDEN -> DRAWER
        page == SEARCH_SOURCES || page == SEARCH_SUMS -> SEARCH
        else -> MENU
    }
}

@Composable
private fun SettingsRoot(startPage: String?, viewModel: SettingsViewModel = viewModel()) {
    val activity = LocalActivity.current as? ComponentActivity
    var page by rememberSaveable { mutableStateOf(startPage ?: Page.MENU) }
    // The page the search bar of the home screen opened: back from there returns to the home screen.
    var homePage by rememberSaveable { mutableStateOf(startPage) }
    // Kept here, so that back returns to the same place in the menu.
    val menuState = rememberLazyListState()
    // What is typed in the search of the settings; null while the search is closed.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val open = { to: String -> page = to }
    // The page a search result opened: back from there returns to the results in one step.
    var foundPage by rememberSaveable { mutableStateOf<String?>(null) }
    val back: () -> Unit = {
        when (page) {
            homePage -> activity?.finish()
            foundPage -> page = Page.MENU
            else -> page = Page.above(page)
        }
    }
    BackHandler(enabled = page != Page.MENU || query != null) {
        if (page != Page.MENU) back() else query = null
    }
    // Opened again while it was still open in the background.
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { intent ->
            val asked = SettingsActivity.askedPage(intent)
            when {
                asked != null -> {
                    page = asked
                    foundPage = null
                    query = null
                }
                // What the search opened was a side step: the settings themselves start at the menu.
                homePage != null -> page = Page.MENU
            }
            homePage = asked
        }
        activity?.addOnNewIntentListener(listener)
        onDispose { activity?.removeOnNewIntentListener(listener) }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.systemBarsPadding()) {
            when (page) {
                Page.MENU -> {
                    MenuTop(query, onQuery = { query = it })
                    val typed = query
                    if (typed.isNullOrBlank()) {
                        SettingsMenu(
                            viewModel = viewModel,
                            state = menuState,
                            open = {
                                foundPage = null
                                open(it)
                            },
                        )
                    } else {
                        SettingsResults(
                            query = typed,
                            open = {
                                foundPage = it
                                open(it)
                            },
                        )
                    }
                }
                Page.THEME -> ThemePage(viewModel, back)
                Page.TRANSPARENCY -> TransparencyPage(viewModel, back)
                Page.ICONS -> IconsScreen(viewModel, back)
                Page.WALLPAPER -> SunScreen(back)
                Page.FONTS -> FontsScreen(viewModel, back)
                Page.HOME -> HomePage(viewModel, back)
                Page.WIDGETS -> WidgetsPage(viewModel, back)
                Page.DOCK -> DockSettingsPage(viewModel, back)
                Page.DRAWER -> DrawerPage(
                    viewModel = viewModel,
                    onBack = back,
                    onOpenTabs = { open(Page.TABS) },
                    onOpenScrolling = { open(Page.SCROLLING) },
                    onOpenHidden = { open(Page.HIDDEN) },
                )
                Page.TABS -> TabsScreen(viewModel, back, onOpenTab = { open(Page.TAB_PREFIX + it) })
                Page.SCROLLING -> ScrollingPage(viewModel, back)
                Page.HIDDEN -> HiddenAppsScreen(viewModel, back)
                Page.QUICK -> QuickPage(viewModel, back)
                Page.GESTURES -> GesturesPage(viewModel, back)
                Page.SEARCH -> SearchPage(
                    viewModel = viewModel,
                    onBack = back,
                    onOpenSources = { open(Page.SEARCH_SOURCES) },
                    onOpenSums = { open(Page.SEARCH_SUMS) },
                )
                Page.SEARCH_SOURCES -> SearchSourcesPage(viewModel, back)
                Page.SEARCH_SUMS -> SumsPage(viewModel, back)
                Page.BADGES -> BadgesPage(viewModel, back)
                Page.BACKUP -> BackupPage(back)
                Page.ABOUT -> AboutPage(back)
                else -> TabAppsScreen(viewModel, page.removePrefix(Page.TAB_PREFIX), back)
            }
        }
    }
}

/** The menu: one short row per subject, in four groups. Every setting is in a page behind it. */
@Composable
private fun ColumnScope.SettingsMenu(viewModel: SettingsViewModel, state: LazyListState, open: (String) -> Unit) {
    val context = LocalContext.current
    val isDefault = rememberIsDefaultHome()
    val version = rememberVersion()
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val sun by remember { SunWallpaper.setup(context) }.collectAsStateWithLifecycle(SunSetup())
    val autoBackup by remember { AutoBackup.config(context) }.collectAsStateWithLifecycle(AutoBackupConfig())
    LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("settings_menu"), state = state, contentPadding = PaddingValues(bottom = 16.dp)) {
        // Only while it needs attention; after that it is in About.
        if (!isDefault) {
            item {
                SettingRow(
                    title = stringResource(R.string.settings_default_home),
                    summary = stringResource(R.string.settings_default_no),
                    highlight = true,
                    onClick = { SystemActions.openHomeSettings(context) },
                    modifier = Modifier.testTag("setting_default_home"),
                )
            }
        }
        item { SectionHeader(stringResource(R.string.settings_appearance)) }
        item {
            val mode = when (theme.mode) {
                ThemeMode.SYSTEM -> R.string.theme_system
                ThemeMode.LIGHT -> R.string.theme_light
                ThemeMode.DARK -> R.string.theme_dark
            }
            MenuRow(R.drawable.ic_palette, R.string.settings_theme, stringResource(mode), "menu_theme") { open(Page.THEME) }
        }
        item {
            MenuRow(R.drawable.ic_opacity, R.string.settings_transparency, stringResource(R.string.settings_transparency_summary), "menu_transparency") {
                open(Page.TRANSPARENCY)
            }
        }
        item {
            MenuRow(R.drawable.ic_shapes, R.string.settings_icons, stringResource(R.string.settings_icons_summary), "setting_icons") { open(Page.ICONS) }
        }
        item { MenuRow(R.drawable.ic_image, R.string.sun_title, sunSummary(sun), "setting_sun") { open(Page.WALLPAPER) } }
        item {
            MenuRow(R.drawable.ic_text, R.string.settings_fonts, stringResource(R.string.settings_fonts_summary), "setting_fonts") { open(Page.FONTS) }
        }
        item { SectionHeader(stringResource(R.string.settings_group_screens)) }
        item {
            MenuRow(R.drawable.ic_desktop, R.string.settings_home, stringResource(R.string.settings_home_summary), "menu_home") { open(Page.HOME) }
        }
        item {
            MenuRow(R.drawable.ic_widgets, R.string.settings_widgets, stringResource(R.string.settings_widgets_summary), "menu_widgets") { open(Page.WIDGETS) }
        }
        item {
            MenuRow(R.drawable.ic_dock, R.string.settings_dock, stringResource(R.string.settings_dock_summary), "menu_dock") { open(Page.DOCK) }
        }
        item {
            MenuRow(R.drawable.ic_apps, R.string.settings_drawer, stringResource(R.string.settings_drawer_summary), "menu_drawer") { open(Page.DRAWER) }
        }
        item {
            MenuRow(R.drawable.ic_star, R.string.settings_left_page, stringResource(R.string.settings_left_page_summary), "menu_quick") { open(Page.QUICK) }
        }
        item { SectionHeader(stringResource(R.string.settings_group_use)) }
        item {
            MenuRow(R.drawable.ic_swipe, R.string.settings_gestures, stringResource(R.string.settings_gestures_summary), "menu_gestures") {
                open(Page.GESTURES)
            }
        }
        item {
            MenuRow(R.drawable.ic_search, R.string.settings_search, stringResource(R.string.settings_search_summary), "menu_search") { open(Page.SEARCH) }
        }
        item {
            if (BuildConfig.FULL_EDITION) {
                val summary = stringResource(if (badges.enabled) R.string.on else R.string.off)
                MenuRow(R.drawable.ic_notifications, R.string.settings_badges, summary, "menu_badges") { open(Page.BADGES) }
            } else {
                val editionsUrl = stringResource(R.string.editions_guide_url)
                MenuRow(
                    R.drawable.ic_notifications,
                    R.string.settings_full_edition,
                    stringResource(R.string.settings_full_edition_short),
                    "menu_full_edition",
                ) { openPage(context, editionsUrl) }
            }
        }
        item { SectionHeader(stringResource(R.string.settings_group_perihel)) }
        item {
            val backup = if (autoBackup.every == BackupEvery.OFF) stringResource(R.string.settings_backup_menu_off) else autoBackupSummary(autoBackup)
            MenuRow(R.drawable.ic_save, R.string.settings_backup, backup, "menu_backup") { open(Page.BACKUP) }
        }
        item {
            MenuRow(R.drawable.ic_info, R.string.settings_about, stringResource(R.string.settings_version, version), "menu_about") { open(Page.ABOUT) }
        }
    }
}

/** The title with a search button, or the search field once that is tapped. */
@Composable
private fun MenuTop(query: String?, onQuery: (String?) -> Unit) {
    if (query == null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp),
        ) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButtonRes(R.drawable.ic_search, stringResource(R.string.settings_find)) { onQuery("") }
        }
    } else {
        val focus = remember { FocusRequester() }
        // The keyboard comes up when the search opens, not when coming back from a setting it found.
        LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
        OutlinedTextField(
            value = query,
            onValueChange = { onQuery(it) },
            placeholder = { Text(stringResource(R.string.settings_find)) },
            singleLine = true,
            leadingIcon = { IconButtonRes(R.drawable.ic_arrow_back, stringResource(R.string.back)) { onQuery(null) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focus)
                .testTag("settings_find"),
        )
    }
}

/** The settings that match what was typed; a tap opens the page they are on. */
@Composable
private fun ColumnScope.SettingsResults(query: String, open: (String) -> Unit) {
    val resources = LocalResources.current
    val found = remember(query, resources) { SettingsIndex.search(query) { resources.getString(it) } }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().imePadding().testTag("settings_results")) {
        if (found.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.search_no_results),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
        items(found) { entry ->
            SettingRow(
                title = stringResource(entry.title),
                summary = stringResource(SettingsIndex.pageTitle(entry.page)),
                onClick = { open(entry.page) },
                chevron = true,
            )
        }
    }
}

/** A row of the menu: an icon, the subject, and in one line what is behind it. */
@Composable
private fun MenuRow(@DrawableRes icon: Int, @StringRes title: Int, summary: String, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .testTag(tag),
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Whether Perihel is the default home app, checked again when coming back from Android's settings. */
@Composable
private fun rememberIsDefaultHome(): Boolean {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(SystemActions.isDefaultHome(context)) }
    LifecycleResumeEffect(Unit) {
        isDefault = SystemActions.isDefaultHome(context)
        onPauseOrDispose { }
    }
    return isDefault
}

@Composable
private fun rememberVersion(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

private fun openPage(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private const val FEEDBACK_URL = "https://github.com/perihellauncher/perihellauncher/issues/new/choose"

/** The default home app, feedback and the version. */
@Composable
internal fun ColumnScope.AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val isDefault = rememberIsDefaultHome()

    SettingsPage(stringResource(R.string.settings_about), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.settings_default_home),
                summary = stringResource(if (isDefault) R.string.settings_default_yes else R.string.settings_default_no),
                highlight = !isDefault,
                onClick = { SystemActions.openHomeSettings(context) },
                modifier = Modifier.testTag("setting_default_home"),
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.settings_feedback),
                summary = stringResource(R.string.settings_feedback_summary),
                onClick = { openPage(context, FEEDBACK_URL) },
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.app_info),
                summary = stringResource(R.string.settings_version, rememberVersion()),
                onClick = { SystemActions.openOwnAppInfo(context) },
            )
        }
    }
}
