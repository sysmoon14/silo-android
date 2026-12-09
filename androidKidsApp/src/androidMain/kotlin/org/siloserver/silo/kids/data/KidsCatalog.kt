package org.siloserver.silo.kids.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.siloserver.silo.model.catalog.BrowseItem
import org.siloserver.silo.model.catalog.CatalogQueryGroup
import org.siloserver.silo.model.catalog.CatalogQueryRule
import org.siloserver.silo.model.catalog.EpisodeListItem
import org.siloserver.silo.model.catalog.sortedForDisplay
import org.siloserver.silo.model.personal.UserLibrary
import org.siloserver.silo.model.section.ResolvedSection
import org.siloserver.silo.model.section.SectionItem
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.apiv2.CatalogContinuationV2
import org.siloserver.silo.playback.nextEpisodeAfter
import org.siloserver.silo.repository.CatalogRepository
import org.siloserver.silo.repository.PersonalDataRepository
import org.siloserver.silo.repository.RecommendationRepository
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
    val backdropUrl: String? = null,
    val backdropThumbhash: String? = null,
    val logoUrl: String? = null,
)

/** The same tile as a row item. */
fun KidsTile.toItem(): KidsItem = KidsItem(
    id = id,
    kind = when (section) {
        KidsSection.Shows -> ItemKind.Show
        KidsSection.Films -> ItemKind.Film
        KidsSection.Songs -> ItemKind.Song
        KidsSection.Stories -> ItemKind.Story
    },
    title = title,
    artUrl = artUrl,
    thumbhash = thumbhash,
    libraryId = libraryId,
    runtimeMinutes = runtimeMinutes,
    wideArtUrl = backdropUrl,
    wideThumbhash = backdropThumbhash,
    logoUrl = logoUrl,
)

/** A row from the Silo server: this profile's own Home rows, or a library's. */
data class SiloRow(
    val id: String,
    val title: String,
    /** Null for a Home row. */
    val libraryId: Int?,
    val items: List<KidsItem>,
)

/** What the profile's Home on the server holds, shaped for Silo Kids. */
data class SiloHome(
    /** Part-watched episodes and films, and next episodes, newest first. */
    val keepWatching: List<KidsItem>,
    /** Every other Home row, in the server's order. */
    val rows: List<SiloRow>,
)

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
    /** The wide picture across the top of the show's page. */
    val backdropUrl: String? = null,
    val backdropThumbhash: String? = null,
    /** The show's name drawn as a picture, when the server has one. */
    val logoUrl: String? = null,
    val overview: String? = null,
)

