// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import io.github.perihellauncher.core.FontChoice
import io.github.perihellauncher.core.FontSetup
import io.github.perihellauncher.core.FontWeightChoice
import io.github.perihellauncher.core.IconLook
import io.github.perihellauncher.core.IconPlace
import io.github.perihellauncher.core.IconShape
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.perihellauncher.core.LeftPageSetup
import io.github.perihellauncher.core.LeftPart
import io.github.perihellauncher.core.AlphabetIndex
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.DrawerConfig
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.data.SecretStore
import io.github.perihellauncher.data.SearchMemory
import io.github.perihellauncher.ai.SuggestedTab
import io.github.perihellauncher.ai.AiProvider
import io.github.perihellauncher.ai.AiSettings
import io.github.perihellauncher.ai.AiSorter
import io.github.perihellauncher.core.DrawerGrid
import io.github.perihellauncher.data.DesktopStore
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.AppRepository
import io.github.perihellauncher.icons.IconPackInfo
import io.github.perihellauncher.icons.IconPacks
import io.github.perihellauncher.data.DrawerStore
import io.github.perihellauncher.data.ScrubFocus
import io.github.perihellauncher.data.ClockTap
import io.github.perihellauncher.data.GestureStore
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.ScreenAction
import io.github.perihellauncher.core.ScreenGesture
import io.github.perihellauncher.core.ScreenGestures
import io.github.perihellauncher.data.BadgeCorner
import io.github.perihellauncher.data.BadgeOptions
import io.github.perihellauncher.data.BadgeStyle
import io.github.perihellauncher.data.LoadedApp
import io.github.perihellauncher.data.OptionsStore
import io.github.perihellauncher.data.SearchSources
import io.github.perihellauncher.data.ThemeMode
import io.github.perihellauncher.data.ThemeOptions
import io.github.perihellauncher.ui.GridChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import io.github.perihellauncher.core.ScreenPosition
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** The drawer settings: tabs, hidden apps and drawer options. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application, viewModelScope)
    private val store = DrawerStore(application)
    private val desktopStore = DesktopStore(application)
    private val dockStore = DockStore(application)
    private val gestureStore = GestureStore(application)
    private val options = OptionsStore(application)

    val searchSources: StateFlow<SearchSources> = options.searchSources
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSources())
    val badges: StateFlow<BadgeOptions> = options.badges
        .stateIn(viewModelScope, SharingStarted.Eagerly, BadgeOptions())

    val leftSetup: StateFlow<LeftPageSetup> = options.leftSetup
        .stateIn(viewModelScope, SharingStarted.Eagerly, LeftPageSetup())

    fun setQuickPartShown(part: LeftPart, shown: Boolean) = launch { options.editLeftSetup { it.withShown(part, shown) } }
    fun moveQuickPart(part: LeftPart, by: Int) = launch { options.editLeftSetup { it.moved(part, by) } }
    fun setQuickPartRows(part: LeftPart, rows: Int) = launch { options.editLeftSetup { it.withRows(part, rows) } }
    fun resetMostUsed() = launch { options.resetUsage() }
    /** The installed icon packs; read again each time the settings open. */
    val iconPacks: StateFlow<List<IconPackInfo>> = kotlinx.coroutines.flow.flow { emit(IconPacks.installed(application)) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val iconPack: StateFlow<String?> = options.iconPack.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun setIconPack(packageName: String?) = launch { options.setIconPack(packageName) }

    val iconLook: StateFlow<IconLook> = options.iconLook.stateIn(viewModelScope, SharingStarted.Eagerly, IconLook())
    fun setIconShape(value: IconShape) = launch { options.setIconShape(value) }
    fun setIconCorner(value: Int) = launch { options.setIconCorner(value) }
    fun setIconReshapeLegacy(value: Boolean) = launch { options.setIconReshapeLegacy(value) }
    fun setIconShapePacks(value: Boolean) = launch { options.setIconShapePacks(value) }
    fun setIconShadow(value: Boolean) = launch { options.setIconShadow(value) }
    fun setIconWiggle(value: Boolean) = launch { options.setIconWiggle(value) }
    fun setIconSize(place: IconPlace, percent: Int) = launch { options.setIconSize(place, percent) }

    val fontSetup: StateFlow<FontSetup> = options.fontSetup.stateIn(viewModelScope, SharingStarted.Eagerly, FontSetup())
    fun setMainFont(value: FontChoice) = launch { options.setMainFont(value) }
    fun setClockFont(value: FontChoice?) = launch { options.setClockFont(value) }
    fun setLabelSize(value: Int) = launch { options.setLabelSize(value) }
    fun setLabelWeight(value: FontWeightChoice) = launch { options.setLabelWeight(value) }
    fun setClockWeight(value: FontWeightChoice) = launch { options.setClockWeight(value) }

    val theme: StateFlow<ThemeOptions> = options.theme
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeOptions())

    fun setThemeMode(value: ThemeMode) = launch { options.setThemeMode(value) }
    fun setDynamicColor(value: Boolean) = launch { options.setDynamicColor(value) }
    fun setAccent(value: Int) = launch { options.setAccent(value) }
    fun setAccentFromWallpaper(value: Boolean) = launch { options.setAccentFromWallpaper(value) }
    fun setAmoled(value: Boolean) = launch { options.setAmoled(value) }
    fun setDockTransparency(value: Int) = launch { options.setDockTransparency(value) }
    fun setDrawerTransparency(value: Int) = launch { options.setDrawerTransparency(value) }
    fun setPanelTransparency(value: Int) = launch { options.setPanelTransparency(value) }
    fun setBlur(value: Int) = launch { options.setBlur(value) }

    fun setSearchApps(value: Boolean) = launch { options.setSearchApps(value) }
    fun setSearchContacts(value: Boolean) = launch { options.setSearchContacts(value) }
    fun setSearchMessages(value: Boolean) = launch { options.setSearchMessages(value) }
    fun setSearchShortcuts(value: Boolean) = launch { options.setSearchShortcuts(value) }
    fun setSearchSettings(value: Boolean) = launch { options.setSearchSettings(value) }
    fun setSearchCalendar(value: Boolean) = launch { options.setSearchCalendar(value) }
    fun setSearchFiles(value: Boolean) = launch { options.setSearchFiles(value) }
    fun setSearchCalculator(value: Boolean) = launch { options.setSearchCalculator(value) }
    fun setSearchCurrency(value: Boolean) = launch {
        options.setSearchCurrency(value)
        if (value) SearchMemory(getApplication()).refreshRates(force = true)
    }
    fun setSearchRecent(value: Boolean) = launch {
        options.setSearchRecent(value)
        if (!value) SearchMemory(getApplication()).clearRecent()
    }
    fun setSearchAutoOpen(value: Boolean) = launch { options.setSearchAutoOpen(value) }
    fun clearRecentSearches() = launch { SearchMemory(getApplication()).clearRecent() }
    /** The day of the exchange rates, written as the phone writes dates, or null without rates. */
    val ratesDate: StateFlow<String?> = SearchMemory(application).rates
        .map { rates ->
            rates?.date?.let { date ->
                runCatching {
                    java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
                }.getOrDefault(date)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun setBadges(value: Boolean) = launch { options.setBadges(value) }
    fun setBadgeStyle(value: BadgeStyle) = launch { options.setBadgeStyle(value) }
    fun setBadgeCorner(value: BadgeCorner) = launch { options.setBadgeCorner(value) }

    /** Desktop grid: columns, rows and subgrid positioning. */
    val desktopGrid: StateFlow<GridChoice> = desktopStore.layout
        .map { GridChoice(it.columns, it.rows, it.subgrid) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, GridChoice(DesktopLayout.DEFAULT_COLUMNS, DesktopLayout.DEFAULT_ROWS))

    fun setDesktopGrid(choice: GridChoice) = launch {
        desktopStore.update { it.withGrid(choice.columns, choice.rows).withSubgrid(choice.subgrid) }
    }

    /** The desktop grid and its alignment in every screen position. */
    val desktopGrids: StateFlow<Map<ScreenPosition, GridChoice>> = combine(
        ScreenPosition.entries.map { p ->
            combine(desktopStore.layoutFor(p), desktopStore.alignFor(p)) { layout, align -> p to GridChoice(layout.columns, layout.rows, layout.subgrid, align) }
        },
    ) { it.toMap() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun setDesktopGrid(position: ScreenPosition, choice: GridChoice) = launch {
        desktopStore.updateFor(position) { it.withGrid(choice.columns, choice.rows).withSubgrid(choice.subgrid) }
        desktopStore.setAlign(position, choice.align)
    }

    val drawerColumnsAll: StateFlow<Map<ScreenPosition, Int>> = combine(
        ScreenPosition.entries.map { p -> store.columnsFor(p).map { p to it } },
    ) { it.toMap() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun setDrawerColumns(position: ScreenPosition, value: Int) = launch { store.setColumns(position, value) }

    val dockSlotsAll: StateFlow<Map<ScreenPosition, Int>> = combine(
        ScreenPosition.entries.map { p -> dockStore.slotsFor(p).map { p to it } },
    ) { it.toMap() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun setDockSlots(position: ScreenPosition, value: Int) = launch { dockStore.setSlots(position, value) }

    val drawerColumns: StateFlow<Int> = store.columns
        .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerGrid.DEFAULT_COLUMNS)


    val scrollHaptics: StateFlow<Boolean> = store.scrollHaptics
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setScrollHaptics(value: Boolean) = launch { store.setScrollHaptics(value) }

    val drawerReachable: StateFlow<Boolean> = store.reachable
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDrawerReachable(value: Boolean) = launch { store.setReachable(value) }

    val scrubFocus: StateFlow<ScrubFocus> = store.scrubFocus
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScrubFocus.DIM)

    fun setScrubFocus(value: ScrubFocus) = launch { store.setScrubFocus(value) }

    val drawerFoldersLocked: StateFlow<Boolean> = store.foldersLocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDrawerFoldersLocked(value: Boolean) = launch { store.setFoldersLocked(value) }

    val dockSlots: StateFlow<Int> = dockStore.slots
        .stateIn(viewModelScope, SharingStarted.Eagerly, DockPage.DEFAULT_SLOTS)


    val dockEndless: StateFlow<Boolean> = dockStore.endless.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDockEndless(value: Boolean) = launch { dockStore.setEndless(value) }

    val desktopEndless: StateFlow<Boolean> = desktopStore.endless.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDesktopEndless(value: Boolean) = launch { desktopStore.setEndless(value) }

    val widgetOverlap: StateFlow<Boolean> = desktopStore.widgetOverlap.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setWidgetOverlap(value: Boolean) = launch { desktopStore.setWidgetOverlap(value) }

    val allowRotation: StateFlow<Boolean> = options.allowRotation.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAllowRotation(value: Boolean) = launch { options.setAllowRotation(value) }

    val widgetLockBadge: StateFlow<Boolean> = options.widgetLockBadge.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setWidgetLockBadge(value: Boolean) = launch { options.setWidgetLockBadge(value) }

    val dockLeft: StateFlow<Boolean> = dockStore.onLeft.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDockLeft(value: Boolean) = launch { dockStore.setOnLeft(value) }

    val mirrored: StateFlow<Boolean> = dockStore.mirror.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setMirrored(value: Boolean) = launch { dockStore.setMirror(value) }

    val clockTap: StateFlow<ClockTap> = gestureStore.clockTap
        .stateIn(viewModelScope, SharingStarted.Eagerly, ClockTap.ALARMS)

    fun setClockTap(value: ClockTap) = launch { gestureStore.setClockTap(value) }

    val gestureDots: StateFlow<Boolean> = gestureStore.dots
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setGestureDots(on: Boolean) = launch { gestureStore.setDots(on) }

    val screenGestures: StateFlow<ScreenGestures> = gestureStore.screen
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScreenGestures())

    fun setScreenGesture(gesture: ScreenGesture, action: ScreenAction) = launch {
        gestureStore.updateScreen { it.with(gesture, action) }
    }

    val dockSwipe: StateFlow<DockSwipe> = gestureStore.dockSwipe
        .stateIn(viewModelScope, SharingStarted.Eagerly, DockSwipe.OFF)

    fun setDockSwipe(value: DockSwipe) = launch { gestureStore.setDockSwipe(value) }

    val layoutLocked: StateFlow<Boolean> = gestureStore.layoutLocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setLayoutLocked(locked: Boolean) = launch { gestureStore.setLayoutLocked(locked) }

    val config: StateFlow<DrawerConfig> = store.config
        .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerConfig())

    /** All installed apps A-Z, with the user's names. Perihel itself is left out: hiding it would hide the settings. */
    val apps: StateFlow<List<LoadedApp>> = combine(repository.apps, config) { list, cfg ->
        val own = application.packageName
        val named = list
            .filter { it.component.packageName != own || it.entry.isWorkProfile }
            .map { app -> cfg.renamed[app.key]?.let { app.copy(entry = app.entry.copy(label = it)) } ?: app }
        val byKey = named.associateBy { it.key }
        AlphabetIndex.sort(named.map { it.entry }).mapNotNull { byKey[it.key] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val showUnsorted = store.showUnsorted.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val showAll = store.showAll.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val openOnLastTab = store.openOnLastTab.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    init {
        repository.start()
    }

    fun setShowUnsorted(value: Boolean) = launch { store.setShowUnsorted(value) }
    fun setShowAll(value: Boolean) = launch { store.setShowAll(value) }
    fun setOpenOnLastTab(value: Boolean) = launch { store.setOpenOnLastTab(value) }

    fun addTab(name: String) = update { it.withTabAdded(UUID.randomUUID().toString(), name) }
    fun renameTab(id: String, name: String) = update { it.withTabRenamed(id, name) }
    fun removeTab(id: String) = update { it.withTabRemoved(id) }
    fun moveTab(from: Int, to: Int) = update { it.withTabMoved(from, to) }
    fun setTabApp(tabId: String, key: AppKey, inTab: Boolean) = update { cfg ->
        val tab = cfg.tab(tabId) ?: return@update cfg
        cfg.withTabApps(tabId, if (inTab) tab.apps + key else tab.apps - key)
    }

    fun setHidden(key: AppKey, hidden: Boolean) = update { it.withHidden(key, hidden) }

    fun setTabColor(id: String, color: Int?) = update { it.withTabColor(id, color) }

    private val secrets = SecretStore(application)
    val aiSettings: StateFlow<Map<AiProvider, AiSettings>> = secrets.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val aiProvider: StateFlow<AiProvider> = secrets.chosen.stateIn(viewModelScope, SharingStarted.Eagerly, AiProvider.CLAUDE)

    /** The settings of the chosen provider. */
    fun aiCurrent(): AiSettings = aiSettings.value[aiProvider.value] ?: AiSettings(aiProvider.value)

    fun saveAi(settings: AiSettings) = launch { secrets.save(settings) }

    /** The apps AI sorting would look at: those in no own tab yet, or all apps when every app has one. Never the private space. */
    fun aiCandidates(): List<LoadedApp> {
        val cfg = config.value
        val inTab = cfg.tabs.flatMap { it.apps }.toSet()
        val visible = apps.value.filter { it.key !in cfg.hidden && !it.entry.isPrivate }
        return visible.filter { it.key !in inTab }.ifEmpty { visible }
    }

    /**
     * Asks the chosen AI for tabs. Only the app names leave the phone. On failure the result
     * holds the reason, which is also written to the log (tag "Perihel").
     */
    suspend fun aiSort(settings: AiSettings, apps: List<LoadedApp>, language: String): Result<List<SuggestedTab>> =
        runCatching { AiSorter.sort(settings, apps.map { it.label }.distinct(), language) }
            .onFailure { Log.w("Perihel", "AI sorting failed", it) }

    /**
     * Adds the proposed tabs. The AI saw every name once, so an app that is both personal and
     * in the work profile goes into the tab with both copies.
     */
    fun applyAiTabs(tabs: List<SuggestedTab>, apps: List<LoadedApp>) = update { cfg ->
        val names = apps.map { it.label }.distinct()
        tabs.fold(cfg) { acc, tab ->
            val id = UUID.randomUUID().toString()
            val chosen = tab.apps.mapNotNull { names.getOrNull(it) }.toSet()
            acc.withTabAdded(id, tab.name).withTabApps(id, apps.filter { it.label in chosen }.map { it.key }.toSet())
        }
    }

    /**
     * Makes a tab for every kind of app found (named by [names]); [onDone] gets the number
     * of new tabs. Every app present now counts as seen, so it is not sorted again.
     */
    fun makeAutoTabs(names: Map<Int, String>, onDone: (Int) -> Unit) = launch {
        val entries = repository.apps.value.map { it.entry }.filterNot { it.isPrivate }
        var before = 0
        var after = 0
        store.update { cfg ->
            before = cfg.tabs.size
            cfg.withAutoTabs(entries, { names[it].orEmpty() }, { "auto_$it" }).also { after = it.tabs.size }
        }
        onDone(after - before)
    }

    private fun update(change: (DrawerConfig) -> DrawerConfig) = launch { store.update(change) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    override fun onCleared() {
        repository.stop()
    }
}
