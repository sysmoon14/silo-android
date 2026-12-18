package org.siloserver.silo.kids.ui.grownups

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.FilmRule
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.device.CrashReportsProblem
import org.siloserver.silo.kids.device.UpdateProblem
import org.siloserver.silo.kids.device.UpdateState
import org.siloserver.silo.kids.limits.StopReason
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.LocalTabletControls
import org.siloserver.silo.kids.ui.components.PinPad
import org.siloserver.silo.kids.ui.components.StarRow

/** The pages behind the padlock, in the order the side list shows them. */
enum class GrownUpsPage(val labelRes: Int, val icon: ImageVector) {
    Today(R.string.grownups_today, Icons.Rounded.WbSunny),
    ScreenTime(R.string.grownups_screen_time, Icons.Rounded.AccessTime),
    Rows(R.string.grownups_rows, Icons.Rounded.ViewAgenda),
    Look(R.string.grownups_look, Icons.Rounded.Palette),
    Playback(R.string.grownups_playback, Icons.Rounded.PlayCircleOutline),
    Tablet(R.string.grownups_tablet, Icons.Rounded.TabletAndroid),
}

/** What Android says about the tablet right now; read again whenever the screen returns. */
data class TabletState(
    val pinned: Boolean = false,
    val canBeHomeScreen: Boolean = false,
    val isHomeScreen: Boolean = false,
)

/** What the grown-ups pages can ask for. */
class GrownUpsActions(
    val onChange: ((KidsSettings) -> KidsSettings) -> Unit = {},
    val onAddTime: () -> Unit = {},
    val onDoneForToday: (Boolean) -> Unit = {},
    val onBack: () -> Unit = {},
    val onNewPin: (String) -> Unit = {},
    val onChangeChild: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onPinApp: (Boolean) -> Unit = {},
    val onHomeScreen: (Boolean) -> Unit = {},
    val onAndroidSettings: () -> Unit = {},
    val onRowVisible: (page: KidsPage, key: String, visible: Boolean) -> Unit = { _, _, _ -> },
    val onRowMove: (page: KidsPage, key: String, up: Boolean) -> Unit = { _, _, _ -> },
    val onCheckUpdate: () -> Unit = {},
    val onInstallUpdate: () -> Unit = {},
    val onAllowInstalls: () -> Unit = {},
    val onCrashReports: (Boolean) -> Unit = {},
)

@Composable
fun GrownUpsScreen(
    viewModel: GrownUpsViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onChangeChild: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val controls = LocalTabletControls.current
    var page by rememberSaveable { mutableStateOf(GrownUpsPage.Today) }
    var tablet by remember { mutableStateOf(TabletState()) }
    fun readTablet() {
        tablet = TabletState(controls.isPinned(), controls.canBeHomeScreen(), controls.isHomeScreen())
    }

    // A grown-up may come back from Android's own settings with things changed.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readTablet()
                viewModel.onReturned()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.signedOut) { if (state.signedOut) onSignedOut() }

    BackHandler(onBack = onBack)
    GrownUpsContent(
        state = state,
        page = page,
        onPage = { page = it },
        tablet = tablet,
        actions = GrownUpsActions(
            onChange = viewModel::change,
            onAddTime = viewModel::addFifteenMinutes,
            onDoneForToday = viewModel::setDoneForToday,
            onBack = onBack,
            onNewPin = viewModel::setPin,
            onChangeChild = onChangeChild,
            onOpenDownloads = onOpenDownloads,
            onSignOut = viewModel::signOut,
            onPinApp = { wanted ->
                viewModel.change { it.copy(pinApp = wanted) }
                controls.setPinned(wanted)
                readTablet()
            },
            onHomeScreen = { wanted ->
                if (wanted) controls.offerAsHomeScreen() else controls.stopBeingHomeScreen()
                readTablet()
            },
            onAndroidSettings = controls::openAndroidSettings,
            onRowVisible = viewModel::setRowVisible,
            onRowMove = viewModel::moveRow,
            onCheckUpdate = viewModel::checkForUpdate,
            onInstallUpdate = {
                // Android's install prompt can't show over a pinned app.
                controls.unpin()
                viewModel.installUpdate()
            },
            onAllowInstalls = { controls.openOutside(viewModel.updatePermission()) },
            onCrashReports = viewModel::setCrashReports,
        ),
    )
}

