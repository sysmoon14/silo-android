package org.siloserver.silo.kids.ui.info

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import org.siloserver.silo.kids.data.KidsStills
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.browse.ItemRoutes
import org.siloserver.silo.kids.ui.browse.artwork
import org.siloserver.silo.kids.ui.browse.aspect
import org.siloserver.silo.kids.ui.browse.locks
import org.siloserver.silo.kids.ui.browse.play
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

data class InfoUiState(
    /** What was tapped: its name and picture, before the server answers. */
    val item: KidsItem,
    val loading: Boolean = true,
    val info: KidsInfo? = null,
    /** Moments from inside a film or episode, arriving after the page. */
    val stills: List<ImageBitmap> = emptyList(),
    val settings: KidsSettings = KidsSettings(),
    val status: BudgetStatus? = null,
) {
    /** The pictures to look through: the server's, else the one that was tapped. */
    val pictures: List<KidsPicture>
        get() = info?.pictures?.takeIf { it.isNotEmpty() } ?: listOfNotNull(
            item.wideArtUrl?.let { KidsPicture(it, item.wideThumbhash, 16f / 9f) },
            item.artUrl?.takeIf { it != item.wideArtUrl }?.let { KidsPicture(it, item.thumbhash, item.kind.aspect()) },
        )
}

/** A film, episode, story or song's own page: pictures to look at, then Play. */
class InfoViewModel(
    private val catalog: KidsCatalog,
    private val stills: KidsStills,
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
            // Only downloads to be used: no more reading from the server than the page needs.
            val target = info?.stillsFrom?.takeIf { !settingsStore.settings.value.onlyShowDownloads } ?: return@launch
            val found = runCatching { stills.stills(target) }.getOrDefault(emptyList())
            if (found.isNotEmpty()) _uiState.update { it.copy(stills = found) }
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
            onPlay = {
                if (state.settings.locks(state.item)) gate = Gate.Film else routes.play(state.item, approved = false)
            },
            onGrownUps = { gate = Gate.GrownUps },
        )
        when (gate) {
            Gate.Film -> GrownUpsGate(
                isPin = viewModel::isPin,
                onPassed = {
                    gate = null
                    routes.play(state.item, approved = true)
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

private enum class Gate { Film, GrownUps }

/** One picture in the strip and the viewer: the server's, or a still cut from the film. */
private sealed interface Shown {
    val aspect: Float

    data class Art(val picture: KidsPicture) : Shown {
        override val aspect: Float get() = picture.aspect
    }

    data class Still(val image: ImageBitmap) : Shown {
        override val aspect: Float get() = image.width.toFloat() / image.height.coerceAtLeast(1)
    }
}

@Composable
fun InfoContent(state: InfoUiState, onBack: () -> Unit, onPlay: () -> Unit, onGrownUps: () -> Unit) {
    val stop = state.status?.stop
    if (stop != null) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps, onHome = onBack)
        return
    }
    val feedback = LocalKidsFeedback.current
    val item = state.item
    val info = state.info
    val title = info?.title?.takeIf { it.isNotBlank() } ?: item.title
    val shown = remember(state.pictures, state.stills) {
        state.pictures.map { Shown.Art(it) } + state.stills.map { Shown.Still(it) }
    }
    var viewing by remember { mutableStateOf<Int?>(null) }

    Box(Modifier.fillMaxSize().background(KidsColors.Ground)) {
        // The big picture behind everything, fading into the page where the words sit.
        val backdrop = info?.backdrop ?: item.wideArtUrl?.let { KidsPicture(it, item.wideThumbhash, 16f / 9f) }
        if (backdrop != null) {
            KidsArt(backdrop.url, backdrop.thumbhash, Modifier.fillMaxSize(), kind = item.kind.artwork())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(0f to KidsColors.Ground, 0.45f to KidsColors.Ground.copy(alpha = 0.82f), 1f to Color.Transparent),
                ),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to KidsColors.Ground)))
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
                Modifier.weight(1f).fillMaxWidth().padding(start = 56.dp, end = 56.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(state, Modifier.fillMaxSize(0.92f).weight(1f, fill = false))
                Column(Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Heading(title, info, item)
                    Facts(item.kind, info?.runtimeMinutes ?: item.runtimeMinutes)
                    info?.overview?.let {
                        Text(it, style = KidsType.Body, color = KidsColors.Soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    PlayPill(
                        kind = item.kind,
                        locked = state.settings.locks(item),
                        onClick = {
                            feedback.tap()
                            onPlay()
                        },
                    )
                }
            }
            Pictures(
                shown = shown,
                loading = state.loading,
                onOpen = { index ->
                    feedback.tap()
                    viewing = index
                },
            )
        }

        viewing?.let { start ->
            PictureViewer(shown, start, onClose = {
                feedback.tap()
                viewing = null
            })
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

/** The one big yellow button. A film behind the PIN shows the padlock. */
@Composable
private fun PlayPill(kind: ItemKind, locked: Boolean, onClick: () -> Unit) {
    val listen = kind == ItemKind.Story
    val label = stringResource(if (listen) R.string.info_listen else R.string.show_play)
    val icon: ImageVector = when {
        locked -> Icons.Rounded.Lock
        listen -> Icons.Rounded.Headphones
        else -> Icons.Rounded.PlayArrow
    }
    val description = if (locked) stringResource(R.string.info_play_locked) else label
    Row(
        modifier = Modifier
            .padding(top = 8.dp)
            .width(320.dp)
            .shadow(12.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(KidsColors.Yellow)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(if (locked) 40.dp else 54.dp))
        Text(label, style = KidsType.Title, color = KidsColors.OnYellow)
    }
}

/** A strip of every picture along the bottom; tap one to see it big. */
@Composable
private fun Pictures(shown: List<Shown>, loading: Boolean, onOpen: (Int) -> Unit) {
    val height = 132.dp
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(
            Modifier.padding(start = 56.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Photo, contentDescription = null, tint = KidsColors.Yellow, modifier = Modifier.size(28.dp))
            Text(stringResource(R.string.info_pictures), style = KidsType.Heading, color = KidsColors.White)
        }
        Box(Modifier.fillMaxWidth().height(height)) {
            if (shown.isEmpty() && loading) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterStart).padding(start = 56.dp).size(40.dp), color = KidsColors.Yellow, strokeWidth = 5.dp)
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(shown) { index, picture ->
                    val description = stringResource(R.string.info_picture, index + 1)
                    val shape = RoundedCornerShape(20.dp)
                    PictureView(
                        picture,
                        ContentScale.Crop,
                        Modifier
                            .height(height)
                            .width(height * picture.aspect.coerceIn(0.5f, 2.4f))
                            .clip(shape)
                            .border(4.dp, KidsColors.White, shape)
                            .clickable(role = Role.Button, onClick = { onOpen(index) })
                            .semantics { contentDescription = description },
                    )
                }
            }
        }
    }
}

