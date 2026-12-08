package org.siloserver.silo.kids

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.robolectric.Shadows.shadowOf
import org.siloserver.silo.kids.ui.components.KidsStage
import org.siloserver.silo.kids.ui.theme.KidsTheme
import java.io.File
import kotlin.test.assertEquals

/**
 * Draws a screen on the app's stage and saves what was drawn under
 * `build/screens/`, to look at or attach as evidence of a visible change.
 */
abstract class ScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    protected fun show(content: @Composable () -> Unit) {
        composeRule.setContent { KidsTheme { KidsStage { content() } } }
        composeRule.waitForIdle()
    }

    /**
     * Copies the window's pixels. Compose's own `captureToImage` waits for a
     * redraw that Robolectric never delivers, so this asks for the copy itself.
     */
    protected fun save(name: String) {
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
}
