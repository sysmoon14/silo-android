package org.siloserver.silo.kids.device

import kotlinx.coroutines.CancellationException
import org.siloserver.silo.common.diagnostics.DiagnosticsBinding
import org.siloserver.silo.common.diagnostics.DiagnosticsConsentMode
import org.siloserver.silo.common.diagnostics.DiagnosticsCoordinator
import org.siloserver.silo.common.diagnostics.DiagnosticsDestinationKind
import org.siloserver.silo.common.diagnostics.DiagnosticsIdentityResolver
import org.siloserver.silo.common.diagnostics.DiagnosticsSettingsStore
import org.siloserver.silo.model.diagnostics.DiagnosticsAvailabilityStatus

/** Whether this tablet sends crash reports, and why it can't when it can't. */
data class CrashReportsState(
    val on: Boolean = false,
    val problem: CrashReportsProblem? = null,
)

enum class CrashReportsProblem {
    /** The server couldn't be reached to confirm the account. */
    NoConnection,

    /** The Silo server has diagnostics reports turned off or has nowhere to keep them. */
    OffOnServer,
}

/**
 * Crash reports from this tablet, sent only to the family's own Silo server.
 *
 * Silo's shared diagnostics let only an adult profile choose where reports go
 * and allow sending without asking, and this app only ever runs a child's
 * profile. Here the grown-ups PIN is the adult check: the switch behind it
 * confirms the family's server for this account and sends reports without
 * asking, because a child can't answer a prompt. Reports never go to Silo's
 * hosted collector; the shared code refuses a child's report there anyway.
 *
 * The choice is stored where the shared diagnostics keep it, so the
 * coordinator applies it on its next refresh. Turning it off erases the
 * reports still waiting to be sent.
 */
class KidsCrashReports(
    private val settings: DiagnosticsSettingsStore,
    private val identity: DiagnosticsIdentityResolver,
    private val coordinator: DiagnosticsCoordinator,
) {
    suspend fun read(): CrashReportsState {
        if (settings.explicitDestinationKind() != DiagnosticsDestinationKind.SELF_HOSTED) return CrashReportsState()
        val account = currentAccount() ?: return CrashReportsState(problem = CrashReportsProblem.NoConnection)
        val on = settings.consent(account.binding, account.noticeVersion).mode == DiagnosticsConsentMode.ALWAYS
        return CrashReportsState(on = on, problem = if (on) account.problem else null)
    }

    /** Turns reports on or off; answers what stopped it, or null when it's done. */
    suspend fun set(on: Boolean): CrashReportsProblem? {
        if (on) {
            // Name the family's server first: the account is then read from it.
            settings.setDestinationKind(DiagnosticsDestinationKind.SELF_HOSTED)
            if (settings.explicitDestinationKind() != DiagnosticsDestinationKind.SELF_HOSTED) {
                return CrashReportsProblem.NoConnection
            }
        }
        val account = currentAccount() ?: return CrashReportsProblem.NoConnection
        if (on && account.problem != null) return account.problem
        val mode = if (on) DiagnosticsConsentMode.ALWAYS else DiagnosticsConsentMode.NEVER
        settings.setConsent(account.binding, mode, account.noticeVersion)
        runCatching { coordinator.refresh() }.onFailure { if (it is CancellationException) throw it }
        return null
    }

    private data class Account(
        val binding: DiagnosticsBinding,
        val noticeVersion: Int,
        val problem: CrashReportsProblem?,
    )

    /**
     * The signed-in account on the family's server, read live when the server
     * answers and from the last confirmed copy when it doesn't. Only a live
     * read can say the server takes reports.
     */
    private suspend fun currentAccount(): Account? {
        val live = try {
            identity.resolve(requirePersistentCapture = true)
                ?.takeIf { it.destinationKind == DiagnosticsDestinationKind.SELF_HOSTED }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (live != null) {
            val problem = if (live.status == DiagnosticsAvailabilityStatus.AVAILABLE) null else CrashReportsProblem.OffOnServer
            return Account(live.binding, live.noticeVersion, problem)
        }
        val cached = settings.cachedContext()
            ?.takeIf { it.destinationKind == DiagnosticsDestinationKind.SELF_HOSTED }
            ?: return null
        return Account(cached.binding, cached.noticeVersion, CrashReportsProblem.NoConnection)
    }
}
