package org.siloserver.silo.kids.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.siloserver.silo.common.downloads.DownloadEnqueuer
import org.siloserver.silo.common.downloads.DownloadMetadataStore
import org.siloserver.silo.common.downloads.DownloadSlotLocks
import org.siloserver.silo.common.downloads.DownloadStorage
import org.siloserver.silo.common.downloads.LegacyDownloadImporter
import org.siloserver.silo.common.downloads.isEpisodeDownload
import org.siloserver.silo.common.downloads.tileArtwork
import org.siloserver.silo.common.settings.PlayerSettingsStore
import org.siloserver.silo.model.download.DownloadMediaType
import org.siloserver.silo.model.download.DownloadQuality
import org.siloserver.silo.model.download.DownloadRecord
import org.siloserver.silo.model.download.DownloadSidecar
import org.siloserver.silo.model.download.DownloadStatus
import org.siloserver.silo.model.download.labelFor
import org.siloserver.silo.model.download.statusEnum
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.repository.DownloadsRepository
import org.siloserver.silo.repository.ProfileRepository

enum class SavedState { Saving, Saved, Failed }

/** One episode, film or story kept on the tablet, or on its way there. */
data class SavedItem(
    val recordId: String,
    val fileId: Int,
    /** What the player is asked for: the episode's, film's or story's id. */
    val contentId: String,
    /** The show an episode belongs to; null for films and stories. */
    val seriesId: String?,
    val section: KidsSection,
    /** The show's, film's or story's name. */
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    /** Square-ish art for a tile: the show's or film's poster. */
    val artUrl: String?,
    val thumbhash: String?,
    val state: SavedState,
    /** How much has arrived, from 0 to 1. */
    val progress: Float,
    /** Where the file is; set once [state] is [SavedState.Saved]. */
    val uri: String?,
    val sizeBytes: Long,
    val durationSeconds: Double?,
)

/** A size new downloads can be: one of Silo's download presets, as the server names it. */
data class DownloadSize(val quality: DownloadQuality, val label: String) {
    /** Roughly what an hour of it takes, from the preset's bitrate; null for the original file. */
    val bytesPerHour: Long? get() = quality.targetBitrateKbps?.let { it.toLong() * 1000 / 8 * 3600 }
}

/**
 * What is kept on the tablet for watching without Wi-Fi.
 *
 * A thin face on the download engine the phone app uses: the same workers
 * fetch the files and the same store lists them, so a file saved here is
 * tracked, resumed and cleaned up exactly as it is there.
 */
