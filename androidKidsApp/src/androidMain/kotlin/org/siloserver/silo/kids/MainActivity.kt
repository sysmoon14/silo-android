package org.siloserver.silo.kids

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import org.koin.android.ext.android.inject
import org.siloserver.silo.kids.ui.components.KidsLogo
import org.siloserver.silo.kids.ui.components.KidsStage
import org.siloserver.silo.kids.ui.navigation.KidsNavigation
import org.siloserver.silo.kids.ui.navigation.StartDestinationResolver
import org.siloserver.silo.kids.ui.theme.KidsTheme

class MainActivity : ComponentActivity() {
    private val startDestination: StartDestinationResolver by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KidsTheme {
                KidsStage {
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

/** The mark on the cobalt ground while the start screen is worked out. */
@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { KidsLogo() }
}
