@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.siloserver.silo.kids.ui.story

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay
import org.siloserver.silo.common.player.AudiobookPlayerViewModel
import org.siloserver.silo.common.player.SiloPlaybackService
import org.siloserver.silo.common.ui.components.DefaultArtworkKind
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/**
 * Plays a story. The listening itself is Silo's shared audiobook player, the
 * one the phone and TV use, so where a story got to follows the child between
 * devices; this is only a child-sized face for it.
 */
@Composable
fun StoryScreen(viewModel: AudiobookPlayerViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, SiloPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            { if (future.isDone && !future.isCancelled) controller = runCatching { future.get() }.getOrNull() },
            MoreExecutors.directExecutor(),
        )
        onDispose {
            controller?.let {
                runCatching {
                    it.pause()
                    it.stop()
                    it.clearMediaItems()
                }
                it.release()
            }
            controller = null
            if (!future.isDone) future.cancel(true)
        }
    }

    // Each stream is handed to the player once; a second pass would restart the story.
    var prepared by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(controller, state.streamUrl) {
        val target = controller ?: return@LaunchedEffect
        val url = state.streamUrl ?: return@LaunchedEffect
        if (url == prepared) return@LaunchedEffect
        val item = MediaItem.Builder()
            .setUri(url)
            // The shared player seeks the engine only while it holds this book.
            .setMediaId(viewModel.mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                    .setTitle(state.title)
                    .setArtist(state.author ?: state.narrator)
                    .also { data -> state.coverUrl?.takeIf { it.isNotBlank() }?.let { data.setArtworkUri(it.toUri()) } }
                    .build(),
            )
            .build()
        val resume = viewModel.resumePositionSeconds.value
        target.setMediaItem(item, ((resume ?: 0.0).coerceAtLeast(0.0) * 1000).toLong())
        target.prepare()
        if (resume != null && resume > 0) viewModel.consumeResumePosition()
        // Stories are told at their own pace.
        target.playbackParameters = PlaybackParameters(1f)
        target.playWhenReady = true
        prepared = url
    }

    LaunchedEffect(state.isPaused) { if (state.isPaused) viewModel.flushPosition() }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushPosition()
            viewModel.stopPlaybackSession()
        }
    }

    DisposableEffect(controller) {
        val target = controller
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = viewModel.onPlayingChanged(isPlaying)

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
                viewModel.onPauseStateChanged(!playWhenReady)

            override fun onPlayerError(error: PlaybackException) = viewModel.onPlayerError(error)
        }
        target?.addListener(listener)
        onDispose { runCatching { target?.removeListener(listener) } }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                viewModel.onPositionChanged(
                    it.currentPosition / 1000.0,
                    it.currentMediaItem?.localConfiguration?.uri?.toString(),
                    isLoaded = it.playbackState == Player.STATE_READY || it.playbackState == Player.STATE_ENDED,
                )
            }
            delay(250)
        }
    }
    LaunchedEffect(controller, state.isPaused) { controller?.playWhenReady = !state.isPaused }

    StoryContent(
        title = state.title,
        coverUrl = state.coverUrl,
        coverThumbhash = state.coverThumbhash,
        loading = state.isLoading || (state.streamUrl == null && state.error == null),
        failed = state.error != null,
        playing = !state.isPaused,
        progress = if (state.durationSeconds > 0) (state.positionSeconds / state.durationSeconds).toFloat() else 0f,
        onBack = onBack,
        onPlayPause = viewModel::togglePlay,
        onBackward = { viewModel.seekBy(-SKIP_SECONDS) },
        onForward = { viewModel.seekBy(SKIP_SECONDS) },
        onRetry = viewModel::retryPlayback,
    )
}

private const val SKIP_SECONDS = 30.0

@Composable
fun StoryContent(
    title: String,
    coverUrl: String?,
    coverThumbhash: String?,
    loading: Boolean,
    failed: Boolean,
    playing: Boolean,
    progress: Float,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onBackward: () -> Unit,
    onForward: () -> Unit,
    onRetry: () -> Unit,
) {
    val feedback = LocalKidsFeedback.current
    Box(Modifier.fillMaxSize().background(KidsColors.Ground).systemBarsPadding().padding(28.dp)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 110.dp, end = 40.dp, top = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shape = RoundedCornerShape(40.dp)
            KidsArt(
                coverUrl,
                coverThumbhash,
                Modifier.fillMaxHeight(0.86f).aspectRatio(1f).clip(shape).border(6.dp, KidsColors.White, shape),
                kind = DefaultArtworkKind.Audiobook,
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(36.dp),
            ) {
                Text(
                    title,
                    style = KidsType.Title,
                    color = KidsColors.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    failed -> {
                        Text(stringResource(R.string.player_problem_body), style = KidsType.Body, color = KidsColors.Soft, textAlign = TextAlign.Center)
                        RoundButton(Icons.Rounded.Refresh, stringResource(R.string.setup_try_again), onRetry, size = 112.dp)
                    }
                    loading -> CircularProgressIndicator(Modifier.size(72.dp), color = KidsColors.Yellow, strokeWidth = 7.dp)
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundButton(Icons.Rounded.Replay30, stringResource(R.string.story_back), onBackward, size = 100.dp)
                            RoundButton(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                stringResource(if (playing) R.string.player_pause else R.string.player_play),
                                onPlayPause,
                                size = 156.dp,
                                container = KidsColors.Yellow,
                                content = KidsColors.OnYellow,
                            )
                            RoundButton(Icons.Rounded.Forward30, stringResource(R.string.story_forward), onForward, size = 100.dp)
                        }
                        KidsProgressBar(progress, Modifier.fillMaxWidth(), height = 16.dp)
                    }
                }
            }
        }
        RoundButton(
            Icons.AutoMirrored.Rounded.ArrowBack,
            stringResource(R.string.show_back),
            onClick = {
                feedback.tap()
                onBack()
            },
            modifier = Modifier.align(Alignment.TopStart),
            size = 76.dp,
        )
    }
}
