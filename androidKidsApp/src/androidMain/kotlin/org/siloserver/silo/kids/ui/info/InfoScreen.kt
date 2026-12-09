package org.siloserver.silo.kids.ui.info

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.common.ui.components.ThumbhashImage
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsInfo
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsPicture
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.MoreLikeThis
import org.siloserver.silo.kids.data.section
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.browse.ItemRoutes
import org.siloserver.silo.kids.ui.browse.ItemTile
import org.siloserver.silo.kids.ui.browse.artwork
import org.siloserver.silo.kids.ui.browse.aspect
import org.siloserver.silo.kids.ui.browse.locks
import org.siloserver.silo.kids.ui.browse.play
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.home.shows
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

data class InfoUiState(
    /** What was tapped: its name and picture, before the server answers. */
    val item: KidsItem,
    val loading: Boolean = true,
    val info: KidsInfo? = null,
    /** Films (or stories, or songs) to go to next, arriving after the page. */
    val more: MoreLikeThis = MoreLikeThis(),
    val settings: KidsSettings = KidsSettings(),
    val status: BudgetStatus? = null,
)

/** A film, episode, story or song's own page: what it is, then Play, then what else to watch. */
class InfoViewModel(
    private val catalog: KidsCatalog,
    rowCache: KidsRowCache,
    private val settingsStore: KidsSettingsStore,
    budget: BudgetMonitor,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val contentId: String = checkNotNull(savedStateHandle[ARG_CONTENT])
    private val kind: ItemKind = savedStateHandle.get<String>(ARG_KIND)
        ?.let { name -> ItemKind.entries.firstOrNull { it.name == name } } ?: ItemKind.Film
    private val libraryId: Int? = savedStateHandle.get<String>(ARG_LIBRARY)?.toIntOrNull()

    private val _uiState = MutableStateFlow(
        InfoUiState(
            item = rowCache.item(contentId)?.takeIf { it.kind == kind }
                ?: KidsItem(id = contentId, kind = kind, title = "", artUrl = null, thumbhash = null, libraryId = libraryId),
            settings = settingsStore.settings.value,
        ),
    )
    val uiState: StateFlow<InfoUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { budget.status.collect { status -> _uiState.update { it.copy(status = status) } } }
        viewModelScope.launch { settingsStore.settings.collect { settings -> _uiState.update { it.copy(settings = settings) } } }
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val info = (catalog.info(contentId, kind, libraryId) as? Loaded.Ok)?.value
            _uiState.update { it.copy(loading = false, info = info) }
            // An episode belongs to its show's page; and with only downloads in use, nothing more is read.
            if (kind == ItemKind.Episode || settingsStore.settings.value.onlyShowDownloads) return@launch
            val more = runCatching { catalog.moreLike(contentId, kind, libraryId) }.getOrDefault(MoreLikeThis())
            _uiState.update { it.copy(more = more) }
        }
    }

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    companion object {
        const val ARG_CONTENT = "contentId"
        const val ARG_KIND = "kind"
        const val ARG_LIBRARY = "libraryId"
    }
}

@Composable
fun InfoScreen(viewModel: InfoViewModel, routes: ItemRoutes, onBack: () -> Unit, onGrownUps: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var gate by remember { mutableStateOf<Gate?>(null) }
    Box(Modifier.fillMaxSize()) {
        InfoContent(
            state = state,
            onBack = onBack,
            onPlay = { fromStart ->
                if (state.settings.locks(state.item)) {
                    gate = Gate.Film(fromStart)
                } else {
                    routes.play(state.item, approved = false, fromStart = fromStart)
                }
            },
            onOpen = { item -> if (item.kind == ItemKind.Show) routes.onShow(item.id, item.libraryId) else routes.onInfo(item) },
            onGrownUps = { gate = Gate.GrownUps },
        )
        when (val shown = gate) {
            is Gate.Film -> GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gate = null
                    routes.play(state.item, approved = true, fromStart = shown.fromStart)
                },
                onDismiss = { gate = null },
                title = stringResource(R.string.gate_film_title),
                subtitle = stringResource(R.string.gate_film_subtitle),
            )
            Gate.GrownUps -> GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gate = null
                    onGrownUps()
                },
                onDismiss = { gate = null },
            )
            null -> Unit
        }
    }
}

