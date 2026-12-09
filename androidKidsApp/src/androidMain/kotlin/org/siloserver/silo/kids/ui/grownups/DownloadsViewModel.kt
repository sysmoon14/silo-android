package org.siloserver.silo.kids.ui.grownups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.DownloadSize
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsShow
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.model.download.DownloadQuality
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.repository.CatalogRepository

data class DownloadsUiState(
    val loading: Boolean = true,
    /** The server can't be reached: only what is already saved can be shown. */
    val offline: Boolean = false,
    /** Everything that could be saved, by section, in the order Home shows it. */
    val library: Map<KidsSection, List<KidsTile>> = emptyMap(),
    /** The title picked on the left; null shows what is on the tablet. */
    val picked: KidsTile? = null,
    val pickedLoading: Boolean = false,
    val show: KidsShow? = null,
    val season: Int? = null,
    val episodes: List<KidsEpisode> = emptyList(),
    val saved: List<SavedItem> = emptyList(),
    val freeBytes: Long = 0,
    /** The last save couldn't be started. */
    val couldNotSave: Boolean = false,
    /** What the grown-up typed to find a title. */
    val query: String = "",
    /** The sizes the server will make; just the original until it answers. */
    val sizes: List<DownloadSize> = listOf(DownloadSize(DownloadQuality.Original, DownloadQuality.Original.label)),
    /** The size new downloads ask for. */
    val size: DownloadQuality = DownloadQuality.Original,
) {
    /** [library] cut down to the titles that match [query]; all of it when nothing is typed. */
    val shown: Map<KidsSection, List<KidsTile>>
        get() = matching(library, query)
}

/** The titles whose names contain every word of [query], ignoring case and accents. */
internal fun matching(library: Map<KidsSection, List<KidsTile>>, query: String): Map<KidsSection, List<KidsTile>> {
    val words = folded(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return library
    return library
        .mapValues { (_, tiles) -> tiles.filter { tile -> folded(tile.title).let { title -> words.all { it in title } } } }
        .filterValues { it.isNotEmpty() }
}

private fun folded(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()

/** Choosing what to keep on the tablet for a trip. */
class DownloadsViewModel(
    private val catalog: KidsCatalog,
    private val catalogRepository: CatalogRepository,
    private val downloads: KidsDownloads,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

    private var bySeason: Map<Int, List<KidsEpisode>> = emptyMap()
    private var pickJob: Job? = null

    init {
        viewModelScope.launch {
            downloads.items.collect { items -> _uiState.update { it.copy(saved = items) } }
        }
        viewModelScope.launch {
            downloads.size.collect { size -> _uiState.update { it.copy(size = size) } }
        }
        viewModelScope.launch {
            val sizes = runCatching { downloads.sizes() }.getOrNull()
            if (!sizes.isNullOrEmpty()) _uiState.update { it.copy(sizes = sizes) }
        }
        viewModelScope.launch {
            runCatching { downloads.refresh() }
            _uiState.update { it.copy(freeBytes = downloads.freeBytes()) }
            when (val libraries = catalog.libraries()) {
                is Loaded.Ok -> {
                    val library = LinkedHashMap<KidsSection, List<KidsTile>>()
                    // Songs can't be saved: Silo has no download for music.
                    for (section in listOf(KidsSection.Shows, KidsSection.Films, KidsSection.Stories)) {
                        val tiles = (catalog.tiles(section, libraries.value[section].orEmpty()) as? Loaded.Ok)?.value.orEmpty()
                        if (tiles.isNotEmpty()) library[section] = tiles
                    }
                    _uiState.update { it.copy(loading = false, library = library) }
                }
                else -> _uiState.update { it.copy(loading = false, offline = true) }
            }
        }
    }

    fun pick(tile: KidsTile?) {
        pickJob?.cancel()
        bySeason = emptyMap()
        _uiState.update {
            it.copy(picked = tile, show = null, season = null, episodes = emptyList(),
                pickedLoading = tile?.section == KidsSection.Shows, couldNotSave = false)
        }
        if (tile == null || tile.section != KidsSection.Shows) return
        pickJob = viewModelScope.launch {
            val show = (catalog.show(tile.id, tile.libraryId) as? Loaded.Ok)?.value
            if (show == null) {
                _uiState.update { it.copy(pickedLoading = false, offline = true) }
                return@launch
            }
            val first = show.seasons.firstOrNull()
            _uiState.update { it.copy(show = show, season = first) }
            if (first != null) loadSeason(show, first)
            _uiState.update { it.copy(pickedLoading = false) }
        }
    }

    fun selectSeason(season: Int) {
        val show = _uiState.value.show ?: return
        _uiState.update { it.copy(season = season, episodes = bySeason[season].orEmpty()) }
        if (season !in bySeason) viewModelScope.launch { loadSeason(show, season) }
    }

    private suspend fun loadSeason(show: KidsShow, season: Int) {
        val episodes = (catalog.episodes(show.id, season, show.libraryId) as? Loaded.Ok)?.value.orEmpty()
        bySeason = bySeason + (season to episodes)
        _uiState.update { if (it.season == season && it.show?.id == show.id) it.copy(episodes = episodes) else it }
    }

    fun saveEpisode(episode: KidsEpisode) {
        val show = _uiState.value.show ?: return
        viewModelScope.launch { report(downloads.saveEpisode(show, episode)) }
    }

    /** Saves every episode of the season on screen that isn't saved yet. */
    fun saveSeason() {
        val state = _uiState.value
        val show = state.show ?: return
        val have = state.saved.mapTo(HashSet()) { it.contentId }
        viewModelScope.launch {
            var ok = true
            for (episode in state.episodes) {
                if (episode.contentId !in have) ok = downloads.saveEpisode(show, episode) && ok
            }
            report(ok)
        }
    }

    /** Saves a film or a story. */
    fun saveSingle(tile: KidsTile) {
        viewModelScope.launch {
            val detail = (catalogRepository.getItemDetail(tile.id, tile.libraryId) as? ApiResult.Success)?.data
            val fileId = detail?.versions?.firstOrNull()?.fileId
            report(fileId != null && downloads.saveSingle(tile.id, fileId, tile.title))
        }
    }

    fun search(query: String) = _uiState.update { it.copy(query = query) }

    fun setSize(quality: DownloadQuality) {
        viewModelScope.launch { downloads.setSize(quality) }
    }

    fun retry(item: SavedItem) {
        viewModelScope.launch { report(runCatching { downloads.retry(item) }.getOrDefault(false)) }
    }

    fun remove(item: SavedItem) {
        viewModelScope.launch {
            runCatching { downloads.remove(item) }
            _uiState.update { it.copy(freeBytes = downloads.freeBytes()) }
        }
    }

    private fun report(ok: Boolean) = _uiState.update { it.copy(couldNotSave = !ok) }
}
