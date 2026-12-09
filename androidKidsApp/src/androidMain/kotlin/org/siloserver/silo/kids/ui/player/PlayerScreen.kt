package org.siloserver.silo.kids.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import android.app.Activity
import android.content.ComponentName
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.siloserver.silo.common.player.ActivePlayerHolder
import org.siloserver.silo.common.player.SiloPlaybackService
import org.siloserver.silo.common.player.SiloPlayerFactory
import org.siloserver.silo.common.player.mountVideoMedia
import org.siloserver.silo.common.ui.components.DefaultArtworkKind
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.components.HoldToOpen
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.browse.PlayDisc
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.limits.TooLongContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

private const val CONTROLS_STAY_MILLIS = 5_000L
private const val SKIP_BACK_MILLIS = 10_000L

/**
 * The screen an episode, film or song plays on, and the screens that follow
 * it: "what next?", the goodnight screen, or a way out when it won't play.
 *
 * The player itself belongs to the playback service, as in the phone and TV
 * apps; this screen connects to it, hands it what to play and draws its own
 * few big controls over the picture.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onExit: () -> Unit,
    onGrownUps: () -> Unit,
    onQuickOnes: () -> Unit = onExit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val holder: ActivePlayerHolder = koinInject()
    val playerFactory: SiloPlayerFactory = koinInject()
    val player by holder.player.collectAsStateWithLifecycle()

    var connected by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableLongStateOf(0L) }
    val thumbnail by viewModel.thumbnail.collectAsStateWithLifecycle()
    var gate by remember { mutableStateOf(false) }
    val stage by rememberUpdatedState(state.stage)
    val currentMount by rememberUpdatedState(state.mount)

    // Connecting a controller is what starts the playback service and its player.
    DisposableEffect(context) {
        var controller: MediaController? = null
        val token = SessionToken(context, ComponentName(context, SiloPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                if (future.isDone && !future.isCancelled) {
                    controller = runCatching { future.get() }.getOrNull()
                    connected = controller != null
                }
            },
            MoreExecutors.directExecutor(),
        )
        onDispose {
            // Releasing alone would leave the service playing behind Home.
            controller?.let {
                runCatching {
                    it.pause()
                    it.stop()
                    it.clearMediaItems()
                }
                it.release()
            }
            if (!future.isDone) future.cancel(true)
        }
    }

    val mount = state.mount
    LaunchedEffect(player, connected, mount?.token) {
        val target = player ?: return@LaunchedEffect
        if (!connected) return@LaunchedEffect
        if (mount == null) {
            // Finished or stopped: make sure nothing carries on behind the next screen.
            target.pause()
            target.stop()
            return@LaunchedEffect
        }
        // Words on screen are no use to a child who can't read yet. The
        // language is a first guess; the exact soundtrack is set once the
        // player lists them.
        target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguages(*listOfNotNull(mount.audio?.language, mount.audio?.preferredLanguage, "en").distinct().toTypedArray())
            .build()
        progress = 0f
        buffering = true
        mountVideoMedia(target, playerFactory, mount.spec)
    }

    DisposableEffect(player) {
        val target = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (!isPlaying && stage == PlayerStage.Playing) viewModel.onPaused()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                // Stopping the player also reports an end; only a real one counts.
                if (playbackState == Player.STATE_ENDED && stage == PlayerStage.Playing) viewModel.onEnded()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (stage == PlayerStage.Playing) viewModel.onPlayerError()
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audio = currentMount?.audio ?: return
                val target = player ?: return
                val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                val pick = pickAudioGroup(groups.map { it.mediaTrackGroup.getFormat(0).language }, audio) ?: return
                val group = groups[pick]
                if (group.isSelected) return
                target.trackSelectionParameters = target.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                    .build()
            }
        }
        target?.addListener(listener)
        onDispose { target?.removeListener(listener) }
    }

    LaunchedEffect(player, state.stage) {
        val target = player ?: return@LaunchedEffect
        if (state.stage != PlayerStage.Playing) return@LaunchedEffect
        while (true) {
            delay(1_000)
            val position = target.currentPosition
            val duration = target.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            if (duration > 0) progress = (position.toFloat() / duration).coerceIn(0f, 1f)
            durationMs = duration
            viewModel.tick(position, duration, target.isPlaying)
        }
    }

    // The tablet must not doze off mid-episode.
    val keepAwake = state.stage == PlayerStage.Playing && !state.audioOnly
    DisposableEffect(keepAwake) {
        val window = (context as? Activity)?.window
        if (keepAwake) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // A picture nobody can see shouldn't keep playing: the power button pauses it. A song carries on.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player, state.audioOnly) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !state.audioOnly) player?.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // With the screen locked, Back does nothing either.
    BackHandler { if (!state.locked) onExit() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                }
            },
            // The service's own player draws the picture; a controller cannot.
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        PlayerContent(
            state = state,
            playing = playing,
            buffering = buffering || !connected || player == null,
            progress = progress,
            durationMs = durationMs,
            thumbnail = thumbnail,
            actions = PlayerActions(
                onExit = onExit,
                onPlayPause = { player?.let { if (it.isPlaying) it.pause() else it.play() } },
                onBack10 = { player?.let { it.seekTo((it.currentPosition - SKIP_BACK_MILLIS).coerceAtLeast(0)) } },
                onNext = viewModel::skipToNext,
                onLock = viewModel::lock,
                onUnlock = viewModel::unlock,
                onPlayNext = viewModel::playNext,
                onReplay = viewModel::replay,
                onRetry = viewModel::retry,
                onGrownUps = { gate = true },
                onQuickOnes = onQuickOnes,
                onScrub = { fraction -> viewModel.preview(fraction?.let { it * durationMs / 1000.0 }) },
                onSeek = { fraction ->
                    player?.let {
                        val duration = it.duration.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: return@let
                        it.seekTo((fraction * duration).toLong())
                        progress = fraction
                    }
                },
            ),
        )
        if (gate) {
            GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gate = false
                    onGrownUps()
                },
                onDismiss = { gate = false },
            )
        }
    }
}

class PlayerActions(
    val onExit: () -> Unit,
    val onPlayPause: () -> Unit,
    val onBack10: () -> Unit,
    val onNext: () -> Unit,
    val onLock: () -> Unit,
    val onUnlock: () -> Unit,
    val onPlayNext: () -> Unit,
    val onReplay: () -> Unit,
    val onRetry: () -> Unit,
    val onGrownUps: () -> Unit,
    /** From "too long for today": the row of short things. */
    val onQuickOnes: () -> Unit = {},
    /** A finger on the scrub bar, how far along (0 to 1), or null once it lets go. */
    val onScrub: (Float?) -> Unit = {},
    /** The finger let go here: play from this point. */
    val onSeek: (Float) -> Unit = {},
)

