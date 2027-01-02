// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import android.widget.Toast
import io.github.perihellauncher.core.AppIconSizes
import io.github.perihellauncher.core.IconLook
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.perihellauncher.R
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.core.WidgetConfirm
import io.github.perihellauncher.core.WidgetKind
import io.github.perihellauncher.core.GridAlign
import io.github.perihellauncher.core.stackable
import io.github.perihellauncher.core.LeftPageSetup
import io.github.perihellauncher.core.LeftPart
import io.github.perihellauncher.core.AppKey
import io.github.perihellauncher.core.IconChoice
import io.github.perihellauncher.core.AppSearch
import io.github.perihellauncher.core.Cell
import io.github.perihellauncher.core.DesktopItem
import io.github.perihellauncher.core.DesktopLayout
import io.github.perihellauncher.core.DockLayout
import io.github.perihellauncher.core.DockPage
import io.github.perihellauncher.core.DrawerConfig
import io.github.perihellauncher.core.DrawerGrid
import io.github.perihellauncher.core.DrawerFolder
import io.github.perihellauncher.core.DrawerItem
import io.github.perihellauncher.core.DrawerTab
import io.github.perihellauncher.core.DrawerTabs
import io.github.perihellauncher.core.GestureAction
import io.github.perihellauncher.core.DockSwipe
import io.github.perihellauncher.core.IconGestures
import io.github.perihellauncher.core.ScreenGestures
import io.github.perihellauncher.core.Swipe
import io.github.perihellauncher.core.TabKind
import io.github.perihellauncher.widget.Widgets
import io.github.perihellauncher.data.AppRepository
import io.github.perihellauncher.data.PrivateSpace
import io.github.perihellauncher.data.BadgeOptions
import io.github.perihellauncher.data.Contact
import io.github.perihellauncher.data.ContactsRepository
import io.github.perihellauncher.data.MessageHit
import io.github.perihellauncher.data.CalendarHit
import io.github.perihellauncher.data.FileHit
import io.github.perihellauncher.data.PerihelHit
import io.github.perihellauncher.data.PhoneSearch
import io.github.perihellauncher.data.SettingHit
import io.github.perihellauncher.data.ShortcutHit
import io.github.perihellauncher.data.StoreHit
import io.github.perihellauncher.data.OptionsStore
import io.github.perihellauncher.data.SearchSources
import io.github.perihellauncher.data.ThemeMode
import io.github.perihellauncher.system.Badges
import io.github.perihellauncher.data.DefaultDock
import io.github.perihellauncher.data.DesktopStore
import io.github.perihellauncher.data.DockStore
import io.github.perihellauncher.data.DrawerStore
import io.github.perihellauncher.data.ScrubFocus
import io.github.perihellauncher.data.ClockTap
import io.github.perihellauncher.data.GestureStore
import io.github.perihellauncher.data.LoadedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import io.github.perihellauncher.data.Service
import io.github.perihellauncher.data.ServiceHit
import io.github.perihellauncher.data.Services
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import io.github.perihellauncher.core.Calculator
import io.github.perihellauncher.core.Conversions
import io.github.perihellauncher.core.Quantity
import io.github.perihellauncher.data.ExchangeRates
import io.github.perihellauncher.data.SearchMemory
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the search found besides apps. */
data class OtherResults(
    val contacts: List<Contact> = emptyList(),
    val messages: List<MessageHit> = emptyList(),
    val shortcuts: List<ShortcutHit> = emptyList(),
    val settings: List<SettingHit> = emptyList(),
    /** Perihel's own settings. */
    val perihel: List<PerihelHit> = emptyList(),
    val calendar: List<CalendarHit> = emptyList(),
    val files: List<FileHit> = emptyList(),
    /** The app stores that can look for what was typed, for when nothing is found. */
    val stores: List<StoreHit> = emptyList(),
) {
    val isEmpty: Boolean get() = perihel.isEmpty() && onlyApps

    /** Nothing that keeps the only app left from opening by itself; a mere mention in a setting's explanation does not. */
    val leavesAppAlone: Boolean get() = perihel.none { it.byName } && onlyApps

    private val onlyApps: Boolean
        get() = contacts.isEmpty() && messages.isEmpty() && shortcuts.isEmpty() && settings.isEmpty() && calendar.isEmpty() && files.isEmpty()
}

/**
 * The answer to a sum or a conversion, shown above the results: [title] is the answer,
 * [subtitle] what was asked (and for money, the date of the rate). A tap copies [copy].
 */
data class SearchAnswer(val title: String, val subtitle: String, val copy: String)

/** Something in a drawer tab, ready to draw. */
sealed interface UiItem {
    val id: String

    data class App(val app: LoadedApp) : UiItem {
        override val id: String get() = app.key.serialize()
    }

    data class Folder(val folder: DrawerFolder, val apps: List<LoadedApp>) : UiItem {
        override val id: String get() = "folder:" + folder.id
    }
}

/** A header with the items under it. */
data class UiSection(val letter: String, val items: List<UiItem>)

/** An icon on a desktop page, ready to draw. */
sealed interface UiDesktopItem {
    val id: String
    val cell: Cell

    data class App(override val id: String, override val cell: Cell, val app: LoadedApp) : UiDesktopItem

    data class Folder(override val id: String, override val cell: Cell, val name: String, val apps: List<LoadedApp>) : UiDesktopItem

