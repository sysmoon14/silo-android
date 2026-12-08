package org.siloserver.silo.kids.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.model.auth.DeviceCodeFormat
import org.siloserver.silo.model.auth.DeviceLoginPollResponse
import org.siloserver.silo.model.auth.DeviceLoginStartResponse
import org.siloserver.silo.model.auth.PasswordLoginFailure
import org.siloserver.silo.network.AccountSessionChangedException
import org.siloserver.silo.network.AccountSessionExpectation
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.repository.AuthRepository
import org.siloserver.silo.repository.DeviceLoginRepository
import org.siloserver.silo.repository.DeviceSignInMachine
import org.siloserver.silo.repository.DeviceSignInState

/** What the code panel shows. */
enum class SignInStatus {
    GettingCode,
    Waiting,

    /** A grown-up has opened the code on their phone. */
    Opened,
    Unreachable,
    TooManyRequests,
    SignedIn,
    CouldntFinish,
    Denied,
    Paused,
    Failed,
    UpdateRequired,
}

data class SignInCode(
    /** Grouped for reading aloud and typing: `4821 7730`. */
    val userCode: String,
    /** The address the QR opens. */
    val qrContent: String,
    /** `silo.example.com/activate`, for typing into a browser. */
    val activateText: String,
)

/** Why a password sign-in was refused. */
enum class PasswordError {
    UsernameRequired,
    PasswordRequired,
    InvalidCredentials,
    PasswordSignInOff,
    AccountDisabled,
    RateLimited,
    Network,
    SaveFailed,
    Other,
}

data class SignInUiState(
    val serverName: String? = null,
    val serverHost: String? = null,
    val code: SignInCode? = null,
    val status: SignInStatus = SignInStatus.GettingCode,
    /** The account in "Signed in as …". */
    val accountName: String? = null,
    /** The server offers no code sign-in: only the password form works. */
    val passwordOnly: Boolean = false,
    val showPasswordForm: Boolean = false,
    val username: String = "",
    val password: String = "",
    val passwordBusy: Boolean = false,
    val passwordError: PasswordError? = null,
    /** The server's own wording for [PasswordError.Other], when it gave one. */
    val passwordErrorDetail: String? = null,
    /** The session is saved: move on to choosing the child. */
    val signedIn: Boolean = false,
)

/**
 * Signs the tablet in to the server chosen on the step before.
 *
 * It shows a code the way a TV does: a grown-up scans the QR or types the
 * code on their phone, where they are already signed in, so no password is
 * typed in front of the child. A [DeviceSignInMachine] gets the code, polls
 * it, renews it when it expires, and reports failures. A password form is the
 * fallback.
 *
 * Whichever finishes first wins ([tryCompleteAuth]); the other is cancelled so
 * it cannot overwrite the session just saved. The server hands an approval's
 * tokens out once, so leaving the screen never interrupts the save.
 *
 * A smaller sibling of the TV app's `TvLoginViewModel`: the same commit
 * rules, without nearby-phone pairing or network-provider sign-in.
 */