/** Everything drawn over the picture. */
@Composable
fun PlayerContent(
    state: PlayerUiState,
    playing: Boolean,
    buffering: Boolean,
    progress: Float,
    actions: PlayerActions,
    durationMs: Long = 0L,
    thumbnail: ImageBitmap? = null,
) {
    when (state.stage) {
        PlayerStage.Loading -> Box(Modifier.fillMaxSize().background(Color.Black)) { Spinner(Modifier.align(Alignment.Center)) }
        PlayerStage.Playing -> Watching(state, playing, buffering, progress, durationMs, thumbnail, actions)
        PlayerStage.WhatNext -> WhatNext(state, actions)
        PlayerStage.TimesUp -> TimesUpContent(
            reason = state.stopReason ?: org.siloserver.silo.kids.limits.StopReason.OutOfTime,
            onGrownUps = actions.onGrownUps,
            onHome = actions.onExit,
        )
        PlayerStage.TooLong -> TooLongContent(onQuickOnes = actions.onQuickOnes, onHome = actions.onExit, onGrownUps = actions.onGrownUps)
        PlayerStage.Problem -> Problem(state.offline, actions)
    }
}

@Composable
private fun Spinner(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier.size(72.dp), color = KidsColors.Yellow, strokeWidth = 7.dp)
}

