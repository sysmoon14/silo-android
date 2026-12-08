package org.siloserver.silo.kids.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.common.ui.components.DefaultArtworkKind
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KeepWatching
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.components.HoldToOpen
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.components.RoundTile
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** Where a tap on Home leads. */
class HomeRoutes(
    val onShow: (seriesId: String, libraryId: Int?) -> Unit,
    /** [approved] is true when a grown-up has just entered the PIN for it. */
    val onWatch: (contentId: String, approved: Boolean) -> Unit,
    val onStory: (contentId: String, libraryId: Int?) -> Unit,
    val onSong: (contentId: String) -> Unit,
    val onGrownUps: () -> Unit,
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, routes: HomeRoutes) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.onShown() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // What the PIN, once entered, opens: settings, or the film that was tapped.
    var gateForSettings by remember { mutableStateOf(false) }
    var gateForFilm by remember { mutableStateOf<String?>(null) }

    fun watchFilm(contentId: String) {
        if (state.settings.filmsNeedGrownUp) gateForFilm = contentId else routes.onWatch(contentId, false)
    }

    Box(Modifier.fillMaxSize()) {
        HomeContent(
            state = state,
            onSection = viewModel::select,
            onTile = { tile ->
                when (tile.section) {
                    KidsSection.Shows -> routes.onShow(tile.id, tile.libraryId)
                    KidsSection.Films -> watchFilm(tile.id)
                    KidsSection.Stories -> routes.onStory(tile.id, tile.libraryId)
                    KidsSection.Songs -> routes.onSong(tile.id)
                }
            },
            onKeepWatching = { card -> if (card.isFilm) watchFilm(card.contentId) else routes.onWatch(card.contentId, false) },
            onGrownUps = { gateForSettings = true },
            onRetry = viewModel::load,
        )
        if (gateForSettings) {
            GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gateForSettings = false
                    routes.onGrownUps()
                },
                onDismiss = { gateForSettings = false },
            )
        }
        gateForFilm?.let { film ->
            GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gateForFilm = null
                    routes.onWatch(film, true)
                },
                onDismiss = { gateForFilm = null },
                title = stringResource(R.string.gate_film_title),
                subtitle = stringResource(R.string.gate_film_subtitle),
            )
        }
    }
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onSection: (KidsSection) -> Unit,
    onTile: (KidsTile) -> Unit,
    onKeepWatching: (KeepWatching) -> Unit,
    onGrownUps: () -> Unit,
    onRetry: () -> Unit,
) {
    val stop = state.status?.stop
    if (stop != null && !state.loading) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps)
        return
    }
    val feedback = LocalKidsFeedback.current
    Row(Modifier.fillMaxSize()) {
        Rail(
            sections = state.sections,
            selected = state.selected,
            onSection = { section, name ->
                feedback.tap()
                feedback.say(name)
                onSection(section)
            },
            onGrownUps = onGrownUps,
        )
        Box(Modifier.weight(1f).fillMaxHeight().systemBarsPadding()) {
            when {
                state.loading -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center).size(64.dp),
                    color = KidsColors.Yellow,
                    strokeWidth = 6.dp,
                )
                state.problem != null -> Problem(state.problem, state.savedOnly, onRetry, Modifier.align(Alignment.Center))
                else -> Shelf(
                    state = state,
                    onTile = { tile ->
                        feedback.tap()
                        feedback.say(tile.title)
                        onTile(tile)
                    },
                    onKeepWatching = { card ->
                        feedback.tap()
                        feedback.say(card.title)
                        onKeepWatching(card)
                    },
                )
            }
            state.status?.takeIf { it.limited && state.problem == null && !state.loading }?.let { status ->
                Stars(status, Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = 32.dp))
            }
            if (state.savedOnly && state.problem == null && !state.loading) {
                Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = stringResource(R.string.home_saved_only),
                    tint = KidsColors.Muted,
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 26.dp, start = 36.dp).size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun Stars(status: BudgetStatus, modifier: Modifier = Modifier) {
    StarRow(
        stars = status.stars,
        description = pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft),
        modifier = modifier,
        size = 34.dp,
    )
}

@Composable
private fun Rail(
    sections: List<KidsSection>,
    selected: KidsSection,
    onSection: (KidsSection, String) -> Unit,
    onGrownUps: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .fillMaxHeight()
            .background(KidsColors.Rail)
            .systemBarsPadding()
            .padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_kids_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(64.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // One tab is no choice: the rail stays clear until there are two.
            if (sections.size > 1) {
                sections.forEach { section ->
                    val name = stringResource(section.label())
                    RailTab(section.icon(), name, section == selected) { onSection(section, name) }
                }
            }
        }
        HoldToOpen(description = stringResource(R.string.gate_open), onOpened = onGrownUps)
    }
}

@Composable
private fun RailTab(icon: ImageVector, name: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(if (selected) KidsColors.Yellow else KidsColors.Panel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) KidsColors.OnYellow else KidsColors.White,
                modifier = Modifier.size(46.dp),
            )
        }
        Text(name, style = KidsType.Small, color = if (selected) KidsColors.White else KidsColors.Muted, maxLines = 1)
    }
}