private sealed interface Gate {
    data class Film(val fromStart: Boolean) : Gate

    data object GrownUps : Gate
}

@Composable
fun InfoContent(
    state: InfoUiState,
    onBack: () -> Unit,
    onPlay: (fromStart: Boolean) -> Unit,
    onGrownUps: () -> Unit,
    onOpen: (KidsItem) -> Unit = {},
) {
    val stop = state.status?.stop
    if (stop != null) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps, onHome = onBack)
        return
    }
    val feedback = LocalKidsFeedback.current
    val item = state.item
    val info = state.info
    val title = info?.title?.takeIf { it.isNotBlank() } ?: item.title
    // A film's backdrop is its picture; other things keep their cover beside the words.
    val film = item.kind == ItemKind.Film
    val more = state.more.items.filter { state.settings.shows(it.kind.section) }

    Box(Modifier.fillMaxSize().background(KidsColors.Ground)) {
        // The big picture behind everything, fading into the page where the words sit.
        val backdrop = info?.backdrop ?: item.wideArtUrl?.let { KidsPicture(it, item.wideThumbhash, 16f / 9f) }
        if (backdrop != null) {
            KidsArt(backdrop.url, backdrop.thumbhash, Modifier.fillMaxSize(), kind = item.kind.artwork())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(0f to KidsColors.Ground, 0.4f to KidsColors.Ground.copy(alpha = 0.82f), 0.68f to Color.Transparent),
                ),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 0.72f to KidsColors.Ground)))
        }

        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    stringResource(R.string.show_back),
                    onClick = {
                        feedback.tap()
                        onBack()
                    },
                    size = 72.dp,
                )
                Spacer(Modifier.weight(1f))
                state.status?.takeIf { it.limited }?.let {
                    StarRow(
                        stars = it.stars,
                        description = pluralStringResource(R.plurals.minutes_left_today, it.minutesLeft, it.minutesLeft),
                        size = 34.dp,
                    )
                }
            }
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(start = if (film) 100.dp else 56.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = if (film) Alignment.Top else Alignment.CenterVertically,
            ) {
                if (!film) Cover(state, Modifier.fillMaxSize(0.92f).weight(1f, fill = false))
                Column(Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Heading(title, info, item)
                    Facts(item.kind, info?.runtimeMinutes ?: item.runtimeMinutes)
                    info?.overview?.let {
                        Text(it, style = KidsType.Body, color = KidsColors.Soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    PlayButtons(
                        kind = item.kind,
                        locked = state.settings.locks(item),
                        progress = info?.progress ?: 0f,
                        onPlay = { fromStart ->
                            feedback.tap()
                            onPlay(fromStart)
                        },
                    )
                }
            }
            if (more.isNotEmpty()) {
                MoreRow(
                    items = more,
                    nextFilmId = state.more.nextFilmId,
                    settings = state.settings,
                    start = if (film) 100.dp else 56.dp,
                    onOpen = { next ->
                        feedback.tap()
                        onOpen(next)
                    },
                )
            }
        }
    }
}

/** The tall (or square) cover, whole, with a white edge. */
@Composable
private fun Cover(state: InfoUiState, modifier: Modifier) {
    val item = state.item
    val cover = state.info?.cover ?: item.artUrl?.let { KidsPicture(it, item.thumbhash, item.kind.aspect()) }
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val aspect = cover?.aspect ?: item.kind.aspect()
        Box(
            Modifier
                .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < maxWidth / maxHeight)
                .shadow(16.dp, shape, clip = false)
                .clip(shape)
                .border(5.dp, KidsColors.White, shape),
        ) {
            KidsArt(cover?.url, cover?.thumbhash, Modifier.fillMaxSize(), kind = item.kind.artwork())
        }
    }
}

