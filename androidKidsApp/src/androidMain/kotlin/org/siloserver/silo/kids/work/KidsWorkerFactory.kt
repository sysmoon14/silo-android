package org.siloserver.silo.kids.work

import io.ktor.client.HttpClient
import org.siloserver.silo.common.downloads.DownloadHttp
import org.siloserver.silo.common.downloads.DownloadMetadataStore
import org.siloserver.silo.common.downloads.mayNameDownloads
import org.siloserver.silo.common.downloads.DownloadStatusWorker
import org.siloserver.silo.common.downloads.DownloadStorage
import org.siloserver.silo.common.downloads.DownloadWorker
import org.siloserver.silo.common.downloads.OfflineSubtitleRefreshWorker
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.repository.DownloadsRepository
import org.siloserver.silo.repository.ProfileRepository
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
            // Saving for a trip: the phone app's download workers, built the same way.
            DownloadWorker::class.java.name -> DownloadWorker(
                appContext = appContext,
                params = workerParameters,
                repository = koin.get<DownloadsRepository>(),
                storage = koin.get<DownloadStorage>(),
                metadataStore = koin.get<DownloadMetadataStore>(),
                // Downloads get their own connections, as on the phone.
                httpClient = koin.get<HttpClient>(DownloadHttp),
                authorities = koin.get(),
                devices = koin.get(),
                transitions = koin.get(),
                gate = koin.get(),
                activeScope = {
                    koin.get<ServerRegistry>().activeServerId.value to koin.get<ProfileRepository>().getActiveProfileId()
                },
                activeAccount = { koin.get<ServerRegistry>().activeAccountId.value },
                settings = koin.get(),
                mayName = koin.get<ServerRegistry>()::mayNameDownloads,
            )
            DownloadStatusWorker::class.java.name -> DownloadStatusWorker(
                appContext = appContext,
                params = workerParameters,
                repository = koin.get<DownloadsRepository>(),
                authorities = koin.get(),
                devices = koin.get(),
            )
            OfflineSubtitleRefreshWorker::class.java.name -> OfflineSubtitleRefreshWorker(
                appContext = appContext,
                params = workerParameters,
                metadataStore = koin.get<DownloadMetadataStore>(),
                storage = koin.get<DownloadStorage>(),
                httpClient = koin.get<HttpClient>(),
                authorities = koin.get(),
                transitions = koin.get(),
                gate = koin.get(),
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
