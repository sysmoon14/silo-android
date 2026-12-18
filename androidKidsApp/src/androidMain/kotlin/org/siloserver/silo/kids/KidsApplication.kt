package org.siloserver.silo.kids

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import org.siloserver.silo.common.downloads.DownloadWorker
import android.app.Application
import android.util.Log
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.siloserver.silo.common.di.playerInfraModule
import org.siloserver.silo.common.di.playerModule
import org.siloserver.silo.common.di.watchPartyModule
import org.siloserver.silo.common.diagnostics.DiagnosticsCoordinator
import org.siloserver.silo.common.diagnostics.DiagnosticsStartup
import org.siloserver.silo.common.diagnostics.diagnosticsModule
import org.siloserver.silo.common.images.buildSiloImageLoader
import org.siloserver.silo.common.ui.marquee.marqueeModule
import org.siloserver.silo.di.sharedModules
import org.siloserver.silo.kids.di.kidsModule
import org.siloserver.silo.kids.work.KidsWorkerFactory

/**
 * Everything the app's dependency graph is built from: the shared Silo
 * modules in the order the phone and TV apps load them, with this app's own
 * in the place theirs take. Named so a test can build the same graph.
 */
fun kidsKoinModules(): List<Module> =
    sharedModules() + playerModule + playerInfraModule + marqueeModule + watchPartyModule +
        kidsModule + diagnosticsModule

/**
 * Starts the shared Silo modules with this app's own on top, then the same
 * background helpers the phone and TV apps start. Each helper is guarded:
 * none of them may stop the app from opening.
 *
 * Crash capture and the diagnostics coordinator start as they do on the
 * phone. Nothing is recorded or sent until a grown-up switches crash reports
 * on (see KidsCrashReports), and then reports go only to the family's server.
 */
class KidsApplication : Application(), Configuration.Provider, SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        // Before Koin, so a crash while the app starts is caught too.
        DiagnosticsStartup.installCrashCapture(this)
        val koin = startKoin {
            androidContext(this@KidsApplication)
            modules(kidsKoinModules())
        }.koin
        DiagnosticsStartup.startCoordinator { koin.get<DiagnosticsCoordinator>() }

        // Account-scoped local data: purge what belongs to signed-out accounts.
        guarded("account local data") {
            org.siloserver.silo.common.store.AccountLocalData(
                context = this,
                registry = koin.get(),
                launchPreferences = koin.get(),
            ).start()
        }
        guarded("image capabilities") {
            koin.get<org.siloserver.silo.repository.ImageCapabilitiesSession>()
                .start(CoroutineScope(SupervisorJob() + Dispatchers.IO))
        }
        // Clears a profile whose PIN proof the server stopped accepting.
        guarded("profile verification recovery") {
            koin.get<org.siloserver.silo.repository.ProfileVerificationRecovery>()
        }
        // WorkManager's own initialiser is removed in the manifest so that this
        // factory, which can build workers that take dependencies, is the one used.
        guarded("work manager") { WorkManager.initialize(this, workManagerConfiguration) }
        // Use the server's local address when the tablet is at home.
        guarded("local route") {
            org.siloserver.silo.common.network.LocalRouteStarter.create(
                context = this,
                registry = koin.get(),
                tokenManager = koin.get(),
            ).start(ProcessLifecycleOwner.get().lifecycle)
        }
        // Send watch progress saved while the server was out of reach.
        guarded("outbox sync") {
            org.siloserver.silo.common.data.sync.OutboxSyncStarter(context = this, registry = koin.get()).start()
        }
        startAfterKoin(koin)
        startDownloads(koin)
    }

    /** What saving for a trip needs before the first download: its notification, and tidying after sign-outs. */
    private fun startDownloads(koin: Koin) {
        guarded("downloads channel") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    DownloadWorker.NOTIFICATION_CHANNEL_ID,
                    getString(R.string.tablet_downloads),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) }
                getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            }
        }
        // Removes files saved under a server this tablet has since left.
        guarded("orphaned downloads") {
            org.siloserver.silo.common.downloads.installOrphanedServerDataPurge(
                context = this,
                registry = koin.get(),
                database = koin.get(),
                storage = koin.get(),
                legacyImporter = koin.getOrNull(),
            )
        }
    }

    /** Helpers that only matter once something is playing; kept apart so playback's own set stays readable. */
    private fun startAfterKoin(koin: Koin) {
        // Measures the connection for the player's automatic quality.
        guarded("bandwidth probe") {
            koin.get<org.siloserver.silo.common.player.probe.BandwidthProbeScheduler>()
                .start(ProcessLifecycleOwner.get().lifecycle, phoneOrTablet = true)
        }
        guarded("route event replay") {
            org.siloserver.silo.common.player.RouteEventReplayStarter(
                registry = koin.get(),
                playback = koin.get(),
            ).start()
        }
    }

    private inline fun guarded(what: String, block: () -> Unit) {
        runCatching(block).onFailure {
            // Class name only: an exception chain can carry server or account data.
            Log.w(TAG, "Start-up helper failed ($what): ${it::class.simpleName}")
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(KidsWorkerFactory()).build()

    /** The same image loading as the phone and TV apps. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = buildSiloImageLoader(context, cacheDir)

    private companion object {
        const val TAG = "KidsApplication"
    }
}
