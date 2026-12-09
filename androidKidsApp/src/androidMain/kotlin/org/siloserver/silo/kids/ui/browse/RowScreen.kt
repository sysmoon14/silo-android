package org.siloserver.silo.kids.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsExtra
import org.siloserver.silo.kids.data.KidsFavourites
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.section
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.home.shows
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

data class RowUiState(
    /** A Silo row's own name; null for a row Silo Kids makes, named by [extra]. */
    val title: String? = null,
    val extra: KidsExtra? = null,
    val loading: Boolean = true,
    val items: List<KidsItem> = emptyList(),
    /** The server couldn't give the row. */
    val failed: Boolean = false,
    val status: BudgetStatus? = null,
    val settings: KidsSettings = KidsSettings(),
)

/** Everything in one row, opened by tapping its heading. */
class RowViewModel(
    private val catalog: KidsCatalog,
    private val rowCache: KidsRowCache,
    private val settingsStore: KidsSettingsStore,
    budget: BudgetMonitor,
    private val opened: KidsFavourites,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val key: String = checkNotNull(savedStateHandle[ARG_KEY])
    private val page: KidsPage = savedStateHandle.get<String>(ARG_PAGE)
        ?.let { name -> KidsPage.entries.firstOrNull { it.name == name } } ?: KidsPage.Home
    private val extra = KidsExtra.ofKey(key)

    private val _uiState = MutableStateFlow(
        RowUiState(title = savedStateHandle.get<String>(ARG_TITLE), extra = extra, settings = settingsStore.settings.value),
    )
    val uiState: StateFlow<RowUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { budget.status.collect { status -> _uiState.update { it.copy(status = status) } } }
        viewModelScope.launch { settingsStore.settings.collect { settings -> _uiState.update { it.copy(settings = settings) } } }
        load()
    }

    fun load() {
        if (extra != null) {
            _uiState.update { it.copy(loading = false, items = rowCache.get(key).orEmpty().filter(::allowed)) }
            return
        }
        val (libraryId, sectionId) = parseSiloKey(key) ?: run {
            _uiState.update { it.copy(loading = false, failed = true) }
            return
        }
        _uiState.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            when (val result = catalog.rowItems(libraryId, sectionId, page.section)) {
                is Loaded.Ok -> {
                    rowCache.learn(result.value)
                    _uiState.update { it.copy(loading = false, items = rowCache.fill(result.value).filter(::allowed)) }
                }
                else -> _uiState.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun onOpened(item: KidsItem) = opened.opened(item)

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    private fun allowed(item: KidsItem): Boolean = page.holds(item.kind) && settingsStore.settings.value.shows(item.kind.section)

    companion object {
        const val ARG_KEY = "key"
        const val ARG_PAGE = "page"
        const val ARG_TITLE = "title"

        /** The library (null for Home) and row id of a Silo row's key. */
        fun parseSiloKey(key: String): Pair<Int?, String>? {
            val parts = key.split(":", limit = 4)
            return when {
                parts.size >= 3 && parts[0] == "silo" && parts[1] == "home" -> null to key.removePrefix("silo:home:")
                parts.size == 4 && parts[0] == "silo" && parts[1] == "lib" -> parts[2].toIntOrNull()?.let { it to parts[3] }
                else -> null
            }
        }
    }
}

@Composable
fun RowScreen(viewModel: RowViewModel, routes: ItemRoutes, onBack: () -> Unit, onGrownUps: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BehindPin(viewModel::isPin, onGrownUps) { askForPin ->
        OpensItems(routes, state.settings, viewModel::isPin, onOpened = viewModel::onOpened) { open, play ->
            // Keep watching carries on where it left off; anything else opens its own page first.
            val onItem = if (state.extra == KidsExtra.KeepWatching) play else open
            RowContent(state, onBack = onBack, onItem = onItem, onRetry = viewModel::load, onGrownUps = askForPin)
        }
    }
}

@Composable
fun RowContent(
    state: RowUiState,
    onBack: () -> Unit,
    onItem: (KidsItem) -> Unit,
    onRetry: () -> Unit,
    onGrownUps: () -> Unit,
) {
    val stop = state.status?.stop
    if (stop != null) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps, onHome = onBack)
        return
    }
    val feedback = LocalKidsFeedback.current
    val title = state.title ?: state.extra?.let { stringResource(it.label()) }.orEmpty()
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        BackBar(title = title, status = state.status, onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center).size(64.dp),
                    color = KidsColors.Yellow,
                    strokeWidth = 6.dp,
                )
                state.failed || state.items.isEmpty() -> Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        stringResource(if (state.failed) R.string.row_failed else R.string.row_empty),
                        style = KidsType.Heading,
                        color = KidsColors.White,
                        textAlign = TextAlign.Center,
                    )
                    if (state.failed) KidsPrimaryButton(stringResource(R.string.setup_try_again), onRetry)
                }
                else -> ItemGrid(
                    items = state.items,
                    settings = state.settings,
                    onItem = { item ->
                        feedback.tap()
                        feedback.say(item.title)
                        onItem(item)
                    },
                )
            }
        }
    }
}

/** Back on the left, the page's name, and the stars on the right. */
@Composable
fun BackBar(title: String, status: BudgetStatus?, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val feedback = LocalKidsFeedback.current
    Row(
        Modifier.fillMaxWidth().height(110.dp).padding(start = 28.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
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
        Text(title, style = KidsType.Title, color = KidsColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
        status?.takeIf { it.limited }?.let {
            StarRow(
                stars = it.stars,
                description = pluralStringResource(R.plurals.minutes_left_today, it.minutesLeft, it.minutesLeft),
                size = 34.dp,
            )
        }
    }
}

/** Pictures in lines that fill the width, scrolling down. */
@Composable
fun ItemGrid(
    items: List<KidsItem>,
    settings: KidsSettings,
    onItem: (KidsItem) -> Unit,
    modifier: Modifier = Modifier,
    tile: Dp = TILE_HEIGHT,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val gap = 24.dp
        val lines = packLines(items, maxWidth - 72.dp, tile, gap)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(lines.size) { index ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    lines[index].forEach { item ->
                        ItemTile(item, onClick = { onItem(item) }, height = tile, locked = settings.locks(item))
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