@Composable
fun GrownUpsContent(
    state: GrownUpsUiState,
    page: GrownUpsPage,
    onPage: (GrownUpsPage) -> Unit,
    tablet: TabletState,
    actions: GrownUpsActions,
) {
    // One sheet at a time sits over the page: a choice, the PIN change, or a question.
    var sheet by remember { mutableStateOf<(@Composable (close: () -> Unit) -> Unit)?>(null) }

    Box(Modifier.fillMaxSize().background(GrownUpsColors.Background)) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
                    .padding(horizontal = 20.dp, vertical = 28.dp),
            ) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    Text(stringResource(R.string.app_name), style = GrownUpsType.Brand, color = GrownUpsColors.Text)
                    if (state.childName.isNotEmpty()) {
                        Text(state.childName, style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
                    }
                }
                Spacer(Modifier.height(22.dp))
                GrownUpsPage.entries.forEach { entry ->
                    val current = entry == page
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (current) GrownUpsColors.Card else GrownUpsColors.Background)
                            .clickable(role = Role.Tab) { onPage(entry) }
                            .semantics { selected = current }
                            .padding(horizontal = 14.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(entry.icon, contentDescription = null, tint = GrownUpsColors.Text, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(
                            stringResource(entry.labelRes),
                            style = if (current) GrownUpsType.RowStrong else GrownUpsType.Row,
                            color = GrownUpsColors.Text,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.weight(1f))
                GrownUpsButton(
                    text = stringResource(R.string.grownups_back),
                    onClick = actions.onBack,
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.fillMaxHeight().width(1.dp).background(GrownUpsColors.Line))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 56.dp, end = 56.dp, top = 30.dp, bottom = 30.dp),
            ) {
                Column(Modifier.widthIn(max = 680.dp)) {
                    Text(
                        stringResource(page.labelRes),
                        style = GrownUpsType.Title,
                        color = GrownUpsColors.Text,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(24.dp))
                    val open: (@Composable (close: () -> Unit) -> Unit) -> Unit = { sheet = it }
                    when (page) {
                        GrownUpsPage.Today -> TodayPage(state, actions)
                        GrownUpsPage.ScreenTime -> ScreenTimePage(state.settings, actions.onChange, open)
                        GrownUpsPage.Rows -> RowsPage(state.rows, actions.onRowVisible, actions.onRowMove)
                        GrownUpsPage.Look -> LookPage(state.settings, actions.onChange)
                        GrownUpsPage.Playback -> PlaybackPage(state.settings, actions.onChange, open)
                        GrownUpsPage.Tablet -> TabletPage(state, tablet, actions, open)
                    }
                }
            }
        }
        sheet?.let { content -> content { sheet = null } }
    }
}

@Composable
private fun TodayPage(state: GrownUpsUiState, actions: GrownUpsActions) {
    val status = state.status
    val watched = state.usage.watchedSeconds / 60
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GrownUpsColors.Card)
            .padding(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (status.limited) {
                StarRow(
                    stars = status.stars,
                    description = pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft),
                    size = 34.dp,
                    full = GrownUpsColors.Star,
                    empty = GrownUpsColors.StarEmpty,
                )
                Spacer(Modifier.width(20.dp))
            }
            Column {
                Text(
                    text = if (status.limited) {
                        pluralStringResource(R.plurals.today_watched_of, status.allowanceSeconds / 60, watched, status.allowanceSeconds / 60)
                    } else {
                        pluralStringResource(R.plurals.today_watched, watched, watched)
                    },
                    style = GrownUpsType.Headline,
                    color = GrownUpsColors.Text,
                )
                Spacer(Modifier.height(4.dp))
                Text(todaySummary(state), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (status.limited) {
                GrownUpsButton(stringResource(R.string.today_add), actions.onAddTime, primary = true)
            }
            if (state.usage.doneForToday) {
                GrownUpsButton(stringResource(R.string.today_undo_done), { actions.onDoneForToday(false) })
            } else {
                GrownUpsButton(stringResource(R.string.today_done), { actions.onDoneForToday(true) })
            }
        }
    }
    Spacer(Modifier.height(26.dp))
    val entries = state.usage.entries.asReversed()
    if (entries.isEmpty()) {
        SettingsGroup(
            heading = stringResource(R.string.today_list_heading),
            note = stringResource(R.string.today_note),
            rows = listOf({ ValueRow(stringResource(R.string.today_list_empty), "", onClick = null) }),
        )
    } else {
        SettingsGroup(
            heading = stringResource(R.string.today_list_heading),
            note = stringResource(R.string.today_note),
            rows = entries.map { entry ->
                {
                    val minutes = ((entry.seconds + 30) / 60).coerceAtLeast(1)
                    val length = pluralStringResource(R.plurals.minutes_short, minutes, minutes)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, style = GrownUpsType.Row, color = GrownUpsColors.Text)
                            Text(
                                if (entry.detail.isEmpty()) {
                                    length
                                } else {
                                    stringResource(
                                        R.string.today_entry_detail,
                                        stringResource(R.string.today_entry_episode, entry.detail),
                                        length,
                                    )
                                },
                                style = GrownUpsType.Note,
                                color = GrownUpsColors.Secondary,
                            )
                        }
                        Text(clockText(entry.startedAt), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
                    }
                }
            },
        )
    }
}

