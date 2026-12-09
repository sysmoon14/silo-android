package org.siloserver.silo.kids.limits

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.WatchLedger
import java.time.Clock
import java.time.LocalDateTime

/**
 * Today's [BudgetStatus], kept current: it changes when the child watches,
 * when a grown-up changes a setting, and as the clock moves towards goodnight.
 */
class BudgetMonitor(
    private val settings: KidsSettingsStore,
    private val ledger: WatchLedger,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun now(): BudgetStatus =
        WatchBudget.status(settings.settings.value, ledger.refresh(), LocalDateTime.now(clock))

    /** Why something already playing must stop now, or null to carry on. */
    fun refusalToContinue(useStars: Boolean = true): StopReason? =
        WatchBudget.refusalToContinue(settings.settings.value, ledger.refresh(), LocalDateTime.now(clock), useStars)

    /** Why something [runtimeSeconds] long may not start now, or null to go ahead. */
    fun refusalToStart(runtimeSeconds: Int?, useStars: Boolean = true): StopReason? =
        WatchBudget.refusalToStart(settings.settings.value, now(), runtimeSeconds, useStars)

    val status: Flow<BudgetStatus> = combine(settings.settings, ledger.today, ticks()) { _, _, _ -> now() }
        .distinctUntilChanged()

    private fun ticks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MILLIS)
        }
    }

    private companion object {
        const val TICK_MILLIS = 20_000L
    }
}
