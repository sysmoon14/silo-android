package org.siloserver.silo.kids.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.siloserver.silo.common.player.AudiobookPlayerViewModel
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.ui.components.LocalTabletControls
import org.siloserver.silo.kids.data.KidsExtra
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.ui.browse.ItemRoutes
import org.siloserver.silo.kids.ui.browse.RowScreen
import org.siloserver.silo.kids.ui.browse.RowViewModel
import org.siloserver.silo.kids.ui.browse.SearchScreen
import org.siloserver.silo.kids.ui.grownups.DownloadsScreen
import org.siloserver.silo.kids.ui.grownups.GrownUpsScreen
import org.siloserver.silo.kids.ui.home.HomeRoutes
import org.siloserver.silo.kids.ui.home.HomeScreen
import org.siloserver.silo.kids.ui.info.InfoScreen
import org.siloserver.silo.kids.ui.info.InfoViewModel
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.ui.player.PlayerScreen
import org.siloserver.silo.kids.ui.player.PlayerViewModel
import org.siloserver.silo.kids.ui.setup.ChoosePinScreen
import org.siloserver.silo.kids.ui.setup.FindServerScreen
import org.siloserver.silo.kids.ui.setup.HowMuchScreen
import org.siloserver.silo.kids.ui.setup.LockTabletScreen
import org.siloserver.silo.kids.ui.setup.PickChildScreen
import org.siloserver.silo.kids.ui.setup.SignInScreen
import org.siloserver.silo.kids.ui.show.ShowScreen
import org.siloserver.silo.kids.ui.show.ShowViewModel
import org.siloserver.silo.kids.ui.story.StoryScreen
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.repository.ProfileVerificationRecovery

/** Every screen the app has. */
object KidsRoute {
    const val FIND_SERVER = "setup/server"
    const val SIGN_IN = "setup/sign-in"
    const val PICK_CHILD = "setup/child"
    const val SETUP_PIN = "setup/pin"
    const val SETUP_HOW_MUCH = "setup/how-much"
    const val SETUP_LOCK = "setup/lock"
    const val HOME = "home"
    const val GROWN_UPS = "grown-ups"
    const val DOWNLOADS = "grown-ups/downloads"
    const val SEARCH = "search"
    const val ROW = "row/{${RowViewModel.ARG_KEY}}?${RowViewModel.ARG_PAGE}={${RowViewModel.ARG_PAGE}}" +
        "&${RowViewModel.ARG_TITLE}={${RowViewModel.ARG_TITLE}}"

    private const val LIBRARY = "libraryId"
    const val SHOW = "show/{${ShowViewModel.ARG_SERIES}}?$LIBRARY={$LIBRARY}"
    const val STORY = "story/{contentId}?$LIBRARY={$LIBRARY}"
    const val INFO = "info/{${InfoViewModel.ARG_CONTENT}}?${InfoViewModel.ARG_KIND}={${InfoViewModel.ARG_KIND}}" +
        "&$LIBRARY={$LIBRARY}"
    const val PLAYER = "player/{${PlayerViewModel.ARG_CONTENT}}" +
        "?${PlayerViewModel.ARG_APPROVED}={${PlayerViewModel.ARG_APPROVED}}" +
        "&${PlayerViewModel.ARG_AUDIO}={${PlayerViewModel.ARG_AUDIO}}" +
        "&${PlayerViewModel.ARG_FROM_START}={${PlayerViewModel.ARG_FROM_START}}"

    fun show(seriesId: String, libraryId: Int?): String =
        "show/${Uri.encode(seriesId)}" + libraryId?.let { "?$LIBRARY=$it" }.orEmpty()

    fun story(contentId: String, libraryId: Int?): String =
        "story/${Uri.encode(contentId)}" + libraryId?.let { "?$LIBRARY=$it" }.orEmpty()

    fun info(contentId: String, kind: ItemKind, libraryId: Int?): String =
        "info/${Uri.encode(contentId)}?${InfoViewModel.ARG_KIND}=${kind.name}" + libraryId?.let { "&$LIBRARY=$it" }.orEmpty()