    data class Widget(
        override val id: String,
        override val cell: Cell,
        val width: Int,
        val height: Int,
        val kind: WidgetKind,
        /** The other widgets of a stack, after [kind]. */
        val more: List<WidgetKind> = emptyList(),
        val vertical: Boolean = true,
        val bare: Boolean = false,
        /** Which widget of the stack is on screen, for the menu. */
        val shown: Int = 0,
        /** Which widgets ask for a confirmation before a tap reaches them, and how. */
        val locks: Map<WidgetKind, WidgetConfirm> = emptyMap(),
    ) : UiDesktopItem {
        fun confirmOf(kind: WidgetKind): WidgetConfirm = locks[kind] ?: WidgetConfirm.OFF
        val kinds: List<WidgetKind> get() = listOf(kind) + more
        val isStack: Boolean get() = more.isNotEmpty()
        val shownKind: WidgetKind get() = kinds.getOrElse(shown) { kind }
    }
}

/** Where a widget goes: the middle screen, or a desktop page. */
sealed interface WidgetPlace {
    data object Center : WidgetPlace
    data class Desktop(val page: Int) : WidgetPlace
}

/** The desktop pages with their grid size. */
data class UiDesktop(val columns: Int, val rows: Int, val pages: List<List<UiDesktopItem>>, val subgrid: Boolean = false)

