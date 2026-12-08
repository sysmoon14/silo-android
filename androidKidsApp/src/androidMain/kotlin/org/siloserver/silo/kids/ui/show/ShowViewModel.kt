package org.siloserver.silo.kids.ui.show

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.KidsShow
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.SavedState

data class ShowUiState(
    val loading: Boolean = true,
    val show: KidsShow? = null,
    /** The season on screen. */
    val season: Int? = null,
    /** That season's episodes. */
    val episodes: List<KidsEpisode> = emptyList(),
    /** What the Play button plays: the episode they are part-way through, or the next unwatched one. */
    val upNext: KidsEpisode? = null,
    /** The server can't be reached and nothing of this show is saved. */
    val unreachable: Boolean = false,
)

class ShowViewModel(
    private val catalog: KidsCatalog,
    private val downloads: KidsDownloads,
    private val settings: KidsSettingsStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val seriesId: String = checkNotNull(savedStateHandle[ARG_SERIES])
    private val libraryId: Int? = savedStateHandle.get<String>(ARG_LIBRARY)?.toIntOrNull()

    private val _uiState = MutableStateFlow(ShowUiState())
    val uiState: StateFlow<ShowUiState> = _uiState.asStateFlow()

    private var bySeason: Map<Int, List<KidsEpisode>> = emptyMap()
    private var job: Job? = null

    /** Reads the show. Called each time the page comes on screen, so a just-watched episode gets its tick. */
    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            if (settings.settings.value.onlyShowDownloads) {
                loadSaved()
                return@launch
            }
            when (val result = catalog.show(seriesId, libraryId)) {
                is Loaded.Ok -> loadSeasons(result.value)
                Loaded.Offline -> loadSaved()
                Loaded.Failed -> _uiState.update { it.copy(loading = false, unreachable = it.show == null) }
            }
        }
    }

    fun selectSeason(season: Int) {
        val episodes = bySeason[season] ?: return
        _uiState.update { it.copy(season = season, episodes = episodes) }
    }

    private suspend fun loadSeasons(show: KidsShow) {
        val loaded = coroutineScope {
            show.seasons.take(MAX_SEASONS).map { season ->
                async { season to (catalog.episodes(seriesId, season, libraryId) as? Loaded.Ok)?.value.orEmpty() }
            }.awaitAll()
        }.filter { it.second.isNotEmpty() }
        publish(show.copy(seasons = loaded.map { it.first }), loaded.toMap())
    }

    private suspend fun loadSaved() {
        runCatching { downloads.refresh() }
        val saved = downloads.items.value.filter { it.seriesId == seriesId && it.state == SavedState.Saved }
        if (saved.isEmpty()) {
            _uiState.update { it.copy(loading = false, unreachable = true) }
            return
        }
        val episodes = saved.map {
            KidsEpisode(
                contentId = it.contentId,
                seasonNumber = it.seasonNumber ?: 1,
                episodeNumber = it.episodeNumber ?: 0,
                title = it.episodeTitle,
                artUrl = null,
                thumbhash = null,
                runtimeMinutes = ((it.durationSeconds ?: 0.0) / 60).toInt(),
                played = false,
                progress = 0f,
                fileId = it.fileId,
            )
        }.groupBy { it.seasonNumber }.toSortedMap()
        val first = saved.first()
        publish(
            KidsShow(seriesId, first.title, first.artUrl, first.thumbhash, libraryId = null, seasons = episodes.keys.toList()),
            episodes,
        )
    }

    private fun publish(show: KidsShow, seasons: Map<Int, List<KidsEpisode>>) {
        bySeason = seasons
        val all = show.seasons.flatMap { seasons[it].orEmpty() }
        val upNext = all.firstOrNull { it.progress > 0f && !it.played }
            ?: all.getOrNull(all.indexOfLast { it.played } + 1)
            ?: all.firstOrNull()
        _uiState.update { state ->
            // Stay on the season they chose; otherwise open on the one Play would play.
            val season = state.season?.takeIf { it in seasons } ?: upNext?.seasonNumber ?: show.seasons.firstOrNull()
            state.copy(
                loading = false,
                show = show,
                season = season,
                episodes = season?.let(seasons::get).orEmpty(),
                upNext = upNext,
                unreachable = false,
            )
        }
    }

    companion object {
        const val ARG_SERIES = "seriesId"
        const val ARG_LIBRARY = "libraryId"
        private const val MAX_SEASONS = 30
    }
}