@Composable
private fun todaySummary(state: GrownUpsUiState): String {
    val settings = state.settings
    val status = state.status
    val first = when (status.stop) {
        StopReason.DoneForToday -> stringResource(R.string.today_stop_done)
        StopReason.Bedtime -> stringResource(R.string.today_stop_bedtime, clockText(settings.goodMorningAt))
        StopReason.OutOfTime -> stringResource(R.string.today_stop_time)
        null -> if (status.limited) {
            pluralStringResource(R.plurals.minutes_left_today, status.minutesLeft, status.minutesLeft) + "."
        } else {
            stringResource(R.string.today_no_limit)
        }
    }
    val bedtime = if (settings.bedtimeEnabled && status.stop != StopReason.Bedtime) {
        " " + stringResource(R.string.today_goodnight_at, clockText(settings.goodnightAt))
    } else {
        ""
    }
    return first + bedtime
}

private typealias OpenSheet = (@Composable (close: () -> Unit) -> Unit) -> Unit

@Composable
private fun minutesLabel(minutes: Int): String =
    if (minutes == KidsSettings.NO_LIMIT) {
        stringResource(R.string.time_no_limit)
    } else {
        pluralStringResource(R.plurals.minutes_short, minutes, minutes)
    }

@Composable
private fun ScreenTimePage(settings: KidsSettings, onChange: ((KidsSettings) -> KidsSettings) -> Unit, open: OpenSheet) {
    val dailyChoices = DAILY_MINUTES.map { Choice(it, minutesLabel(it)) }
    val starChoices = STAR_MINUTES.map { Choice(it, minutesLabel(it)) }
    val overrunChoices = OVERRUN_MINUTES.map { Choice(it, stringResource(R.string.time_overrun_value, minutesLabel(it))) }
    val filmChoices = listOf(
        Choice(FilmRule.Free, stringResource(R.string.time_films_free)),
        Choice(FilmRule.AskGrownUp, stringResource(R.string.time_films_ask)),
        Choice(FilmRule.UseStars, stringResource(R.string.time_films_stars)),
    )
    val filmNote = stringResource(
        when (settings.films) {
            FilmRule.AskGrownUp -> R.string.time_films_note_ask
            FilmRule.Free -> R.string.time_films_note_free
            FilmRule.UseStars -> R.string.time_films_note_stars
        },
    )
    val weekdays = stringResource(R.string.time_weekdays)
    val weekends = stringResource(R.string.time_weekends)
    val star = stringResource(R.string.time_star)
    val films = stringResource(R.string.time_films)
    val goodnight = stringResource(R.string.time_goodnight)
    val morning = stringResource(R.string.time_morning)
    val overrun = stringResource(R.string.time_overrun)

    SettingsGroup(
        heading = stringResource(R.string.time_each_day),
        note = filmNote,
        rows = listOf(
            {
                ValueRow(weekdays, minutesLabel(settings.weekdayMinutes)) {
                    open { close ->
                        ChoiceSheet(weekdays, dailyChoices, settings.weekdayMinutes, { v -> onChange { it.copy(weekdayMinutes = v) }; close() }, close)
                    }
                }
            },
            {
                ValueRow(weekends, minutesLabel(settings.weekendMinutes)) {
                    open { close ->
                        ChoiceSheet(weekends, dailyChoices, settings.weekendMinutes, { v -> onChange { it.copy(weekendMinutes = v) }; close() }, close)
                    }
                }
            },
            {
                ValueRow(star, minutesLabel(settings.starMinutes)) {
                    open { close ->
                        ChoiceSheet(star, starChoices, settings.starMinutes, { v -> onChange { it.copy(starMinutes = v) }; close() }, close)
                    }
                }
            },
            {
                ValueRow(films, filmChoices.first { it.value == settings.films }.label) {
                    open { close ->
                        ChoiceSheet(films, filmChoices, settings.films, { v -> onChange { it.copy(films = v) }; close() }, close)
                    }
                }
            },
        ),
    )
    SettingsGroup(
        heading = stringResource(R.string.time_bedtime),
        rows = buildList<@Composable () -> Unit> {
            add { ToggleRow(stringResource(R.string.time_bedtime), settings.bedtimeEnabled, { v -> onChange { it.copy(bedtimeEnabled = v) } }) }
            if (settings.bedtimeEnabled) {
                add {
                    ValueRow(goodnight, clockText(settings.goodnightAt)) {
                        open { close ->
                            ChoiceSheet(goodnight, timeChoices(GOODNIGHT_RANGE), settings.goodnightAt, { v -> onChange { it.copy(goodnightAt = v) }; close() }, close)
                        }
                    }
                }
                add {
                    ValueRow(morning, clockText(settings.goodMorningAt)) {
                        open { close ->
                            ChoiceSheet(morning, timeChoices(MORNING_RANGE), settings.goodMorningAt, { v -> onChange { it.copy(goodMorningAt = v) }; close() }, close)
                        }
                    }
                }
            }
        },
    )
    SettingsGroup(
        heading = stringResource(R.string.time_winding_down),
        note = stringResource(R.string.time_note),
        rows = buildList<@Composable () -> Unit> {
            add { ToggleRow(stringResource(R.string.time_finish), settings.letLastEpisodeFinish, { v -> onChange { it.copy(letLastEpisodeFinish = v) } }) }
            if (settings.letLastEpisodeFinish) {
                add {
                    ValueRow(overrun, stringResource(R.string.time_overrun_value, minutesLabel(settings.overrunMinutes))) {
                        open { close ->
                            ChoiceSheet(overrun, overrunChoices, settings.overrunMinutes, { v -> onChange { it.copy(overrunMinutes = v) }; close() }, close)
                        }
                    }
                }
            }
            add { ToggleRow(stringResource(R.string.time_show_stars), settings.showStarsWhileWatching, { v -> onChange { it.copy(showStarsWhileWatching = v) } }) }
        },
    )
}

