package org.siloserver.silo.kids.ui.grownups

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.DownloadSize
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.ui.home.label
import org.siloserver.silo.model.download.DownloadQuality

class DownloadsActions(
    val onBack: () -> Unit = {},
    val onPick: (KidsTile?) -> Unit = {},
    val onSeason: (Int) -> Unit = {},
    val onSaveEpisode: (KidsEpisode) -> Unit = {},
    val onSaveSeason: () -> Unit = {},
    val onSaveSingle: (KidsTile) -> Unit = {},
    val onRemove: (SavedItem) -> Unit = {},
    val onRetry: (SavedItem) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onSize: (DownloadQuality) -> Unit = {},
)

@Composable
fun DownloadsScreen(viewModel: DownloadsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    // Newer tablets ask before an app may show its "saving" notice. Saving works either way.
    val context = LocalContext.current
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    DownloadsContent(
        state,
        DownloadsActions(
            onBack = onBack,
            onPick = viewModel::pick,
            onSeason = viewModel::selectSeason,
            onSaveEpisode = viewModel::saveEpisode,
            onSaveSeason = viewModel::saveSeason,
            onSaveSingle = viewModel::saveSingle,
            onRemove = viewModel::remove,
            onRetry = viewModel::retry,
            onSearch = viewModel::search,
            onSize = viewModel::setSize,
        ),
    )
}

/** Two columns: what there is on the left, and the picked title's episodes on the right. */
@Composable
fun DownloadsContent(state: DownloadsUiState, actions: DownloadsActions) {
    var choosingSize by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(GrownUpsColors.Background)) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            LazyColumn(
                modifier = Modifier.width(340.dp).fillMaxHeight().padding(start = 24.dp, top = 20.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = actions.onBack).padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = GrownUpsColors.Text,
                            modifier = Modifier.padding(10.dp).size(24.dp),
                        )
                        Text(stringResource(R.string.tablet_downloads), style = GrownUpsType.Brand, color = GrownUpsColors.Text)
                    }
                    Spacer(Modifier.height(16.dp))
                    ListRow(stringResource(R.string.downloads_on_tablet), selected = state.picked == null) { actions.onPick(null) }
                    if (state.library.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        SearchField(state.query, actions.onSearch)
                    }
                }
                val shown = state.shown
                if (shown.isEmpty() && state.query.isNotBlank()) {
                    item {
                        Text(
                            stringResource(R.string.downloads_search_none, state.query.trim()),
                            style = GrownUpsType.Note,
                            color = GrownUpsColors.Secondary,
                            modifier = Modifier.padding(start = 16.dp, top = 18.dp),
                        )
                    }
                }
                shown.forEach { (section, tiles) ->
                    item(key = "heading-${section.name}") {
                        Text(
                            stringResource(section.label()).uppercase(),
                            style = GrownUpsType.Section,
                            color = GrownUpsColors.Secondary,
                            modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 6.dp),
                        )
                    }
                    items(tiles, key = { "${section.name}-${it.id}" }) { tile ->
                        ListRow(tile.title, selected = state.picked?.id == tile.id) { actions.onPick(tile) }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 28.dp, top = 24.dp)) {
                when {
                    state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = GrownUpsColors.Secondary)
                    state.picked == null -> OnTablet(state, actions, onChooseSize = { choosingSize = true })
                    state.picked.section == KidsSection.Shows -> ShowPane(state, actions)
                    else -> SinglePane(state.picked, state, actions)
                }
            }
        }
        if (choosingSize) {
            ChoiceSheet(
                title = stringResource(R.string.downloads_size),
                choices = state.sizes.map { Choice(it.quality, sizeLabel(it)) },
                selected = state.size,
                onPick = { actions.onSize(it); choosingSize = false },
                onDismiss = { choosingSize = false },
            )
        }
    }
}

/** "Original file", or "5 Mbps · up to 1080p · about 2.3 GB an hour". */
@Composable
private fun sizeLabel(size: DownloadSize): String {
    val perHour = size.bytesPerHour ?: return stringResource(R.string.downloads_size_original)
    return stringResource(R.string.downloads_size_per_hour, size.label, Formatter.formatShortFileSize(LocalContext.current, perHour))
}

