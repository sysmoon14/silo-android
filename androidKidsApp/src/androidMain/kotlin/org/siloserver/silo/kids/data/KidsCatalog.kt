package org.siloserver.silo.kids.data

import org.siloserver.silo.model.catalog.BrowseItem
import org.siloserver.silo.model.catalog.EpisodeListItem
import org.siloserver.silo.model.catalog.sortedForDisplay
import org.siloserver.silo.model.personal.UserLibrary
import org.siloserver.silo.model.section.SectionItem
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.apiv2.CatalogContinuationV2
import org.siloserver.silo.playback.nextEpisodeAfter
import org.siloserver.silo.repository.CatalogRepository
import org.siloserver.silo.repository.PersonalDataRepository
import org.siloserver.silo.repository.SectionRepository

/** The four kinds of thing Home can show. */
enum class KidsSection { Shows, Films, Songs, Stories }

/** One round picture on Home. */
data class KidsTile(
    val id: String,
    val title: String,
    val section: KidsSection,
    val artUrl: String?,
    val thumbhash: String?,
    val libraryId: Int?,
    val runtimeMinutes: Int? = null,
)

/** Something part-watched, or the next episode of a show on the go: Home's big cards. */
data class KeepWatching(
    /** The episode or film to play. */
    val contentId: String,
    /** The show it belongs to, or null for a film. */
    val seriesId: String?,
    /** The show's or film's name. */
    val title: String,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val artUrl: String?,
    val thumbhash: String?,
    /** How far through, from 0 to 1. */
    val progress: Float,
    val runtimeMinutes: Int?,
) {
    val isFilm: Boolean get() = seriesId == null
}

data class KidsEpisode(
    val contentId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String?,
    val artUrl: String?,
    val thumbhash: String?,
    val runtimeMinutes: Int,
    val played: Boolean,
    /** How far through, from 0 to 1; 0 when not started. */
    val progress: Float,
    val fileId: Int?,
)

data class KidsShow(
    val id: String,
    val title: String,
    val artUrl: String?,
    val thumbhash: String?,
    val libraryId: Int?,
    /** Season numbers in the order to show them; specials last. */
    val seasons: List<Int>,
)

/** A read from the server: the value, or why there isn't one. */
sealed interface Loaded<out T> {
    data class Ok<T>(val value: T) : Loaded<T>

    /** The server could not be reached. */
    data object Offline : Loaded<Nothing>

    /** The server answered, but not with this. */
    data object Failed : Loaded<Nothing>
}

/**
 * What Home and the show page read from the Silo server, shaped for a child's
 * screens. The server has already decided what this profile may see; nothing
 * here filters by age or library.
 */