@Composable
private fun PlaybackPage(settings: KidsSettings, onChange: ((KidsSettings) -> KidsSettings) -> Unit, open: OpenSheet) {
    val volume = stringResource(R.string.playback_volume)
    val volumeChoices = VOLUME_PERCENT.map { Choice(it, stringResource(R.string.percent, it)) }
    SettingsGroup(
        heading = stringResource(R.string.playback_between),
        note = stringResource(R.string.playback_between_note),
        rows = listOf({ ToggleRow(stringResource(R.string.playback_auto_next), settings.autoPlayNext, { v -> onChange { it.copy(autoPlayNext = v) } }) }),
    )
    SettingsGroup(
        heading = stringResource(R.string.playback_while),
        note = stringResource(R.string.playback_while_note),
        rows = listOf(
            { ToggleRow(stringResource(R.string.playback_lock), settings.lockScreenWhileWatching, { v -> onChange { it.copy(lockScreenWhileWatching = v) } }) },
            {
                ValueRow(volume, stringResource(R.string.percent, settings.maxVolumePercent)) {
                    open { close ->
                        ChoiceSheet(volume, volumeChoices, settings.maxVolumePercent, { v -> onChange { it.copy(maxVolumePercent = v) }; close() }, close)
                    }
                }
            },
        ),
    )
    SettingsGroup(
        heading = stringResource(R.string.playback_sound),
        rows = listOf(
            { ToggleRow(stringResource(R.string.playback_button_sounds), settings.buttonSounds, { v -> onChange { it.copy(buttonSounds = v) } }) },
            { ToggleRow(stringResource(R.string.playback_say_names), settings.sayNames, { v -> onChange { it.copy(sayNames = v) } }) },
        ),
    )
    SettingsGroup(
        heading = stringResource(R.string.playback_show_on_home),
        note = stringResource(R.string.playback_show_note),
        rows = listOf(
            { ToggleRow(stringResource(R.string.section_films), settings.showFilms, { v -> onChange { it.copy(showFilms = v) } }) },
            { ToggleRow(stringResource(R.string.section_songs), settings.showSongs, { v -> onChange { it.copy(showSongs = v) } }) },
            { ToggleRow(stringResource(R.string.section_stories), settings.showStories, { v -> onChange { it.copy(showStories = v) } }) },
        ),
    )
}