class SignInViewModel(
    private val authRepository: AuthRepository,
    private val tokenManager: TokenManager,
    private val deviceLogin: DeviceLoginRepository,
    private val serverRegistry: ServerRegistry,
    private val deviceName: String,
    /** Outlives the screen, for withdrawing an abandoned code. */
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    private var machine: DeviceSignInMachine? = null

    /** The sign-in context the machine's codes were started under. */
    private var machineExpectation: AccountSessionExpectation? = null
    private var machineObserver: Job? = null
    private var deviceLoginJob: Job? = null
    private var passwordJob: Job? = null

    /** Saves an approval's tokens; never cancelled by [onStop]. */
    private var approvalJob: Job? = null
    private var authCompleted = false
    private var visible = true

    /** An approval that arrived while a password save held the sign-in. */
    private var heldApproval: Pair<DeviceLoginPollResponse, AccountSessionExpectation>? = null

    init {
        serverRegistry.activeEntry.value?.let { entry ->
            _uiState.update {
                it.copy(serverName = entry.displayName, serverHost = DeviceCodeFormat.host(entry.url))
            }
        }
        startDeviceLogin()
    }

    fun onUsernameChanged(value: String) = _uiState.update { it.copy(username = value, passwordError = null) }

    fun onPasswordChanged(value: String) = _uiState.update { it.copy(password = value, passwordError = null) }

    fun onShowPasswordForm(show: Boolean) = _uiState.update { it.copy(showPasswordForm = show, passwordError = null) }

    fun onPasswordSignIn() {
        val state = _uiState.value
        if (state.passwordBusy) return
        if (state.username.isBlank()) {
            _uiState.update { it.copy(passwordError = PasswordError.UsernameRequired) }
            return
        }
        if (state.password.isBlank()) {
            _uiState.update { it.copy(passwordError = PasswordError.PasswordRequired) }
            return
        }
        _uiState.update { it.copy(passwordBusy = true, passwordError = null, passwordErrorDetail = null) }
        passwordJob?.cancel()
        passwordJob = viewModelScope.launch {
            val expected = captureExpectation()
            if (expected == null) {
                passwordFailed(PasswordError.SaveFailed)
                return@launch
            }
            when (val result = authRepository.loginForTokens(state.username, state.password, expected)) {
                is ApiResult.Success -> {
                    if (!tryCompleteAuth()) {
                        _uiState.update { it.copy(passwordBusy = false) }
                        return@launch
                    }
                    // The code keeps polling until this session is saved: if
                    // the save fails, the code on screen still works.
                    try {
                        tokenManager.replaceAccountSession(
                            expectedIdentity = expected,
                            accessToken = result.data.accessToken,
                            refreshToken = result.data.refreshToken,
                            expiresIn = result.data.expiresIn,
                            account = authRepository.accountSignIn(expected.serverId, result.data.user),
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        val committed = sessionHolds(result.data.accessToken, result.data.refreshToken)
                        authCompleted = committed
                        if (committed) {
                            authRepository.onSessionCommitted()
                            abandonDeviceCode()
                            _uiState.update { it.copy(passwordBusy = false, signedIn = true) }
                        } else {
                            passwordFailed(PasswordError.SaveFailed)
                            if (machineExpectation?.serverUrl == expected.serverUrl) machineExpectation = captureExpectation()
                            resumeDeviceSignIn()
                        }
                        return@launch
                    }
                    // Tokens were committed here rather than inside the
                    // repository, so refresh the server's contract verdict the
                    // way every other sign-in does.
                    authRepository.onSessionCommitted()
                    heldApproval = null
                    abandonDeviceCode()
                    _uiState.update { it.copy(passwordBusy = false, signedIn = true) }
                }
                is ApiResult.Error -> {
                    if (authCompleted) {
                        _uiState.update { it.copy(passwordBusy = false) }
                        return@launch
                    }
                    val error = when (PasswordLoginFailure.of(result.code, result.error)) {
                        PasswordLoginFailure.InvalidCredentials -> PasswordError.InvalidCredentials
                        PasswordLoginFailure.LocalLoginDisabled -> PasswordError.PasswordSignInOff
                        PasswordLoginFailure.AccountDisabled -> PasswordError.AccountDisabled
                        PasswordLoginFailure.RateLimited -> PasswordError.RateLimited
                        else -> PasswordError.Other
                    }
                    passwordFailed(error, result.message.takeIf { it.isNotBlank() && error == PasswordError.Other })
                }
                is ApiResult.NetworkError -> {
                    if (authCompleted) {
                        _uiState.update { it.copy(passwordBusy = false) }
                        return@launch
                    }
                    passwordFailed(PasswordError.Network)
                }
            }
        }
    }

    private fun passwordFailed(error: PasswordError, detail: String? = null) {
        _uiState.update { it.copy(passwordBusy = false, passwordError = error, passwordErrorDetail = detail) }
    }

    /** The app went to the background: stop polling, keep the code. */
    fun onStop() {
        visible = false
        machine?.requestStop()
    }

    /** The app is visible again: poll now, renewing the code if it expired meanwhile. */
    fun onStart() {
        if (visible && deviceLoginJob?.isActive == true) return
        visible = true
        if (authCompleted) return
        val current = machine
        if (current == null) {
            if (deviceLoginJob?.isActive == true) return
            startDeviceLogin()
            return
        }
        if (current.isSettled) return
        current.noteActivity()
        runMachine(current)
    }

    /** "Try again" / "Show a new code": withdraw the old code and start fresh. */
    fun restartDeviceLogin() {
        if (authCompleted) return
        abandonDeviceCode()
        machine?.restart()
        _uiState.update { it.copy(code = null, status = SignInStatus.GettingCode) }
        startDeviceLogin()
    }

    /**
     * "Change server": withdraw the code and go back a step. A server this
     * tablet never signed in to is forgotten, so it isn't offered again as if
     * it had been chosen. Ignored while a sign-in is being saved.
     */
    fun onChangeServer(onLeft: () -> Unit) {
        if (authCompleted || _uiState.value.passwordBusy || approvalJob?.isActive == true) return
        abandonDeviceCode()
        val serverId = serverRegistry.activeServerId.value
        viewModelScope.launch {
            if (serverId != null) {
                try {
                    val unused = serverRegistry.accounts.value.none { it.serverId == serverId } &&
                        tokenManager.getAccessTokenForScope(serverId).isNullOrBlank()
                    if (unused) serverRegistry.remove(serverId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // A failed write keeps the server listed; leaving still works.
                }
            }
            onLeft()
        }
    }

    private fun startDeviceLogin() {
        deviceLoginJob?.cancel()
        deviceLoginJob = viewModelScope.launch {
            val expected = captureExpectation()
            if (expected == null) {
                _uiState.update { it.copy(code = null, status = SignInStatus.Failed) }
                return@launch
            }
            val current = machine?.takeIf { it.serverUrl == expected.serverUrl }
                ?: DeviceSignInMachine(
                    repository = deviceLogin,
                    serverUrl = expected.serverUrl,
                    deviceName = deviceName,
                    // The platform string this app sends on every request.
                    devicePlatform = "android",
                ).also { created ->
                    machine = created
                    observe(created)
                }
            machineExpectation = expected
            if (!visible) return@launch
            runUntilSettled(current, expected)
        }
    }

    private fun runMachine(current: DeviceSignInMachine) {
        // A run still finishing its last call after onStop is let finish (its
        // answer may carry the tokens), then this run picks up from there.
        val previous = deviceLoginJob
        val next = viewModelScope.launch {
            previous?.join()
            if (current.isSettled) return@launch
            val expected = captureExpectation()
            val bound = machineExpectation
            if (expected == null || expected.serverUrl != current.serverUrl || bound?.isSameSession(expected) != true) {
                _uiState.update { it.copy(code = null, status = SignInStatus.Failed) }
                return@launch
            }
            if (!visible) return@launch
            runUntilSettled(current, expected)
        }
        next.invokeOnCompletion { cause -> if (cause is CancellationException) previous?.cancel() }
        deviceLoginJob = next
    }

    private suspend fun runUntilSettled(current: DeviceSignInMachine, expected: AccountSessionExpectation) {
        current.run()
        val terminal = current.state.value
        if (terminal is DeviceSignInState.Approved) launchApproval(terminal.response, expected)
    }

    private fun launchApproval(response: DeviceLoginPollResponse, expected: AccountSessionExpectation) {
        if (approvalJob?.isActive == true) return
        approvalJob = viewModelScope.launch { handleApproved(response, expected) }
    }

    private fun observe(current: DeviceSignInMachine) {
        machineObserver?.cancel()
        machineObserver = viewModelScope.launch {
            current.state.collect { state -> publish(state) }
        }
    }

    private fun publish(state: DeviceSignInState) {
        // The approval's outcome is shown by handleApproved, once the session
        // is actually saved.
        if (state is DeviceSignInState.Approved) return
        val shown = _uiState.value.status
        if (shown == SignInStatus.SignedIn || shown == SignInStatus.CouldntFinish) return
        _uiState.update {
            when (state) {
                DeviceSignInState.GettingCode -> it.copy(code = null, status = SignInStatus.GettingCode)
                is DeviceSignInState.ShowingCode -> it.copy(
                    code = state.session.display(),
                    status = if (state.opened) SignInStatus.Opened else SignInStatus.Waiting,
                )
                DeviceSignInState.Denied -> it.copy(code = null, status = SignInStatus.Denied)
                DeviceSignInState.Paused -> it.copy(code = null, status = SignInStatus.Paused)
                is DeviceSignInState.Unreachable ->
                    it.copy(code = state.session?.display(), status = SignInStatus.Unreachable)
                is DeviceSignInState.TooManyRequests ->
                    it.copy(code = state.session?.display(), status = SignInStatus.TooManyRequests)
                DeviceSignInState.NoDeviceSignIn ->
                    it.copy(code = null, status = SignInStatus.Failed, passwordOnly = true, showPasswordForm = true)
                DeviceSignInState.UpdateRequired -> it.copy(code = null, status = SignInStatus.UpdateRequired)
                DeviceSignInState.Failed -> it.copy(code = null, status = SignInStatus.Failed)
                is DeviceSignInState.Approved -> it
            }
        }
    }

    /** Saves the approved tokens. On failure the panel says so and offers a new code; it never claims "Signed in". */
    private suspend fun handleApproved(response: DeviceLoginPollResponse, expected: AccountSessionExpectation) {
        val accessToken = response.accessToken
        val refreshToken = response.refreshToken
        if (accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) {
            _uiState.update { it.copy(status = SignInStatus.CouldntFinish) }
            return
        }
        val current = runCatching { tokenManager.captureAccountSessionExpectation() }.getOrNull()
        if (!tryCompleteAuth()) {
            // A password save holds the sign-in. The server won't hand these
            // tokens out again, so keep them in case that save fails.
            heldApproval = response to expected
            return
        }
        if (!expected.isSameSession(current)) {
            authCompleted = false
            _uiState.update { it.copy(status = SignInStatus.CouldntFinish) }
            return
        }
        passwordJob?.cancel()
        try {
            tokenManager.replaceAccountSession(
                expectedIdentity = expected,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresIn = response.expiresIn ?: 0L,
                account = authRepository.accountSignIn(expected.serverId, response.user),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: AccountSessionChangedException) {
            authCompleted = false
            _uiState.update { it.copy(passwordBusy = false, status = SignInStatus.CouldntFinish) }
            return
        } catch (_: Throwable) {
            val committed = sessionHolds(accessToken, refreshToken)
            authCompleted = committed
            if (committed) {
                authRepository.onSessionCommitted()
                _uiState.update { it.copy(passwordBusy = false, signedIn = true) }
            } else {
                _uiState.update { it.copy(passwordBusy = false, status = SignInStatus.CouldntFinish) }
            }
            return
        }
        authRepository.onSessionCommitted()
        _uiState.update {
            it.copy(
                passwordBusy = false,
                status = SignInStatus.SignedIn,
                accountName = response.user?.username?.takeIf { name -> name.isNotBlank() },
            )
        }
        // Let "Signed in" register before the next step replaces it.
        delay(SIGNED_IN_DWELL_MS)
        _uiState.update { it.copy(signedIn = true) }
    }

    private suspend fun sessionHolds(accessToken: String, refreshToken: String): Boolean = runCatching {
        tokenManager.getAccessToken() == accessToken && tokenManager.getRefreshToken() == refreshToken
    }.getOrDefault(false)

    /** The password save failed without committing: carry on with the code. */
    private fun resumeDeviceSignIn() {
        if (authCompleted) return
        val held = heldApproval
        if (held != null) {
            heldApproval = null
            launchApproval(held.first, held.second)
            return
        }
        val current = machine ?: return
        if (visible && !current.isSettled && deviceLoginJob?.isActive != true) runMachine(current)
    }

    private fun tryCompleteAuth(): Boolean {
        if (authCompleted) return false
        authCompleted = true
        return true
    }

    /** The sign-in context, read again if the first read races a server switch landing as the screen opens. */
    private suspend fun captureExpectation(): AccountSessionExpectation? {
        repeat(EXPECTATION_ATTEMPTS) { attempt ->
            val expected = runCatching { tokenManager.captureAccountSessionExpectation() }.getOrNull()
            if (expected != null) return expected
            if (attempt < EXPECTATION_ATTEMPTS - 1) delay(EXPECTATION_RETRY_MS)
        }
        return null
    }

    private fun abandonDeviceCode() {
        deviceLoginJob?.cancel()
        deviceLoginJob = null
        machine?.abandon(backgroundScope)
    }

    private fun DeviceLoginStartResponse.display() = SignInCode(
        userCode = DeviceCodeFormat.display(userCode),
        qrContent = verificationUriComplete,
        activateText = DeviceCodeFormat.activateText(verificationUri, verificationUriComplete),
    )

    override fun onCleared() {
        deviceLoginJob?.cancel()
        passwordJob?.cancel()
        // Leaving the screen: an abandoned code must not stay approvable.
        machine?.abandon(backgroundScope)
        super.onCleared()
    }

    private companion object {
        const val EXPECTATION_ATTEMPTS = 3
        const val EXPECTATION_RETRY_MS = 250L
        const val SIGNED_IN_DWELL_MS = 1_000L
    }
}
