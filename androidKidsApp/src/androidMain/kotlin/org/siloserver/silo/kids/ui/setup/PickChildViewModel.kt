package org.siloserver.silo.kids.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.model.profile.Profile
import org.siloserver.silo.model.profile.authorizedProfileToken
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.AuthScopeSnapshot
import org.siloserver.silo.repository.ProfileCommitResult
import org.siloserver.silo.repository.ProfileRepository

enum class PickChildError {
    Network,
    Server,
}

enum class PinError {
    Wrong,
    Network,
    Server,
}

data class PickChildUiState(
    val loading: Boolean = true,
    /** The profiles marked as a child's on the server. */
    val children: List<Profile> = emptyList(),
    /** The household's other profiles, listed only when asked for. */
    val others: List<Profile> = emptyList(),
    val showOthers: Boolean = false,
    val selectedId: String? = null,
    /** Library names by id, for the limits card; empty until read. */
    val libraryNames: Map<Int, String> = emptyMap(),
    val error: PickChildError? = null,
    /** The picked profile has a PIN: the pad is open for it. */
    val pinFor: Profile? = null,
    val pinBusy: Boolean = false,
    val pinError: PinError? = null,
    val committing: Boolean = false,
    /** The tablet now belongs to this profile: move on. */
    val done: Boolean = false,
) {
    val shown: List<Profile> get() = if (showOthers) children + others else children
    val selected: Profile? get() = shown.firstOrNull { it.id == selectedId }
}

/**
 * Step two of set-up: which child this tablet is for.
 *
 * The server decides what a profile may watch (its age rating and libraries),
 * so this step only reads those limits and shows them. Profiles marked as a
 * child's are offered first. The rest of the household is one tap away,
 * because a family may keep a child on an ordinary profile with limits set.
 */
class PickChildViewModel(
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PickChildUiState())
    val uiState: StateFlow<PickChildUiState> = _uiState.asStateFlow()

    /** The sign-in the listed profiles were read under; a pick is only saved while it still holds. */
    private var listScope: AuthScopeSnapshot? = null
    private var loadAttempt = 0
    private var pinAttempt = 0

    init {
        load()
    }

    fun load() {
        val attempt = ++loadAttempt
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val scope = profileRepository.captureIdentityScope()
            val listed = profileRepository.listProfiles()
            if (attempt != loadAttempt) return@launch
            when (listed) {
                is ApiResult.Success -> {
                    listScope = scope
                    val (children, others) = listed.data.partition { it.isChild }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            children = children,
                            others = others,
                            // One child is the common case: it starts picked.
                            selectedId = it.selectedId?.takeIf { id -> listed.data.any { p -> p.id == id } }
                                ?: children.singleOrNull()?.id,
                        )
                    }
                    loadLibraryNames()
                }
                is ApiResult.Error -> _uiState.update { it.copy(loading = false, error = PickChildError.Server) }
                is ApiResult.NetworkError -> _uiState.update { it.copy(loading = false, error = PickChildError.Network) }
            }
        }
    }

    /** Names for the limits card. Without them the card counts libraries instead. */
    private fun loadLibraryNames() {
        viewModelScope.launch {
            val libraries = profileRepository.listAssignableLibraries()
            if (libraries is ApiResult.Success) {
                _uiState.update { it.copy(libraryNames = libraries.data.associate { library -> library.id to library.name }) }
            }
        }
    }

    fun onSelect(profile: Profile) {
        if (_uiState.value.committing) return
        _uiState.update { it.copy(selectedId = profile.id) }
    }

    fun onShowOthers() = _uiState.update { it.copy(showOthers = true) }

    /** "Next": save the pick, asking for the profile's PIN first when it has one. */
    fun onConfirm() {
        val state = _uiState.value
        val profile = state.selected ?: return
        if (state.committing) return
        pinAttempt++
        if (profile.hasPin) {
            _uiState.update { it.copy(pinFor = profile, pinError = null, pinBusy = false) }
            return
        }
        commit(profile, token = null, scope = listScope)
    }

    fun onPinDismissed() {
        // Abandon a check still on its way for the dismissed profile.
        pinAttempt++
        _uiState.update { it.copy(pinFor = null, pinError = null, pinBusy = false) }
    }

    fun onPinEntered(pin: String) {
        val profile = _uiState.value.pinFor ?: return
        val attempt = ++pinAttempt
        _uiState.update { it.copy(pinBusy = true, pinError = null) }
        viewModelScope.launch {
            val scope = profileRepository.captureIdentityScope()
            val result = profileRepository.verifyPin(profile.id, pin)
            if (attempt != pinAttempt) return@launch
            when (result) {
                is ApiResult.Success -> {
                    // A wrong PIN answers 200 with valid=false, so only an
                    // issued token counts.
                    val token = result.data.authorizedProfileToken()
                    if (token == null) {
                        _uiState.update { it.copy(pinBusy = false, pinError = PinError.Wrong) }
                    } else {
                        _uiState.update { it.copy(pinFor = null, pinBusy = false) }
                        commit(profile, token, scope)
                    }
                }
                is ApiResult.Error -> _uiState.update { it.copy(pinBusy = false, pinError = PinError.Server) }
                is ApiResult.NetworkError -> _uiState.update { it.copy(pinBusy = false, pinError = PinError.Network) }
            }
        }
    }

    private fun commit(profile: Profile, token: String?, scope: AuthScopeSnapshot?) {
        _uiState.update { it.copy(committing = true) }
        viewModelScope.launch {
            when (profileRepository.selectProfile(profile.id, token, scope)) {
                ProfileCommitResult.Committed -> _uiState.update { it.copy(committing = false, done = true) }
                // The sign-in changed underneath the list: read it again.
                ProfileCommitResult.ScopeChanged -> {
                    _uiState.update { it.copy(committing = false, selectedId = null) }
                    load()
                }
            }
        }
    }

    fun onDoneConsumed() = _uiState.update { it.copy(done = false) }
}
