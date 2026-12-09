package org.siloserver.silo.kids.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsExtra
import org.siloserver.silo.kids.data.KidsFavourites
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsRow
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.data.KidsRowsStore
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.RowStyle
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.data.SiloHome
import org.siloserver.silo.kids.data.SiloRow
import org.siloserver.silo.kids.data.section
import org.siloserver.silo.kids.data.toItem
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.model.personal.UserLibrary

/** Why Home has nothing to show. */
enum class HomeProblem { Offline, Failed, Empty }

data class HomeUiState(
    val loading: Boolean = true,
    /** The tabs on the rail, in order: Home first. */
    val pages: List<KidsPage> = emptyList(),
    val selected: KidsPage = KidsPage.Home,
    /** The selected page's rows, as a grown-up arranged them. */
    val rows: List<KidsRow> = emptyList(),
    /** Everything in the selected section, A to Z; empty on Home. */
    val all: List<KidsItem> = emptyList(),
    val status: BudgetStatus? = null,
    val settings: KidsSettings = KidsSettings(),
    /** Showing what is saved on the tablet, not the server's libraries. */
    val savedOnly: Boolean = false,
    val problem: HomeProblem? = null,
)

/**
 * Home: a page of rows mixing every library, and a page per section with its
 * own rows and everything A to Z. Rows come from the profile's Home and
 * libraries on the Silo server, plus a few Silo Kids makes itself; a grown-up
 * chooses which show and in what order.
 */
