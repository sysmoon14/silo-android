package org.siloserver.silo.kids.work

import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import org.koin.core.context.GlobalContext
import org.siloserver.silo.common.data.sync.SyncEngine
import org.siloserver.silo.common.data.sync.SyncWorker
import org.siloserver.silo.common.diagnostics.DiagnosticsCoordinator
import org.siloserver.silo.common.diagnostics.DiagnosticsUploadWorker
import org.siloserver.silo.common.diagnostics.HostedDiagnosticsDeletionWorker
import org.siloserver.silo.common.diagnostics.HostedDiagnosticsReportDeleter
import org.siloserver.silo.common.diagnostics.PendingReportStore

/**
 * Builds the background workers that take dependencies, from Koin.
 *
 * The sibling of the phone's `AppWorkerFactory` and the TV's
 * `TvWorkerFactory`; see those for why Koin's own worker factory isn't used.
 * Add a branch per worker this app schedules.
 */
class KidsWorkerFactory : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        val koin = GlobalContext.get()
        return when (workerClassName) {
            // Sends watch progress saved while the server was out of reach.
            SyncWorker::class.java.name -> SyncWorker(
                appContext = appContext,
                params = workerParameters,
                syncEngine = koin.get<SyncEngine>(),
            )
            DiagnosticsUploadWorker::class.java.name -> DiagnosticsUploadWorker(
                appContext = appContext,
                params = workerParameters,
                coordinator = koin.get<DiagnosticsCoordinator>(),
            )
            HostedDiagnosticsDeletionWorker::class.java.name -> HostedDiagnosticsDeletionWorker(
                appContext = appContext,
                params = workerParameters,
                reports = koin.get<PendingReportStore>(),
                deleter = koin.get<HostedDiagnosticsReportDeleter>(),
            )
            else -> {
                Log.w(TAG, "No factory match for $workerClassName")
                null
            }
        }
    }

    private companion object {
        const val TAG = "KidsWorkerFactory"
    }
}
