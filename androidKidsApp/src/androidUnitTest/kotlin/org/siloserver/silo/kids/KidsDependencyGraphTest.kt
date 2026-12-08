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
import org.siloserver.silo.kids.ui.home.HomeViewModel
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
    }

    @Test
    fun everythingStartedAtLaunchCanBeBuilt() {
        assertNotNull(koin.get<ImageCapabilitiesSession>())
        assertNotNull(koin.get<ProfileVerificationRecovery>())
        assertNotNull(koin.get<BandwidthProbeScheduler>())
        // KidsWorkerFactory's worker.
        assertNotNull(koin.get<SyncEngine>())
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
