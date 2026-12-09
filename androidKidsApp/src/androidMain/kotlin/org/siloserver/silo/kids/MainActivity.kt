package org.siloserver.silo.kids

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import org.koin.android.ext.android.inject
import org.siloserver.silo.common.network.ServerReachabilityMonitor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.data.WatchLedger
import org.siloserver.silo.kids.device.KidsVoice
import org.siloserver.silo.kids.device.TabletLock
import org.siloserver.silo.kids.device.VolumeCap
import org.siloserver.silo.kids.ui.components.KidsFeedback
import org.siloserver.silo.kids.ui.components.KidsLogo
import org.siloserver.silo.kids.ui.components.KidsStage
import org.siloserver.silo.kids.ui.components.LocalKidsFeedback
import org.siloserver.silo.kids.ui.components.LocalTabletControls
import org.siloserver.silo.kids.ui.components.TabletControls
import org.siloserver.silo.kids.ui.navigation.KidsNavigation
import org.siloserver.silo.kids.ui.navigation.StartDestinationResolver
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsPalettes
import org.siloserver.silo.kids.ui.theme.KidsTheme

class MainActivity : ComponentActivity() {
    private val startDestination: StartDestinationResolver by inject()
    private val feedback: KidsFeedback by inject()
    private val voice: KidsVoice by inject()
    private val volumeCap: VolumeCap by inject()
    private val ledger: WatchLedger by inject()
    private val reachability: ServerReachabilityMonitor by inject()
    private val settings: KidsSettingsStore by inject()

    /** What screens may ask of the tablet, answered by this Activity. */
    private val tabletControls = object : TabletControls {
        override fun isPinned() = TabletLock.isPinned(this@MainActivity)

        override fun setPinned(pinned: Boolean) = TabletLock.setPinned(this@MainActivity, pinned)

        override fun canBeHomeScreen() = TabletLock.canBeHomeScreen()

        override fun isHomeScreen() = TabletLock.isHomeScreen(this@MainActivity)

        override fun offerAsHomeScreen() {
            // A pinned app may not open another, Android's settings included.
            TabletLock.setPinned(this@MainActivity, false)
            TabletLock.offerAsHomeScreen(this@MainActivity)
        }

        override fun stopBeingHomeScreen() = TabletLock.stopBeingHomeScreen(this@MainActivity)

        override fun openAndroidSettings() {
            TabletLock.setPinned(this@MainActivity, false)
            TabletLock.openAndroidSettings(this@MainActivity)
        }

        override fun openOutside(intent: android.content.Intent) {
            TabletLock.setPinned(this@MainActivity, false)
            runCatching { startActivity(intent) }
        }

        override fun unpin() = TabletLock.setPinned(this@MainActivity, false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The colour a grown-up picked, from the first frame and whenever it changes.
        KidsColors.palette = KidsPalettes.of(settings.settings.value.colour)
        lifecycleScope.launch {
            settings.settings.map { it.colour }.distinctUntilChanged().collect { KidsColors.palette = KidsPalettes.of(it) }
        }
        setContent {
            KidsTheme {
                KidsStage {
                    CompositionLocalProvider(
                        LocalTabletControls provides tabletControls,
                        LocalKidsFeedback provides feedback,
                    ) {
                        // Resolved once per process; a recreated Activity restores
                        // the screen it was on instead of starting over.
                        var start by rememberSaveable { mutableStateOf<String?>(null) }
                        LaunchedEffect(Unit) {
                            if (start == null) start = startDestination.resolve(lifecycleScope)
                        }
                        val destination = start
                        if (destination == null) Splash() else KidsNavigation(startDestination = destination)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        volumeCap.start()
        // Notices a new day when the tablet wakes after midnight.
        ledger.refresh()
        runCatching { reachability.startForeground() }
    }

    override fun onStop() {
        volumeCap.stop()
        voice.hush()
        runCatching { reachability.stopForeground() }
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The whole screen is the child's: the system bars stay away until swiped in.
        if (hasFocus) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // At the grown-up's loudest volume, the up key does nothing.
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && volumeCap.atCap()) return true
        return super.onKeyDown(keyCode, event)
    }
}

/** The mark on the cobalt ground while the start screen is worked out. */
@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { KidsLogo() }
}
