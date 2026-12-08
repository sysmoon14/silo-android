package org.siloserver.silo.kids.ui.grownups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.WatchLedger
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.repository.AuthRepository
import org.siloserver.silo.repository.ProfileRepository

data class GrownUpsUiState(
    val settings: KidsSettings,
    val usage: DayUsage,
    val status: BudgetStatus,
    val childName: String = "",
    val serverName: String = "",
    /** Episodes and films saved on the tablet. */
    val downloadCount: Int = 0,
    val signingOut: Boolean = false,
    /** The tablet was signed out: go back to set-up. */
    val signedOut: Boolean = false,
)

private data class Account(
    val childName: String = "",
    val serverName: String = "",
    val signingOut: Boolean = false,
    val signedOut: Boolean = false,
)

/** Everything behind the padlock: today's time, and the tablet's settings. */
class GrownUpsViewModel(
    private val settingsStore: KidsSettingsStore,
    private val ledger: WatchLedger,
    private val budget: BudgetMonitor,
    private val profileRepository: ProfileRepository,
    private val serverRegistry: ServerRegistry,
    private val authRepository: AuthRepository,
    downloadCount: StateFlow<Int>,
) : ViewModel() {
    private val account = MutableStateFlow(Account())

    val uiState: StateFlow<GrownUpsUiState> = combine(
        settingsStore.settings,
        ledger.today,
        budget.status,
        account,
        downloadCount,
    ) { settings, usage, status, account, downloads ->
        GrownUpsUiState(
            settings = settings,
            usage = usage,
            status = status,
            childName = account.childName,
            serverName = account.serverName,
            downloadCount = downloads,
            signingOut = account.signingOut,
            signedOut = account.signedOut,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        GrownUpsUiState(settingsStore.settings.value, ledger.refresh(), budget.now()),
    )

    init {
        val entry = serverRegistry.activeEntry.value
        val server = entry?.userOverrideName ?: entry?.fetchedName ?: entry?.url.orEmpty()
        account.update { it.copy(serverName = server) }
        viewModelScope.launch {
            val name = runCatching { profileRepository.getActiveProfile()?.name }.getOrNull().orEmpty()
            account.update { it.copy(childName = name) }
        }
    }

    fun change(change: (KidsSettings) -> KidsSettings) = settingsStore.update(change)

    fun addFifteenMinutes() {
        ledger.addExtra(EXTRA_MINUTES)
    }

    fun setDoneForToday(done: Boolean) {
        ledger.setDoneForToday(done)
    }

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    fun setPin(pin: String) = settingsStore.setPin(pin)

    /** Signs the tablet out of the server. The grown-ups PIN and settings stay. */
    fun signOut() {
        if (account.value.signingOut) return
        account.update { it.copy(signingOut = true) }
        viewModelScope.launch {
            // The session is cleared here even when the server can't be told.
            runCatching { authRepository.logout() }
            account.update { it.copy(signingOut = false, signedOut = true) }
        }
    }

    companion object {
        const val EXTRA_MINUTES = 15
    }
}
