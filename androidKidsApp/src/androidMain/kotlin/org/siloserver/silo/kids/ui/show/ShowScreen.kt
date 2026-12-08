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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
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
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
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
            else -> Row(Modifier.fillMaxSize().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                // The show's own picture, with the one yellow button under it.
                Column(
                    modifier = Modifier.width(330.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    KidsArt(
                        show.artUrl,
                        show.thumbhash,
                        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(36.dp)).border(5.dp, KidsColors.White, RoundedCornerShape(36.dp)),
                    )
                    val upNext = state.upNext
                    PlayPill(
                        enabled = upNext != null,
                        onClick = {
                            if (upNext != null) {
                                feedback.tap()
                                onPlay(upNext.contentId)
                            }
                        },
                    )
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        show.title,
                        style = KidsType.Title,
                        color = KidsColors.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 96.dp, top = 12.dp),
                    )
                    if (show.seasons.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(start = 96.dp),
                        ) {
                            items(show.seasons) { season ->
                                SeasonChip(season, season == state.season) {
                                    feedback.tap()
                                    onSeason(season)
                                }
                            }
                        }
                    }
                    val grid = rememberLazyGridState()
                    // Open with the episode Play would play in view.
                    LaunchedEffect(state.season, state.upNext?.contentId) {
                        val index = state.episodes.indexOfFirst { it.contentId == state.upNext?.contentId }
                        if (index > 2) grid.scrollToItem(index - index % 3)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = grid,
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 24.dp, top = 6.dp),
                    ) {
                        items(state.episodes, key = { it.contentId }) { episode ->
                            EpisodeTile(
                                episode = episode,
                                fallbackArt = show.artUrl,
                                fallbackHash = show.thumbhash,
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
        }
        RoundButton(
            Icons.AutoMirrored.Rounded.ArrowBack,
            stringResource(R.string.show_back),
            onClick = {
                feedback.tap()
                onBack()
            },
            modifier = Modifier.align(Alignment.TopStart).padding(start = if (show == null) 28.dp else 390.dp, top = 28.dp),
            size = 76.dp,
        )
    }
}

@Composable
private fun PlayPill(enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.show_play)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (enabled) 10.dp else 0.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(if (enabled) KidsColors.Yellow else KidsColors.Panel)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) KidsColors.OnYellow else KidsColors.Muted
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = tint, modifier = Modifier.size(52.dp))
        Text(description, style = KidsType.Heading, color = tint)
    }
}

@Composable
private fun SeasonChip(season: Int, selected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.show_season, season)
    Box(
        Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(if (selected) KidsColors.Yellow else KidsColors.Panel)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(season.toString(), style = KidsType.Heading, color = if (selected) KidsColors.OnYellow else KidsColors.White)
    }
}

@Composable
private fun EpisodeTile(
    episode: KidsEpisode,
    fallbackArt: String?,
    fallbackHash: String?,
    current: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    val description = when {
        episode.played -> stringResource(R.string.show_episode_watched, episode.episodeNumber)
        else -> stringResource(R.string.show_episode, episode.episodeNumber)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(shape)
            .border(if (current) 6.dp else 0.dp, if (current) KidsColors.Yellow else KidsColors.Panel, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        KidsArt(
            url = episode.artUrl ?: fallbackArt,
            thumbhash = if (episode.artUrl != null) episode.thumbhash else fallbackHash,
            modifier = Modifier.fillMaxSize(),
        )
        NumberBadge(episode.episodeNumber, Modifier.align(Alignment.TopStart).padding(12.dp), size = 48.dp)
        if (episode.played) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).clip(CircleShape).background(KidsColors.Yellow),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(28.dp))
            }
        }
        if (episode.progress > 0.01f) {
            KidsProgressBar(
                episode.progress,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                track = KidsColors.Night.copy(alpha = 0.6f),
            )
        }
    }
}
