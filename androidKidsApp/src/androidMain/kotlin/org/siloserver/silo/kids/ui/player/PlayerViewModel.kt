package org.siloserver.silo.kids.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.siloserver.silo.common.player.FinalPlaybackPosition
import org.siloserver.silo.common.player.FinalPlaybackPositionWriter
import org.siloserver.silo.common.player.PlaybackSessionLifecycle
import org.siloserver.silo.common.player.PlaybackSessionManager
import org.siloserver.silo.common.player.VideoPlayerMediaSpec
import org.siloserver.silo.common.player.seek.sourcePositionForPlayer
import org.siloserver.silo.common.player.video.VideoPlaybackSessionCoordinator
import org.siloserver.silo.common.player.video.VideoPlaybackStartRequest
import org.siloserver.silo.common.player.video.VideoPlayerUiState
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.data.WatchLedger
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.limits.StopReason
import org.siloserver.silo.model.playback.PlayMethod
import org.siloserver.silo.model.playback.PlaybackTimeline
import org.siloserver.silo.repository.port.PlaybackWriteScope
import org.siloserver.silo.repository.port.UserItemStatePort

enum class PlayerStage {
    /** Getting ready. */
    Loading,
    Playing,
    /** It finished: choose the next one, watch again, or go home. */
    WhatNext,
    /** Watching is over for today. */
    TimesUp,
    /** It can't be played right now. */
    Problem,
}

/** Something for the player to load. A new [token] means load it afresh, even the same thing again. */
data class KidsMount(val token: Long, val spec: VideoPlayerMediaSpec)

data class PlayerUiState(
    val stage: PlayerStage = PlayerStage.Loading,
    /** The show's or film's name. */
    val title: String = "",
    val episodeNumber: Int? = null,
    val artUrl: String? = null,
    val mount: KidsMount? = null,
    /** The episode after this one, once known. */
    val next: KidsEpisode? = null,
    val status: BudgetStatus? = null,
    /** Stars are drawn over the picture. */
    val showStars: Boolean = false,
    /** Taps do nothing until the padlock is held. */
    val locked: Boolean = false,
    val stopReason: StopReason? = null,
    /** Sound only: a song. The screen shows its picture. */
    val audioOnly: Boolean = false,
    /** [PlayerStage.Problem] because the server can't be reached. */
    val offline: Boolean = false,
)

/**
 * Plays one episode, film or song, then decides what comes after it.
 *
 * It also keeps the watching rules: nothing starts that would overrun today's
 * time by more than the grown-up allows, every second played is counted, and
 * playback stops if a grown-up ends the day while it runs.
 */