/** Narrows the list on the left as the grown-up types. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val label = stringResource(R.string.downloads_search)
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = GrownUpsType.Row.copy(color = GrownUpsColors.Text),
        cursorBrush = SolidColor(GrownUpsColors.Text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(GrownUpsColors.Card)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = GrownUpsColors.Secondary, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, style = GrownUpsType.Row, color = GrownUpsColors.Secondary, maxLines = 1)
                    inner()
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.downloads_search_clear),
                        tint = GrownUpsColors.Secondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onChange("") }
                            .padding(10.dp)
                            .size(20.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun ListRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = if (selected) GrownUpsType.RowStrong else GrownUpsType.Row,
        color = GrownUpsColors.Text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) GrownUpsColors.Card else GrownUpsColors.Background)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 13.dp),
    )
}

@Composable
private fun OnTablet(state: DownloadsUiState, actions: DownloadsActions, onChooseSize: () -> Unit) {
    val context = LocalContext.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text(stringResource(R.string.downloads_on_tablet), style = GrownUpsType.Title, color = GrownUpsColors.Text)
            Spacer(Modifier.height(6.dp))
            val used = Formatter.formatShortFileSize(context, state.saved.sumOf { it.sizeBytes })
            val free = Formatter.formatShortFileSize(context, state.freeBytes)
            Text(stringResource(R.string.downloads_space, used, free), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
            if (state.offline) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.downloads_offline), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
            }
            if (state.couldNotSave) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.downloads_failed), style = GrownUpsType.Note, color = GrownUpsColors.Danger)
            }
        }
        item {
            val current = state.sizes.firstOrNull { it.quality == state.size }
                ?: DownloadSize(state.size, state.size.label)
            // One choice offers nothing to pick: the server sends only originals.
            val choose = onChooseSize.takeIf { state.sizes.size > 1 }
            SettingsGroup(rows = listOf({ ValueRow(stringResource(R.string.downloads_size), sizeLabel(current), choose) }))
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.downloads_size_note),
                style = GrownUpsType.Note,
                color = GrownUpsColors.Secondary,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
        if (state.saved.isEmpty()) {
            item { Text(stringResource(R.string.downloads_none), style = GrownUpsType.Row, color = GrownUpsColors.Secondary) }
        }
        state.saved.groupBy { it.seriesId ?: it.contentId }.values.forEach { group ->
            item(key = group.first().recordId) {
                SettingsGroup(
                    heading = group.first().title,
                    rows = group.map { item ->
                        {
                            val name = when {
                                item.episodeNumber != null && !item.episodeTitle.isNullOrBlank() ->
                                    stringResource(R.string.downloads_episode_named, item.episodeNumber, item.episodeTitle)
                                item.episodeNumber != null -> stringResource(R.string.today_entry_episode, item.episodeNumber.toString())
                                else -> item.title
                            }
                            SaveRow(name, item, onSave = null, onRemove = { actions.onRemove(item) }, onRetry = { actions.onRetry(item) })
                        }
                    },
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ShowPane(state: DownloadsUiState, actions: DownloadsActions) {
    val show = state.show
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(state.picked?.title.orEmpty(), style = GrownUpsType.Title, color = GrownUpsColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (show == null) {
            if (state.pickedLoading) CircularProgressIndicator(color = GrownUpsColors.Secondary)
            else Text(stringResource(R.string.downloads_offline), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (show.seasons.size > 1) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(show.seasons) { season ->
                        GrownUpsButton(
                            stringResource(R.string.show_season, season),
                            { actions.onSeason(season) },
                            primary = season == state.season,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            GrownUpsButton(stringResource(R.string.downloads_save_all), actions.onSaveSeason, enabled = state.episodes.isNotEmpty())
        }
        if (state.couldNotSave) {
            Text(stringResource(R.string.downloads_failed), style = GrownUpsType.Note, color = GrownUpsColors.Danger)
        }
        LazyColumn {
            item {
                SettingsGroup(
                    rows = state.episodes.map { episode ->
                        {
                            val saved = state.saved.firstOrNull { it.contentId == episode.contentId }
                            val name = if (episode.title.isNullOrBlank()) {
                                stringResource(R.string.today_entry_episode, episode.episodeNumber.toString())
                            } else {
                                stringResource(R.string.downloads_episode_named, episode.episodeNumber, episode.title)
                            }
                            SaveRow(
                                name,
                                saved,
                                onSave = { actions.onSaveEpisode(episode) }.takeIf { episode.fileId != null },
                                onRemove = saved?.let { { actions.onRemove(it) } },
                                onRetry = saved?.let { { actions.onRetry(it) } },
                            )
                        }
                    },
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SinglePane(tile: KidsTile, state: DownloadsUiState, actions: DownloadsActions) {
    val saved = state.saved.firstOrNull { it.contentId == tile.id }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(tile.title, style = GrownUpsType.Title, color = GrownUpsColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (state.couldNotSave) {
            Text(stringResource(R.string.downloads_failed), style = GrownUpsType.Note, color = GrownUpsColors.Danger)
        }
        SettingsGroup(
            rows = listOf(
                {
                    SaveRow(
                        stringResource(tile.section.label()),
                        saved,
                        onSave = { actions.onSaveSingle(tile) },
                        onRemove = saved?.let { { actions.onRemove(it) } },
                        onRetry = saved?.let { { actions.onRetry(it) } },
                    )
                },
            ),
        )
    }
}

/** One thing that can be kept on the tablet: its name, how the save is going, and the button for the next step. */
@Composable
private fun SaveRow(
    name: String,
    saved: SavedItem?,
    onSave: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onRetry: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = GrownUpsType.Row, color = GrownUpsColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val note = when (saved?.state) {
                SavedState.Saved -> stringResource(R.string.downloads_saved, Formatter.formatShortFileSize(context, saved.sizeBytes))
                SavedState.Saving -> stringResource(R.string.downloads_saving, (saved.progress * 100).toInt())
                SavedState.Failed -> stringResource(R.string.downloads_failed_item)
                null -> null
            }
            if (note != null) {
                Text(
                    note,
                    style = GrownUpsType.Note,
                    color = if (saved?.state == SavedState.Failed) GrownUpsColors.Danger else GrownUpsColors.Secondary,
                )
            }
            if (saved?.state == SavedState.Saving) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { saved.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = GrownUpsColors.ToggleOn,
                    trackColor = GrownUpsColors.Line,
                    drawStopIndicator = {},
                )
            }
        }
        if (saved?.state == SavedState.Failed && onRetry != null) {
            GrownUpsButton(stringResource(R.string.downloads_retry), onRetry, primary = true)
        }
        when {
            saved != null && onRemove != null -> GrownUpsButton(
                stringResource(if (saved.state == SavedState.Saving) R.string.pin_cancel else R.string.downloads_remove),
                onRemove,
            )
            onSave != null -> GrownUpsButton(stringResource(R.string.downloads_save), onSave, primary = true)
        }
    }
}