/** What a film's page suggests next: the rest of its series of films first, then ones like it. */
data class MoreLikeThis(
    val items: List<KidsItem> = emptyList(),
    /** The film that follows this one in its series, when there is one. */
    val nextFilmId: String? = null,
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
    private val recommendations: RecommendationRepository,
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

    /**
     * The profile's Home rows on the server, with the part-watched ones pulled
     * out for the big cards. Null when the server can't say.
     */
    suspend fun home(): SiloHome? {
        val owner = runCatching { sections.captureHomeAuthority() }.getOrNull() ?: return null
        val result = sections.getHomeSections(owner) as? ApiResult.Success ?: return null
        val (progress, others) = result.data.sections.partition { it.isProgressRow() }
        val keepWatching = progress
            .flatMap { it.items }
            .filter { it.type.lowercase() in PLAYABLE_VIDEO_TYPES }
            .distinctBy { it.contentId }
            // One card per show: the first is the one the server put first.
            .distinctBy { it.seriesId ?: it.contentId }
            .mapNotNull { it.toKeepWatching() }
        return SiloHome(keepWatching, others.map { it.toRow(libraryId = null, librarySection = null) })
    }

    /** A library's own rows on the server, in its order; part-watched rows are left to the big cards. */
    suspend fun libraryRows(library: UserLibrary, section: KidsSection): List<SiloRow> {
        val owner = runCatching { sections.captureLibrarySectionAuthority() }.getOrNull() ?: return emptyList()
        val result = sections.getLibrarySections(library.id, owner) as? ApiResult.Success ?: return emptyList()
        return result.data.sections
            .filterNot { it.isProgressRow() }
            .map { it.toRow(library.id, section) }
    }

    /** Everything in one Silo row, for its own page. */
    suspend fun rowItems(libraryId: Int?, sectionId: String, librarySection: KidsSection?): Loaded<List<KidsItem>> {
        val owner = runCatching {
            if (libraryId == null) sections.captureHomeAuthority() else sections.captureLibrarySectionAuthority()
        }.getOrNull() ?: return Loaded.Failed
        val items = ArrayList<KidsItem>()
        var continuation: CatalogContinuationV2? = null
        do {
            when (val page = sections.getSectionCatalogItems(libraryId, sectionId, owner, continuation)) {
                is ApiResult.Success -> {
                    page.data.items.mapNotNullTo(items) { it.toItem(libraryId, librarySection) }
                    continuation = page.data.continuation.takeIf { page.data.hasMore }
                }
                is ApiResult.NetworkError -> return if (items.isEmpty()) Loaded.Offline else Loaded.Ok(items)
                is ApiResult.Error -> return if (items.isEmpty()) Loaded.Failed else Loaded.Ok(items)
            }
        } while (continuation != null && items.size < MAX_TILES)
        return Loaded.Ok(items.distinctBy { it.id })
    }

    /** What this profile marked as a favourite in Silo: shows, films and stories. */
    suspend fun favourites(): List<KidsItem> {
        val favourite = listOf(
            CatalogQueryGroup(rules = listOf(CatalogQueryRule(field = "favorited", op = "is", value = true))),
        )
        return FAVOURITE_TYPES.flatMap { (mediaType, section) ->
            val page = catalog.browse(mediaType = mediaType, sort = "title", order = "asc", limit = PAGE_SIZE, queryGroups = favourite)
            (page as? ApiResult.Success)?.data?.items.orEmpty().mapNotNull { it.toItem(libraryId = null, librarySection = section) }
        }.distinctBy { it.id }
    }

    /** Shows, films, stories and songs whose names match [query]. */
    suspend fun search(query: String): Loaded<List<KidsItem>> =
        when (val result = catalog.browse(query = query, limit = SEARCH_LIMIT)) {
            is ApiResult.Success -> Loaded.Ok(
                result.data.items.mapNotNull { it.toItem(libraryId = null, librarySection = null) }.distinctBy { it.id },
            )
            is ApiResult.NetworkError -> Loaded.Offline
            is ApiResult.Error -> Loaded.Failed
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
                backdropUrl = detail.backdropUrl,
                backdropThumbhash = detail.backdropThumbhash,
                logoUrl = detail.logoUrl?.takeIf { it.isNotBlank() },
                overview = (detail.overview ?: detail.tagline)?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }

    /** An item's own page: its words and every picture the server has for it. */
    suspend fun info(contentId: String, kind: ItemKind, libraryId: Int?): Loaded<KidsInfo> =
        when (val result = catalog.getItemDetail(contentId, libraryId)) {
            is ApiResult.Success -> Loaded.Ok(result.data.toInfo(kind))
            is ApiResult.NetworkError -> Loaded.Offline
            is ApiResult.Error -> Loaded.Failed
        }

    /**
     * For a film's page: the other films in its box set (the next one first),
     * then what the server calls similar. Either may be missing; nothing
     * found is an empty row, never an error.
     */
    suspend fun moreLike(contentId: String, kind: ItemKind, libraryId: Int?): MoreLikeThis = coroutineScope {
        val set = async { if (kind == ItemKind.Film) boxSet(contentId, libraryId) else emptyList() }
        val alike = async { similar(contentId) }
        val films = set.await()
        val index = films.indexOfFirst { it.id == contentId }
        val next = films.getOrNull(index + 1)?.takeIf { index >= 0 }
        val items = (listOfNotNull(next) + films + alike.await())
            .filter { it.id != contentId }
            .distinctBy { it.id }
            .take(MAX_MORE)
        MoreLikeThis(items, next?.id)
    }

    private suspend fun boxSet(contentId: String, libraryId: Int?): List<KidsItem> {
        val libraries = (personal.knownUserLibraries() as? ApiResult.Success)?.data ?: return emptyList()
        if (libraries.none { it.boxSetsEnabled && (libraryId == null || it.id == libraryId) }) return emptyList()
        val found = (catalog.getItemBoxSet(contentId, libraryId) as? ApiResult.Success)?.data ?: return emptyList()
        return found.items.mapNotNull { it.toItem(libraryId = libraryId, librarySection = KidsSection.Films) }
    }

    private suspend fun similar(contentId: String): List<KidsItem> {
        val owner = runCatching { recommendations.captureSimilarAuthority() }.getOrNull() ?: return emptyList()
        var found = emptyList<BrowseItem>()
        runCatching { recommendations.loadSimilarCards(contentId, owner, stillCurrent = { true }) { found = it } }
        return found.mapNotNull { it.toItem(libraryId = null, librarySection = null) }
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
        backdropUrl = backdropUrl,
        backdropThumbhash = backdropThumbhash,
        logoUrl = logoUrl?.takeIf { it.isNotBlank() },
        artUrl = posterUrl ?: backdropUrl,
        thumbhash = if (posterUrl != null) posterThumbhash else backdropThumbhash,
        libraryId = libraryId,
        runtimeMinutes = runtime,
    )

    private fun ResolvedSection.isProgressRow(): Boolean =
        PROGRESS_ROWS.any { it in id.lowercase() || it in sectionType.lowercase() }

    private fun ResolvedSection.toRow(libraryId: Int?, librarySection: KidsSection?) = SiloRow(
        id = id,
        title = title,
        libraryId = libraryId,
        items = items.mapNotNull { it.toItem(libraryId, librarySection) }.distinctBy { it.id },
    )

    private fun SectionItem.toKeepWatching(): KidsItem? {
        val kind = if (seriesId == null) ItemKind.Film else ItemKind.Episode
        val progress = fraction(positionSeconds, durationSeconds)
        // A wide picture suits the card: the episode's own still, else the show's backdrop.
        val wide = backdropUrl ?: seriesBackdropUrl
        return KidsItem(
            id = contentId,
            kind = kind,
            title = if (kind == ItemKind.Film) title else seriesTitle ?: title,
            artUrl = seriesPosterUrl ?: posterUrl,
            thumbhash = if (seriesPosterUrl != null) seriesPosterThumbhash else posterThumbhash,
            wideArtUrl = wide ?: posterUrl ?: seriesPosterUrl,
            wideThumbhash = when {
                backdropUrl != null -> backdropThumbhash
                seriesBackdropUrl != null -> seriesBackdropThumbhash
                posterUrl != null -> posterThumbhash
                else -> seriesPosterThumbhash
            },
            runtimeMinutes = runtime ?: durationSeconds?.let { (it / 60).toInt() },
            seriesId = seriesId,
            episodeNumber = episodeNumber,
            progress = progress,
            upNext = kind == ItemKind.Episode && progress <= 0.01f,
        )
    }

    private fun SectionItem.toItem(libraryId: Int?, librarySection: KidsSection?): KidsItem? = rowItem(
        kind = kindOf(type, librarySection), contentId = contentId, title = title, libraryId = libraryId,
        seriesId = seriesId, seriesTitle = seriesTitle, runtime = runtime,
        poster = posterUrl to posterThumbhash, backdrop = backdropUrl to backdropThumbhash,
        seriesPoster = seriesPosterUrl to seriesPosterThumbhash, seriesBackdrop = seriesBackdropUrl to seriesBackdropThumbhash,
        logoUrl = logoUrl,
    )

    private fun BrowseItem.toItem(libraryId: Int?, librarySection: KidsSection?): KidsItem? = rowItem(
        kind = kindOf(type, librarySection), contentId = contentId, title = title, libraryId = libraryId,
        seriesId = seriesId, seriesTitle = seriesTitle, runtime = runtime,
        poster = posterUrl to posterThumbhash, backdrop = backdropUrl to backdropThumbhash,
        seriesPoster = seriesPosterUrl to seriesPosterThumbhash, seriesBackdrop = seriesBackdropUrl to seriesBackdropThumbhash,
        logoUrl = logoUrl,
    )

    /**
     * One thing in a row, as a round tile: its backdrop with its logo on it.
     * An episode stands for its show, so a row of new episodes reads as the
     * shows that have them, the same as a row of new shows; tapping it opens
     * the show. Keep watching alone has episodes of their own.
     */
    private fun rowItem(
        kind: ItemKind?,
        contentId: String,
        title: String,
        libraryId: Int?,
        seriesId: String?,
        seriesTitle: String?,
        runtime: Int?,
        poster: Pair<String?, String?>,
        backdrop: Pair<String?, String?>,
        seriesPoster: Pair<String?, String?>,
        seriesBackdrop: Pair<String?, String?>,
        logoUrl: String?,
    ): KidsItem? {
        kind ?: return null
        val logo = logoUrl?.takeIf { it.isNotBlank() }
        if (kind == ItemKind.Episode && seriesId != null) {
            // The show's own pictures; an episode's backdrop may be a still from it.
            val cover = seriesPoster.takeIf { it.first != null } ?: poster
            val wide = seriesBackdrop.takeIf { it.first != null } ?: backdrop
            return KidsItem(
                id = seriesId,
                kind = ItemKind.Show,
                title = seriesTitle ?: title,
                artUrl = cover.first ?: wide.first,
                thumbhash = if (cover.first != null) cover.second else wide.second,
                wideArtUrl = wide.first,
                wideThumbhash = wide.second,
                libraryId = libraryId,
                runtimeMinutes = runtime,
                logoUrl = logo,
            )
        }
        val episode = kind == ItemKind.Episode
        return KidsItem(
            id = contentId,
            kind = kind,
            title = if (episode) seriesTitle ?: title else title,
            artUrl = if (episode) backdrop.first ?: poster.first else poster.first ?: backdrop.first,
            thumbhash = if (episode) {
                if (backdrop.first != null) backdrop.second else poster.second
            } else {
                if (poster.first != null) poster.second else backdrop.second
            },
            wideArtUrl = (backdrop.first ?: seriesBackdrop.first).takeIf { !episode },
            wideThumbhash = (if (backdrop.first != null) backdrop.second else seriesBackdrop.second).takeIf { !episode },
            libraryId = libraryId,
            runtimeMinutes = runtime,
            seriesId = seriesId,
            logoUrl = logo.takeIf { !episode },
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
        private const val SEARCH_LIMIT = 60
        private const val MAX_MORE = 16
        private val PLAYABLE_VIDEO_TYPES = setOf("episode", "movie")
        private val FAVOURITE_TYPES = listOf(
            "series" to KidsSection.Shows,
            "movie" to KidsSection.Films,
            "audiobook" to KidsSection.Stories,
        )
        private val SONG_TYPES = setOf("track", "song", "album", "music", "audio")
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

        /**
         * What a tap on an item of this [type] should do. Types the app has no
         * screen for (collections, people, books) give null and are left out,
         * unless the library they come from says what they are.
         */
        fun kindOf(type: String, librarySection: KidsSection?): ItemKind? = when (type.trim().lowercase()) {
            in SHOW_LIBRARIES -> ItemKind.Show
            "movie", "film" -> ItemKind.Film
            "episode" -> ItemKind.Episode
            in STORY_LIBRARIES -> ItemKind.Story
            in SONG_TYPES -> ItemKind.Song
            else -> when (librarySection) {
                KidsSection.Songs -> ItemKind.Song
                KidsSection.Stories -> ItemKind.Story
                else -> null
            }
        }

        private fun mediaTypeFor(section: KidsSection): String? = when (section) {
            KidsSection.Shows -> "series"
            KidsSection.Films -> "movie"
            KidsSection.Stories -> "audiobook"
            KidsSection.Songs -> null
        }
    }
}