/** One drawer tab. [name] is null for the built-in tabs, which get a translated name. */
/** A drawer tab as shown; [color] is the user's ARGB colour for it, or null. */
data class UiTab(val id: String, val kind: TabKind, val name: String?, val sections: List<UiSection>, val color: Int? = null)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application, viewModelScope)
    private val dockStore = DockStore(application)
    private val drawerStore = DrawerStore(application)
    private val desktopStore = DesktopStore(application)
    private val gestureStore = GestureStore(application)
    private val optionsStore = OptionsStore(application)
    private val contacts = ContactsRepository(application)
    val phoneSearch = PhoneSearch(application)
    private val searchMemory = SearchMemory(application)
    private val services = Services(application)

    /** Whether Perihel may read contacts and messages; checked again each time the launcher comes back. */
    private val canReadContacts = MutableStateFlow(contacts.canReadContacts())
    private val canReadMessages = MutableStateFlow(contacts.canReadMessages())
    private val canReadCalendar = MutableStateFlow(phoneSearch.canReadCalendar())
    private val canReadFiles = MutableStateFlow(phoneSearch.canReadFiles())

    fun refreshPermissions() {
        canReadContacts.value = contacts.canReadContacts()
        canReadMessages.value = contacts.canReadMessages()
        canReadCalendar.value = phoneSearch.canReadCalendar()
        canReadFiles.value = phoneSearch.canReadFiles()
        // Apps may have changed their shortcuts in the meantime.
        phoneSearch.forgetShortcuts()
    }

    val contactsAllowed: StateFlow<Boolean> = canReadContacts

    /** The starred contacts for the left page. */
    val favourites: StateFlow<List<Contact>> = canReadContacts
        .flatMapLatest { allowed -> if (allowed) contacts.starred() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Which parts the Quick page shows, in which order and how high. */
    val leftSetup: StateFlow<LeftPageSetup> = optionsStore.leftSetup
        .stateIn(viewModelScope, SharingStarted.Eagerly, LeftPageSetup())

    /** Folds a part of the Quick page to its header, or opens it again. */
    fun setQuickPartCollapsed(part: LeftPart, collapsed: Boolean) {
        viewModelScope.launch { optionsStore.editLeftSetup { it.withCollapsed(part, collapsed) } }
    }

    /** The keys of the apps pinned to the Quick page. */
    val pinnedKeys: StateFlow<List<AppKey>> = optionsStore.pinned
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setPinned(app: LoadedApp, pinned: Boolean) {
        viewModelScope.launch { optionsStore.setPinned(app.key, pinned) }
    }

    fun movePinned(key: AppKey, index: Int) {
        viewModelScope.launch { optionsStore.movePinned(key, index) }
    }

    /** Leaves an app out of the most used apps until they are reset in the settings. */
    fun hideFromMostUsed(app: LoadedApp) {
        viewModelScope.launch { optionsStore.hideFromUsage(app.key) }
    }

    val badgeOptions: StateFlow<BadgeOptions> = optionsStore.badges
        .stateIn(viewModelScope, SharingStarted.Eagerly, BadgeOptions())

    val badgeCounts = Badges.counts

    private val searchSources: StateFlow<SearchSources> = optionsStore.searchSources
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSources())

    val drawerConfig: StateFlow<DrawerConfig> = drawerStore.config
        .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerConfig())

    /** Installed apps with the names the user gave them. */
    private val namedApps: StateFlow<List<LoadedApp>> = combine(repository.apps, drawerConfig) { apps, config ->
        apps.map { app -> withName(app, config) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val appsByKey: StateFlow<Map<AppKey, LoadedApp>> = namedApps
        .map { list -> list.associateBy { it.key } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val tabOptions = combine(drawerStore.showUnsorted, drawerStore.showAll) { unsorted, all -> unsorted to all }

    /** The private space, shown as the Secure tab; null when there is none. */
    val privateSpace: StateFlow<PrivateSpace?> = repository.privateSpace

    fun setPrivateLocked(locked: Boolean) = repository.setPrivateLocked(locked)

    /** Opens Android's settings of the private space. */
    fun openPrivateSpaceSettings(context: android.content.Context) {
        val sender = repository.privateSpaceSettings() ?: return
        runCatching { context.startIntentSender(sender, null, 0, 0, 0) }
    }

    private val hasPrivateSpace = repository.privateSpace.map { it != null }.distinctUntilChanged()

    val tabs: StateFlow<List<UiTab>> = combine(namedApps, drawerConfig, tabOptions, hasPrivateSpace) { apps, config, (unsorted, all), private ->
        val byKey = apps.associateBy { it.key }
        DrawerTabs.build(config, apps.map { it.entry }, unsorted, all, private).map { tab ->
            UiTab(
                id = tab.id,
                kind = tab.kind,
                name = tab.name,
                color = config.tab(tab.id)?.color,
                sections = tab.sections.map { section ->
                    UiSection(
                        section.letter,
                        section.items.mapNotNull { item ->
                            when (item) {
                                is DrawerItem.App -> byKey[item.entry.key]?.let { UiItem.App(it) }
                                is DrawerItem.Folder -> UiItem.Folder(item.folder, item.apps.mapNotNull { byKey[it.key] })
                            }
                        },
                    )
                },
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The user's own tabs, for the edit dialog. */
    val ownTabs: StateFlow<List<DrawerTab>> = drawerConfig
        .map { it.tabs }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Where the grids stand in the position shown now, when the screen is wider than they need. */
    val gridAlign: StateFlow<GridAlign> = desktopStore.align.stateIn(viewModelScope, SharingStarted.Eagerly, GridAlign.FILL)

    val drawerColumns: StateFlow<Int> = drawerStore.columns
        .stateIn(viewModelScope, SharingStarted.Eagerly, DrawerGrid.DEFAULT_COLUMNS)

    val scrollHaptics: StateFlow<Boolean> = drawerStore.scrollHaptics
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val drawerReachable: StateFlow<Boolean> = drawerStore.reachable
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val drawerFoldersLocked: StateFlow<Boolean> = drawerStore.foldersLocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val scrubFocus: StateFlow<ScrubFocus> = drawerStore.scrubFocus
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScrubFocus.DIM)

    val openOnLastTab: StateFlow<Boolean> = drawerStore.openOnLastTab
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** The tab id saved last time, read once at start. */
    suspend fun savedLastTab(): String? = drawerStore.lastTab.first()

    fun setLastTab(id: String) {
        viewModelScope.launch { drawerStore.setLastTab(id) }
    }

    /** The desktops. Apps that are no longer installed are left out (and folders shrink). */
    val desktop: StateFlow<UiDesktop> = combine(desktopStore.layout, appsByKey) { layout, byKey ->
        val clean = if (byKey.isEmpty()) layout else layout.keepOnly(byKey.keys)
        UiDesktop(
            columns = clean.columns,
            rows = clean.rows,
            subgrid = clean.subgrid,
            pages = clean.pages.map { page ->
                page.items.mapNotNull { item ->
                    when (item) {
                        is DesktopItem.App -> byKey[item.key]?.let { UiDesktopItem.App(item.id, item.cell, it) }
                        is DesktopItem.Folder -> UiDesktopItem.Folder(item.id, item.cell, item.name, item.apps.mapNotNull { byKey[it] })
                        is DesktopItem.Widget -> item.toUi()
                    }
                }
            },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiDesktop(DesktopLayout.DEFAULT_COLUMNS, DesktopLayout.DEFAULT_ROWS, listOf(emptyList())))

    /** The widgets on the middle screen, on the grid of the desktops. */
    val center: StateFlow<UiDesktop> = desktopStore.center.map { layout ->
        UiDesktop(
            columns = layout.columns,
            rows = layout.rows,
            pages = listOf(layout.pages.first().items.filterIsInstance<DesktopItem.Widget>().map { it.toUi() }),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiDesktop(DesktopLayout.DEFAULT_COLUMNS, DesktopLayout.DEFAULT_ROWS, listOf(emptyList())))

    private fun DesktopItem.Widget.toUi() = UiDesktopItem.Widget(id, cell, width, height, kind, more, vertical, bare, locks = locks)

    val widgetOverlap: StateFlow<Boolean> = desktopStore.widgetOverlap
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Puts [kind] on top of the stack [targetId] (a single widget becomes a stack). */
    fun stackWidget(place: WidgetPlace, targetId: String, kind: WidgetKind) =
        updateWidgets(place) { it.withStacked(targetId, listOf(kind)) }

    /** Moves widget (or stack) [id] onto the stack [targetId], also from the other screen. */
    fun moveWidgetOntoStack(place: WidgetPlace, id: String, to: WidgetPlace, targetId: String) {
        if (place == to) {
            updateWidgets(place) { it.withMovedOntoStack(id, targetId) }
            return
        }
        viewModelScope.launch {
            val from = if (place == WidgetPlace.Center) desktopStore.center.first() else desktopStore.layout.first()
            val widget = from.item(id)?.second as? DesktopItem.Widget ?: return@launch
            if (widget.kinds.any { !it.stackable() }) return@launch
            update(place) { it.withRemoved(id) }
            update(to) { it.withStacked(targetId, widget.kinds, widget.locks) }
        }
    }

    fun takeFromStack(place: WidgetPlace, id: String, index: Int) = updateWidgets(place) { it.withTakenFromStack(id, index, newId()) }

    fun dissolveStack(place: WidgetPlace, id: String) = updateWidgets(place) { layout -> layout.withStackDissolved(id) { newId() } }

    fun reorderStack(place: WidgetPlace, id: String, from: Int, to: Int) = updateWidgets(place) { it.withStackReordered(id, from, to) }

    fun setStackVertical(place: WidgetPlace, id: String, vertical: Boolean) = updateWidgets(place) { it.withStackVertical(id, vertical) }

    fun setWidgetBare(place: WidgetPlace, id: String, bare: Boolean) = updateWidgets(place) { it.withWidgetBare(id, bare) }

    fun setWidgetConfirm(place: WidgetPlace, id: String, kind: WidgetKind, confirm: WidgetConfirm) =
        updateWidgets(place) { it.withWidgetConfirm(id, kind, confirm) }

    fun setWidgetOverlap(on: Boolean) {
        viewModelScope.launch { desktopStore.setWidgetOverlap(on) }
    }

    /** Removes widget [index] of stack [id] for good, and frees its Android widget id. */
    fun removeFromStack(place: WidgetPlace, id: String, index: Int) {
        viewModelScope.launch {
            val layout = if (place == WidgetPlace.Center) desktopStore.center.first() else desktopStore.layout.first()
            val stack = layout.item(id)?.second as? DesktopItem.Widget ?: return@launch
            val kind = stack.kinds.getOrNull(index) ?: return@launch
            if (!stack.isStack) {
                removeWidget(place, id)
                return@launch
            }
            val newId = newId()
            update(place) { it.withTakenFromStack(id, index, newId).withRemoved(newId) }
            if (kind is WidgetKind.System) runCatching { Widgets.host(getApplication()).deleteAppWidgetId(kind.widgetId) }
        }
    }

    // Widgets

    /** Places a widget of [width] by [height] cells at [cell], or on the nearest free spot. */
    fun placeWidget(place: WidgetPlace, cell: Cell, width: Int, height: Int, kind: WidgetKind) {
        val widget = DesktopItem.Widget(newId(), cell, width, height, kind)
        updateWidgets(place) { it.withWidget((place as? WidgetPlace.Desktop)?.page ?: 0, widget) }
    }

    fun moveWidget(place: WidgetPlace, id: String, to: WidgetPlace, cell: Cell) {
        if (place == to) {
            updateWidgets(place) { it.withMoved(id, (place as? WidgetPlace.Desktop)?.page ?: 0, cell, folderName) }
            return
        }
        // Between the middle screen and the desktops.
        viewModelScope.launch {
            val from = if (place == WidgetPlace.Center) desktopStore.center.first() else desktopStore.layout.first()
            val widget = from.item(id)?.second as? DesktopItem.Widget ?: return@launch
            // First onto the other screen: when there is no room there, it stays where it was.
            if (update(to) { it.withWidget((to as? WidgetPlace.Desktop)?.page ?: 0, widget.copy(cell = cell)) }) {
                update(place) { it.withRemoved(id) }
            }
        }
    }

    fun resizeWidget(place: WidgetPlace, id: String, cell: Cell, width: Int, height: Int) =
        updateWidgets(place) { it.withWidgetResized(id, cell, width, height) }

    /** Takes a widget off the screen, and frees its Android widget id. */
    fun removeWidget(place: WidgetPlace, id: String) {
        viewModelScope.launch {
            val layout = if (place == WidgetPlace.Center) desktopStore.center.first() else desktopStore.layout.first()
            val kinds = (layout.item(id)?.second as? DesktopItem.Widget)?.kinds.orEmpty()
            update(place) { it.withRemoved(id) }
            kinds.filterIsInstance<WidgetKind.System>().forEach { kind ->
                runCatching { Widgets.host(getApplication()).deleteAppWidgetId(kind.widgetId) }
            }
        }
    }

    private fun updateWidgets(place: WidgetPlace, change: (DesktopLayout) -> DesktopLayout) {
        viewModelScope.launch { update(place, change) }
    }

    /** Saves a change of widgets; false when the middle screen has no room for it. */
    private suspend fun update(place: WidgetPlace, change: (DesktopLayout) -> DesktopLayout): Boolean {
        if (place != WidgetPlace.Center) {
            desktopStore.update(change)
            return true
        }
        val saved = desktopStore.updateCenter(change)
        if (!saved) {
            Toast.makeText(getApplication(), R.string.widget_no_room, Toast.LENGTH_SHORT).show()
            // A new widget that found no room gives its Android widget id back.
            releaseUnusedWidgets()
        }
        return saved
    }

    /** Puts the widget with a new Android id in place of [old] on every screen. */
    fun replaceWidgetKind(old: WidgetKind.System, new: WidgetKind.System) {
        viewModelScope.launch {
            desktopStore.update { it.withWidgetKindReplaced(old, new) }
            desktopStore.updateCenter { it.withWidgetKindReplaced(old, new) }
        }
    }

    /**
     * A restored backup, or one from another phone, holds widget ids that Android no longer
     * knows. Each such widget gets a new id for the same widget when Android allows that without
     * asking and the widget needs no setup; the others show a tile to add them again with a tap.
     */
    private suspend fun repairWidgets() {
        val tried = mutableSetOf<WidgetKind.System>()
        combine(desktopStore.layout, desktopStore.center) { desktops, center ->
            (desktops.pages + center.pages).flatMap { it.items }
                .flatMap { (it as? DesktopItem.Widget)?.kinds.orEmpty() }
                .filterIsInstance<WidgetKind.System>()
                .toSet()
        }.distinctUntilChanged().collect { kinds ->
            val app = getApplication<Application>()
            kinds.filter { it !in tried && Widgets.info(app, it) == null }.forEach { kind ->
                tried += kind
                val info = Widgets.providerOf(app, kind) ?: return@forEach
                if (Widgets.needsSetup(info)) return@forEach
                val host = Widgets.host(app)
                val id = host.allocateAppWidgetId()
                val bound = runCatching { Widgets.manager(app).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
                if (!bound) {
                    host.deleteAppWidgetId(id)
                    return@forEach
                }
                val new = WidgetKind.System(id, kind.provider, kind.userSerial)
                tried += new
                desktopStore.update { it.withWidgetKindReplaced(kind, new) }
                desktopStore.updateCenter { it.withWidgetKindReplaced(kind, new) }
            }
        }
    }

    /** Frees widget ids that no screen uses (an add that was cancelled, a widget of a removed app). */
    private suspend fun releaseUnusedWidgets() {
        val used = desktopStore.layout.first().systemWidgetIds() + desktopStore.center.first().systemWidgetIds()
        runCatching { Widgets.releaseUnused(getApplication(), used) }
    }

    private val dockPage = MutableStateFlow(DockLayout.of(DockPage.EMPTY))

    /** The apps on every dock page. */
    val dock: StateFlow<List<List<LoadedApp>>> = combine(dockPage, appsByKey) { layout, byKey ->
        layout.pages.map { page -> page.apps.mapNotNull { byKey[it] } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf(emptyList()))

    val dockEndless: StateFlow<Boolean> = dockStore.endless
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val dockLeft: StateFlow<Boolean> = dockStore.onLeft
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val mirrored: StateFlow<Boolean> = dockStore.mirror
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val desktopEndless: StateFlow<Boolean> = desktopStore.endless
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val searchQuery = MutableStateFlow("")

    /** Hidden apps are never found. */
    val searchResults: StateFlow<List<LoadedApp>> = combine(searchQuery, namedApps, drawerConfig, searchSources) { query, list, config, sources ->
        if (!sources.apps) return@combine emptyList()
        val visible = list.filter { it.key !in config.hidden }
        val byKey = visible.associateBy { it.key }
        AppSearch.search(visible.map { it.entry }, query, SEARCH_LIMIT).mapNotNull { byKey[it.key] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Whether to open the only app left by itself. */
    val autoOpen: StateFlow<Boolean> = searchSources.map { it.autoOpen }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The apps last opened from the search, newest first, while nothing is typed. */
    val recentSearches: StateFlow<List<LoadedApp>> = combine(searchMemory.recent, appsByKey, drawerConfig, searchSources) { keys, byKey, config, sources ->
        if (!sources.recent) emptyList() else keys.filter { it !in config.hidden }.mapNotNull { byKey[it] }.filterNot { it.entry.isPrivate }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** A sum, a unit or (full edition, when turned on) money that the query asks for. */
    val searchAnswer: StateFlow<SearchAnswer?> = combine(searchQuery, searchSources, searchMemory.rates) { query, sources, rates ->
        if (query.isBlank()) null else answerFor(query.trim(), sources, rates)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun answerFor(query: String, sources: SearchSources, rates: ExchangeRates?): SearchAnswer? {
        val decimal = DecimalFormatSymbols.getInstance().decimalSeparator
        if (sources.calculator) {
            Calculator.evaluate(query)?.let { value ->
                val text = Calculator.format(value, decimal)
                return SearchAnswer(title = "= $text", subtitle = query, copy = text)
            }
        }
        val money = if (sources.currency && BuildConfig.FULL_EDITION) rates else null
        val conversion = Conversions.convert(query, money?.rates) ?: return null
        val isMoney = conversion.from.quantity == Quantity.MONEY
        if (!isMoney && !sources.calculator) return null
        val digits = if (isMoney) 2 else 6
        fun number(value: Double) = if (isMoney) {
            String.format(java.util.Locale.getDefault(), "%.2f", value)
        } else {
            Calculator.format(value, decimal, digits)
        }
        val result = number(conversion.result)
        val asked = "${Calculator.format(conversion.amount, decimal)} ${conversion.from.symbol}"
        val subtitle = if (isMoney && money != null) {
            val date = runCatching { LocalDate.parse(money.date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(money.date)
            getApplication<Application>().getString(R.string.search_rate_date, asked, date)
        } else {
            asked
        }
        return SearchAnswer(title = "= $result ${conversion.to.symbol}", subtitle = subtitle, copy = result)
    }

    /** The search opened: fetch today's exchange rates if they are wanted and old. */
    fun onSearchOpened() {
        if (searchSources.value.currency) viewModelScope.launch { searchMemory.refreshRates() }
    }

    /** An app opened from the search, for the row of recent ones. */
    fun rememberSearched(app: LoadedApp) {
        if (searchSources.value.recent && !app.entry.isPrivate) viewModelScope.launch { searchMemory.remember(app.key) }
    }

    /**
     * What the connected services found (full edition), by service. Asked only from three
     * letters on and after a pause in typing, so not every key press becomes a request.
     */
    val serviceResults: StateFlow<List<ServiceHit>> = combine(searchQuery.debounce(SERVICE_DEBOUNCE_MS), services.accounts) { query, accounts -> query.trim() to accounts }
        .mapLatest { (query, accounts) ->
            if (!BuildConfig.FULL_EDITION || query.length < SERVICE_MIN || accounts.isEmpty()) return@mapLatest emptyList()
            coroutineScope {
                accounts.map { account -> async { services.search(account.service, query, SERVICE_LIMIT) } }.awaitAll().flatten()
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Everything else that matches the search, each source only when turned on and allowed. */
    val otherResults: StateFlow<OtherResults> = combine(
        searchQuery.debounce(SEARCH_DEBOUNCE_MS),
        searchSources,
        combine(canReadContacts, canReadMessages, canReadCalendar, canReadFiles) { c, m, cal, f -> listOf(c, m, cal, f) },
        combine(namedApps, drawerConfig) { list, config -> list.filter { it.key !in config.hidden } },
    ) { query, sources, allowed, apps ->
        SearchRequest(
            query = query,
            contacts = sources.contacts && allowed[0],
            messages = sources.messages && allowed[1],
            calendar = sources.calendar && allowed[2],
            files = sources.files && allowed[3],
            shortcuts = sources.shortcuts,
            settings = sources.settings,
            apps = apps,
        )
    }
        .mapLatest { request ->
            if (request.query.isBlank()) return@mapLatest OtherResults()
            val q = request.query
            OtherResults(
                contacts = if (request.contacts) contacts.searchContacts(q, CONTACT_LIMIT) else emptyList(),
                messages = if (request.messages) contacts.searchMessages(q, MESSAGE_LIMIT) else emptyList(),
                shortcuts = if (request.shortcuts) phoneSearch.searchShortcuts(request.apps, q, OTHER_LIMIT, people = request.contacts) else emptyList(),
                settings = if (request.settings) phoneSearch.searchSettings(q, OTHER_LIMIT) else emptyList(),
                perihel = if (request.settings) phoneSearch.searchPerihel(q, PERIHEL_LIMIT) else emptyList(),
                calendar = if (request.calendar) phoneSearch.searchCalendar(q, OTHER_LIMIT) else emptyList(),
                files = if (request.files) phoneSearch.searchFiles(q, OTHER_LIMIT) else emptyList(),
                stores = phoneSearch.stores(q),
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, OtherResults())

    private data class SearchRequest(
        val query: String,
        val contacts: Boolean,
        val messages: Boolean,
        val calendar: Boolean,
        val files: Boolean,
        val shortcuts: Boolean,
        val settings: Boolean,
        val apps: List<LoadedApp>,
    )

    /** The apps pinned to the Quick page that are still installed, in their order. */
    val pinned: StateFlow<List<LoadedApp>> = combine(optionsStore.pinned, namedApps) { keys, list ->
        val byKey = list.associateBy { it.key }
        keys.mapNotNull { byKey[it] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * The most opened apps for the Quick page, as many as its rows hold. Hidden apps stay
     * hidden; pinned apps and apps left out on purpose are not repeated here.
     */
    val mostUsed: StateFlow<List<LoadedApp>> = combine(
        combine(optionsStore.usage, optionsStore.usageHidden, optionsStore.pinned, ::Triple),
        namedApps,
        drawerConfig,
        optionsStore.leftSetup,
    ) { (usage, left, pins), list, config, setup ->
        val skip = config.hidden + left + pins
        // The private space stays out of sight, also while it is unlocked.
        val visible = list.filter { it.key !in skip && !it.entry.isPrivate }
        val byKey = visible.associateBy { it.key }
        usage.top(visible.map { it.entry }, setup.rows(LeftPart.MOST_USED) * QUICK_COLUMNS).mapNotNull { byKey[it.key] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The quick light/dark switch: picks one on purpose instead of following the system. */
    fun setDark(dark: Boolean) {
        viewModelScope.launch { optionsStore.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
    }

    // Icon gestures

    val gestures: StateFlow<IconGestures> = gestureStore.gestures
        .stateIn(viewModelScope, SharingStarted.Eagerly, IconGestures.EMPTY)

    val clockTap: StateFlow<ClockTap> = gestureStore.clockTap
        .stateIn(viewModelScope, SharingStarted.Eagerly, ClockTap.ALARMS)

    val gestureDots: StateFlow<Boolean> = gestureStore.dots
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Every app, hidden ones too, by name: to pick from for a swipe or a hidden folder. */
    val allApps: StateFlow<List<LoadedApp>> = namedApps
        .map { list -> list.filterNot { it.entry.isPrivate }.sortedBy { it.label.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun appFor(key: AppKey): LoadedApp? = appsByKey.value[key]

    val screenGestures: StateFlow<ScreenGestures> = gestureStore.screen
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScreenGestures())

    val dockSwipe: StateFlow<DockSwipe> = gestureStore.dockSwipe
        .stateIn(viewModelScope, SharingStarted.Eagerly, DockSwipe.OFF)

    val widgetLockBadge: StateFlow<Boolean> = optionsStore.widgetLockBadge
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val layoutLocked: StateFlow<Boolean> = gestureStore.layoutLocked
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setLayoutLocked(locked: Boolean) {
        viewModelScope.launch { gestureStore.setLayoutLocked(locked) }
    }

    fun setGesture(target: String, swipe: Swipe, action: GestureAction?) {
        viewModelScope.launch { gestureStore.update { it.with(target, swipe, action) } }
    }

    /** A desktop icon moves to the dock, and takes its swipes along. */
    fun moveDesktopToDock(itemId: String, key: AppKey) {
        viewModelScope.launch {
            gestureStore.update { it.moved(itemId, IconGestures.dockTarget(key)) }
            desktopStore.update { it.withRemoved(itemId) }
        }
    }

    /** A dock icon moves to the desktop, and takes its swipes along unless it lands in a folder. */
    fun moveDockToDesktop(page: Int, cell: Cell, app: LoadedApp) {
        val id = newId()
        viewModelScope.launch {
            // Not onto a widget: the icon stays in the dock.
            if (desktopStore.layout.first().itemCovering(page, cell) is DesktopItem.Widget) return@launch
            desktopStore.update { it.withAppDropped(page, cell, app.key, id, folderName) }
            val loose = desktopStore.layout.first().item(id)?.second is DesktopItem.App
            if (loose) gestureStore.update { it.moved(IconGestures.dockTarget(app.key), id) }
            removeFromDock(app)
        }
    }

    /** Forgets the swipes of icons that are gone, once the dock and the apps are known. */
    private suspend fun cleanGestures() {
        repository.loaded.first { it }
        combine(desktopStore.layout, dockPage, appsByKey) { layout, dock, byKey -> Triple(layout, dock, byKey) }
            .debounce(GESTURE_CLEAN_DELAY_MS)
            .collect { (layout, dock, byKey) ->
                if (byKey.isEmpty()) return@collect
                val targets = layout.pages.flatMap { page -> page.items.map { it.id } }.toSet() +
                    dock.apps.map { IconGestures.dockTarget(it) }
                gestureStore.update { it.keepOnly(targets, byKey.keys) }
                gestureStore.updateScreen { it.keepOnly(byKey.keys) }
            }
    }

    /** Counts an app for the most used ones; what is opened in the private space is not kept. */
    fun recordLaunch(app: LoadedApp) {
        if (app.entry.isPrivate) return
        viewModelScope.launch { optionsStore.recordLaunch(app.key) }
    }

    /** Set once the saved dock is read, so swipes on dock icons are not cleaned up before that. */
    private val dockLoaded = MutableStateFlow(false)

    init {
        repository.start()
        viewModelScope.launch {
            loadDock()
        }
        viewModelScope.launch {
            dockLoaded.first { it }
            cleanGestures()
        }
        viewModelScope.launch { sortNewApps() }
        viewModelScope.launch {
            releaseUnusedWidgets()
            repairWidgets()
        }
    }

    /**
     * Newly installed apps join the automatic tab of their kind. Apps seen before never
     * come back by themselves, so an app taken out of an automatic tab stays out.
     */
    private suspend fun sortNewApps() {
        repository.loaded.first { it }
        repository.apps.collect { apps ->
            if (apps.isEmpty()) return@collect
            // What is in the private space is not written down.
            val (inPrivate, others) = apps.partition { it.entry.isPrivate }
            val installed = others.map { it.key.serialize() }.toSet()
            val known = drawerStore.knownApps.first()
            if (known != null) {
                // The private space's apps only ever show in the Secure tab.
                val fresh = others.filter { it.key.serialize() !in known }.map { it.entry }
                if (fresh.isNotEmpty()) drawerStore.update { it.withNewApps(fresh) }
            }
            val all = known.orEmpty() + installed - inPrivate.map { it.key.serialize() }.toSet()
            if (all != known) drawerStore.setKnownApps(all)
        }
    }

    private suspend fun loadDock() {
        val saved = dockStore.layout.first()
        if (saved != null) {
            dockPage.value = saved
        } else {
            // First start: wait for the app list, then fill the dock with the default apps.
            repository.loaded.first { it }
            val initial = DockLayout.of(DefaultDock.build(getApplication(), repository.apps.value))
                .withSlots(dockStore.slots.first())
            dockPage.value = initial
            dockStore.save(initial)
        }
        dockLoaded.value = true
        // Follows changes made in the settings, such as the number of places.
        dockStore.layout.collect { layout -> if (layout != null && layout != dockPage.value) dockPage.value = layout }
    }

    val drawerButton: StateFlow<Boolean> = dockStore.drawerButton
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setDrawerButton(visible: Boolean) {
        viewModelScope.launch { dockStore.setDrawerButton(visible) }
    }

    /**
     * Drops [app] at [index] on dock page [page] (one past the last makes a new page); an app
     * already in the dock moves. Returns the page the app ends up on, or null when that page
     * is full.
     */
    fun dropOnDock(app: LoadedApp, page: Int, index: Int): Int? {
        val current = dockPage.value
        val updated = current.withInserted(page, app.key, index)
        if (updated == current) return current.pageOf(app.key).takeIf { it == page }
        updateDock(updated)
        return updated.pageOf(app.key)
    }

    fun setDockEndless(value: Boolean) {
        viewModelScope.launch { dockStore.setEndless(value) }
    }

    fun removeFromDock(app: LoadedApp) = updateDock(dockPage.value.withRemoved(app.key))

    private fun updateDock(page: DockLayout) {
        dockPage.value = page
        viewModelScope.launch { dockStore.save(page) }
    }

    // Drawer arrangement

    /** Saves the edit dialog: a new name (blank = original) and the own tabs the app is in. */
    val iconPack: StateFlow<String?> = optionsStore.iconPack.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val iconLook: StateFlow<IconLook> = optionsStore.iconLook.stateIn(viewModelScope, SharingStarted.Eagerly, IconLook())
    val appIconSizes: StateFlow<AppIconSizes> =
        optionsStore.appIconSizes.stateIn(viewModelScope, SharingStarted.Eagerly, AppIconSizes())

    /** The size of one icon in percent, on top of the size of its place. */
    fun setAppIconSize(key: AppKey, percent: Int) {
        viewModelScope.launch { optionsStore.setAppIconSize(key, percent) }
    }

    /** Another icon for one app; null follows the icon pack again. */
    fun setIconChoice(key: AppKey, choice: IconChoice?) {
        viewModelScope.launch { optionsStore.setIconChoice(key, choice) }
    }

    fun editApp(key: AppKey, name: String, nicknames: String, tabIds: Set<String>) = updateDrawer {
        it.withRenamed(key, name).withNicknames(key, nicknames).withAppTabs(key, tabIds)
    }

    /** An app dropped on another app in tab [tabId] makes a folder, or joins the target's folder. */
    fun dropOnApp(tabId: String, dragged: AppKey, target: AppKey) {
        val name = getApplication<Application>().getString(R.string.folder_default_name)
        updateDrawer { it.withAppDroppedOnApp(UUID.randomUUID().toString(), tabId, name, dragged, target) }
    }

    fun dropOnFolder(folderId: String, dragged: AppKey) = updateDrawer { it.withAddedToFolder(folderId, dragged) }

    fun removeFromFolder(folderId: String, key: AppKey) = updateDrawer { it.withRemovedFromFolder(folderId, key) }

    fun renameFolder(folderId: String, name: String) {
        if (name.isNotBlank()) updateDrawer { it.withFolderRenamed(folderId, name) }
    }

    fun removeFolder(folderId: String) = updateDrawer { it.withFolderRemoved(folderId) }

    // Desktops

    private val folderName: String get() = getApplication<Application>().getString(R.string.folder_default_name)

    private fun newId(): String = UUID.randomUUID().toString()

    /** Puts [key] on [cell] of [page]; on an app it makes a folder, on a folder it joins it. */
    fun dropOnDesktop(page: Int, cell: Cell, key: AppKey) = updateDesktop { it.withAppDropped(page, cell, key, newId(), folderName) }

    fun moveOnDesktop(id: String, page: Int, cell: Cell) = updateDesktop { it.withMoved(id, page, cell, folderName) }

    fun removeFromDesktop(id: String) = updateDesktop { it.withRemoved(id) }

    fun removeFromDesktopFolder(folderId: String, key: AppKey) = updateDesktop { it.withRemovedFromFolder(folderId, key, newId()) }

    fun takeFromDesktopFolder(folderId: String, key: AppKey, page: Int, cell: Cell) =
        updateDesktop { it.withTakenFromFolder(folderId, key, page, cell, newId(), folderName) }

    fun leaveDesktopFolder(folderId: String, key: AppKey) = updateDesktop { it.withLeftFolder(folderId, key) }

    fun renameDesktopFolder(folderId: String, name: String) {
        if (name.isNotBlank()) updateDesktop { it.withFolderRenamed(folderId, name) }
    }

    fun dissolveDesktopFolder(folderId: String) = updateDesktop { it.withFolderDissolved(folderId) { newId() } }

    fun addDesktopPage() = updateDesktop { it.withPageAdded() }

    fun setDesktopGrid(choice: GridChoice) = updateDesktop { it.withGrid(choice.columns, choice.rows).withSubgrid(choice.subgrid) }

    fun removeDesktopPage(index: Int) = updateDesktop { it.withPageRemoved(index) }

    /** Empty pages disappear when the desktops are closed. */
    fun cleanDesktopPages() = updateDesktop { it.withoutEmptyPages() }

    private fun updateDesktop(change: (DesktopLayout) -> DesktopLayout) {
        viewModelScope.launch { desktopStore.update(change) }
    }

    private fun updateDrawer(change: (DrawerConfig) -> DrawerConfig) {
        viewModelScope.launch { drawerStore.update(change) }
    }

    override fun onCleared() {
        repository.stop()
    }

    private companion object {
        const val SEARCH_LIMIT = 30
        const val SEARCH_DEBOUNCE_MS = 150L
        const val CONTACT_LIMIT = 8
        const val MESSAGE_LIMIT = 10
        const val OTHER_LIMIT = 10
        const val PERIHEL_LIMIT = 30
        const val SERVICE_LIMIT = 8
        const val SERVICE_MIN = 3
        const val SERVICE_DEBOUNCE_MS = 400L

        /** Three rows of four on the left page. */
        /** Apps per row on the Quick page. */
        const val QUICK_COLUMNS = 4
        const val GESTURE_CLEAN_DELAY_MS = 2_000L

        fun withName(app: LoadedApp, config: DrawerConfig): LoadedApp {
            val name = config.renamed[app.key]
            val nicknames = config.nicknames[app.key].orEmpty()
            if (name == null && nicknames.isEmpty()) return app
            return app.copy(entry = app.entry.copy(label = name ?: app.entry.label, nicknames = nicknames))
        }
    }
}
