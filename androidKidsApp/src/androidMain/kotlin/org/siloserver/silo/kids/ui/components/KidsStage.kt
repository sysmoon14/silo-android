package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.siloserver.silo.kids.ui.theme.KidsColors

/** The width every screen is drawn for, in stage units. */
const val STAGE_WIDTH = 1280f

/**
 * Draws [content] as if every tablet were 1280 units wide.
 *
 * The screens are laid out like a stage, not a page: a few big things in fixed
 * places, the same on an 8-inch tablet as on a 12-inch one. Scaling the
 * density by the real width keeps those proportions without a layout per
 * size. Heights still differ (a 16:9 tablet shows about 720 units, a 4:3 one
 * about 960), so screens must flex vertically. The system font-size setting
 * is not applied: text is sized with the rest of the stage.
 */
@Composable
fun KidsStage(
    modifier: Modifier = Modifier,
    background: Color = KidsColors.Ground,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(background)) {
        val widthPx = constraints.maxWidth.toFloat()
        val stage = Density(density = widthPx / STAGE_WIDTH, fontScale = 1f)
        CompositionLocalProvider(LocalDensity provides stage) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
