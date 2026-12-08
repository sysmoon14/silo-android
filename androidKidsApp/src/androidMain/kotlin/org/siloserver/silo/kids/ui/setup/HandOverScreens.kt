package org.siloserver.silo.kids.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsQuietButton
import org.siloserver.silo.kids.ui.components.LocalTabletControls
import org.siloserver.silo.kids.ui.components.PinPad
import org.siloserver.silo.kids.ui.components.StarRow
import org.siloserver.silo.kids.ui.grownups.clockText
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

// The three steps after the child is chosen. Each writes straight to the
// tablet's settings, so a grown-up who stops half-way keeps what they chose.

/** Step 3: choose the grown-ups PIN, entered twice. */
@Composable
fun ChoosePinScreen(settings: KidsSettingsStore, onDone: () -> Unit) {
    ChoosePinContent(onChosen = { pin ->
        settings.setPin(pin)
        onDone()
    })
}

@Composable
fun ChoosePinContent(onChosen: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    val mismatchText = stringResource(R.string.pin_setup_mismatch)
    SetupScaffold(
        step = SetupStep.Pin,
        title = stringResource(R.string.pin_setup_title),
        subtitle = stringResource(R.string.pin_setup_subtitle),
        bottomStart = {
            if (first != null) KidsQuietButton(stringResource(R.string.pin_setup_start_over), { first = null })
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val chosen = first
            key(chosen) {
                PinPad(
                    title = stringResource(if (chosen == null) R.string.pin_setup_enter else R.string.pin_setup_again),
                    onComplete = { pin ->
                        if (chosen == null) {
                            mismatch = false
                            first = pin
                        } else if (pin == chosen) {
                            onChosen(pin)
                        } else {
                            mismatch = true
                            first = null
                        }
                    },
                    onCancel = null,
                    error = if (mismatch && chosen == null) mismatchText else null,
                )
            }
            Spacer(Modifier.width(48.dp))
            Text(
                stringResource(R.string.pin_setup_note),
                style = KidsType.Small,
                color = KidsColors.Muted,
                modifier = Modifier.widthIn(max = 300.dp),
            )
        }
    }
}

