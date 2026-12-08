package org.siloserver.silo.kids.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.repository.AuthRepository
import org.siloserver.silo.repository.ProfileRepository

data class HomeUiState(
    /** The child this tablet is set up for; null until read. */
    val childName: String? = null,
    val signingOut: Boolean = false,
    /** The tablet was signed out: go back to set-up. */
    val signedOut: Boolean = false,
)

/** Home, until the real one lands: it only confirms who the tablet is for. */
class HomeViewModel(
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val name = profileRepository.getActiveProfile()?.name
            _uiState.update { it.copy(childName = name) }
        }
    }

    /** "Set up again": sign this tablet out of the server. */
    fun onSignOut() {
        if (_uiState.value.signingOut) return
        _uiState.update { it.copy(signingOut = true) }
        viewModelScope.launch {
            // The session is cleared here even when the server can't be told.
            runCatching { authRepository.logout() }
            _uiState.update { it.copy(signingOut = false, signedOut = true) }
        }
    }
}