@Composable
private fun PictureView(picture: Shown, scale: ContentScale, modifier: Modifier) {
    when (picture) {
        is Shown.Art -> KidsArt(picture.picture.url, picture.picture.thumbhash, modifier, contentScale = scale)
        is Shown.Still -> Image(picture.image, contentDescription = null, modifier = modifier.background(KidsColors.Panel), contentScale = scale)
    }
}

/** One picture as big as the screen, whole; swipe or tap the arrows for the next. */
@Composable
private fun PictureViewer(shown: List<Shown>, start: Int, onClose: () -> Unit) {
    val feedback = LocalKidsFeedback.current
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (shown.size - 1).coerceAtLeast(0))) { shown.size }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxSize()
            .background(KidsColors.Night)
            // Taps on the dark around a picture close it, and nothing underneath is reached.
            .clickable(onClick = onClose, indication = null, interactionSource = null),
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            Box(Modifier.fillMaxSize().padding(horizontal = 120.dp, vertical = 36.dp), contentAlignment = Alignment.Center) {
                val picture = shown[page]
                val shape = RoundedCornerShape(24.dp)
                PictureView(
                    picture,
                    ContentScale.Fit,
                    Modifier
                        .aspectRatio(picture.aspect.coerceIn(0.4f, 3f), matchHeightConstraintsFirst = picture.aspect < 1.9f)
                        .clip(shape),
                )
            }
        }
        RoundButton(
            Icons.Rounded.Close,
            stringResource(R.string.info_close),
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(24.dp),
            size = 72.dp,
        )
        if (pager.currentPage > 0) {
            Arrow(Icons.AutoMirrored.Rounded.ArrowBack, R.string.info_previous, Modifier.align(Alignment.CenterStart)) {
                feedback.tap()
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            }
        }
        if (pager.currentPage < shown.size - 1) {
            Arrow(Icons.AutoMirrored.Rounded.ArrowForward, R.string.info_next, Modifier.align(Alignment.CenterEnd)) {
                feedback.tap()
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, description: Int, modifier: Modifier, size: Dp = 80.dp, onClick: () -> Unit) {
    RoundButton(
        icon,
        stringResource(description),
        onClick = onClick,
        modifier = modifier.padding(horizontal = 20.dp),
        size = size,
        container = KidsColors.Yellow,
        content = KidsColors.OnYellow,
    )
}
