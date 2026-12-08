package org.siloserver.silo.kids.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsPrimaryButton
import org.siloserver.silo.kids.ui.components.KidsQuietButton
import org.siloserver.silo.kids.ui.components.KidsTextField
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

@Composable
fun SignInScreen(viewModel: SignInViewModel, onSignedIn: () -> Unit, onChangeServer: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    LaunchedEffect(state.signedIn) {
        if (state.signedIn) onSignedIn()
    }
    SignInContent(
        state = state,
        onNewCode = viewModel::restartDeviceLogin,
        onShowPasswordForm = viewModel::onShowPasswordForm,
        onUsernameChanged = viewModel::onUsernameChanged,
        onPasswordChanged = viewModel::onPasswordChanged,
        onPasswordSignIn = viewModel::onPasswordSignIn,
        onChangeServer = { viewModel.onChangeServer(onChangeServer) },
    )
}

@Composable
fun SignInContent(
    state: SignInUiState,
    onNewCode: () -> Unit,
    onShowPasswordForm: (Boolean) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordSignIn: () -> Unit,
    onChangeServer: () -> Unit,
) {
    if (state.showPasswordForm) {
        PasswordForm(state, onShowPasswordForm, onUsernameChanged, onPasswordChanged, onPasswordSignIn, onChangeServer)
    } else {
        CodePanel(state, onNewCode, onShowPasswordForm, onChangeServer)
    }
}

@Composable
private fun CodePanel(
    state: SignInUiState,
    onNewCode: () -> Unit,
    onShowPasswordForm: (Boolean) -> Unit,
    onChangeServer: () -> Unit,
) {
    val settled = state.status == SignInStatus.SignedIn
    SetupScaffold(
        step = SetupStep.SignIn,
        title = stringResource(R.string.signin_title),
        subtitle = stringResource(R.string.signin_subtitle),
        bottomStart = {
            KidsQuietButton(stringResource(R.string.signin_change_server), onChangeServer, enabled = !settled)
            KidsQuietButton(stringResource(R.string.signin_use_password), { onShowPasswordForm(true) }, enabled = !settled)
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .clip(RoundedCornerShape(36.dp))
                    // White only while there is a code to scan; an empty white
                    // square reads as a broken picture.
                    .background(if (state.code != null) KidsColors.White else KidsColors.Panel),
                contentAlignment = Alignment.Center,
            ) {
                val code = state.code
                if (code != null) {
                    QrCode(
                        content = code.qrContent,
                        size = 244.dp,
                        description = stringResource(R.string.signin_qr_description),
                    )
                } else if (state.status == SignInStatus.GettingCode) {
                    CircularProgressIndicator(Modifier.size(44.dp), color = KidsColors.White, strokeWidth = 4.dp)
                }
            }
            Spacer(Modifier.width(44.dp))
            Column(Modifier.widthIn(max = 460.dp)) {
                val code = state.code
                if (code != null) {
                    Text(stringResource(R.string.signin_code_heading), style = KidsType.Small, color = KidsColors.Soft)
                    Spacer(Modifier.height(6.dp))
                    Text(code.userCode, style = KidsType.Code, color = KidsColors.White, maxLines = 1)
                    Spacer(Modifier.height(14.dp))
                }
                Text(
                    text = statusText(state),
                    style = KidsType.Body,
                    color = if (state.status.needsAttention) KidsColors.Yellow else KidsColors.Soft,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (code != null && state.status.showsCodeHelp) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.signin_code_browser, code.activateText),
                        style = KidsType.Small,
                        color = KidsColors.Muted,
                    )
                }
                if (state.status.offersNewCode) {
                    Spacer(Modifier.height(20.dp))
                    KidsPrimaryButton(stringResource(R.string.signin_new_code), onNewCode)
                }
            }
        }
        val server = state.serverName
        if (server != null) {
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.signin_server, server), style = KidsType.Small, color = KidsColors.Muted)
        }
    }
}

private val SignInStatus.needsAttention: Boolean
    get() = when (this) {
        SignInStatus.Unreachable,
        SignInStatus.TooManyRequests,
        SignInStatus.CouldntFinish,
        SignInStatus.Denied,
        SignInStatus.Paused,
        SignInStatus.Failed,
        SignInStatus.UpdateRequired,
        -> true
        else -> false
    }

