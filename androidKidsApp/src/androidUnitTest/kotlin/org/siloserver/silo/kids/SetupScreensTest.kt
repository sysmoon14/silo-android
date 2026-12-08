package org.siloserver.silo.kids

import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.siloserver.silo.common.discovery.DiscoveredServer
import org.siloserver.silo.kids.ui.components.KidsStage
import org.siloserver.silo.kids.ui.home.HomeContent
import org.siloserver.silo.kids.ui.home.HomeUiState
import org.siloserver.silo.kids.ui.setup.FindServerContent
import org.siloserver.silo.kids.ui.setup.FindServerError
import org.siloserver.silo.kids.ui.setup.FindServerUiState
import org.siloserver.silo.kids.ui.setup.PickChildContent
import org.siloserver.silo.kids.ui.setup.PickChildUiState
import org.siloserver.silo.kids.ui.setup.SignInCode
import org.siloserver.silo.kids.ui.setup.SignInContent
import org.siloserver.silo.kids.ui.setup.SignInStatus
import org.siloserver.silo.kids.ui.setup.SignInUiState
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsTheme
import org.siloserver.silo.kids.ui.theme.KidsType
import org.siloserver.silo.model.profile.Profile
import java.io.File
import kotlin.test.assertEquals

/**
 * Draws each set-up screen in the states a family will meet and checks the
 * things they must be able to see and press. Each drawing is also saved under
 * `build/screens/`, to look at or attach as evidence of a visible change.
 *
 * Drawn on a 10-inch tablet's screen: 1280x800dp, landscape.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w1280dp-h800dp-land-xhdpi")
class SetupScreensTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun findServer_listsServersFoundOnTheNetwork() {
        var picked: DiscoveredServer? = null
        show {
            FindServerContent(
                state = FindServerUiState(found = listOf(HOME_SERVER)),
                onAddressChanged = {},
                onConnectTyped = {},
                onConnectFound = { picked = it },
                onCleartextApproved = {},
                onCleartextDeclined = {},
            )
        }
        composeRule.onNodeWithText("Connect").assertIsNotEnabled()
        composeRule.onNodeWithText(HOME_SERVER.name).assertIsDisplayed().performClick()
        assertEquals(HOME_SERVER, picked)
        save("1a-find-server")
    }

    @Test
    fun findServer_asksBeforeUsingPlainHttp() {
        show {
            FindServerContent(
                state = FindServerUiState(address = "192.168.1.20:8090", pendingCleartextOrigin = "http://192.168.1.20:8090"),
                onAddressChanged = {},
                onConnectTyped = {},
                onConnectFound = {},
                onCleartextApproved = {},
                onCleartextDeclined = {},
            )
        }
        composeRule.onNodeWithText("Connect anyway").assertIsDisplayed()
        save("1a-find-server-plain-http")
    }

    @Test
    fun findServer_saysWhenNothingAnswers() {
        show {
            FindServerContent(
                state = FindServerUiState(address = "silo.example.com", error = FindServerError.NotReachable),
                onAddressChanged = {},
                onConnectTyped = {},
                onConnectFound = {},
                onCleartextApproved = {},
                onCleartextDeclined = {},
            )
        }
        composeRule.onNodeWithText("No Silo server answered at that address. Check it and try again.").assertIsDisplayed()
        save("1a-find-server-error")
    }

    @Test
    fun signIn_showsTheCodeToScanOrType() {
        show { SignIn(SignInUiState(serverName = "Home", code = CODE, status = SignInStatus.Waiting)) }
        composeRule.onNodeWithText("4821 7730").assertIsDisplayed()
        composeRule.onNodeWithText("Use a password instead").assertIsEnabled()
        save("1b-sign-in-code")
    }

    @Test
    fun signIn_offersANewCodeWhenTheOldOneTimedOut() {
        show { SignIn(SignInUiState(serverName = "Home", status = SignInStatus.Paused)) }
        composeRule.onNodeWithText("Show a new code").assertIsDisplayed()
        save("1b-sign-in-timed-out")
    }

    @Test
    fun signIn_passwordFormSaysWhatWentWrong() {
        show {
            SignIn(
                SignInUiState(
                    serverName = "Home",
                    showPasswordForm = true,
                    username = "sam",
                    password = "hunter2",
                    passwordError = org.siloserver.silo.kids.ui.setup.PasswordError.InvalidCredentials,
                ),
            )
        }
        composeRule.onNodeWithText("That username or password isn't right.").assertIsDisplayed()
        save("1b-sign-in-password")
    }

    @Test
    fun pickChild_showsTheChosenProfilesLimits() {
        show { PickChild(PickChildUiState(loading = false, children = listOf(MILA, THEO), selectedId = MILA.id, libraryNames = LIBRARIES)) }
        composeRule.onNodeWithText("Up to PG").assertIsDisplayed()
        composeRule.onNodeWithText("Kids TV, Kids Films").assertIsDisplayed()
        composeRule.onNodeWithText("Next").assertIsEnabled()
        save("2-pick-child")
    }

    @Test
    fun pickChild_nextWaitsForAChoice() {
        show { PickChild(PickChildUiState(loading = false, children = listOf(MILA, THEO))) }
        composeRule.onNodeWithText("Next").assertIsNotEnabled()
    }

    @Test
    fun pickChild_explainsHowToMakeAChildProfile() {
        show { PickChild(PickChildUiState(loading = false, others = listOf(GROWN_UP))) }
        composeRule.onNodeWithText("No child profiles yet").assertIsDisplayed()
        composeRule.onNodeWithText("Show other profiles").assertIsDisplayed()
        save("2-pick-child-none")
    }

    @Test
    fun pickChild_asksForAProfilesPin() {
        show { PickChild(PickChildUiState(loading = false, children = listOf(MILA, THEO), selectedId = THEO.id, pinFor = THEO)) }
        composeRule.onNodeWithText("Enter the PIN for Theo").assertIsDisplayed()
        save("2-pick-child-pin")
    }

    @Test
    fun home_greetsTheChild() {
        show { HomeContent(state = HomeUiState(childName = "Mila"), onSignOut = {}) }
        composeRule.onNodeWithText("Hello, Mila!").assertIsDisplayed()
        save("3-home-placeholder")
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent { KidsTheme { KidsStage { content() } } }
        composeRule.waitForIdle()
    }

    @Composable
    private fun SignIn(state: SignInUiState) {
        SignInContent(
            state = state,
            onNewCode = {},
            onShowPasswordForm = {},
            onUsernameChanged = {},
            onPasswordChanged = {},
            onPasswordSignIn = {},
            onChangeServer = {},
        )
    }

    @Composable
    private fun PickChild(state: PickChildUiState) {
        PickChildContent(
            state = state,
            onSelect = {},
            onShowOthers = {},
            onReload = {},
            onConfirm = {},
            onPinEntered = {},
            onPinDismissed = {},
            // The real avatar loads from a server; an initial stands in here.
            avatar = { profile ->
                Box(
                    Modifier.size(132.dp).clip(CircleShape).background(KidsColors.Avatars[profile.name.length % KidsColors.Avatars.size]),
                    contentAlignment = Alignment.Center,
                ) { Text(profile.name.take(1), style = KidsType.Title, color = KidsColors.Ground) }
            },
        )
    }

    /**
     * Copies the window's pixels. Compose's own `captureToImage` waits for a
     * redraw that Robolectric never delivers, so this asks for the copy itself.
     */
    private fun save(name: String) {
        composeRule.waitForIdle()
        val window = composeRule.activity.window
        val bitmap = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        var result = PixelCopy.ERROR_UNKNOWN
        PixelCopy.request(window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(PixelCopy.SUCCESS, result, "Could not copy the screen for $name")
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        val HOME_SERVER = DiscoveredServer(serverId = "home", name = "Home", url = "http://192.168.1.20:8090")
        val CODE = SignInCode(
            userCode = "4821 7730",
            qrContent = "https://silo.example.com/activate?code=48217730",
            activateText = "silo.example.com/activate",
        )
        val MILA = Profile(
            id = "p1", name = "Mila", isChild = true, maxContentRating = "PG",
            libraryRestrictionsEnabled = true, allowedLibraryIds = listOf(3, 4),
        )
        val THEO = Profile(id = "p2", name = "Theo", isChild = true, hasPin = true, maxContentRating = "G")
        val GROWN_UP = Profile(id = "p0", name = "Sam", isPrimary = true)
        val LIBRARIES = mapOf(3 to "Kids TV", 4 to "Kids Films")
    }
}
