package org.siloserver.silo.kids.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.KeepWatching
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.model.personal.UserLibrary

/** Why Home has nothing to show. */
enum class HomeProblem { Offline, Failed, Empty }

data class HomeUiState(
    val loading: Boolean = true,
    /** The tabs on the rail, in order. */
    val sections: List<KidsSection> = emptyList(),
    val selected: KidsSection = KidsSection.Shows,
    val tiles: List<KidsTile> = emptyList(),
    val tilesLoading: Boolean = false,
    /** The big cards, for the selected tab. */
    val keepWatching: List<KeepWatching> = emptyList(),
    val status: BudgetStatus? = null,
    val settings: KidsSettings = KidsSettings(),
    /** Showing what is saved on the tablet, not the server's libraries. */
    val savedOnly: Boolean = false,
    val problem: HomeProblem? = null,
)

class HomeViewModel(
    private val catalog: KidsCatalog,
    private val downloads: KidsDownloads,
    private val settingsStore: KidsSettingsStore,
    private val budget: BudgetMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(settings = settingsStore.settings.value))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var libraries: Map<KidsSection, List<UserLibrary>> = emptyMap()
    private val tileCache = HashMap<KidsSection, List<KidsTile>>()
    private var allKeepWatching: List<KeepWatching> = emptyList()
    private var loadJob: Job? = null
    private var tilesJob: Job? = null

    init {
        viewModelScope.launch {
            budget.status.collect { status -> _uiState.update { it.copy(status = status) } }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings -> _uiState.update { it.copy(settings = settings) } }
        }
        // What Home lists depends on these four switches; anything else a
        // grown-up changes leaves the tiles alone.
        viewModelScope.launch {
            settingsStore.settings
                .map { listOf(it.showFilms, it.showSongs, it.showStories, it.onlyShowDownloads) }
                .distinctUntilChanged()
                .drop(1)
                .collect { load() }
        }
        viewModelScope.launch {
            downloads.items.collect { if (_uiState.value.savedOnly) showSaved(it) }
        }
        load()
    }

    /** Reads everything again: at start, on "try again", and when a switch changes. */
    fun load() {
        loadJob?.cancel()
        tilesJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = it.tiles.isEmpty(), problem = null) }
            runCatching { downloads.refresh() }
            val settings = settingsStore.settings.value
            if (settings.onlyShowDownloads) {
                enterSavedOnly(ifNothing = HomeProblem.Empty)
                return@launch
            }
            when (val result = catalog.libraries()) {
                is Loaded.Ok -> {
                    libraries = result.value
                    tileCache.clear()
                    val sections = KidsSection.entries.filter { it in libraries && settings.shows(it) }
                    if (sections.isEmpty()) {
                        _uiState.update {
                            it.copy(loading = false, savedOnly = false, sections = emptyList(), tiles = emptyList(),
                                keepWatching = emptyList(), problem = HomeProblem.Empty)
                        }
                        return@launch
                    }
                    val selected = _uiState.value.selected.takeIf { it in sections } ?: sections.first()
                    _uiState.update {
                        it.copy(loading = false, savedOnly = false, sections = sections, selected = selected, problem = null)
                    }
                    loadTiles(selected)
                    refreshKeepWatching()
                }
                Loaded.Offline -> enterSavedOnly(ifNothing = HomeProblem.Offline)
                Loaded.Failed -> _uiState.update { it.copy(loading = false, problem = HomeProblem.Failed) }
            }
        }
    }

    fun select(section: KidsSection) {
        val state = _uiState.value
        if (section == state.selected || section !in state.sections) return
        _uiState.update { it.copy(selected = section, keepWatching = keepWatchingFor(section)) }
        if (state.savedOnly) showSaved(downloads.items.value) else loadTiles(section)
    }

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
        if (lookAgain) load() else refreshKeepWatching(afterMillis = PROGRESS_SETTLE_MILLIS)
    }

    private fun refreshKeepWatching(afterMillis: Long = 0) {
        if (_uiState.value.savedOnly || libraries.isEmpty()) return
        viewModelScope.launch {
            // Leaving the player sends where they got to; give that a moment to land.
            delay(afterMillis)
            allKeepWatching = catalog.keepWatching()
            _uiState.update { it.copy(keepWatching = keepWatchingFor(it.selected)) }
        }
    }

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    private fun keepWatchingFor(section: KidsSection): List<KeepWatching> = when (section) {
        KidsSection.Shows -> allKeepWatching.filter { !it.isFilm }
        KidsSection.Films -> allKeepWatching.filter { it.isFilm }
        else -> emptyList()
    }.take(MAX_CARDS)

    private fun loadTiles(section: KidsSection) {
        tilesJob?.cancel()
        tileCache[section]?.let { cached ->
            _uiState.update { it.copy(tiles = cached, tilesLoading = false) }
            return
        }
        _uiState.update { it.copy(tiles = emptyList(), tilesLoading = true) }
        tilesJob = viewModelScope.launch {
            when (val result = catalog.tiles(section, libraries[section].orEmpty())) {
                is Loaded.Ok -> {
                    tileCache[section] = result.value
                    _uiState.update { if (it.selected == section) it.copy(tiles = result.value, tilesLoading = false) else it }
                }
                Loaded.Offline -> enterSavedOnly(ifNothing = HomeProblem.Offline)
                Loaded.Failed -> _uiState.update { it.copy(tilesLoading = false) }
            }
        }
    }

    private fun enterSavedOnly(ifNothing: HomeProblem) {
        val saved = downloads.items.value.filter { it.state == SavedState.Saved }
        if (saved.isEmpty()) {
            _uiState.update {
                it.copy(loading = false, savedOnly = true, sections = emptyList(), tiles = emptyList(),
                    keepWatching = emptyList(), problem = ifNothing)
            }
        } else {
            _uiState.update { it.copy(savedOnly = true) }
            showSaved(downloads.items.value)
        }
    }

    private fun showSaved(items: List<SavedItem>) {
        val saved = items.filter { it.state == SavedState.Saved }
        val settings = settingsStore.settings.value
        val sections = KidsSection.entries.filter { section -> saved.any { it.section == section } && settings.shows(section) }
        if (sections.isEmpty()) {
            _uiState.update {
                it.copy(loading = false, sections = emptyList(), tiles = emptyList(), keepWatching = emptyList(),
                    problem = it.problem ?: HomeProblem.Empty)
            }
            return
        }
        val selected = _uiState.value.selected.takeIf { it in sections } ?: sections.first()
        val tiles = saved.filter { it.section == selected }
            // One tile per show; films and stories are one tile each.
            .distinctBy { it.seriesId ?: it.contentId }
            .map { KidsTile(it.seriesId ?: it.contentId, it.title, selected, it.artUrl, it.thumbhash, libraryId = null) }
        _uiState.update {
            it.copy(loading = false, savedOnly = true, sections = sections, selected = selected, tiles = tiles,
                tilesLoading = false, keepWatching = emptyList(), problem = null)
        }
    }

    private fun KidsSettings.shows(section: KidsSection): Boolean = when (section) {
        KidsSection.Shows -> true
        KidsSection.Films -> showFilms
        KidsSection.Songs -> showSongs
        KidsSection.Stories -> showStories
    }

    private companion object {
        const val MAX_CARDS = 2
        const val PROGRESS_SETTLE_MILLIS = 1_500L
    }
}