private val SignInStatus.showsCodeHelp: Boolean
    get() = this == SignInStatus.Waiting || this == SignInStatus.Opened

private val SignInStatus.offersNewCode: Boolean
    get() = when (this) {
        SignInStatus.CouldntFinish, SignInStatus.Denied, SignInStatus.Paused, SignInStatus.Failed -> true
        else -> false
    }

@Composable
private fun statusText(state: SignInUiState): String = when (state.status) {
    SignInStatus.GettingCode -> stringResource(R.string.signin_status_getting_code)
    SignInStatus.Waiting -> stringResource(R.string.signin_status_waiting)
    SignInStatus.Opened -> stringResource(R.string.signin_status_opened)
    SignInStatus.Unreachable -> stringResource(R.string.signin_status_unreachable, state.serverHost ?: state.serverName.orEmpty())
    SignInStatus.TooManyRequests -> stringResource(R.string.signin_status_rate_limited)
    SignInStatus.SignedIn -> state.accountName?.let { stringResource(R.string.signin_status_signed_in_as, it) }
        ?: stringResource(R.string.signin_status_signed_in)
    SignInStatus.CouldntFinish -> stringResource(R.string.signin_status_couldnt_finish)
    SignInStatus.Denied -> stringResource(R.string.signin_status_denied)
    SignInStatus.Paused -> stringResource(R.string.signin_status_paused)
    SignInStatus.Failed -> stringResource(R.string.signin_status_failed)
    SignInStatus.UpdateRequired -> stringResource(R.string.signin_status_update_required)
}

@Composable
private fun PasswordForm(
    state: SignInUiState,
    onShowPasswordForm: (Boolean) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPasswordSignIn: () -> Unit,
    onChangeServer: () -> Unit,
) {
    val focus = LocalFocusManager.current
    SetupScaffold(
        step = SetupStep.SignIn,
        title = stringResource(R.string.signin_password_title),
        subtitle = stringResource(R.string.signin_password_subtitle),
        bottomStart = {
            KidsQuietButton(stringResource(R.string.signin_change_server), onChangeServer, enabled = !state.passwordBusy)
            if (!state.passwordOnly) {
                KidsQuietButton(
                    stringResource(R.string.signin_use_code),
                    { onShowPasswordForm(false) },
                    enabled = !state.passwordBusy,
                )
            }
        },
        bottomEnd = {
            KidsPrimaryButton(
                text = stringResource(R.string.signin_submit),
                onClick = onPasswordSignIn,
                busy = state.passwordBusy,
            )
        },
    ) {
        Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(stringResource(R.string.signin_username))
            KidsTextField(
                value = state.username,
                onValueChange = onUsernameChanged,
                label = stringResource(R.string.signin_username),
                enabled = !state.passwordBusy,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
            )
            Spacer(Modifier.height(6.dp))
            SectionLabel(stringResource(R.string.signin_password))
            KidsTextField(
                value = state.password,
                onValueChange = onPasswordChanged,
                label = stringResource(R.string.signin_password),
                enabled = !state.passwordBusy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onPasswordSignIn() }),
            )
            val error = state.passwordError
            if (error != null) {
                Text(
                    text = when (error) {
                        PasswordError.UsernameRequired -> stringResource(R.string.signin_error_username_required)
                        PasswordError.PasswordRequired -> stringResource(R.string.signin_error_password_required)
                        PasswordError.InvalidCredentials -> stringResource(R.string.signin_error_invalid)
                        PasswordError.PasswordSignInOff -> stringResource(R.string.signin_error_password_off)
                        PasswordError.AccountDisabled -> stringResource(R.string.signin_error_disabled)
                        PasswordError.RateLimited -> stringResource(R.string.signin_error_rate_limited)
                        PasswordError.Network -> stringResource(R.string.signin_error_network)
                        PasswordError.SaveFailed -> stringResource(R.string.signin_error_save_failed)
                        PasswordError.Other ->
                            state.passwordErrorDetail ?: stringResource(R.string.signin_error_other)
                    },
                    style = KidsType.Body,
                    color = KidsColors.Yellow,
                    modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}