@Composable
private fun Watching(
    state: PlayerUiState,
    playing: Boolean,
    buffering: Boolean,
    progress: Float,
    durationMs: Long,
    thumbnail: ImageBitmap?,
    actions: PlayerActions,
) {
    val feedback = LocalKidsFeedback.current
    // Shown at the start so a grown-up sees where the buttons are, then they get out of the way.
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, touches, playing) {
        if (controls && playing) {
            delay(CONTROLS_STAY_MILLIS)
            controls = false
        }
    }
    val quiet = remember { MutableInteractionSource() }

    Box(Modifier.fillMaxSize()) {
        if (state.audioOnly) {
            // A song has no picture of its own to watch.
            Column(
                modifier = Modifier.fillMaxSize().background(KidsColors.Ground),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                KidsArt(
                    state.artUrl,
                    null,
                    Modifier.size(340.dp).clip(CircleShape).border(6.dp, KidsColors.White, CircleShape),
                    kind = DefaultArtworkKind.Audiobook,
                )
            }
        }
        // The whole picture is one button: it brings the controls back, unless the screen is locked.
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = quiet, indication = null, enabled = !state.locked) {
                controls = !controls
                touches++
            },
        )
        if (buffering) Spinner(Modifier.align(Alignment.Center))

        if (state.locked) {
            // Only a three-second hold on the padlock gets the controls back.
            HoldToOpen(
                description = stringResource(R.string.player_unlock),
                onOpened = {
                    actions.onUnlock()
                    controls = true
                    touches++
                },
                modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(24.dp),
                tint = KidsColors.White.copy(alpha = 0.55f),
            )
            return@Box
        }

        AnimatedVisibility(visible = controls || !playing || state.audioOnly, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (state.audioOnly) Color.Transparent else KidsColors.Night.copy(alpha = 0.45f))
                    .systemBarsPadding()
                    .padding(28.dp),
            ) {
                RoundButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    stringResource(R.string.show_back),
                    onClick = {
                        feedback.tap()
                        actions.onExit()
                    },
                    modifier = Modifier.align(Alignment.TopStart),
                    size = 76.dp,
                )
                state.status?.takeIf { state.showStars && it.limited }?.let { status ->
                    Stars(status, Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
                }
                if (!state.audioOnly) {
                    RoundButton(
                        Icons.Rounded.Lock,
                        stringResource(R.string.player_lock),
                        onClick = actions.onLock,
                        modifier = Modifier.align(Alignment.TopEnd),
                        size = 76.dp,
                        container = KidsColors.Panel,
                        content = KidsColors.White,
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(
                        Icons.Rounded.Replay10,
                        stringResource(R.string.player_back_ten),
                        onClick = {
                            actions.onBack10()
                            touches++
                        },
                        size = 104.dp,
                    )
                    RoundButton(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (playing) R.string.player_pause else R.string.player_play),
                        onClick = {
                            actions.onPlayPause()
                            touches++
                        },
                        size = 156.dp,
                        container = KidsColors.Yellow,
                        content = KidsColors.OnYellow,
                    )
                    if (state.next != null) {
                        RoundButton(
                            Icons.Rounded.SkipNext,
                            stringResource(R.string.player_next),
                            onClick = {
                                feedback.tap()
                                actions.onNext()
                            },
                            size = 104.dp,
                        )
                    } else {
                        Spacer(Modifier.size(104.dp))
                    }
                }
                // How far through. Dragging the yellow ball moves through it, with a picture of where it lands;
                // a tap alone does nothing, so a stray hand doesn't jump the film.
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.episodeNumber?.let { NumberBadge(it, size = 52.dp) }
                    ScrubBar(
                        progress = progress,
                        durationMs = durationMs,
                        thumbnail = thumbnail,
                        onScrub = { fraction ->
                            actions.onScrub(fraction)
                            touches++
                        },
                        onSeek = { fraction ->
                            feedback.tap()
                            actions.onSeek(fraction)
                            touches++
                        },
                        modifier = Modifier.weight(1f),
                    )
                    state.next?.let { NumberBadge(it.episodeNumber, size = 52.dp, container = KidsColors.Panel, content = KidsColors.White) }
                }
            }
        }
    }
}

/**
 * The time bar, with a ball to drag. While a finger drags, a picture of
 * that moment and its time float above it; letting go plays from there.
 */
@Composable
private fun ScrubBar(
    progress: Float,
    durationMs: Long,
    thumbnail: ImageBitmap?,
    onScrub: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: progress
    val canScrub = durationMs > 0
    val description = stringResource(R.string.player_scrub)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.height(BALL)) {
        val width = constraints.maxWidth.toFloat()
        val ball = with(density) { BALL.toPx() }
        fun at(x: Float) = ((x - ball / 2) / (width - ball).coerceAtLeast(1f)).coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                    if (canScrub) {
                        setProgress { target ->
                            onSeek(target.coerceIn(0f, 1f))
                            true
                        }
                    }
                }
                .pointerInput(canScrub) {
                    if (!canScrub) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = at(offset.x)
                            onScrub(dragging)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragging = at(change.position.x)
                            onScrub(dragging)
                        },
                        onDragEnd = {
                            dragging?.let(onSeek)
                            dragging = null
                            onScrub(null)
                        },
                        onDragCancel = {
                            dragging = null
                            onScrub(null)
                        },
                    )
                },
        ) {
            KidsProgressBar(
                shown,
                Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = BALL / 2),
                height = 16.dp,
            )
            if (canScrub) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(((width - ball) * shown).roundToInt(), 0) }
                        .size(BALL)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(KidsColors.Yellow)
                        .border(5.dp, KidsColors.White, CircleShape),
                )
            }
        }
        val target = dragging
        if (target != null) {
            ScrubPreview(
                thumbnail = thumbnail,
                time = clockText(target * durationMs),
                centreX = ball / 2 + (width - ball) * target,
                barWidth = width,
            )
        }
    }
}