/** The cards and tiles of the selected tab. */
@Composable
private fun Shelf(state: HomeUiState, onTile: (KidsTile) -> Unit, onKeepWatching: (KeepWatching) -> Unit) {
    val kind = state.selected.artwork()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cards = state.keepWatching
        if (cards.isNotEmpty()) {
            // Tall tablets give the cards the spare height; the row of tiles keeps its size.
            val tileSize = 150.dp
            val rowHeight = tileSize + 62.dp
            val cardHeight = (maxHeight - rowHeight - 60.dp - 72.dp).coerceIn(220.dp, 420.dp)
            Column(Modifier.fillMaxSize().padding(top = 72.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(cardHeight).padding(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    KeepWatchingCard(cards[0], big = true, onClick = { onKeepWatching(cards[0]) }, modifier = Modifier.weight(1.55f))
                    if (cards.size > 1) {
                        KeepWatchingCard(cards[1], big = false, onClick = { onKeepWatching(cards[1]) }, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.weight(1f))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(rowHeight),
                    contentPadding = PaddingValues(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(state.tiles, key = { it.id }) { tile ->
                        RoundTile(tile.title, tile.artUrl, tile.thumbhash, { onTile(tile) }, size = tileSize, kind = kind)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        } else if (state.tilesLoading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(64.dp), color = KidsColors.Yellow, strokeWidth = 6.dp)
        } else {
            // No cards: the tiles take the whole stage, two rows deep.
            val rows = if (state.tiles.size > 4) 2 else 1
            val available = maxHeight - 96.dp - 24.dp
            val tileSize = ((available / rows) - 62.dp - 16.dp).coerceIn(140.dp, 230.dp)
            val gridHeight = (tileSize + 62.dp) * rows + 20.dp * (rows - 1)
            LazyHorizontalGrid(
                rows = GridCells.Fixed(rows),
                modifier = Modifier.align(Alignment.Center).fillMaxWidth().height(gridHeight).padding(top = 24.dp),
                contentPadding = PaddingValues(horizontal = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(state.tiles, key = { it.id }) { tile ->
                    RoundTile(tile.title, tile.artUrl, tile.thumbhash, { onTile(tile) }, size = tileSize, kind = kind)
                }
            }
        }
    }
}

@Composable
private fun KeepWatchingCard(card: KeepWatching, big: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = card.episodeNumber?.let { stringResource(R.string.home_card_episode, card.title, it) }
        ?: stringResource(R.string.home_card_film, card.title)
    val shape = RoundedCornerShape(36.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .shadow(14.dp, shape, clip = false)
            .clip(shape)
            .border(5.dp, KidsColors.White, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        KidsArt(card.artUrl, card.thumbhash, Modifier.fillMaxSize(), kind = if (card.isFilm) DefaultArtworkKind.Video else DefaultArtworkKind.Tv)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to KidsColors.Night.copy(alpha = 0.86f)),
            ),
        )
        PlayDisc(if (big) 124.dp else 96.dp, Modifier.align(Alignment.Center))
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 26.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                card.episodeNumber?.let { NumberBadge(it, size = if (big) 52.dp else 44.dp) }
                Text(
                    card.title,
                    style = if (big) KidsType.Heading else KidsType.Label,
                    color = KidsColors.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (card.progress > 0.01f) KidsProgressBar(card.progress, Modifier.fillMaxWidth())
        }
    }
}

/** The yellow play button that sits on a card. */
@Composable
internal fun PlayDisc(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).shadow(12.dp, CircleShape, clip = false).clip(CircleShape).background(KidsColors.Yellow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(size * 0.66f))
    }
}

@Composable
private fun Problem(problem: HomeProblem, savedOnly: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (title, body) = when (problem) {
        HomeProblem.Offline -> R.string.home_offline_title to R.string.home_offline_body
        HomeProblem.Failed -> R.string.home_failed_title to R.string.home_failed_body
        HomeProblem.Empty -> if (savedOnly) {
            R.string.home_nothing_saved_title to R.string.home_nothing_saved_body
        } else {
            R.string.home_empty_title to R.string.home_empty_body
        }
    }
    Column(
        modifier = modifier.padding(horizontal = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (problem == HomeProblem.Offline) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = KidsColors.Muted, modifier = Modifier.size(96.dp))
        }
        Text(stringResource(title), style = KidsType.Title, color = KidsColors.White, textAlign = TextAlign.Center)
        Text(stringResource(body), style = KidsType.Body, color = KidsColors.Soft, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        KidsPrimaryButton(stringResource(R.string.setup_try_again), onRetry)
    }
}

internal fun KidsSection.label(): Int = when (this) {
    KidsSection.Shows -> R.string.section_shows
    KidsSection.Films -> R.string.section_films
    KidsSection.Songs -> R.string.section_songs
    KidsSection.Stories -> R.string.section_stories
}

private fun KidsSection.icon(): ImageVector = when (this) {
    KidsSection.Shows -> Icons.Rounded.Tv
    KidsSection.Films -> Icons.Rounded.Movie
    KidsSection.Songs -> Icons.Rounded.MusicNote
    KidsSection.Stories -> Icons.AutoMirrored.Rounded.MenuBook
}

internal fun KidsSection.artwork(): DefaultArtworkKind = when (this) {
    KidsSection.Shows -> DefaultArtworkKind.Tv
    KidsSection.Films -> DefaultArtworkKind.Video
    KidsSection.Songs, KidsSection.Stories -> DefaultArtworkKind.Audiobook
}
