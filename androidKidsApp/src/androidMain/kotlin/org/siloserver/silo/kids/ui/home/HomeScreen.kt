package org.siloserver.silo.kids.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsRow
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.browse.ItemRoutes
import org.siloserver.silo.kids.ui.browse.ItemRow
import org.siloserver.silo.kids.ui.browse.ItemTile
import org.siloserver.silo.kids.ui.browse.OpensItems
import org.siloserver.silo.kids.ui.browse.RowHeading
import org.siloserver.silo.kids.ui.browse.TILE_HEIGHT
import org.siloserver.silo.kids.ui.browse.packLines
import org.siloserver.silo.kids.ui.browse.icon
import org.siloserver.silo.kids.ui.browse.locks
import org.siloserver.silo.kids.ui.components.HoldToOpen
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** Where a tap on Home leads. */
class HomeRoutes(
    val items: ItemRoutes,
    /** A row's own page, with everything in it. */
    val onRow: (row: KidsRow, page: KidsPage) -> Unit,
    val onSearch: () -> Unit,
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
    var gateForSettings by rememberSaveable { mutableStateOf(false) }

    OpensItems(routes.items, state.settings, viewModel::isPin, onOpened = viewModel::onOpened) { open, play ->
        HomeContent(
            state = state,
            onPage = viewModel::select,
            onItem = open,
            onPlay = play,
            onRow = { row -> routes.onRow(row, state.selected) },
            onSearch = routes.onSearch,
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
    }
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onPage: (KidsPage) -> Unit,
    onItem: (KidsItem) -> Unit,
    onRow: (KidsRow) -> Unit,
    onSearch: () -> Unit,
    onGrownUps: () -> Unit,
    onRetry: () -> Unit,
    /** A tap on a Keep watching card: it carries on straight away. */
    onPlay: (KidsItem) -> Unit = onItem,
) {
    val stop = state.status?.stop
    if (stop != null && !state.loading) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps)
        return
    }
    val feedback = LocalKidsFeedback.current
    Row(Modifier.fillMaxSize()) {
        Rail(
            pages = state.pages,
            selected = state.selected,
            onPage = { page, name ->
                feedback.tap()
                feedback.say(name)
                onPage(page)
            },
            onGrownUps = onGrownUps,
        )
        Column(Modifier.weight(1f).fillMaxHeight().systemBarsPadding()) {
            val ready = !state.loading && state.problem == null
            TopBar(
                title = if (ready) stringResource(state.selected.label()) else "",
                status = state.status?.takeIf { it.limited && ready },
                savedOnly = state.savedOnly && ready,
                onSearch = if (ready) {
                    {
                        feedback.tap()
                        onSearch()
                    }
                } else {
                    null
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> CircularProgressIndicator(
                        Modifier.align(Alignment.Center).size(64.dp),
                        color = KidsColors.Yellow,
                        strokeWidth = 6.dp,
                    )
                    state.problem != null -> Problem(state.problem, state.savedOnly, onRetry, Modifier.align(Alignment.Center))
                    else -> Rows(
                        state = state,
                        onItem = { item ->
                            feedback.tap()
                            feedback.say(item.title)
                            onItem(item)
                        },
                        onPlay = { item ->
                            feedback.tap()
                            onPlay(item)
                        },
                        onHeading = { row, name ->
                            feedback.tap()
                            feedback.say(name)
                            // On Home, a section's row leads to its page; any other row to its own page.
                            val section = row.extra?.section
                            if (section != null) onPage(KidsPage.of(section)) else onRow(row)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(title: String, status: BudgetStatus?, savedOnly: Boolean, onSearch: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().height(96.dp).padding(start = 36.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(title, style = KidsType.Title, color = KidsColors.White, maxLines = 1)
        if (savedOnly) {
            Icon(
                Icons.Rounded.CloudOff,
                contentDescription = stringResource(R.string.home_saved_only),
                tint = KidsColors.Muted,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        status?.let { Stars(it) }
        if (onSearch != null) {
            RoundButton(
                Icons.Rounded.Search,
                stringResource(R.string.search_open),
                onSearch,
                size = 68.dp,
                container = KidsColors.Panel,
                content = KidsColors.White,
            )
        }
    }
}

/** The page's rows, then on a section's page everything in it from A to Z. */
@Composable
private fun Rows(state: HomeUiState, onItem: (KidsItem) -> Unit, onPlay: (KidsItem) -> Unit, onHeading: (KidsRow, String) -> Unit) {
    val listState = rememberLazyListState()
    // A new page starts at its top.
    LaunchedEffect(state.selected) { listState.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tile = TILE_HEIGHT
        val gap = 22.dp
        val lines = packLines(state.all, maxWidth - 72.dp, tile, gap)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(state.rows, key = { it.key }) { row ->
                ItemRow(row, state.settings, onHeading = onHeading, onItem = onItem, onPlay = onPlay)
            }
            val section = state.selected.section
            if (section != null && state.all.isNotEmpty()) {
                item(key = "all-heading") {
                    RowHeading(
                        Icons.Rounded.SortByAlpha,
                        stringResource(R.string.row_all),
                        onClick = null,
                        modifier = Modifier.padding(start = 28.dp),
                    )
                }
                // The grid is drawn a line at a time, so it scrolls with the rows above it.
                items(lines.size, key = { "all-$it" }) { index ->
                    Row(Modifier.padding(horizontal = 36.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        lines[index].forEach { item ->
                            ItemTile(item, onClick = { onItem(item) }, height = tile, locked = state.settings.locks(item))
                        }
                    }
                }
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
    pages: List<KidsPage>,
    selected: KidsPage,
    onPage: (KidsPage, String) -> Unit,
    onGrownUps: () -> Unit,
) {
    // Five tabs need smaller discs to fit a short tablet.
    val disc = if (pages.size > 4) 70.dp else 84.dp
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
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Home and one section is no choice: the rail stays clear until there are two sections.
            if (pages.size > 2) {
                pages.forEach { page ->
                    val name = stringResource(page.label())
                    RailTab(page.icon(), name, page == selected, disc) { onPage(page, name) }
                }
            }
        }
        HoldToOpen(description = stringResource(R.string.gate_open), onOpened = onGrownUps)
    }
}

@Composable
private fun RailTab(icon: ImageVector, name: String, selected: Boolean, disc: Dp, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(disc)
                .clip(CircleShape)
                .background(if (selected) KidsColors.Yellow else KidsColors.Panel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) KidsColors.OnYellow else KidsColors.White,
                modifier = Modifier.size(disc * 0.55f),
            )
        }
        Text(name, style = KidsType.Small, color = if (selected) KidsColors.White else KidsColors.Muted, maxLines = 1)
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

internal fun KidsPage.label(): Int = section?.label() ?: R.string.page_home

private fun KidsPage.icon(): ImageVector = section?.icon() ?: Icons.Rounded.Home