/** The picture of the moment being dragged to, centred over the ball and kept on screen. */
@Composable
private fun ScrubPreview(thumbnail: ImageBitmap?, time: String, centreX: Float, barWidth: Float) {
    val density = LocalDensity.current
    val shape = RoundedCornerShape(18.dp)
    val cardWidth = if (thumbnail != null) PREVIEW_WIDTH else 120.dp
    val cardPx = with(density) { cardWidth.toPx() }
    Column(
        modifier = Modifier
            .offset {
                val x = (centreX - cardPx / 2).coerceIn(0f, (barWidth - cardPx).coerceAtLeast(0f))
                IntOffset(x.roundToInt(), 0)
            }
            .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            .offset(y = -(BALL + 10.dp))
            .width(cardWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (thumbnail != null) {
            Image(
                thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .shadow(12.dp, shape)
                    .clip(shape)
                    .border(5.dp, KidsColors.White, shape),
            )
        }
        Text(
            time,
            style = KidsType.Label,
            color = KidsColors.White,
            modifier = Modifier
                .clip(CircleShape)
                .background(KidsColors.Night.copy(alpha = 0.8f))
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )
    }
}

/** 1:02:15 or 12:34, for the grown-up dragging. */
private fun clockText(millis: Float): String {
    val total = (millis / 1000).toInt().coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private val BALL = 44.dp
private val PREVIEW_WIDTH = 280.dp

@Composable
private fun Stars(status: BudgetStatus, modifier: Modifier = Modifier) {
    StarRow(
        stars = status.stars,
        description = pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft),
        modifier = modifier,
        size = 38.dp,
        empty = KidsColors.White.copy(alpha = 0.35f),
    )
}

@Composable
private fun WhatNext(state: PlayerUiState, actions: PlayerActions) {
    val feedback = LocalKidsFeedback.current
    val next = state.next
    Box(Modifier.fillMaxSize().background(KidsColors.Ground).systemBarsPadding()) {
        state.status?.takeIf { it.limited }?.let { status ->
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StarRow(
                    stars = status.stars,
                    description = pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft),
                    size = 46.dp,
                )
                Text(
                    pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft),
                    style = KidsType.Label,
                    color = KidsColors.Soft,
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.Center).padding(top = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                Icons.Rounded.Replay,
                stringResource(R.string.player_again),
                onClick = {
                    feedback.tap()
                    actions.onReplay()
                },
                size = if (next == null) 150.dp else 112.dp,
                container = if (next == null) KidsColors.Yellow else KidsColors.White,
                content = if (next == null) KidsColors.OnYellow else KidsColors.Ground,
            )
            if (next != null) NextCard(state.title, next, state.artUrl) {
                feedback.tap()
                actions.onPlayNext()
            }
            RoundButton(
                Icons.Rounded.Home,
                stringResource(R.string.player_home),
                onClick = {
                    feedback.tap()
                    actions.onExit()
                },
                size = if (next == null) 150.dp else 112.dp,
            )
        }
        HoldToOpen(
            description = stringResource(R.string.gate_open),
            onOpened = actions.onGrownUps,
            modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp),
        )
    }
}

@Composable
private fun NextCard(showTitle: String, next: KidsEpisode, fallbackArt: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(36.dp)
    val description = stringResource(R.string.home_card_episode, showTitle, next.episodeNumber)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .width(520.dp)
                .aspectRatio(16f / 9f)
                .shadow(14.dp, shape, clip = false)
                .clip(shape)
                .border(6.dp, KidsColors.Yellow, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        ) {
            KidsArt(next.artUrl ?: fallbackArt, if (next.artUrl != null) next.thumbhash else null, Modifier.fillMaxSize())
            PlayDisc(132.dp, Modifier.align(Alignment.Center))
            NumberBadge(next.episodeNumber, Modifier.align(Alignment.TopStart).padding(18.dp), size = 60.dp)
        }
        Text(
            showTitle,
            style = KidsType.Heading,
            color = KidsColors.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(520.dp),
        )
    }
}

@Composable
private fun Problem(offline: Boolean, actions: PlayerActions) {
    Box(Modifier.fillMaxSize().background(KidsColors.Ground).systemBarsPadding()) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(if (offline) R.string.home_offline_title else R.string.player_problem_title),
                style = KidsType.Title,
                color = KidsColors.White,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (offline) R.string.player_problem_offline else R.string.player_problem_body),
                style = KidsType.Body,
                color = KidsColors.Soft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                RoundButton(Icons.Rounded.Refresh, stringResource(R.string.setup_try_again), actions.onRetry, size = 112.dp)
                RoundButton(
                    Icons.Rounded.Home,
                    stringResource(R.string.player_home),
                    actions.onExit,
                    size = 112.dp,
                    container = KidsColors.Yellow,
                    content = KidsColors.OnYellow,
                )
            }
        }
    }
}
