package org.siloserver.silo.kids.ui.browse

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.data.KidsFavourites
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.Loaded
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.data.section
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.home.shows
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

data class SearchUiState(
    val query: String = "",
    val results: List<KidsItem> = emptyList(),
    val searching: Boolean = false,
    /** Searched, and nothing matched. */
    val nothing: Boolean = false,
    val status: BudgetStatus? = null,
    val settings: KidsSettings = KidsSettings(),
)

/**
 * Finding something by its name, a letter at a time. Results come from the
 * server, or from what is saved when the server can't be reached.
 */
class SearchViewModel(
    private val catalog: KidsCatalog,
    private val downloads: KidsDownloads,
    private val settingsStore: KidsSettingsStore,
    budget: BudgetMonitor,
    private val opened: KidsFavourites,
    private val rowCache: KidsRowCache,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState(settings = settingsStore.settings.value))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch { budget.status.collect { status -> _uiState.update { it.copy(status = status) } } }
        viewModelScope.launch { settingsStore.settings.collect { settings -> _uiState.update { it.copy(settings = settings) } } }
    }

    fun type(letter: Char) = setQuery(_uiState.value.query + letter)

    fun delete() = setQuery(_uiState.value.query.dropLast(1))

    fun clear() = setQuery("")

    /** What was said into the microphone, as the whole query. */
    fun spoken(text: String) = setQuery(text.trim().take(MAX_QUERY).uppercase())

    fun onOpened(item: KidsItem) = opened.opened(item)

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    private fun setQuery(query: String) {
        val next = query.take(MAX_QUERY)
        _uiState.update { it.copy(query = next, nothing = false) }
        searchJob?.cancel()
        if (next.isBlank()) {
            _uiState.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            // Letters come quickly: wait for a pause before asking the server.
            delay(TYPING_PAUSE_MILLIS)
            _uiState.update { it.copy(searching = true) }
            val settings = settingsStore.settings.value
            val found = when (val result = catalog.search(next.trim())) {
                is Loaded.Ok -> rowCache.fill(result.value)
                else -> savedMatching(next.trim())
            }.filter { settings.shows(it.kind.section) }
            _uiState.update { it.copy(results = found, searching = false, nothing = found.isEmpty()) }
        }
    }

    private fun savedMatching(query: String): List<KidsItem> =
        downloads.items.value
            .filter { it.state == SavedState.Saved && it.title.contains(query, ignoreCase = true) }
            .distinctBy { it.seriesId ?: it.contentId }
            .map {
                KidsItem(
                    id = it.seriesId ?: it.contentId,
                    kind = when {
                        it.seriesId != null -> ItemKind.Show
                        it.section == KidsSection.Stories -> ItemKind.Story
                        it.section == KidsSection.Songs -> ItemKind.Song
                        else -> ItemKind.Film
                    },
                    title = it.title,
                    artUrl = it.artUrl,
                    thumbhash = it.thumbhash,
                )
            }

    private companion object {
        const val TYPING_PAUSE_MILLIS = 350L
        const val MAX_QUERY = 30
    }
}

@Composable
fun SearchScreen(viewModel: SearchViewModel, routes: ItemRoutes, onBack: () -> Unit, onGrownUps: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Only offered when the tablet has something that can listen.
    val canListen = remember { listenIntent().resolveActivity(context.packageManager) != null }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(viewModel::spoken)
        }
    }
    BehindPin(viewModel::isPin, onGrownUps) { askForPin ->
    OpensItems(routes, state.settings, viewModel::isPin, onOpened = viewModel::onOpened) { open, _ ->
        SearchContent(
            state = state,
            onBack = onBack,
            onLetter = viewModel::type,
            onDelete = viewModel::delete,
            onClear = viewModel::clear,
            onListen = if (canListen) {
                { runCatching { listen.launch(listenIntent()) } }
            } else {
                null
            },
            onItem = open,
            onGrownUps = askForPin,
        )
    }
    }
}