/** The name, drawn as the film's own title picture when the server has one. */
@Composable
private fun Heading(title: String, info: KidsInfo?, item: KidsItem) {
    val logo = info?.logoUrl
    when {
        logo != null -> ThumbhashImage(
            url = logo,
            thumbhash = null,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            transparent = true,
            modifier = Modifier.fillMaxWidth().height(130.dp),
        )
        title.isNotBlank() -> Text(title, style = KidsType.Title, color = KidsColors.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val episode = info?.episodeNumber ?: item.episodeNumber.takeIf { item.kind == ItemKind.Episode }
    if (episode != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberBadge(episode, size = 44.dp)
            info?.showTitle?.let { Text(it, style = KidsType.Heading, color = KidsColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** How long it lasts, in a little pill. */
@Composable
private fun Facts(kind: ItemKind, minutes: Int?) {
    if (minutes == null || minutes <= 0 || kind == ItemKind.Song) return
    Row(
        Modifier.clip(CircleShape).background(KidsColors.Panel.copy(alpha = 0.9f)).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = KidsColors.Yellow, modifier = Modifier.size(24.dp))
        Text(pluralStringResource(R.plurals.minutes_short, minutes, minutes), style = KidsType.Label, color = KidsColors.White)
    }
}

/**
 * The big yellow button. Part-way through a film or episode it says "Carry
 * on" over how far they got, with "From the start" beside it. A film behind
 * the PIN shows the padlock.
 */
@Composable
private fun PlayButtons(kind: ItemKind, locked: Boolean, progress: Float, onPlay: (fromStart: Boolean) -> Unit) {
    val listen = kind == ItemKind.Story
    val resumable = progress > 0f && (kind == ItemKind.Film || kind == ItemKind.Episode)
    val label = stringResource(
        when {
            listen -> R.string.info_listen
            resumable -> R.string.info_carry_on
            else -> R.string.show_play
        },
    )
    val icon: ImageVector = when {
        locked -> Icons.Rounded.Lock
        listen -> Icons.Rounded.Headphones
        else -> Icons.Rounded.PlayArrow
    }
    val description = if (locked) stringResource(R.string.info_play_locked) else label
    Row(
        Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .width(320.dp)
                .shadow(12.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(KidsColors.Yellow)
                .clickable(role = Role.Button, onClick = { onPlay(false) })
                .semantics { contentDescription = description }
                .padding(vertical = if (resumable) 10.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(if (locked) 40.dp else 54.dp))
                Text(label, style = KidsType.Title, color = KidsColors.OnYellow)
            }
            if (resumable) {
                KidsProgressBar(
                    progress,
                    Modifier.padding(top = 4.dp).width(200.dp),
                    height = 10.dp,
                    track = KidsColors.OnYellow.copy(alpha = 0.25f),
                    fill = KidsColors.OnYellow,
                )
            }
        }
        if (resumable) {
            val again = stringResource(R.string.info_from_start)
            val againDescription = if (locked) stringResource(R.string.info_from_start_locked) else again
            Row(
                modifier = Modifier
                    .shadow(8.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(KidsColors.White)
                    .clickable(role = Role.Button, onClick = { onPlay(true) })
                    .semantics { contentDescription = againDescription }
                    .padding(start = 18.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Replay, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(36.dp))
                Text(again, style = KidsType.Button, color = KidsColors.OnYellow)
            }
        }
    }
}

/** "More like this": the same round tiles as Home; the film that comes next says so. */
@Composable
private fun MoreRow(
    items: List<KidsItem>,
    nextFilmId: String?,
    settings: KidsSettings,
    start: Dp,
    onOpen: (KidsItem) -> Unit,
) {
    val height = 150.dp
    Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
        Row(
            Modifier.padding(start = start, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(KidsColors.Panel), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = KidsColors.Yellow, modifier = Modifier.size(24.dp))
            }
            Text(stringResource(R.string.info_more), style = KidsType.Heading, color = KidsColors.White)
        }
        LazyRow(
            contentPadding = PaddingValues(start = start, end = 56.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Box {
                    ItemTile(item, onClick = { onOpen(item) }, height = height, locked = settings.locks(item))
                    if (item.id == nextFilmId) {
                        Text(
                            stringResource(R.string.info_next_film),
                            style = KidsType.Small,
                            color = KidsColors.OnYellow,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = 14.dp)
                                .shadow(6.dp, CircleShape)
                                .clip(CircleShape)
                                .background(KidsColors.Yellow)
                                .padding(horizontal = 14.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}
