package org.siloserver.silo.kids.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.common.ui.marquee.MarqueeProfileAvatar
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsQuietButton
import org.siloserver.silo.kids.ui.components.PinPad
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType
import org.siloserver.silo.model.profile.Profile

@Composable
fun PickChildScreen(viewModel: PickChildViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) {
            viewModel.onDoneConsumed()
            onDone()
        }
    }
    PickChildContent(
        state = state,
        onSelect = viewModel::onSelect,
        onShowOthers = viewModel::onShowOthers,
        onReload = viewModel::load,
        onConfirm = viewModel::onConfirm,
        onPinEntered = viewModel::onPinEntered,
        onPinDismissed = viewModel::onPinDismissed,
    )
}

@Composable
fun PickChildContent(
    state: PickChildUiState,
    onSelect: (Profile) -> Unit,
    onShowOthers: () -> Unit,
    onReload: () -> Unit,
    onConfirm: () -> Unit,
    onPinEntered: (String) -> Unit,
    onPinDismissed: () -> Unit,
    /** Draws a profile's picture; swapped out where no server is reachable. */
    avatar: @Composable (Profile) -> Unit = { MarqueeProfileAvatar(profile = it, size = 132.dp, showsBadges = false) },
) {
    Box {
        SetupScaffold(
            step = SetupStep.Child,
            title = stringResource(R.string.child_title),
            subtitle = when {
                state.loading || state.error != null || state.shown.isEmpty() -> null
                state.showOthers -> stringResource(R.string.child_subtitle_all)
                else -> stringResource(R.string.child_subtitle)
            },
            bottomStart = {
                if (!state.loading && state.error == null && !state.showOthers && state.others.isNotEmpty()) {
                    KidsQuietButton(stringResource(R.string.child_show_others), onShowOthers)
                }
            },
            bottomEnd = {
                KidsPrimaryButton(
                    text = stringResource(R.string.setup_next),
                    onClick = onConfirm,
                    enabled = state.selected != null,
                    busy = state.committing,
                )
            },
        ) {
            val error = state.error
            when {
                state.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = KidsColors.Muted, strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.child_loading), style = KidsType.Body, color = KidsColors.Muted)
                }
                error != null -> {
                    Text(
                        text = when (error) {
                            PickChildError.Network -> stringResource(R.string.child_error_network)
                            PickChildError.Server -> stringResource(R.string.child_error_server)
                        },
                        style = KidsType.Body,
                        color = KidsColors.Yellow,
                    )
                    Spacer(Modifier.height(20.dp))
                    KidsQuietButton(stringResource(R.string.setup_try_again), onReload)
                }
                state.shown.isEmpty() -> {
                    SectionLabel(stringResource(R.string.child_none_title))
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.child_none_body), style = KidsType.Body, color = KidsColors.Soft)
                    Spacer(Modifier.height(20.dp))
                    KidsQuietButton(stringResource(R.string.child_check_again), onReload)
                }
                else -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        state.shown.forEach { profile ->
                            ProfileTile(
                                profile = profile,
                                selected = profile.id == state.selectedId,
                                onClick = { onSelect(profile) },
                                avatar = avatar,
                            )
                        }
                    }
                    val selected = state.selected
                    if (selected != null) {
                        Spacer(Modifier.height(24.dp))
                        LimitsCard(selected, state.libraryNames)
                    }
                }
            }
        }
        val pinFor = state.pinFor
        if (pinFor != null) {
            KidsOverlay(onDismiss = onPinDismissed, maxWidth = 460.dp) {
                PinPad(
                    title = stringResource(R.string.pin_title, pinFor.name),
                    onComplete = onPinEntered,
                    onCancel = onPinDismissed,
                    busy = state.pinBusy,
                    error = when (state.pinError) {
                        PinError.Wrong -> stringResource(R.string.pin_error_wrong)
                        PinError.Network -> stringResource(R.string.pin_error_network)
                        PinError.Server -> stringResource(R.string.pin_error_server)
                        null -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun ProfileTile(
    profile: Profile,
    selected: Boolean,
    onClick: () -> Unit,
    avatar: @Composable (Profile) -> Unit,
) {
    val shape = RoundedCornerShape(36.dp)
    val selectedLabel = stringResource(R.string.child_selected)
    val pinLabel = stringResource(R.string.child_has_pin)
    Box(
        modifier = Modifier
            .size(width = 214.dp, height = 236.dp)
            .then(if (selected) Modifier.border(5.dp, KidsColors.Yellow, shape) else Modifier)
            .padding(8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(KidsColors.Panel)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.selected = selected
                if (profile.hasPin) stateDescription = pinLabel
            },
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                avatar(profile)
                if (profile.hasPin) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(KidsColors.Night),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = KidsColors.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = profile.name,
                style = KidsType.Label,
                color = KidsColors.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-10).dp, y = 10.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KidsColors.Yellow)
                    .semantics { stateDescription = selectedLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = KidsColors.OnYellow)
            }
        }
    }
}

/** What the server lets this profile watch. Read-only: it is changed in Silo. */
@Composable
private fun LimitsCard(profile: Profile, libraryNames: Map<Int, String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(KidsColors.Panel)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val rating = profile.maxContentRating?.takeIf { it.isNotBlank() }
        LimitRow(
            label = stringResource(R.string.child_limit_rating),
            value = rating?.let { stringResource(R.string.child_limit_rating_up_to, it) }
                ?: stringResource(R.string.child_limit_rating_none),
        )
        val allowed = profile.allowedLibraryIds.orEmpty()
        LimitRow(
            label = stringResource(R.string.child_limit_libraries),
            value = when {
                !profile.libraryRestrictionsEnabled -> stringResource(R.string.child_limit_libraries_all)
                allowed.isEmpty() -> stringResource(R.string.child_limit_libraries_none)
                allowed.all { it in libraryNames } -> allowed.mapNotNull { libraryNames[it] }.joinToString(", ")
                else -> pluralStringResource(R.plurals.child_limit_libraries_count, allowed.size, allowed.size)
            },
        )
        Text(
            text = stringResource(
                if (profile.isChild) R.string.child_limit_note else R.string.child_not_child_note,
            ),
            style = KidsType.Small,
            color = if (profile.isChild) KidsColors.Muted else KidsColors.Yellow,
        )
    }
}

@Composable
private fun LimitRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, style = KidsType.Body, color = KidsColors.Soft)
        Spacer(Modifier.width(24.dp))
        Text(
            text = value,
            style = KidsType.Body,
            color = KidsColors.White,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
