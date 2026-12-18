package org.siloserver.silo.kids.ui.grownups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.BuildConfig
import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsRowsStore
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.RowLayout
import org.siloserver.silo.kids.data.WatchLedger
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.device.CrashReportsProblem
import org.siloserver.silo.kids.device.CrashReportsState
import org.siloserver.silo.kids.device.KidsCrashReports
import org.siloserver.silo.kids.device.KidsUpdater
import org.siloserver.silo.kids.device.UpdateState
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
    /** Each page's rows as a grown-up arranged them. */
    val rows: Map<KidsPage, RowLayout> = emptyMap(),
    val signingOut: Boolean = false,
    /** The tablet was signed out: go back to set-up. */
    val signedOut: Boolean = false,
    /** This copy of Silo Kids, as "0.6.0". */
    val appVersion: String = "",
    val update: UpdateState = UpdateState.Idle,
    /** Crash reports to the family's server: whether they're on, and what's in the way. */
    val crashReports: CrashReportsState = CrashReportsState(),
    /** The crash reports switch is being changed. */
    val crashReportsBusy: Boolean = false,
)

private data class Account(
    val childName: String = "",
    val serverName: String = "",
    val signingOut: Boolean = false,
    val signedOut: Boolean = false,
    val crashReports: CrashReportsState = CrashReportsState(),
    val crashReportsBusy: Boolean = false,
)

/** Everything behind the padlock: today's time, and the tablet's settings. */
class GrownUpsViewModel(
    private val settingsStore: KidsSettingsStore,
    private val ledger: WatchLedger,
    private val budget: BudgetMonitor,
    private val rowsStore: KidsRowsStore,
    private val profileRepository: ProfileRepository,
    private val serverRegistry: ServerRegistry,
    private val authRepository: AuthRepository,
    downloadCount: StateFlow<Int>,
    private val updater: KidsUpdater,
    private val crashReports: KidsCrashReports,
) : ViewModel() {
    private val account = MutableStateFlow(Account())
    private val accountAndUpdate = combine(account, updater.state) { account, update -> account to update }

    private val counts = combine(downloadCount, rowsStore.layouts) { downloads, rows -> downloads to rows }

    val uiState: StateFlow<GrownUpsUiState> = combine(
        settingsStore.settings,
        ledger.today,
        budget.status,
        accountAndUpdate,
        counts,
    ) { settings, usage, status, (account, update), (downloads, rows) ->
        GrownUpsUiState(
            settings = settings,
            usage = usage,
            status = status,
            childName = account.childName,
            serverName = account.serverName,
            downloadCount = downloads,
            rows = rows,
            signingOut = account.signingOut,
            signedOut = account.signedOut,
            appVersion = BuildConfig.VERSION_NAME,
            update = update,
            crashReports = account.crashReports,
            crashReportsBusy = account.crashReportsBusy,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        GrownUpsUiState(
            settingsStore.settings.value,
            ledger.refresh(),
            budget.now(),
            rows = rowsStore.layouts.value,
            appVersion = BuildConfig.VERSION_NAME,
            update = updater.state.value,
        ),
    )

    init {
        updater.checkIfStale()
        val entry = serverRegistry.activeEntry.value
        val server = entry?.userOverrideName ?: entry?.fetchedName ?: entry?.url.orEmpty()
        account.update { it.copy(serverName = server) }
        viewModelScope.launch {
            val name = runCatching { profileRepository.getActiveProfile()?.name }.getOrNull().orEmpty()
            account.update { it.copy(childName = name) }
        }
        viewModelScope.launch {
            val state = readCrashReports()
            account.update { it.copy(crashReports = state) }
        }
    }

    fun change(change: (KidsSettings) -> KidsSettings) = settingsStore.update(change)

    fun addFifteenMinutes() {
        ledger.addExtra(EXTRA_MINUTES)
    }

    fun setDoneForToday(done: Boolean) {
        ledger.setDoneForToday(done)
    }

    fun setRowVisible(page: KidsPage, key: String, visible: Boolean) = rowsStore.setVisible(page, key, visible)

    fun moveRow(page: KidsPage, key: String, up: Boolean) = rowsStore.move(page, key, up)

    fun isPin(pin: String): Boolean = settingsStore.isPin(pin)

    fun checkForUpdate() = updater.check()

    /** Downloads and installs the version on offer; Android asks the grown-up to confirm. */
    fun installUpdate() = updater.install()

    /** Android's page where a grown-up lets Silo Kids install updates. */
    fun updatePermission() = updater.permissionIntent()

    /** Back from Android's settings: carry on if installs are now allowed. */
    fun onReturned() = updater.onReturned()

    fun setPin(pin: String) = settingsStore.setPin(pin)

    /** Turns crash reports to the family's server on or off. */
    fun setCrashReports(on: Boolean) {
        if (account.value.crashReportsBusy) return
        account.update { it.copy(crashReportsBusy = true) }
        viewModelScope.launch {
            val problem = try {
                crashReports.set(on)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                CrashReportsProblem.NoConnection
            }
            val state = readCrashReports()
            account.update {
                it.copy(
                    crashReportsBusy = false,
                    crashReports = if (problem != null) state.copy(problem = problem) else state,
                )
            }
        }
    }

    private suspend fun readCrashReports(): CrashReportsState = try {
        crashReports.read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        CrashReportsState(problem = CrashReportsProblem.NoConnection)
    }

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
