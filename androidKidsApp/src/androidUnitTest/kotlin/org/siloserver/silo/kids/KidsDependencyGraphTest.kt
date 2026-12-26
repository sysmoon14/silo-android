package org.siloserver.silo.kids

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.siloserver.silo.common.downloads.DownloadHttp
import org.siloserver.silo.common.settings.PlayerSettingsStore
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.siloserver.silo.common.data.sync.SyncEngine
import org.siloserver.silo.common.player.probe.BandwidthProbeScheduler
import androidx.lifecycle.SavedStateHandle
import io.ktor.client.HttpClient
import org.koin.core.parameter.parametersOf
import org.siloserver.silo.common.downloads.DownloadMetadataStore
import org.siloserver.silo.common.downloads.OfflineMediaResolver
import org.siloserver.silo.common.player.AudiobookPlayerViewModel
import org.siloserver.silo.common.player.SiloPlayerFactory
import org.siloserver.silo.common.player.video.VideoPlaybackSessionCoordinator
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.ui.grownups.DownloadsViewModel
import org.siloserver.silo.kids.ui.grownups.GrownUpsViewModel
import org.siloserver.silo.kids.ui.browse.RowViewModel
import org.siloserver.silo.kids.ui.browse.SearchViewModel
import org.siloserver.silo.kids.ui.home.HomeViewModel
import org.siloserver.silo.kids.ui.info.InfoViewModel
import org.siloserver.silo.kids.ui.player.PlayerViewModel
import org.siloserver.silo.kids.ui.show.ShowViewModel
import org.siloserver.silo.common.diagnostics.DiagnosticsCoordinator
import org.siloserver.silo.kids.device.KidsCrashReports
import org.siloserver.silo.network.apiv2.ApiV2Gate
import org.siloserver.silo.kids.ui.navigation.KidsRoute
import org.siloserver.silo.kids.ui.navigation.StartDestinationResolver
import org.siloserver.silo.kids.ui.setup.FindServerViewModel
import org.siloserver.silo.kids.ui.setup.PickChildViewModel
import org.siloserver.silo.kids.ui.setup.SignInViewModel
import org.siloserver.silo.repository.ImageCapabilitiesSession
import org.siloserver.silo.repository.ProfileVerificationRecovery
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Builds the app's real dependency graph and asks it for everything the app
 * asks it for.
 *
 * The graph is mostly the shared Silo modules, which this app does not own: a
 * shared class gaining a dependency this app's module doesn't supply compiles
 * fine and then crashes on the tablet. This test is where that shows up
 * instead. The one substitution is the encrypted preferences file, which needs
 * the Android Keystore that a JVM test doesn't have.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class KidsDependencyGraphTest {
    private lateinit var koin: Koin

    @Before
    fun startGraph() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val plainPrefs = module {
            single<SharedPreferences> { context.getSharedPreferences("graph_test", Context.MODE_PRIVATE) }
        }
        koin = startKoin {
            androidContext(context)
            modules(kidsKoinModules() + plainPrefs)
        }.koin
    }

    @After
    fun stopGraph() = stopKoin()

    @Test
    fun everyScreenCanBeBuilt() {
        assertNotNull(koin.get<FindServerViewModel>())
        assertNotNull(koin.get<SignInViewModel>())
        assertNotNull(koin.get<PickChildViewModel>())
        assertNotNull(koin.get<HomeViewModel>())
        assertNotNull(koin.get<GrownUpsViewModel>())
        assertNotNull(koin.get<DownloadsViewModel>())
        assertNotNull(koin.get<SearchViewModel>())
        assertNotNull(koin.get<RowViewModel> { parametersOf(SavedStateHandle(mapOf("key" to "kids:Quick", "page" to "Home"))) })
        assertNotNull(koin.get<InfoViewModel> { parametersOf(SavedStateHandle(mapOf("contentId" to "f1", "kind" to "Film"))) })
        // These three read their arguments from the route they are opened on.
        val episode = parametersOf(SavedStateHandle(mapOf("contentId" to "e1", "seriesId" to "s1")))
        assertNotNull(koin.get<ShowViewModel> { episode })
        assertNotNull(koin.get<PlayerViewModel> { episode })
        assertNotNull(koin.get<AudiobookPlayerViewModel> { episode })
    }

    @Test
    fun thePlayerAndDownloadsCanBeBuilt() {
        // The playback service asks for this the moment it is created.
        assertNotNull(koin.get<SiloPlayerFactory>())
        assertNotNull(koin.get<VideoPlaybackSessionCoordinator>())
        assertNotNull(koin.get<OfflineMediaResolver>())
        assertNotNull(koin.get<KidsDownloads>())
        // What KidsWorkerFactory hands the download workers.
        assertNotNull(koin.get<DownloadMetadataStore>())
        assertNotNull(koin.get<HttpClient>())
        assertNotNull(koin.get<HttpClient>(DownloadHttp))
        assertNotNull(koin.get<PlayerSettingsStore>())
        assertNotNull(koin.get<ApiV2Gate>())
    }

    @Test
    fun everythingStartedAtLaunchCanBeBuilt() {
        assertNotNull(koin.get<ImageCapabilitiesSession>())
        assertNotNull(koin.get<ProfileVerificationRecovery>())
        assertNotNull(koin.get<BandwidthProbeScheduler>())
        // KidsWorkerFactory's worker.
        assertNotNull(koin.get<SyncEngine>())
        // Started at launch for crash reports, and what the Grown-ups switch uses.
        assertNotNull(koin.get<DiagnosticsCoordinator>())
        assertNotNull(koin.get<KidsCrashReports>())
    }

    @Test
    fun aNewTabletOpensOnFindingTheServer() {
        val background = CoroutineScope(SupervisorJob())
        try {
            val start = runBlocking { koin.get<StartDestinationResolver>().resolve(background) }
            assertEquals(KidsRoute.FIND_SERVER, start)
        } finally {
            background.cancel()
        }
    }
}
