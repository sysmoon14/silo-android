package org.siloserver.silo.kids.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.common.discovery.DiscoveredServer
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsQuietButton
import org.siloserver.silo.kids.ui.components.KidsTextField
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

@Composable
fun FindServerScreen(viewModel: FindServerViewModel, onConnected: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    LaunchedEffect(state.connected) {
        if (state.connected) {
            viewModel.onConnectedConsumed()
            onConnected()
        }
    }
    FindServerContent(
        state = state,
        onAddressChanged = viewModel::onAddressChanged,
        onConnectTyped = viewModel::onConnectTyped,
        onConnectFound = viewModel::onConnectFound,
        onCleartextApproved = viewModel::onCleartextApproved,
        onCleartextDeclined = viewModel::onCleartextDeclined,
    )
}

@Composable
fun FindServerContent(
    state: FindServerUiState,
    onAddressChanged: (String) -> Unit,
    onConnectTyped: () -> Unit,
    onConnectFound: (DiscoveredServer) -> Unit,
    onCleartextApproved: () -> Unit,
    onCleartextDeclined: () -> Unit,
) {
    Box {
        SetupScaffold(
            step = SetupStep.SignIn,
            title = stringResource(R.string.server_title),
            subtitle = stringResource(R.string.server_subtitle),
        ) {
            SectionLabel(stringResource(R.string.server_found_heading))
            Spacer(Modifier.height(12.dp))
            if (state.found.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = KidsColors.Muted, strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.server_looking), style = KidsType.Body, color = KidsColors.Muted)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.found.forEach { server ->
                        FoundServerRow(
                            server = server,
                            connecting = state.connectingUrl == server.url,
                            enabled = !state.busy,
                            onClick = { onConnectFound(server) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(36.dp))
            SectionLabel(stringResource(R.string.server_address_heading))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                KidsTextField(
                    value = state.address,
                    onValueChange = onAddressChanged,
                    label = stringResource(R.string.server_address_heading),
                    placeholder = stringResource(R.string.server_address_hint),
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { onConnectTyped() }),
                )
                Spacer(Modifier.width(16.dp))
                KidsPrimaryButton(
                    text = stringResource(R.string.server_connect),
                    onClick = onConnectTyped,
                    enabled = state.address.isNotBlank(),
                    busy = state.busy && state.connectingUrl == null,
                )
            }
            val error = state.error
            if (error != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when (error) {
                        FindServerError.BadAddress ->
                            state.errorDetail ?: stringResource(R.string.server_error_bad_address)
                        FindServerError.NotReachable -> stringResource(R.string.server_error_not_reachable)
                        FindServerError.UpdateServer -> stringResource(R.string.server_error_update)
                        FindServerError.ServerNotSetUp -> stringResource(R.string.server_error_not_set_up)
                        FindServerError.UnsafeAddress -> stringResource(R.string.server_error_unsafe)
                    },
                    style = KidsType.Body,
                    color = KidsColors.Yellow,
                )
            }
        }
        val origin = state.pendingCleartextOrigin
        if (origin != null) {
            KidsOverlay(onDismiss = onCleartextDeclined) {
                Text(
                    stringResource(R.string.cleartext_title),
                    style = KidsType.Heading,
                    color = KidsColors.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.cleartext_body, origin),
                    style = KidsType.Body,
                    color = KidsColors.Soft,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    KidsQuietButton(stringResource(R.string.cleartext_decline), onCleartextDeclined)
                    KidsPrimaryButton(stringResource(R.string.cleartext_accept), onCleartextApproved, busy = state.busy)
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text, style = KidsType.Label, color = KidsColors.White, modifier = Modifier.semantics { heading() })
}

@Composable
private fun FoundServerRow(server: DiscoveredServer, connecting: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(KidsColors.Panel)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(server.name, style = KidsType.Label, color = KidsColors.White, maxLines = 1)
            Text(server.detail, style = KidsType.Small, color = KidsColors.Muted, maxLines = 1)
        }
        if (connecting) {
            CircularProgressIndicator(Modifier.size(26.dp), color = KidsColors.Yellow, strokeWidth = 3.dp)
        } else {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = KidsColors.Muted, modifier = Modifier.size(32.dp))
        }
    }
}