@Composable
private fun TabletPage(state: GrownUpsUiState, tablet: TabletState, actions: GrownUpsActions, open: OpenSheet) {
    val settings = state.settings
    UpdatesGroup(state.appVersion, state.update, actions)
    val pinNote = when {
        settings.pinApp && !tablet.pinned -> stringResource(R.string.tablet_pin_not_pinned)
        else -> stringResource(R.string.tablet_pin_note)
    }
    SettingsGroup(
        heading = stringResource(R.string.tablet_staying),
        note = pinNote,
        rows = buildList<@Composable () -> Unit> {
            add { ToggleRow(stringResource(R.string.tablet_pin), settings.pinApp, actions.onPinApp) }
            if (tablet.canBeHomeScreen) {
                add { ToggleRow(stringResource(R.string.tablet_home), tablet.isHomeScreen, actions.onHomeScreen) }
            }
            add { ActionRow(stringResource(R.string.tablet_android_settings), actions.onAndroidSettings) }
        },
    )
    SettingsGroup(
        heading = stringResource(R.string.tablet_offline),
        note = stringResource(R.string.tablet_offline_note),
        rows = listOf(
            {
                ValueRow(
                    stringResource(R.string.tablet_downloads),
                    pluralStringResource(R.plurals.downloads_count, state.downloadCount, state.downloadCount),
                    onClick = actions.onOpenDownloads,
                )
            },
            { ToggleRow(stringResource(R.string.tablet_only_downloads), settings.onlyShowDownloads, { v -> actions.onChange { it.copy(onlyShowDownloads = v) } }) },
        ),
    )
    CrashReportsGroup(state, actions)
    SettingsGroup(
        heading = stringResource(R.string.tablet_grownups),
        note = stringResource(R.string.tablet_grownups_note),
        rows = listOf(
            { ActionRow(stringResource(R.string.tablet_change_pin), { open { close -> ChangePinSheet(actions.onNewPin, close) } }) },
            { ValueRow(stringResource(R.string.tablet_child), state.childName, onClick = actions.onChangeChild) },
            { ValueRow(stringResource(R.string.tablet_server), state.serverName, onClick = null) },
            {
                ActionRow(
                    stringResource(R.string.tablet_sign_out),
                    { open { close -> SignOutSheet(onSignOut = { close(); actions.onSignOut() }, onDismiss = close) } },
                    danger = true,
                )
            },
        ),
    )
}

/** Crash reports, sent only to the family's own Silo server. */
@Composable
private fun CrashReportsGroup(state: GrownUpsUiState, actions: GrownUpsActions) {
    val note = when (state.crashReports.problem) {
        CrashReportsProblem.NoConnection -> stringResource(R.string.crash_reports_note_no_connection)
        CrashReportsProblem.OffOnServer -> stringResource(R.string.crash_reports_note_off_on_server)
        null -> stringResource(R.string.crash_reports_note, state.serverName)
    }
    SettingsGroup(
        heading = stringResource(R.string.crash_reports_heading),
        note = note,
        rows = listOf(
            {
                ToggleRow(
                    stringResource(R.string.crash_reports_send),
                    state.crashReports.on,
                    actions.onCrashReports,
                    enabled = !state.crashReportsBusy,
                )
            },
        ),
    )
}

