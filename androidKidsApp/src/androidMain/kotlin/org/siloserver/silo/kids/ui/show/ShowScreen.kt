package org.siloserver.silo.kids.ui.show

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.siloserver.silo.common.ui.components.ThumbhashImage
import org.siloserver.silo.kids.data.KidsShow
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

@Composable
fun ShowScreen(viewModel: ShowViewModel, onBack: () -> Unit, onPlay: (contentId: String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    ShowContent(state, onBack, onPlay, viewModel::selectSeason, viewModel::load)
}

/**
 * A show's page: its backdrop and logo across the top with Play, which names
 * the episode it starts, then every episode of the season with its name
 * underneath, for the grown-up helping choose.
 */
@Composable
fun ShowContent(
    state: ShowUiState,
    onBack: () -> Unit,
    onPlay: (contentId: String) -> Unit,
    onSeason: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    val feedback = LocalKidsFeedback.current
    val show = state.show
    Box(Modifier.fillMaxSize().background(KidsColors.Ground)) {
        when {
            show == null && state.loading -> CircularProgressIndicator(
                Modifier.align(Alignment.Center).size(64.dp),
                color = KidsColors.Yellow,
                strokeWidth = 6.dp,
            )
            show == null -> Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 80.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.home_offline_title), style = KidsType.Title, color = KidsColors.White, textAlign = TextAlign.Center)
                Text(stringResource(R.string.show_unreachable), style = KidsType.Body, color = KidsColors.Soft, textAlign = TextAlign.Center)
                KidsPrimaryButton(stringResource(R.string.setup_try_again), onRetry)
            }
            else -> Column(Modifier.fillMaxSize()) {
                Header(
                    show = show,
                    state = state,
                    onPlay = { episode ->
                        feedback.tap()
                        onPlay(episode.contentId)
                    },
                    onSeason = { season ->
                        feedback.tap()
                        onSeason(season)
                    },
                )
                val grid = rememberLazyGridState()
                // Open with the episode Play would play in view.
                LaunchedEffect(state.season, state.upNext?.contentId) {
                    val index = state.episodes.indexOfFirst { it.contentId == state.upNext?.contentId }
                    if (index >= COLUMNS) grid.scrollToItem(index - index % COLUMNS)
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(COLUMNS),
                    state = grid,
                    modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    contentPadding = PaddingValues(start = 56.dp, end = 56.dp, top = 4.dp, bottom = 28.dp),
                ) {
                    items(state.episodes, key = { it.contentId }) { episode ->
                        EpisodeCard(
                            episode = episode,
                            fallbackArt = show.backdropUrl ?: show.artUrl,
                            fallbackHash = if (show.backdropUrl != null) show.backdropThumbhash else show.thumbhash,
                            current = episode.contentId == state.upNext?.contentId,
                            onClick = {
                                feedback.tap()
                                onPlay(episode.contentId)
                            },
                        )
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
            modifier = Modifier.align(Alignment.TopStart).systemBarsPadding().padding(start = 28.dp, top = 24.dp),
            size = 72.dp,
        )
    }
}

/** The backdrop, faded into the page, with the logo, a line about the show, Play and the seasons. */
@Composable
private fun Header(show: KidsShow, state: ShowUiState, onPlay: (KidsEpisode) -> Unit, onSeason: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().height(HEADER_HEIGHT)) {
        show.backdropUrl?.let { url ->
            KidsArt(url, show.backdropThumbhash, Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(0f to KidsColors.Ground, 0.34f to KidsColors.Ground.copy(alpha = 0.8f), 0.62f to Color.Transparent),
                ),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to KidsColors.Ground)))
        }
        Column(
            Modifier.systemBarsPadding().padding(start = 128.dp, top = 28.dp).widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ShowTitle(show)
            show.overview?.let {
                Text(it, style = KidsType.Small, color = KidsColors.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            PlayPill(state.upNext, onPlay)
        }
        if (show.seasons.size > 1) {
            Row(
                Modifier.align(Alignment.BottomEnd).systemBarsPadding().padding(end = 56.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                show.seasons.forEach { season ->
                    SeasonChip(season, season == state.season) { onSeason(season) }
                }
            }
        }
    }
}

/** The show's logo, or its name in the app's letters until the logo has loaded (or when there is none). */
@Composable
private fun ShowTitle(show: KidsShow) {
    var logoShown by remember(show.logoUrl) { mutableStateOf(false) }
    Box(Modifier.height(96.dp), contentAlignment = Alignment.CenterStart) {
        if (!logoShown) {
            Text(show.title, style = KidsType.Title, color = KidsColors.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        show.logoUrl?.let { logo ->
            ThumbhashImage(
                url = logo,
                thumbhash = null,
                contentDescription = show.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                transparent = true,
                onSuccess = { logoShown = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The yellow button, saying which episode it plays. */
@Composable
private fun PlayPill(upNext: KidsEpisode?, onPlay: (KidsEpisode) -> Unit) {
    val play = stringResource(R.string.show_play)
    val name = upNext?.let { it.title ?: stringResource(R.string.show_episode, it.episodeNumber) }
    val description = upNext?.let { stringResource(R.string.show_play_described, it.episodeNumber, name.orEmpty()) } ?: play
    val enabled = upNext != null
    Row(
        modifier = Modifier
            .shadow(if (enabled) 10.dp else 0.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(if (enabled) KidsColors.Yellow else KidsColors.Panel)
            .clickable(enabled = enabled, role = Role.Button, onClick = { upNext?.let(onPlay) })
            .semantics { contentDescription = description }
            .padding(start = 16.dp, end = 30.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) KidsColors.OnYellow else KidsColors.Muted
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = tint, modifier = Modifier.size(46.dp))
        Column {
            Text(play, style = KidsType.Heading, color = tint)
            if (upNext != null && name != null) {
                Text(
                    stringResource(R.string.show_play_episode, upNext.episodeNumber, name),
                    style = KidsType.Small.copy(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 18.sp),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
            }
        }
    }
}

@Composable
private fun SeasonChip(season: Int, selected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.show_season, season)
    Box(
        Modifier
            .size(56.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(if (selected) KidsColors.White else KidsColors.Panel)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(season.toString(), style = KidsType.Heading, color = if (selected) KidsColors.OnYellow else KidsColors.White)
    }
}

/** An episode's picture, whole, with its name and length underneath. */
@Composable
private fun EpisodeCard(
    episode: KidsEpisode,
    fallbackArt: String?,
    fallbackHash: String?,
    current: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val name = episode.title?.takeIf { it.isNotBlank() }
    val description = when {
        name != null && episode.played -> stringResource(R.string.show_episode_named_watched, episode.episodeNumber, name)
        name != null -> stringResource(R.string.show_episode_named, episode.episodeNumber, name)
        episode.played -> stringResource(R.string.show_episode_watched, episode.episodeNumber)
        else -> stringResource(R.string.show_episode, episode.episodeNumber)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .border(if (current) 6.dp else 4.dp, if (current) KidsColors.Yellow else KidsColors.White, shape),
        ) {
            KidsArt(
                url = episode.artUrl ?: fallbackArt,
                thumbhash = if (episode.artUrl != null) episode.thumbhash else fallbackHash,
                modifier = Modifier.fillMaxSize(),
            )
            NumberBadge(episode.episodeNumber, Modifier.align(Alignment.TopStart).padding(10.dp), size = 40.dp)
            if (episode.played) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp).size(36.dp).clip(CircleShape).background(KidsColors.Yellow),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(24.dp))
                }
            }
            if (episode.progress > 0.01f) {
                KidsProgressBar(
                    episode.progress,
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    track = KidsColors.Night.copy(alpha = 0.6f),
                )
            }
        }
        if (name != null) {
            Text(
                name,
                style = KidsType.Label.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
                color = if (current) KidsColors.Yellow else KidsColors.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Length(episode)
    }
}

@Composable
private fun Length(episode: KidsEpisode) {
    val minutes = episode.runtimeMinutes
    if (minutes <= 0) return
    val length = pluralStringResource(R.plurals.minutes_short, minutes, minutes)
    val left = ((1f - episode.progress) * minutes).toInt().coerceAtLeast(1)
    val text = if (episode.progress > 0.01f && !episode.played) {
        stringResource(R.string.show_minutes_and_left, length, pluralStringResource(R.plurals.minutes_left_short, left, left))
    } else {
        length
    }
    Text(text, style = KidsType.Small.copy(fontSize = 15.sp), color = KidsColors.Muted, modifier = Modifier.padding(horizontal = 4.dp))
}

private const val COLUMNS = 4
private val HEADER_HEIGHT = 300.dp