private fun listenIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

@Composable
fun SearchContent(
    state: SearchUiState,
    onBack: () -> Unit,
    onLetter: (Char) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onListen: (() -> Unit)?,
    onItem: (KidsItem) -> Unit,
    onGrownUps: () -> Unit,
) {
    val stop = state.status?.stop
    if (stop != null) {
        TimesUpContent(reason = stop, onGrownUps = onGrownUps, onHome = onBack)
        return
    }
    val feedback = LocalKidsFeedback.current
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        BackBar(title = stringResource(R.string.search_title), status = state.status, onBack = onBack)
        QueryBox(
            query = state.query,
            onDelete = {
                feedback.tap()
                onDelete()
            },
            onClear = {
                feedback.tap()
                onClear()
            },
            onListen = onListen?.let { listen ->
                {
                    feedback.tap()
                    listen()
                }
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.searching && state.results.isEmpty() -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center).size(56.dp),
                    color = KidsColors.Yellow,
                    strokeWidth = 6.dp,
                )
                state.nothing -> Text(
                    stringResource(R.string.search_nothing),
                    style = KidsType.Heading,
                    color = KidsColors.Soft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 60.dp),
                )
                state.query.isEmpty() -> Text(
                    stringResource(R.string.search_hint),
                    style = KidsType.Heading,
                    color = KidsColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 60.dp),
                )
                else -> LazyRow(
                    modifier = Modifier.align(Alignment.CenterStart),
                    contentPadding = PaddingValues(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(state.results, key = { it.id }) { item ->
                        ItemTile(
                            item,
                            onClick = {
                                feedback.tap()
                                feedback.say(item.title)
                                onItem(item)
                            },
                            height = 170.dp,
                            locked = state.settings.locks(item),
                        )
                    }
                }
            }
        }
        Keyboard(onLetter = { letter ->
            feedback.tap()
            feedback.say(letter.toString())
            onLetter(letter)
        })
    }
}

@Composable
private fun QueryBox(query: String, onDelete: () -> Unit, onClear: () -> Unit, onListen: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(76.dp)
                .clip(CircleShape)
                .background(KidsColors.White)
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = KidsColors.Ground, modifier = Modifier.size(36.dp))
            Text(
                query,
                style = KidsType.Code,
                color = KidsColors.Ground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.search_clear),
                    tint = KidsColors.Ground,
                    modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClear).padding(6.dp),
                )
            }
        }
        RoundButton(
            Icons.AutoMirrored.Rounded.Backspace,
            stringResource(R.string.pin_delete),
            onDelete,
            size = 76.dp,
            container = KidsColors.Panel,
            content = KidsColors.White,
            enabled = query.isNotEmpty(),
        )
        if (onListen != null) {
            RoundButton(
                Icons.Rounded.Mic,
                stringResource(R.string.search_listen),
                onListen,
                size = 76.dp,
                container = KidsColors.Yellow,
                content = KidsColors.OnYellow,
            )
        }
    }
}

/** Big letter keys in alphabetical order: easier to find than a typewriter's. */
@Composable
private fun Keyboard(onLetter: (Char) -> Unit) {
    val space = stringResource(R.string.search_space)
    Column(
        Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KEY_ROWS.forEach { letters ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                letters.forEach { letter ->
                    val shape = RoundedCornerShape(20.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(70.dp)
                            .clip(shape)
                            .background(KidsColors.PanelRaised)
                            .clickable(role = Role.Button) { onLetter(letter) }
                            .semantics { contentDescription = if (letter == ' ') space else letter.toString() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (letter == ' ') "␣" else letter.toString(),
                            style = KidsType.Heading,
                            color = KidsColors.White,
                        )
                    }
                }
            }
        }
    }
}

private val KEY_ROWS = listOf("ABCDEFGHI", "JKLMNOPQR", "STUVWXYZ ").map { it.toList() }