class HomeViewModel(
    private val catalog: KidsCatalog,
    private val downloads: KidsDownloads,
    private val settingsStore: KidsSettingsStore,
    private val budget: BudgetMonitor,
    private val rowsStore: KidsRowsStore,
    private val rowCache: KidsRowCache,
    private val opened: KidsFavourites,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(settings = settingsStore.settings.value))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var libraries: Map<KidsSection, List<UserLibrary>> = emptyMap()
    private val all = HashMap<KidsSection, List<KidsItem>>()
    private val libraryRows = HashMap<KidsSection, List<SiloRow>>()
    private var home: SiloHome? = null
    private var favourites: List<KidsItem> = emptyList()
    private var loadJob: Job? = null
    private var pageJob: Job? = null

    init {
        viewModelScope.launch {
            budget.status.collect { status -> _uiState.update { it.copy(status = status) } }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings -> _uiState.update { it.copy(settings = settings) } }
        }
        // What Home lists depends on these four switches; anything else a
        // grown-up changes leaves the rows alone.
        viewModelScope.launch {
            settingsStore.settings
                .map { listOf(it.showFilms, it.showSongs, it.showStories, it.onlyShowDownloads) }
                .distinctUntilChanged()
                .drop(1)
                .collect { load() }
        }
        viewModelScope.launch {
            rowsStore.layouts.drop(1).collect { rebuild() }
        }
        viewModelScope.launch {
            downloads.items.collect { if (_uiState.value.savedOnly) showSaved(it) }
        }
        load()
    }

    /** Reads everything again: at start, on "try again", and when a switch changes. */
    fun load() {
        loadJob?.cancel()
        pageJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = it.rows.isEmpty() && it.all.isEmpty(), problem = null) }
            runCatching { downloads.refresh() }
            val settings = settingsStore.settings.value
            if (settings.onlyShowDownloads) {
                enterSavedOnly(ifNothing = HomeProblem.Empty)
                return@launch
            }
            when (val result = catalog.libraries()) {
                is Loaded.Ok -> {
                    libraries = result.value
                    all.clear()
                    libraryRows.clear()
                    val sections = KidsSection.entries.filter { it in libraries && settings.shows(it) }
                    if (sections.isEmpty()) {
                        _uiState.update {
                            it.copy(loading = false, savedOnly = false, pages = emptyList(), rows = emptyList(),
                                all = emptyList(), problem = HomeProblem.Empty)
                        }
                        return@launch
                    }
                    val pages = listOf(KidsPage.Home) + sections.map { KidsPage.of(it) }
                    val selected = _uiState.value.selected.takeIf { it in pages } ?: KidsPage.Home
                    _uiState.update { it.copy(savedOnly = false, pages = pages, selected = selected, problem = null) }
                    readEverything(sections)
                    _uiState.update { it.copy(loading = false) }
                    rebuild()
                    loadPage(_uiState.value.selected)
                }
                Loaded.Offline -> enterSavedOnly(ifNothing = HomeProblem.Offline)
                Loaded.Failed -> _uiState.update { it.copy(loading = false, problem = HomeProblem.Failed) }
            }
        }
    }

    /** Home's rows need every section's list, the server's Home, and the favourites, read side by side. */
    private suspend fun readEverything(sections: List<KidsSection>) = coroutineScope {
        val lists = sections.map { section ->
            async { section to catalog.tiles(section, libraries[section].orEmpty()) }
        }
        val homeRead = async { runCatching { catalog.home() }.getOrNull() }
        val favouritesRead = async { runCatching { catalog.favourites() }.getOrDefault(emptyList()) }
        lists.awaitAll().forEach { (section, result) ->
            if (result is Loaded.Ok) all[section] = result.value.map { it.toItem() }
        }
        home = homeRead.await()
        favourites = favouritesRead.await()
    }

    fun select(page: KidsPage) {
        val state = _uiState.value
        if (page == state.selected || page !in state.pages) return
        _uiState.update { it.copy(selected = page) }
        if (state.savedOnly) {
            showSaved(downloads.items.value)
        } else {
            rebuild()
            loadPage(page)
        }
    }

    /** Remembers what they open, for the Favourites row. */
    fun onOpened(item: KidsItem) = opened.opened(item)

    /**
     * Called each time Home comes back on screen, from another page or when
     * the tablet wakes. What was just watched moves the cards, and a tablet
     * that was without Wi-Fi looks for the server again.
     */
    fun onShown() {
        if (loadJob?.isActive == true) return
        val state = _uiState.value
        val lookAgain = state.problem == HomeProblem.Offline || state.problem == HomeProblem.Failed ||
            (state.savedOnly && !settingsStore.settings.value.onlyShowDownloads)
        if (lookAgain) {
            load()
        } else if (!state.savedOnly && libraries.isNotEmpty()) {
            viewModelScope.launch {
                // Leaving the player sends where they got to; give that a moment to land.
                delay(PROGRESS_SETTLE_MILLIS)
                runCatching { catalog.home() }.getOrNull()?.let { home = it }
                rebuild()
            }
        }
    }

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    /** A section's page also shows its libraries' own rows on the server: read once, when first opened. */
    private fun loadPage(page: KidsPage) {
        val section = page.section ?: return
        if (section in libraryRows) return
        pageJob?.cancel()
        pageJob = viewModelScope.launch {
            val rows = libraries[section].orEmpty().flatMap { library ->
                runCatching { catalog.libraryRows(library, section) }.getOrDefault(emptyList())
            }
            libraryRows[section] = rows
            rebuild()
        }
    }

    /** Puts the selected page's rows together from what has been read so far. */
    private fun rebuild() {
        val state = _uiState.value
        if (state.savedOnly || libraries.isEmpty()) return
        val page = state.selected
        val settings = settingsStore.settings.value
        // Favourites and A to Z lists can arrive without logos or wide
        // pictures; borrow them from the server's rows, which carry them.
        val siloRows = home?.rows.orEmpty() + libraryRows.values.flatten()
        rowCache.learn(siloRows.flatMap { it.items })
        rowCache.learn(all.values.flatten())
        rowCache.learn(favourites)
        val known = all.mapValues { (_, items) -> rowCache.fill(items) }
        val loved = rowCache.fill((favourites + opened.mostOpened()).distinctBy { it.id })
        val rows = KidsRowBuilder(settings).build(
            page = page,
            keepWatching = home?.keepWatching.orEmpty(),
            favourites = loved,
            siloRows = if (page == KidsPage.Home) home?.rows.orEmpty() else libraryRows[page.section].orEmpty(),
            all = known,
        )
        rowCache.put(KidsExtra.Favourites.key, KidsRowBuilder(settings).favourites(loved))
        rowCache.put(KidsExtra.Quick.key, KidsRowBuilder(settings).quick(known))
        rowCache.put(KidsExtra.KeepWatching.key, home?.keepWatching.orEmpty())

        rowsStore.remember(page, rows.map { it.info() })
        val arranged = rowsStore.layout(page).arrange(rows)
        val section = page.section
        _uiState.update {
            if (it.selected != page) it else it.copy(rows = arranged, all = section?.let { s -> known[s] }.orEmpty())
        }
    }

    private fun enterSavedOnly(ifNothing: HomeProblem) {
        val saved = downloads.items.value.filter { it.state == SavedState.Saved }
        if (saved.isEmpty()) {
            _uiState.update {
                it.copy(loading = false, savedOnly = true, pages = emptyList(), rows = emptyList(), all = emptyList(),
                    problem = ifNothing)
            }
        } else {
            _uiState.update { it.copy(savedOnly = true) }
            showSaved(downloads.items.value)
        }
    }

    /** Without the server: Home has a row per section of what is saved, and each section lists it all. */
    private fun showSaved(items: List<SavedItem>) {
        val saved = items.filter { it.state == SavedState.Saved }
        val settings = settingsStore.settings.value
        val bySection = KidsSection.entries
            .filter { settings.shows(it) }
            .associateWith { section ->
                saved.filter { it.section == section }
                    // One tile per show; films and stories are one tile each.
                    .distinctBy { it.seriesId ?: it.contentId }
                    .map { it.toItem() }
            }
            .filterValues { it.isNotEmpty() }
        if (bySection.isEmpty()) {
            _uiState.update {
                it.copy(loading = false, pages = emptyList(), rows = emptyList(), all = emptyList(),
                    problem = it.problem ?: HomeProblem.Empty)
            }
            return
        }
        val pages = listOf(KidsPage.Home) + bySection.keys.map { KidsPage.of(it) }
        val selected = _uiState.value.selected.takeIf { it in pages } ?: KidsPage.Home
        val rows = if (selected == KidsPage.Home) {
            bySection.map { (section, list) ->
                val extra = KidsExtra.forSection(section)
                KidsRow(key = extra.key, title = null, extra = extra, style = RowStyle.Tiles, items = list)
            }
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(loading = false, savedOnly = true, pages = pages, selected = selected, rows = rows,
                all = selected.section?.let { s -> bySection[s] }.orEmpty(), problem = null)
        }
    }

    private fun SavedItem.toItem() = KidsItem(
        id = seriesId ?: contentId,
        kind = when (section) {
            KidsSection.Shows -> if (seriesId != null) ItemKind.Show else ItemKind.Film
            KidsSection.Films -> ItemKind.Film
            KidsSection.Songs -> ItemKind.Song
            KidsSection.Stories -> ItemKind.Story
        },
        title = title,
        artUrl = artUrl,
        thumbhash = thumbhash,
    )

    private companion object {
        const val PROGRESS_SETTLE_MILLIS = 1_500L
    }
}