class KidsDownloads(
    private val enqueuer: DownloadEnqueuer,
    private val repository: DownloadsRepository,
    private val metadata: DownloadMetadataStore,
    private val storage: DownloadStorage,
    private val legacyImporter: LegacyDownloadImporter,
    private val serverRegistry: ServerRegistry,
    private val profileRepository: ProfileRepository,
    private val settings: PlayerSettingsStore,
    private val scope: CoroutineScope,
) {
    private data class Where(val serverId: String, val accountId: String, val profileId: String)

    private val _items = MutableStateFlow<List<SavedItem>>(emptyList())

    /** Everything saved or saving for this child, in show, season and episode order. */
    val items: StateFlow<List<SavedItem>> = _items.asStateFlow()

    /** How many things are fully saved, for the grown-ups' settings row. */
    val savedCount: StateFlow<Int> = items
        .map { all -> all.count { it.state == SavedState.Saved } }
        .stateIn(scope, SharingStarted.Eagerly, 0)

    private val lock = Mutex()
    private var sidecars: Map<String, DownloadSidecar> = emptyMap()
    private var removing: Set<String> = emptySet()
    private var watching = false

    /** Reads what is on the tablet, then asks the server what it knows. Safe to call often. */
    suspend fun refresh() {
        legacyImporter.awaitImport(System.currentTimeMillis())
        reload()
        val seeded = lock.withLock { sidecars.values.map { it.record } }
        repository.seedFromSidecars(seeded)
        publish(repository.records.value)
        watch()
        scope.launch {
            val where = where()
            val result = repository.refresh(
                keepIdsAbsentFromServer = seeded.mapTo(HashSet()) { it.id },
                serverId = where.serverId,
                profileId = where.profileId,
                accountId = where.accountId,
            )
            if (result is ApiResult.Success) {
                reload()
                publish(repository.records.value)
            }
        }
    }

    /** The saved file for [contentId], if all of it is on the tablet. */
    fun saved(contentId: String): SavedItem? =
        _items.value.firstOrNull { it.contentId == contentId && it.state == SavedState.Saved }

    /** Saved or saving, for showing a mark on a tile. */
    fun find(contentId: String): SavedItem? = _items.value.firstOrNull { it.contentId == contentId }

    suspend fun saveEpisode(show: KidsShow, episode: KidsEpisode): Boolean {
        val fileId = episode.fileId ?: return false
        val result = enqueuer.startEpisode(
            seriesContentId = show.id,
            episodeContentId = episode.contentId,
            fileId = fileId,
            seriesTitle = show.title,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber,
            episodeTitle = episode.title,
            posterUrl = show.artUrl,
            posterIsEpisodeStill = false,
        )
        return settle(result)
    }

    /** Saves a film or a one-file story. */
    suspend fun saveSingle(contentId: String, fileId: Int, title: String): Boolean =
        settle(enqueuer.start(contentId, fileId, title))

    suspend fun remove(item: SavedItem) {
        val where = where()
        lock.withLock {
            removing = removing + item.recordId
            sidecars = sidecars - item.recordId
        }
        publish(repository.records.value)
        try {
            // The phone's order: stop the worker, record the delete so it
            // survives being offline, then drop the bytes and the row.
            enqueuer.cancel(item.recordId)
            repository.enqueueDurableDelete(where.serverId, where.accountId, where.profileId, item.recordId, item.fileId)
            DownloadSlotLocks.of(where.serverId, where.accountId, where.profileId, item.fileId).withLock {
                withContext(Dispatchers.IO) {
                    storage.delete(where.serverId, where.accountId, where.profileId, item.fileId)
                }
                metadata.deleteSidecar(where.serverId, where.accountId, where.profileId, item.fileId)
            }
            // Offline, this fails and the recorded delete replays later.
            repository.delete(item.recordId)
        } finally {
            lock.withLock { removing = removing - item.recordId }
            reload()
            publish(repository.records.value)
        }
    }

    /** The size new downloads ask for. The download engine reads the same setting. */
    val size: Flow<DownloadQuality> = settings.defaultDownloadQualityFlow.map(DownloadQuality::fromWire)

    /**
     * The sizes this server will make: always the original file, and smaller
     * copies when the server converts downloads for this account.
     */
    suspend fun sizes(): List<DownloadSize> {
        runCatching { repository.refreshCapability() }
        val capability = repository.capability.value
        val offered = capability?.allowedQualities() ?: listOf(DownloadQuality.Original)
        return offered.map { DownloadSize(it, capability.labelFor(it)) }
    }

    suspend fun setSize(quality: DownloadQuality) = settings.setDefaultDownloadQuality(quality.wire)

    /** Starts a download that failed again from the beginning. */
    suspend fun retry(item: SavedItem): Boolean {
        remove(item)
        val seriesId = item.seriesId
        val result = if (item.section == KidsSection.Shows && seriesId != null) {
            enqueuer.startEpisode(
                seriesContentId = seriesId,
                episodeContentId = item.contentId,
                fileId = item.fileId,
                seriesTitle = item.title,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
                posterUrl = item.artUrl,
                posterIsEpisodeStill = false,
            )
        } else {
            enqueuer.start(item.contentId, item.fileId, item.title)
        }
        return settle(result)
    }

    /** How much room the tablet has left, in bytes. */
    suspend fun freeBytes(): Long = withContext(Dispatchers.IO) { runCatching { storage.usableSpaceBytes() }.getOrDefault(0L) }

    private suspend fun settle(result: ApiResult<Unit>): Boolean {
        val accepted = result is ApiResult.Success ||
            (result is ApiResult.Error && result.error == DownloadEnqueuer.ALREADY_ACTIVE_ERROR)
        reload()
        publish(repository.records.value)
        watch()
        return accepted
    }

    private fun watch() {
        if (watching) return
        watching = true
        scope.launch { repository.records.collect { publish(it) } }
        // Artwork is saved after the file completes, and a worker that gives
        // up writes only to the store: both need their own re-read.
        scope.launch {
            metadata.savedArtworkChanges().drop(1).collect {
                reload()
                publish(repository.records.value)
            }
        }
        scope.launch {
            metadata.failedRecordIdChanges().drop(1).collect {
                reload()
                publish(repository.records.value)
            }
        }
    }

    private suspend fun where(): Where = Where(
        serverId = serverRegistry.activeServerId.value ?: DownloadEnqueuer.DEFAULT_SERVER_ID,
        accountId = serverRegistry.activeAccountId.value.orEmpty(),
        profileId = withContext(Dispatchers.IO) { profileRepository.getActiveProfileId() }
            ?: DownloadEnqueuer.DEFAULT_PROFILE_ID,
    )

    private suspend fun reload() {
        val where = where()
        val rows = runCatching { metadata.listSidecars(where.serverId, where.accountId, where.profileId) }
            .getOrElse { emptyList() }
        val pending = runCatching {
            repository.pendingDeletionsForScope(where.serverId, where.accountId, where.profileId)
        }.getOrElse { emptyList() }.mapTo(HashSet()) { it.recordId }
        lock.withLock {
            sidecars = rows.associateBy { it.record.id }.filterKeys { it !in removing && it !in pending }
        }
    }

    private suspend fun publish(records: List<DownloadRecord>) {
        val live = records.associateBy { it.id }
        // A record the store hasn't been read for (just queued), or one that
        // finished since the last read: read the store again first.
        val stale = lock.withLock {
            live.values.any { record ->
                record.id !in removing && (
                    sidecars[record.id] == null ||
                        (record.statusEnum() == DownloadStatus.Completed &&
                            sidecars[record.id]?.record?.statusEnum() != DownloadStatus.Completed)
                    )
            }
        }
        if (stale) reload()
        val where = where()
        val current = lock.withLock { sidecars.values.toList() }
        val built = withContext(Dispatchers.IO) {
            val showArt = current.filter { it.isEpisodeDownload() }
                .groupBy { it.seriesContentId ?: it.record.contentId }
                .mapValues { (_, group) -> group.tileArtwork() }
            current.mapNotNull { sidecar ->
                val section = when {
                    sidecar.isEpisodeDownload() -> KidsSection.Shows
                    DownloadMediaType.fromWire(sidecar.mediaType) == DownloadMediaType.Movie -> KidsSection.Films
                    DownloadMediaType.fromWire(sidecar.mediaType) == DownloadMediaType.Audiobook -> KidsSection.Stories
                    else -> return@mapNotNull null
                }
                val record = sidecar.record
                val liveRecord = live[record.id]
                val stored = record.statusEnum()
                val status = when (stored) {
                    // The store is right about an ending; the server is fresher about progress.
                    DownloadStatus.Completed, DownloadStatus.Failed, DownloadStatus.Cancelled -> stored
                    else -> liveRecord?.statusEnum() ?: stored
                }
                val location = if (status == DownloadStatus.Completed) {
                    storage.locateLocalMedia(where.serverId, where.accountId, where.profileId, record.mediaFileId)
                } else {
                    null
                }
                val state = when {
                    status == DownloadStatus.Completed && location != null -> SavedState.Saved
                    status == DownloadStatus.Completed || status == DownloadStatus.Failed ||
                        status == DownloadStatus.Cancelled || status == DownloadStatus.Unknown -> SavedState.Failed
                    else -> SavedState.Saving
                }
                val sent = liveRecord?.bytesSent ?: record.bytesSent
                val size = (liveRecord?.fileSize ?: record.fileSize).takeIf { it > 0 } ?: record.fileSize
                val seriesId = if (section == KidsSection.Shows) sidecar.seriesContentId ?: record.contentId else null
                val art = seriesId?.let(showArt::get) ?: sidecar.tileArtwork()
                SavedItem(
                    recordId = record.id,
                    fileId = record.mediaFileId,
                    contentId = if (section == KidsSection.Shows) record.episodeId ?: record.contentId else record.contentId,
                    seriesId = seriesId,
                    section = section,
                    title = if (section == KidsSection.Shows) sidecar.seriesTitle ?: sidecar.title else sidecar.title,
                    episodeTitle = sidecar.title.takeIf { section == KidsSection.Shows && it != sidecar.seriesTitle },
                    seasonNumber = sidecar.seasonNumber,
                    episodeNumber = sidecar.episodeNumber,
                    artUrl = art.url,
                    thumbhash = art.thumbhash,
                    state = state,
                    progress = when {
                        state == SavedState.Saved -> 1f
                        size > 0 -> (sent.toFloat() / size).coerceIn(0f, 1f)
                        else -> 0f
                    },
                    uri = location?.uriString,
                    sizeBytes = location?.sizeBytes ?: size,
                    durationSeconds = sidecar.durationSeconds,
                )
            }.sortedWith(
                compareBy<SavedItem>({ it.title.lowercase() }, { it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }),
            )
        }
        _items.value = built
    }
}