/** Step 4: how much each day, and bedtime. */
@Composable
fun HowMuchScreen(settings: KidsSettingsStore, onNext: () -> Unit) {
    val current by settings.settings.collectAsStateWithLifecycle()
    HowMuchContent(
        settings = current,
        onDaily = { minutes -> settings.update { it.copy(weekdayMinutes = minutes, weekendMinutes = minutes) } },
        onGoodnight = { minute -> settings.update { it.copy(goodnightAt = minute, bedtimeEnabled = true) } },
        onMorning = { minute -> settings.update { it.copy(goodMorningAt = minute, bedtimeEnabled = true) } },
        onNext = onNext,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HowMuchContent(
    settings: KidsSettings,
    onDaily: (Int) -> Unit,
    onGoodnight: (Int) -> Unit,
    onMorning: (Int) -> Unit,
    onNext: () -> Unit,
) {
    var picking by remember { mutableStateOf<TimeToPick?>(null) }
    val daily = settings.weekdayMinutes
    Box {
        SetupScaffold(
            step = SetupStep.HowMuch,
            title = stringResource(R.string.how_much_title),
            subtitle = stringResource(R.string.how_much_subtitle),
            bottomEnd = { KidsPrimaryButton(stringResource(R.string.setup_next), onNext) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HOW_MUCH_CHOICES.forEach { minutes ->
                    val selected = daily == minutes
                    Column(
                        modifier = Modifier
                            .size(width = 150.dp, height = 124.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(if (selected) KidsColors.PanelRaised else KidsColors.Panel)
                            .then(
                                if (selected) Modifier.border(4.dp, KidsColors.Yellow, RoundedCornerShape(28.dp)) else Modifier,
                            )
                            .selectable(selected = selected, role = Role.RadioButton) { onDaily(minutes) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            if (minutes == KidsSettings.NO_LIMIT) stringResource(R.string.how_much_any) else minutes.toString(),
                            style = KidsType.Title,
                            color = KidsColors.White,
                        )
                        Text(
                            stringResource(if (minutes == KidsSettings.NO_LIMIT) R.string.how_much_no_limit else R.string.how_much_minutes),
                            style = KidsType.Small,
                            color = KidsColors.Soft,
                        )
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(44.dp)) {
                if (daily == KidsSettings.NO_LIMIT) {
                    Text(stringResource(R.string.how_much_note_any), style = KidsType.Body, color = KidsColors.Soft)
                } else {
                    val stars = (daily + settings.starMinutes - 1) / settings.starMinutes
                    val note = pluralStringResource(R.plurals.how_much_note, stars, daily, stars)
                    StarRow(stars = List(stars) { 1f }, description = note, size = 36.dp)
                    Spacer(Modifier.width(18.dp))
                    Text(note, style = KidsType.Body, color = KidsColors.Soft)
                }
            }
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TimeCard(stringResource(R.string.time_goodnight), clockText(settings.goodnightAt)) { picking = TimeToPick.Goodnight }
                TimeCard(stringResource(R.string.time_morning), clockText(settings.goodMorningAt)) { picking = TimeToPick.Morning }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.how_much_later), style = KidsType.Small, color = KidsColors.Muted)
        }
        picking?.let { which ->
            val goodnight = which == TimeToPick.Goodnight
            KidsOverlay(onDismiss = { picking = null }, maxWidth = 760.dp) {
                Text(
                    stringResource(if (goodnight) R.string.time_goodnight else R.string.time_morning),
                    style = KidsType.Heading,
                    color = KidsColors.White,
                )
                Spacer(Modifier.height(20.dp))
                val range = if (goodnight) GOODNIGHT_TIMES else MORNING_TIMES
                val selected = if (goodnight) settings.goodnightAt else settings.goodMorningAt
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    range.forEach { minute ->
                        val isSelected = minute == selected
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) KidsColors.Yellow else KidsColors.PanelRaised)
                                .selectable(selected = isSelected, role = Role.RadioButton) {
                                    if (goodnight) onGoodnight(minute) else onMorning(minute)
                                    picking = null
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Text(
                                clockText(minute),
                                style = KidsType.Label,
                                color = if (isSelected) KidsColors.OnYellow else KidsColors.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class TimeToPick { Goodnight, Morning }

@Composable
private fun TimeCard(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .width(316.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(KidsColors.Panel)
            .selectable(selected = false, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = KidsType.Body, color = KidsColors.Soft, modifier = Modifier.weight(1f))
        Text(value, style = KidsType.Heading, color = KidsColors.White)
    }
}

/** Step 5: how the tablet stays in Silo Kids, then hand it over. */
@Composable
fun LockTabletScreen(settings: KidsSettingsStore, onHandOver: () -> Unit) {
    val current by settings.settings.collectAsStateWithLifecycle()
    val controls = LocalTabletControls.current
    var isHome by remember { mutableStateOf(controls.isHomeScreen()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) isHome = controls.isHomeScreen()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LockTabletContent(
        pinApp = current.pinApp,
        canBeHomeScreen = controls.canBeHomeScreen(),
        isHomeScreen = isHome,
        lockWhileWatching = current.lockScreenWhileWatching,
        onPinApp = { wanted -> settings.update { it.copy(pinApp = wanted) } },
        onHomeScreen = { wanted ->
            if (wanted) controls.offerAsHomeScreen() else controls.stopBeingHomeScreen()
            isHome = controls.isHomeScreen()
        },
        onLockWhileWatching = { wanted -> settings.update { it.copy(lockScreenWhileWatching = wanted) } },
        onHandOver = {
            settings.update { it.copy(setupComplete = true) }
            onHandOver()
        },
    )
}

@Composable
fun LockTabletContent(
    pinApp: Boolean,
    canBeHomeScreen: Boolean,
    isHomeScreen: Boolean,
    lockWhileWatching: Boolean,
    onPinApp: (Boolean) -> Unit,
    onHomeScreen: (Boolean) -> Unit,
    onLockWhileWatching: (Boolean) -> Unit,
    onHandOver: () -> Unit,
) {
    SetupScaffold(
        step = SetupStep.Lock,
        title = stringResource(R.string.lock_title),
        subtitle = stringResource(R.string.lock_subtitle),
        bottomEnd = { KidsPrimaryButton(stringResource(R.string.lock_hand_over), onHandOver) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LockOption(stringResource(R.string.tablet_pin), stringResource(R.string.lock_pin_body), pinApp, onPinApp)
            if (canBeHomeScreen) {
                LockOption(stringResource(R.string.lock_home), stringResource(R.string.lock_home_body), isHomeScreen, onHomeScreen)
            }
            LockOption(stringResource(R.string.lock_touch), stringResource(R.string.lock_touch_body), lockWhileWatching, onLockWhileWatching)
        }
    }
}

@Composable
private fun LockOption(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(if (checked) KidsColors.PanelRaised else KidsColors.Panel)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = KidsType.Label, color = KidsColors.White)
            Spacer(Modifier.height(2.dp))
            Text(body, style = KidsType.Small, color = KidsColors.Soft)
        }
        Spacer(Modifier.width(20.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (checked) KidsColors.Yellow else KidsColors.Indigo),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = KidsColors.OnYellow)
        }
    }
}

private val HOW_MUCH_CHOICES = listOf(30, 45, 60, KidsSettings.NO_LIMIT)
private val GOODNIGHT_TIMES = (17 * 60)..(21 * 60) step 15
private val MORNING_TIMES = (5 * 60 + 30)..(9 * 60) step 15