/** Whether a grown-up lets this section show. Shows always do. */
internal fun KidsSettings.shows(section: KidsSection): Boolean = when (section) {
    KidsSection.Shows -> true
    KidsSection.Films -> showFilms
    KidsSection.Songs -> showSongs
    KidsSection.Stories -> showStories
}

/**
 * Which rows a page has, before a grown-up's order is applied: keep watching,
 * favourites, Silo's rows, quick ones, and on Home a row per section.
 */
internal class KidsRowBuilder(private val settings: KidsSettings) {

    fun build(
        page: KidsPage,
        keepWatching: List<KidsItem>,
        favourites: List<KidsItem>,
        siloRows: List<SiloRow>,
        all: Map<KidsSection, List<KidsItem>>,
    ): List<KidsRow> {
        fun allowed(item: KidsItem) = page.holds(item.kind) && settings.shows(item.kind.section)
        val rows = ArrayList<KidsRow>()

        val keep = keepWatching.filter(::allowed).take(MAX_CARDS)
        if (keep.isNotEmpty()) rows += extraRow(KidsExtra.KeepWatching, RowStyle.Cards, keep)

        val loved = favourites(favourites).filter(::allowed)
        if (loved.isNotEmpty()) rows += extraRow(KidsExtra.Favourites, RowStyle.Tiles, loved)

        siloRows.forEach { row ->
            val items = row.items.filter(::allowed)
            if (items.isNotEmpty()) {
                rows += KidsRow(
                    key = if (row.libraryId == null) KidsRow.homeKey(row.id) else KidsRow.libraryKey(row.libraryId, row.id),
                    title = row.title,
                    extra = null,
                    style = RowStyle.Tiles,
                    items = items,
                    libraryId = row.libraryId,
                    sectionId = row.id,
                )
            }
        }

        val quick = quick(all).filter(::allowed)
        if (quick.isNotEmpty()) rows += extraRow(KidsExtra.Quick, RowStyle.Tiles, quick)

        if (page == KidsPage.Home) {
            KidsSection.entries.filter { settings.shows(it) }.forEach { section ->
                val items = all[section].orEmpty()
                if (items.isNotEmpty()) rows += extraRow(KidsExtra.forSection(section), RowStyle.Tiles, items.take(MAX_PREVIEW))
            }
        }
        return rows
    }

    fun favourites(items: List<KidsItem>): List<KidsItem> =
        items.distinctBy { it.id }.filter { settings.shows(it.kind.section) }

    /** Shows with short episodes and short films, A to Z. */
    fun quick(all: Map<KidsSection, List<KidsItem>>): List<KidsItem> =
        (all[KidsSection.Shows].orEmpty() + all[KidsSection.Films].orEmpty())
            .filter { it.isQuick && settings.shows(it.kind.section) }
            .distinctBy { it.id }
            .sortedBy { it.title.lowercase() }

    private fun extraRow(extra: KidsExtra, style: RowStyle, items: List<KidsItem>) =
        KidsRow(key = extra.key, title = null, extra = extra, style = style, items = items)

    private companion object {
        const val MAX_CARDS = 10
        const val MAX_PREVIEW = 20
    }
}