/** This copy's version, whether a newer one is on GitHub, and the button that installs it. */
@Composable
private fun UpdatesGroup(version: String, update: UpdateState, actions: GrownUpsActions) {
    val note = when (update) {
        UpdateState.Idle, UpdateState.Checking -> stringResource(R.string.update_note_idle)
        UpdateState.ReleaseBuildsOnly -> stringResource(R.string.update_note_test_build)
        UpdateState.UpToDate -> stringResource(R.string.update_note_newest)
        is UpdateState.Available -> stringResource(R.string.update_note_ready, update.release.versionName)
        is UpdateState.Downloading -> stringResource(R.string.update_note_downloading, update.release.versionName)
        is UpdateState.NeedsPermission -> stringResource(R.string.update_note_permission)
        UpdateState.Blocked -> stringResource(R.string.update_note_blocked)
        is UpdateState.Installing -> stringResource(R.string.update_note_installing)
        is UpdateState.Failed -> when (update.problem) {
            UpdateProblem.NoConnection -> stringResource(R.string.update_note_no_connection)
            UpdateProblem.NotTrusted -> stringResource(R.string.update_note_not_trusted)
            UpdateProblem.InstallFailed -> stringResource(R.string.update_note_install_failed)
        }
    }
    SettingsGroup(
        heading = stringResource(R.string.update_heading),
        note = note,
        rows = buildList<@Composable () -> Unit> {
            add { ValueRow(stringResource(R.string.update_version), version, onClick = null) }
            when (update) {
                UpdateState.Idle, UpdateState.UpToDate ->
                    add { ActionRow(stringResource(R.string.update_check), actions.onCheckUpdate) }
                UpdateState.Checking ->
                    add { ValueRow(stringResource(R.string.update_checking), "", onClick = null) }
                is UpdateState.Available ->
                    add { ActionRow(stringResource(R.string.update_install, update.release.versionName), actions.onInstallUpdate) }
                is UpdateState.Downloading -> add {
                    val percent = update.fraction?.let { stringResource(R.string.update_percent, (it * 100).toInt()) }.orEmpty()
                    ValueRow(stringResource(R.string.update_downloading), percent, onClick = null)
                }
                is UpdateState.NeedsPermission ->
                    add { ActionRow(stringResource(R.string.update_allow), actions.onAllowInstalls) }
                is UpdateState.Installing ->
                    add { ValueRow(stringResource(R.string.update_installing), "", onClick = null) }
                is UpdateState.Failed -> add {
                    ActionRow(
                        stringResource(R.string.update_try_again),
                        if (update.release == null) actions.onCheckUpdate else actions.onInstallUpdate,
                    )
                }
                UpdateState.Blocked, UpdateState.ReleaseBuildsOnly -> Unit
            }
        },
    )
}

/** Choose a new grown-ups PIN: enter it, then enter it again. */
@Composable
private fun ChangePinSheet(onNewPin: (String) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    val mismatchText = stringResource(R.string.pin_setup_mismatch)
    KidsOverlay(onDismiss = onDismiss, maxWidth = 460.dp) {
        val chosen = first
        key(chosen) {
            PinPad(
                title = stringResource(if (chosen == null) R.string.pin_change_new else R.string.pin_setup_again),
                onComplete = { pin ->
                    if (chosen == null) {
                        mismatch = false
                        first = pin
                    } else if (pin == chosen) {
                        onNewPin(pin)
                        onDismiss()
                    } else {
                        mismatch = true
                        first = null
                    }
                },
                onCancel = onDismiss,
                error = if (mismatch && chosen == null) mismatchText else null,
            )
        }
    }
}

@Composable
private fun SignOutSheet(onSignOut: () -> Unit, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier.fillMaxSize().background(GrownUpsColors.Background.copy(alpha = 0.7f)).clickable(onClick = onDismiss).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(GrownUpsColors.Card)
                .clickable(enabled = false) {}
                .padding(24.dp),
        ) {
            Text(stringResource(R.string.tablet_sign_out_title), style = GrownUpsType.Headline, color = GrownUpsColors.Text)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.tablet_sign_out_body), style = GrownUpsType.Note, color = GrownUpsColors.Secondary)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GrownUpsButton(stringResource(R.string.pin_cancel), onDismiss)
                GrownUpsButton(stringResource(R.string.tablet_sign_out), onSignOut, primary = true)
            }
        }
    }
}

private fun timeChoices(range: IntProgression): List<Choice<Int>> = range.map { Choice(it, clockText(it)) }

private val DAILY_MINUTES = listOf(15, 30, 45, 60, 90, 120, KidsSettings.NO_LIMIT)
private val STAR_MINUTES = listOf(10, 15, 20, 30)
private val OVERRUN_MINUTES = listOf(5, 10, 15, 20)
private val VOLUME_PERCENT = listOf(40, 50, 60, 70, 80, 90, 100)
private val GOODNIGHT_RANGE = (16 * 60)..(22 * 60) step 15
private val MORNING_RANGE = (5 * 60)..(10 * 60) step 15