    fun row(key: String, page: KidsPage, title: String?): String =
        "row/${Uri.encode(key)}?${RowViewModel.ARG_PAGE}=${page.name}" +
            title?.let { "&${RowViewModel.ARG_TITLE}=${Uri.encode(it)}" }.orEmpty()

    fun player(contentId: String, approved: Boolean = false, audio: Boolean = false, fromStart: Boolean = false): String =
        "player/${Uri.encode(contentId)}?${PlayerViewModel.ARG_APPROVED}=$approved&${PlayerViewModel.ARG_AUDIO}=$audio" +
            "&${PlayerViewModel.ARG_FROM_START}=$fromStart"

    /** The child's own screens: where the tablet should be held in the app. */
    fun isChildSide(route: String?): Boolean =
        route == HOME || route == SHOW || route == STORY || route == PLAYER || route == SEARCH || route == ROW ||
            route == INFO
}

/**
 * The app's screens.
 *
 * Set-up steps replace one another rather than stacking: a tablet that is
 * half set up has one place to be, and Back must never walk a child out of
 * Home into set-up. From Home the child's screens stack in the ordinary way,
 * and the grown-ups' pages open only from behind the PIN.
 */
@Composable
fun KidsNavigation(startDestination: String, navController: NavHostController = rememberNavController()) {
    val settings: KidsSettingsStore = koinInject()
    val tokenManager: TokenManager = koinInject()
    val profileRecovery: ProfileVerificationRecovery = koinInject()
    val controls = LocalTabletControls.current
    val rowCache: KidsRowCache = koinInject()

    // The server ended the sign-in, or stopped accepting the profile: back to that step.
    LaunchedEffect(tokenManager) {
        tokenManager.sessionExpired.collect { navController.replaceWith(KidsRoute.SIGN_IN) }
    }
    LaunchedEffect(profileRecovery) {
        profileRecovery.profileCleared.collect { navController.replaceWith(KidsRoute.PICK_CHILD) }
    }

    // Hold the tablet in the app when it is handed to the child: on opening
    // at Home, and on coming back to Home from set-up or the grown-ups' pages.
    // Not on every screen change, so a grown-up who unpins it isn't asked again
    // at each tap.
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var wasChildSide by remember { mutableStateOf(false) }
    LaunchedEffect(route) {
        val childSide = KidsRoute.isChildSide(route)
        if (route == KidsRoute.HOME && !wasChildSide && settings.settings.value.pinApp) controls.setPinned(true)
        if (route != null) wasChildSide = childSide
    }

    // What a tap on a show, film, episode, story or song opens, from any of the child's screens.
    val itemRoutes = remember(navController) {
        ItemRoutes(
            onShow = { id, library -> navController.navigate(KidsRoute.show(id, library)) },
            onInfo = { item ->
                rowCache.keep(item)
                navController.navigate(KidsRoute.info(item.id, item.kind, item.libraryId))
            },
            onWatch = { id, approved, fromStart ->
                navController.navigate(KidsRoute.player(id, approved = approved, fromStart = fromStart))
            },
            onStory = { id, library -> navController.navigate(KidsRoute.story(id, library)) },
            onSong = { id -> navController.navigate(KidsRoute.player(id, audio = true)) },
        )
    }
    // From the goodnight screen anywhere: to the grown-ups' pages, with Home underneath.
    val toGrownUps = { navController.navigate(KidsRoute.GROWN_UPS) { popUpTo(KidsRoute.HOME) } }

    NavHost(navController = navController, startDestination = startDestination) {
        setUp(navController, settings)
        composable(KidsRoute.HOME) {
            // Home is the root for the child: Back does nothing here.
            BackHandler {}
            HomeScreen(
                viewModel = koinViewModel(),
                routes = HomeRoutes(
                    items = itemRoutes,
                    onRow = { row, page -> navController.navigate(KidsRoute.row(row.key, page, row.title)) },
                    onSearch = { navController.navigate(KidsRoute.SEARCH) },
                    onGrownUps = { navController.navigate(KidsRoute.GROWN_UPS) },
                ),
            )
        }
        composable(
            KidsRoute.ROW,
            arguments = listOf(optional(RowViewModel.ARG_PAGE), optional(RowViewModel.ARG_TITLE)),
        ) {
            RowScreen(
                viewModel = koinViewModel(),
                routes = itemRoutes,
                onBack = { navController.popBackStack() },
                onGrownUps = toGrownUps,
            )
        }
        composable(KidsRoute.SEARCH) {
            SearchScreen(
                viewModel = koinViewModel(),
                routes = itemRoutes,
                onBack = { navController.popBackStack() },
                onGrownUps = toGrownUps,
            )
        }
        composable(
            KidsRoute.INFO,
            arguments = listOf(optional(InfoViewModel.ARG_KIND), optional("libraryId")),
        ) {
            InfoScreen(
                viewModel = koinViewModel(),
                routes = itemRoutes,
                onBack = { navController.popBackStack() },
                onGrownUps = toGrownUps,
            )
        }
        composable(KidsRoute.SHOW, arguments = listOf(optional("libraryId"))) {
            ShowScreen(
                viewModel = koinViewModel(),
                onBack = { navController.popBackStack() },
                onPlay = { id -> navController.navigate(KidsRoute.player(id)) },
            )
        }
        composable(
            KidsRoute.PLAYER,
            arguments = listOf(
                optional(PlayerViewModel.ARG_APPROVED),
                optional(PlayerViewModel.ARG_AUDIO),
                optional(PlayerViewModel.ARG_FROM_START),
            ),
        ) {
            PlayerScreen(
                viewModel = koinViewModel(),
                onExit = { navController.popBackStack() },
                onGrownUps = toGrownUps,
                onQuickOnes = {
                    navController.navigate(KidsRoute.row(KidsExtra.Quick.key, KidsPage.Home, title = null)) {
                        popUpTo(KidsRoute.PLAYER) { inclusive = true }
                    }
                },
            )
        }
        composable(KidsRoute.STORY, arguments = listOf(optional("libraryId"))) {
            StoryScreen(viewModel = koinViewModel<AudiobookPlayerViewModel>(), onBack = { navController.popBackStack() })
        }
        composable(KidsRoute.GROWN_UPS) {
            GrownUpsScreen(
                viewModel = koinViewModel(),
                onBack = { navController.popBackStack(KidsRoute.HOME, inclusive = false) },
                onSignedOut = { navController.replaceWith(KidsRoute.SIGN_IN) },
                onChangeChild = { navController.replaceWith(KidsRoute.PICK_CHILD) },
                onOpenDownloads = { navController.navigate(KidsRoute.DOWNLOADS) },
            )
        }
        composable(KidsRoute.DOWNLOADS) {
            DownloadsScreen(viewModel = koinViewModel(), onBack = { navController.popBackStack() })
        }
    }
}

/** Set-up: server, sign-in, child, then the three things a grown-up chooses before handing over. */
private fun NavGraphBuilder.setUp(navController: NavHostController, settings: KidsSettingsStore) {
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
            onDone = {
                // Changing the child later keeps the PIN and limits already chosen.
                val next = if (settings.settings.value.setupComplete) KidsRoute.HOME else KidsRoute.SETUP_PIN
                navController.replaceWith(next)
            },
        )
    }
    composable(KidsRoute.SETUP_PIN) {
        ChoosePinScreen(settings = settings, onDone = { navController.replaceWith(KidsRoute.SETUP_HOW_MUCH) })
    }
    composable(KidsRoute.SETUP_HOW_MUCH) {
        HowMuchScreen(settings = settings, onNext = { navController.replaceWith(KidsRoute.SETUP_LOCK) })
    }
    composable(KidsRoute.SETUP_LOCK) {
        LockTabletScreen(settings = settings, onHandOver = { navController.replaceWith(KidsRoute.HOME) })
    }
}

private fun optional(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

private fun NavHostController.replaceWith(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