class PlayerViewModel(
    private val coordinator: VideoPlaybackSessionCoordinator,
    private val sessionManager: PlaybackSessionManager,
    private val lifecycle: PlaybackSessionLifecycle,
    private val userItemState: UserItemStatePort,
    private val finalWriter: FinalPlaybackPositionWriter,
    private val catalog: KidsCatalog,
    private val downloads: KidsDownloads,
    private val settings: KidsSettingsStore,
    private val budget: BudgetMonitor,
    private val ledger: WatchLedger,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val firstContentId: String = checkNotNull(savedStateHandle[ARG_CONTENT])
    private val audioOnly: Boolean = savedStateHandle.get<String>(ARG_AUDIO) == "true"

    /** A grown-up entered the PIN for the first thing played here; the limits don't apply to it. */
    private val approvedContentId: String? = firstContentId.takeIf { savedStateHandle.get<String>(ARG_APPROVED) == "true" }

    /** What is loaded in the player. */
    private class Now(
        val contentId: String,
        val fileId: Int?,
        val sessionId: String?,
        val seriesId: String?,
        val seasonNumber: Int?,
        val episodeNumber: Int?,
        val durationSeconds: Double,
        val timeline: PlaybackTimeline?,
        val title: String,
        /** Whether watching it uses up today's time. */
        val counts: Boolean,
    )

    private val _uiState = MutableStateFlow(
        PlayerUiState(audioOnly = audioOnly, locked = settings.settings.value.lockScreenWhileWatching && !audioOnly),
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var now: Now? = null
    private var lastContentId: String = firstContentId
    private var lastPosition = 0.0
    private var uncounted = 0
    private var ticks = 0
    private var mountToken = 0L
    private var writeScope: PlaybackWriteScope? = null
    private var startJob: Job? = null

    init {
        viewModelScope.launch {
            budget.status.collect { status -> _uiState.update { it.copy(status = status) } }
        }
        viewModelScope.launch {
            // An administrator stopped the session from the server.
            lifecycle.sessionEndedEvents.collect { ended -> if (ended == now?.sessionId) fail(offline = false) }
        }
        play(firstContentId, fromStart = savedStateHandle.get<String>(ARG_FROM_START) == "true")
    }

    fun isPin(pin: String): Boolean = settings.isPin(pin)

    fun lock() = _uiState.update { it.copy(locked = true) }

    fun unlock() = _uiState.update { it.copy(locked = false) }

    /** Once a second while the player is on screen. */
    fun tick(positionMs: Long, durationMs: Long, playing: Boolean) {
        val current = now ?: return
        if (_uiState.value.stage != PlayerStage.Playing) return
        val playerSeconds = positionMs.coerceAtLeast(0) / 1000.0
        val position = current.timeline?.sourcePositionForPlayer(playerSeconds) ?: playerSeconds
        val duration = current.durationSeconds.takeIf { it > 0 } ?: (durationMs.coerceAtLeast(0) / 1000.0)
        lastPosition = position
        current.sessionId?.let { lifecycle.reportPosition(position, duration, !playing, it) }
        if (!playing) return
        uncounted++
        ticks++
        if (uncounted >= LEDGER_EVERY_SECONDS) flushLedger(current)
        if (ticks % CHECK_EVERY_SECONDS == 0) {
            savePosition(current, position, duration)
            if (current.counts) {
                flushLedger(current)
                budget.refusalToContinue()?.let { reason -> stopFor(reason) }
            }
        }
    }

    /** They pressed pause: a good moment to save where they are. */
    fun onPaused() {
        val current = now ?: return
        flushLedger(current)
        savePosition(current, lastPosition, current.durationSeconds)
    }

    /** It played to the end. */
    fun onEnded() {
        val finished = now ?: return
        if (_uiState.value.stage != PlayerStage.Playing) return
        startJob?.cancel()
        startJob = viewModelScope.launch {
            // Report the very end, so the server marks it watched.
            val end = finished.durationSeconds.takeIf { it > 0 } ?: lastPosition
            close(finished, end)
            afterwards(finished)
        }
    }

    /** They pressed next before the end. */
    fun skipToNext() {
        val current = now ?: return
        val next = _uiState.value.next ?: return
        startJob?.cancel()
        startJob = viewModelScope.launch {
            close(current, lastPosition)
            play(next.contentId, fromStart = false)
        }
    }

    fun playNext() {
        val next = _uiState.value.next ?: return
        play(next.contentId, fromStart = false)
    }

    fun replay() = play(lastContentId, fromStart = true)

    fun retry() = play(lastContentId, fromStart = false)

    fun onPlayerError() {
        val current = now ?: return
        viewModelScope.launch {
            close(current, lastPosition)
            fail(offline = false)
        }
    }

    private fun play(contentId: String, fromStart: Boolean) {
        startJob?.cancel()
        startJob = viewModelScope.launch {
            now?.let { close(it, lastPosition) }
            lastContentId = contentId
            lastPosition = 0.0
            _uiState.update {
                it.copy(stage = PlayerStage.Loading, mount = null, next = null, stopReason = null, offline = false)
            }
            val counts = !audioOnly && contentId != approvedContentId
            if (counts) {
                budget.now().stop?.let { reason ->
                    timesUp(reason)
                    return@launch
                }
            }
            writeScope = runCatching { finalWriter.captureScope() }.getOrNull()
            if (downloads.items.value.isEmpty()) runCatching { downloads.refresh() }
            val saved = downloads.saved(contentId)
            if (saved != null) playSaved(saved, fromStart, counts) else playStream(contentId, fromStart, counts)
        }
    }

    /** Plays the copy on the tablet: no server, so it works in the car. */
    private suspend fun playSaved(saved: SavedItem, fromStart: Boolean, counts: Boolean) {
        val uri = saved.uri ?: return fail(offline = false)
        val duration = saved.durationSeconds ?: 0.0
        val remembered = if (fromStart) 0.0 else runCatching { userItemState.localPosition(saved.contentId, saved.fileId) }.getOrNull() ?: 0.0
        // Nearly at the end means it was finished: start it again.
        val start = if (duration > 0 && remembered > duration * NEARLY_DONE) 0.0 else remembered
        if (refusedToStart(counts, duration, start)) return
        begin(
            Now(
                contentId = saved.contentId,
                fileId = saved.fileId,
                sessionId = null,
                seriesId = saved.seriesId,
                seasonNumber = saved.seasonNumber,
                episodeNumber = saved.episodeNumber,
                durationSeconds = duration,
                timeline = null,
                title = saved.title,
                counts = counts,
            ),
            VideoPlayerMediaSpec(
                contentId = saved.contentId,
                streamUrl = uri,
                playMethod = PlayMethod.DIRECT,
                serverUrl = "",
                title = saved.title,
                artworkUrl = saved.artUrl,
                startPositionSeconds = start,
                durationSeconds = duration,
                allowsLocalRoute = true,
            ),
            artUrl = saved.artUrl,
        )
    }

    private suspend fun playStream(contentId: String, fromStart: Boolean, counts: Boolean) {
        val request = VideoPlaybackStartRequest(
            contentId = contentId,
            preferredFileId = null,
            roomId = null,
            // Null resumes where the server says they were.
            resumePositionOverride = if (fromStart) 0.0 else null,
        )
        when (val result = coordinator.start(request)) {
            is VideoPlayerUiState.Ready -> {
                val sessionId = result.sessionId
                if (sessionId != null) {
                    // The starter leaves the new session unconfirmed; the server
                    // treats it as live only once this goes through.
                    val confirmed = withContext(NonCancellable) {
                        lifecycle.settlePendingPublicationIfCurrent(sessionId, confirm = true) {
                            sessionManager.confirmVideoSessionPublication(sessionId)
                        }
                    }
                    if (!confirmed) {
                        withContext(NonCancellable) {
                            if (!sessionManager.rollbackUnpublishedVideoSession(sessionId)) sessionManager.stopSession(sessionId)
                        }
                        return fail(offline = false)
                    }
                }
                val duration = result.durationSeconds ?: 0.0
                if (refusedToStart(counts, duration, result.sourceStartPositionSeconds)) {
                    withContext(NonCancellable) { sessionId?.let { lifecycle.stop(it) } }
                    return
                }
                val plan = result.playbackPlan
                begin(
                    Now(
                        contentId = result.contentId,
                        fileId = result.fileId ?: result.mediaFileId,
                        sessionId = sessionId,
                        seriesId = result.seriesId,
                        seasonNumber = result.seasonNumber,
                        episodeNumber = result.episodeNumber,
                        durationSeconds = duration,
                        timeline = plan?.timeline,
                        title = result.seriesTitle ?: result.title,
                        counts = counts,
                    ),
                    VideoPlayerMediaSpec(
                        contentId = result.contentId,
                        streamUrl = result.streamUrl,
                        playMethod = result.playMethod,
                        delivery = plan?.delivery ?: result.delivery,
                        serverUrl = result.serverUrl,
                        container = result.container,
                        title = result.title,
                        artworkUrl = result.artworkUrl,
                        startPositionSeconds = result.startPositionSeconds,
                        durationSeconds = duration,
                        timelineOffsetSeconds = plan?.timeline?.timelineOffsetSeconds ?: 0.0,
                        requestHeaders = result.requestHeaders,
                        allowsLocalRoute = true,
                    ),
                    artUrl = result.artworkUrl,
                )
            }
            is VideoPlayerUiState.ServerUnreachable -> fail(offline = true)
            else -> fail(offline = false)
        }
    }

    /** True, with the goodnight screen up, when what is left of it would overrun today's time. */
    private fun refusedToStart(counts: Boolean, durationSeconds: Double, startSeconds: Double): Boolean {
        if (!counts) return false
        val remaining = (durationSeconds - startSeconds).takeIf { durationSeconds > 0 }?.toInt()?.coerceAtLeast(0)
        val reason = budget.refusalToStart(remaining) ?: return false
        timesUp(reason)
        return true
    }

    private fun begin(playing: Now, spec: VideoPlayerMediaSpec, artUrl: String?) {
        now = playing
        uncounted = 0
        ticks = 0
        val current = settings.settings.value
        _uiState.update {
            it.copy(
                stage = PlayerStage.Playing,
                title = playing.title,
                episodeNumber = playing.episodeNumber,
                artUrl = artUrl,
                mount = KidsMount(++mountToken, spec),
                showStars = playing.counts && current.showStarsWhileWatching,
                locked = current.lockScreenWhileWatching && !audioOnly,
            )
        }
        // Found in the background so the next button can appear while they watch.
        viewModelScope.launch {
            val next = nextAfter(playing)
            if (now === playing) _uiState.update { it.copy(next = next) }
        }
    }

    private suspend fun afterwards(finished: Now) {
        if (finished.counts) {
            budget.now().stop?.let { reason ->
                timesUp(reason)
                return
            }
        }
        val next = _uiState.value.next ?: nextAfter(finished)
        val auto = next != null && settings.settings.value.autoPlayNext &&
            budget.refusalToStart(next.runtimeMinutes.takeIf { it > 0 }?.times(60)) == null
        if (next != null && auto) {
            play(next.contentId, fromStart = false)
        } else {
            _uiState.update { it.copy(stage = PlayerStage.WhatNext, mount = null, next = next) }
        }
    }

    private suspend fun nextAfter(current: Now): KidsEpisode? {
        val seriesId = current.seriesId ?: return null
        val season = current.seasonNumber ?: return null
        val episode = current.episodeNumber ?: return null
        if (current.sessionId != null) {
            catalog.nextEpisode(seriesId, season, episode, libraryId = null)?.let { return it }
        }
        // Without the server, the next one is the next saved one.
        return downloads.items.value
            .filter { it.seriesId == seriesId && it.state == SavedState.Saved }
            .filter { (it.seasonNumber ?: 0) > season || ((it.seasonNumber ?: 0) == season && (it.episodeNumber ?: 0) > episode) }
            .minWithOrNull(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
            ?.let {
                KidsEpisode(
                    contentId = it.contentId,
                    seasonNumber = it.seasonNumber ?: season,
                    episodeNumber = it.episodeNumber ?: 0,
                    title = it.episodeTitle,
                    artUrl = it.artUrl,
                    thumbhash = it.thumbhash,
                    runtimeMinutes = ((it.durationSeconds ?: 0.0) / 60).toInt(),
                    played = false,
                    progress = 0f,
                    fileId = it.fileId,
                )
            }
    }

    private fun stopFor(reason: StopReason) {
        val current = now ?: return
        startJob?.cancel()
        startJob = viewModelScope.launch {
            close(current, lastPosition)
            timesUp(reason)
        }
    }

    private fun timesUp(reason: StopReason) {
        _uiState.update { it.copy(stage = PlayerStage.TimesUp, stopReason = reason, mount = null, locked = false) }
    }

    private fun fail(offline: Boolean) {
        _uiState.update { it.copy(stage = PlayerStage.Problem, offline = offline, mount = null, locked = false) }
    }

    private fun flushLedger(current: Now) {
        if (uncounted <= 0) return
        // Songs play as long as they like and aren't listed as watching.
        if (!audioOnly) {
            val detail = current.episodeNumber?.toString().orEmpty()
            ledger.addWatched(current.contentId, current.title, detail, uncounted, counts = current.counts)
        }
        uncounted = 0
    }

    private fun savePosition(current: Now, position: Double, duration: Double) {
        val fileId = current.fileId ?: return
        viewModelScope.launch {
            runCatching { userItemState.recordPosition(current.contentId, fileId, position, duration.takeIf { it > 0 }) }
        }
    }

    /** Saves where [current] got to and ends its session with the server. */
    private suspend fun close(current: Now, position: Double) = withContext(NonCancellable) {
        if (now === current) now = null
        flushLedger(current)
        submitFinal(current, position)
        current.sessionId?.let { runCatching { lifecycle.stop(it) } }
    }

    private fun submitFinal(current: Now, position: Double) {
        val fileId = current.fileId ?: return
        val scope = writeScope ?: return
        finalWriter.submit(
            FinalPlaybackPosition(scope, current.contentId, fileId, position, current.durationSeconds.takeIf { it > 0 }),
        )
    }

    override fun onCleared() {
        // Leaving the screen mid-episode: nothing here may suspend.
        val current = now ?: return
        now = null
        flushLedger(current)
        submitFinal(current, lastPosition)
        current.sessionId?.let { lifecycle.stopAsync(it) }
    }

    companion object {
        const val ARG_CONTENT = "contentId"
        const val ARG_APPROVED = "approved"
        const val ARG_AUDIO = "audio"
        const val ARG_FROM_START = "fromStart"

        private const val LEDGER_EVERY_SECONDS = 5
        private const val CHECK_EVERY_SECONDS = 10
        private const val NEARLY_DONE = 0.95
    }
}
