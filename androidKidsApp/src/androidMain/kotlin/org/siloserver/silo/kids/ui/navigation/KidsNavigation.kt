package org.siloserver.silo.kids.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.koin.compose.viewmodel.koinViewModel
import org.siloserver.silo.kids.ui.home.HomeScreen
import org.siloserver.silo.kids.ui.setup.FindServerScreen
import org.siloserver.silo.kids.ui.setup.PickChildScreen
import org.siloserver.silo.kids.ui.setup.SignInScreen

/** Every screen the app has. */
object KidsRoute {
    const val FIND_SERVER = "setup/server"
    const val SIGN_IN = "setup/sign-in"
    const val PICK_CHILD = "setup/child"
    const val HOME = "home"
}

/**
 * The app's screens. Each step replaces the one before it rather than
 * stacking on it: a tablet that is half set up has one place to be, and Back
 * must never walk a child out of Home into set-up.
 */
@Composable
fun KidsNavigation(startDestination: String, navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = startDestination) {
        composable(KidsRoute.FIND_SERVER) {
            FindServerScreen(
                viewModel = koinViewModel(),
                onConnected = { navController.replaceWith(KidsRoute.SIGN_IN) },
            )
        }
        composable(KidsRoute.SIGN_IN) {
            SignInScreen(
                viewModel = koinViewModel(),
                onSignedIn = { navController.replaceWith(KidsRoute.PICK_CHILD) },
                onChangeServer = { navController.replaceWith(KidsRoute.FIND_SERVER) },
            )
        }
        composable(KidsRoute.PICK_CHILD) {
            PickChildScreen(
                viewModel = koinViewModel(),
                onDone = { navController.replaceWith(KidsRoute.HOME) },
            )
        }
        composable(KidsRoute.HOME) {
            // Home is the root for the child: Back does nothing here.
            BackHandler {}
            HomeScreen(
                viewModel = koinViewModel(),
                onSignedOut = { navController.replaceWith(KidsRoute.SIGN_IN) },
            )
        }
    }
}

private fun NavHostController.replaceWith(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
