package org.siloserver.silo.kids.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.common.discovery.DiscoveredServer
import org.siloserver.silo.common.discovery.LanServerDiscovery
import org.siloserver.silo.common.network.CleartextConsentStore
import org.siloserver.silo.common.network.ServerSetupScheme
import org.siloserver.silo.common.network.ServerSetupValidationException
import org.siloserver.silo.common.network.buildServerSetupCandidateUrls
import org.siloserver.silo.common.network.cleartextOrigin
import org.siloserver.silo.model.server.ServerContract
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.apiv2.ApiV2ProbeResult
import org.siloserver.silo.repository.AuthRepository
import org.siloserver.silo.repository.CONTRACT_PROVEN_BY_V2_RESPONSE

/** Why connecting to a server failed. */
enum class FindServerError {
    /** Nothing was typed, or it isn't an address. */
    BadAddress,

    /** Nothing at that address answered as a Silo server. */
    NotReachable,

    /** The server is too old for this app. */
    UpdateServer,

    /** The server has no admin account yet: finish its set-up elsewhere first. */
    ServerNotSetUp,

    /** A plain-HTTP address that can't be safely identified. */
    UnsafeAddress,
}

data class FindServerUiState(
    val address: String = "",
    /** Silo servers answering on this Wi-Fi. */
    val found: List<DiscoveredServer> = emptyList(),
    val busy: Boolean = false,
    /** The found server being connected to, so its button shows progress. */
    val connectingUrl: String? = null,
    val error: FindServerError? = null,
    /** The typed address's own validation message, when it has one. */
    val errorDetail: String? = null,
    /** A plain-HTTP server waiting for the grown-up's go-ahead; its origin. */
    val pendingCleartextOrigin: String? = null,
    /** The server is saved: move on to sign-in. */
    val connected: Boolean = false,
)

/**
 * Step one of set-up, first half: which Silo server this tablet plays from.
 *
 * Servers on the same Wi-Fi are listed as they are found; an address can be
 * typed instead. Either way the address is probed exactly as the phone and TV
 * apps probe it, and a plain-HTTP server is saved only after a grown-up
 * agrees to it.
 */
class FindServerViewModel(
    private val authRepository: AuthRepository,
    private val cleartextConsent: CleartextConsentStore,
    private val discovery: LanServerDiscovery,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FindServerUiState())
    val uiState: StateFlow<FindServerUiState> = _uiState.asStateFlow()

    private var pendingCleartext: PendingCleartext? = null

    init {
        viewModelScope.launch {
            discovery.servers.collect { servers -> _uiState.update { it.copy(found = servers) } }
        }
    }

    /** The screen is visible: look for servers on the network. */
    fun onStart() = discovery.start()

    fun onStop() = discovery.stop()

    fun onAddressChanged(value: String) {
        _uiState.update { it.copy(address = value, error = null, errorDetail = null) }
    }

    fun onConnectTyped() {
        if (_uiState.value.busy) return
        val candidates = try {
            buildServerSetupCandidateUrls(_uiState.value.address, ServerSetupScheme.Auto, "")
        } catch (error: ServerSetupValidationException) {
            _uiState.update { it.copy(error = FindServerError.BadAddress, errorDetail = error.message) }
            return
        }
        connect(candidates, found = null)
    }

    fun onConnectFound(server: DiscoveredServer) {
        if (_uiState.value.busy) return
        connect(listOf(server.url), found = server)
    }

    private fun connect(candidates: List<String>, found: DiscoveredServer?) {
        pendingCleartext = null
        _uiState.update {
            it.copy(
                busy = true,
                connectingUrl = found?.url,
                error = null,
                errorDetail = null,
                pendingCleartextOrigin = null,
            )
        }
        viewModelScope.launch {
            when (val result = probe(candidates)) {
                is ProbeResult.Ready -> onReachable(result.url, result.contract)
                is ProbeResult.Failed -> _uiState.update {
                    it.copy(busy = false, connectingUrl = null, error = result.error)
                }
            }
        }
    }

    private suspend fun probe(candidates: List<String>): ProbeResult {
        for ((index, candidate) in candidates.withIndex()) {
            val last = index == candidates.lastIndex
            if (authRepository.probeServerContract(candidate) is ApiV2ProbeResult.UpdateServer) {
                return ProbeResult.Failed(FindServerError.UpdateServer)
            }
            when (val status = authRepository.getSetupStatus(candidate)) {
                is ApiResult.Success ->
                    return if (status.data.needsSetup) {
                        ProbeResult.Failed(FindServerError.ServerNotSetUp)
                    } else {
                        // The v2 set-up call answering is proof of v2 on its own.
                        ProbeResult.Ready(candidate, CONTRACT_PROVEN_BY_V2_RESPONSE)
                    }
                is ApiResult.Error, is ApiResult.NetworkError ->
                    if (last) return ProbeResult.Failed(FindServerError.NotReachable)
            }
        }
        return ProbeResult.Failed(FindServerError.NotReachable)
    }

    private suspend fun onReachable(url: String, contract: ServerContract?) {
        if (!url.startsWith("http://", ignoreCase = true)) {
            save(url, contract)
            return
        }
        val origin = cleartextOrigin(url)
        if (origin == null) {
            _uiState.update { it.copy(busy = false, connectingUrl = null, error = FindServerError.UnsafeAddress) }
            return
        }
        if (cleartextConsent.isApproved(origin)) {
            save(url, contract)
            return
        }
        pendingCleartext = PendingCleartext(url, origin, contract)
        _uiState.update { it.copy(busy = false, connectingUrl = null, pendingCleartextOrigin = origin) }
    }

    /** The grown-up agreed to a plain-HTTP server. */
    fun onCleartextApproved() {
        val pending = pendingCleartext ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            cleartextConsent.approve(pending.origin)
            if (pendingCleartext !== pending) return@launch
            pendingCleartext = null
            save(pending.url, pending.contract)
        }
    }

    fun onCleartextDeclined() {
        pendingCleartext = null
        _uiState.update { it.copy(busy = false, pendingCleartextOrigin = null) }
    }

    private suspend fun save(url: String, contract: ServerContract?) {
        authRepository.setServerUrl(url, contract)
        _uiState.update {
            it.copy(busy = false, connectingUrl = null, pendingCleartextOrigin = null, connected = true)
        }
    }

    fun onConnectedConsumed() = _uiState.update { it.copy(connected = false) }

    override fun onCleared() {
        discovery.stop()
        super.onCleared()
    }

    private sealed interface ProbeResult {
        data class Ready(val url: String, val contract: ServerContract?) : ProbeResult
        data class Failed(val error: FindServerError) : ProbeResult
    }

    private class PendingCleartext(val url: String, val origin: String, val contract: ServerContract?)
}