class KidsCatalog(
    private val personal: PersonalDataRepository,
    private val catalog: CatalogRepository,
    private val sections: SectionRepository,
) {
    /** The profile's libraries, grouped by the Home section they feed. */
    suspend fun libraries(): Loaded<Map<KidsSection, List<UserLibrary>>> =
        when (val result = personal.listUserLibraries()) {
            is ApiResult.Success -> {
                val grouped = KidsSection.entries.associateWith { section ->
                    result.data.filter { section in sectionsFor(it.type) }.sortedBy { it.sortOrder }
                }.filterValues { it.isNotEmpty() }
                Loaded.Ok(grouped)
            }
            is ApiResult.NetworkError -> Loaded.Offline
            is ApiResult.Error -> Loaded.Failed
        }

    /** Everything in [libraries] for [section], in title order. */
    suspend fun tiles(section: KidsSection, libraries: List<UserLibrary>): Loaded<List<KidsTile>> {
        val tiles = ArrayList<KidsTile>()
        for (library in libraries) {
            var continuation: CatalogContinuationV2? = null
            do {
                val page = catalog.browse(
                    mediaType = mediaTypeFor(section),
                    libraryId = library.id,
                    sort = "title",
                    order = "asc",
                    continuation = continuation,
                    limit = PAGE_SIZE,
                )
                when (page) {
                    is ApiResult.Success -> {
                        page.data.items.mapTo(tiles) { it.toTile(section, library.id) }
                        continuation = page.data.continuation.takeIf { page.data.hasMore }
                    }
                    is ApiResult.NetworkError -> return if (tiles.isEmpty()) Loaded.Offline else Loaded.Ok(tiles.sorted())
                    is ApiResult.Error -> return if (tiles.isEmpty()) Loaded.Failed else Loaded.Ok(tiles.sorted())
                }
            } while (continuation != null && tiles.size < MAX_TILES)
        }
        return Loaded.Ok(tiles.sorted())
    }

    /** Part-watched episodes and films, and next episodes, newest first. Empty when there are none or the server can't say. */
    suspend fun keepWatching(): List<KeepWatching> {
        val owner = runCatching { sections.captureHomeAuthority() }.getOrNull() ?: return emptyList()
        val result = sections.getHomeSections(owner) as? ApiResult.Success ?: return emptyList()
        return result.data.sections
            .filter { section -> PROGRESS_ROWS.any { it in section.id.lowercase() || it in section.sectionType.lowercase() } }
            .flatMap { it.items }
            .filter { it.type.lowercase() in PLAYABLE_VIDEO_TYPES }
            .distinctBy { it.contentId }
            // One card per show: the first is the one the server put first.
            .distinctBy { it.seriesId ?: it.contentId }
            .map { it.toKeepWatching() }
    }

    suspend fun show(seriesId: String, libraryId: Int?): Loaded<KidsShow> {
        val detail = when (val result = catalog.getItemDetail(seriesId, libraryId)) {
            is ApiResult.Success -> result.data
            is ApiResult.NetworkError -> return Loaded.Offline
            is ApiResult.Error -> return Loaded.Failed
        }
        val seasons = when (val result = catalog.getSeasons(seriesId, libraryId)) {
            is ApiResult.Success -> result.data.seasons.sortedForDisplay()
            is ApiResult.NetworkError -> return Loaded.Offline
            is ApiResult.Error -> return Loaded.Failed
        }
        return Loaded.Ok(
            KidsShow(
                id = detail.contentId,
                title = detail.title,
                artUrl = detail.posterUrl ?: detail.backdropUrl,
                thumbhash = if (detail.posterUrl != null) detail.posterThumbhash else detail.backdropThumbhash,
                libraryId = libraryId,
                seasons = seasons.filter { it.episodeCount > 0 || seasons.size == 1 }.map { it.seasonNumber },
            ),
        )
    }

    suspend fun episodes(seriesId: String, seasonNumber: Int, libraryId: Int?): Loaded<List<KidsEpisode>> =
        when (val result = catalog.getEpisodes(seriesId, seasonNumber, libraryId)) {
            is ApiResult.Success -> Loaded.Ok(result.data.episodes.sortedBy { it.episodeNumber }.map { it.toKidsEpisode() })
            is ApiResult.NetworkError -> Loaded.Offline
            is ApiResult.Error -> Loaded.Failed
        }

    /** The episode after [seasonNumber]x[episodeNumber], looking into the next season too. Null at the end of a show. */
    suspend fun nextEpisode(seriesId: String, seasonNumber: Int, episodeNumber: Int, libraryId: Int?): KidsEpisode? {
        val pool = ArrayList<EpisodeListItem>()
        (catalog.getEpisodes(seriesId, seasonNumber, libraryId) as? ApiResult.Success)?.let { pool += it.data.episodes }
        val nextSeason = (catalog.getSeasons(seriesId, libraryId) as? ApiResult.Success)?.data?.seasons
            ?.filter { !it.isSpecials && it.seasonNumber > seasonNumber }
            ?.minByOrNull { it.seasonNumber }
        if (nextSeason != null) {
            (catalog.getEpisodes(seriesId, nextSeason.seasonNumber, libraryId) as? ApiResult.Success)?.let { pool += it.data.episodes }
        }
        return nextEpisodeAfter(pool, seasonNumber, episodeNumber)?.toKidsEpisode()
    }

    private fun List<KidsTile>.sorted(): List<KidsTile> = distinctBy { it.id }.sortedBy { it.title.lowercase() }

    private fun BrowseItem.toTile(section: KidsSection, libraryId: Int) = KidsTile(
        id = contentId,
        title = title,
        section = section,
        artUrl = posterUrl ?: backdropUrl,
        thumbhash = if (posterUrl != null) posterThumbhash else backdropThumbhash,
        libraryId = libraryId,
        runtimeMinutes = runtime,
    )

    private fun SectionItem.toKeepWatching(): KeepWatching {
        val film = seriesId == null
        // A wide picture suits the card: the episode's own still, else the show's backdrop.
        val wide = backdropUrl ?: seriesBackdropUrl
        return KeepWatching(
            contentId = contentId,
            seriesId = seriesId,
            title = if (film) title else seriesTitle ?: title,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            artUrl = wide ?: posterUrl ?: seriesPosterUrl,
            thumbhash = when {
                backdropUrl != null -> backdropThumbhash
                seriesBackdropUrl != null -> seriesBackdropThumbhash
                posterUrl != null -> posterThumbhash
                else -> seriesPosterThumbhash
            },
            progress = fraction(positionSeconds, durationSeconds),
            runtimeMinutes = runtime ?: durationSeconds?.let { (it / 60).toInt() },
        )
    }

    private fun EpisodeListItem.toKidsEpisode() = KidsEpisode(
        contentId = contentId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        title = title,
        artUrl = stillUrl,
        thumbhash = stillThumbhash,
        runtimeMinutes = runtime,
        played = userData?.played == true,
        progress = if (userData?.played == true) 0f else fraction(userData?.positionSeconds, userData?.durationSeconds),
        fileId = files.firstOrNull()?.fileId,
    )

    private fun fraction(position: Double?, duration: Double?): Float {
        if (position == null || duration == null || duration <= 0.0) return 0f
        return (position / duration).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        private const val PAGE_SIZE = 100
        private const val MAX_TILES = 400
        private val PROGRESS_ROWS = listOf("continue", "in_progress", "next_up", "up_next")
        private val PLAYABLE_VIDEO_TYPES = setOf("episode", "movie")
        private val SHOW_LIBRARIES = setOf("series", "show", "shows", "tv")
        private val FILM_LIBRARIES = setOf("movie", "movies")
        private val MIXED_LIBRARIES = setOf("video", "mixed")
        private val SONG_LIBRARIES = setOf("music", "album", "albums", "artist", "artists", "audio")
        private val STORY_LIBRARIES = setOf("audiobook", "audiobooks")

        /** The Home sections a library of this [type] feeds. Reading libraries feed none. */
        fun sectionsFor(type: String?): Set<KidsSection> = when (type?.trim()?.lowercase()) {
            in SHOW_LIBRARIES -> setOf(KidsSection.Shows)
            in FILM_LIBRARIES -> setOf(KidsSection.Films)
            in MIXED_LIBRARIES -> setOf(KidsSection.Shows, KidsSection.Films)
            in SONG_LIBRARIES -> setOf(KidsSection.Songs)
            in STORY_LIBRARIES -> setOf(KidsSection.Stories)
            else -> emptySet()
        }

        private fun mediaTypeFor(section: KidsSection): String? = when (section) {
            KidsSection.Shows -> "series"
            KidsSection.Films -> "movie"
            KidsSection.Stories -> "audiobook"
            KidsSection.Songs -> null
        }
    }
}
