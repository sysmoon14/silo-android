package org.siloserver.silo.kids.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.siloserver.silo.kids.ui.theme.KidsColors

/** How long the padlock must be held before it opens. */
const val HOLD_TO_OPEN_MILLIS = 3000

/**
 * The grown-ups' padlock. It opens only after a three-second hold, shown as a
 * ring filling round it, so a stray tap from a small hand does nothing.
 *
 * A screen reader's activate gesture opens it directly: holding a finger still
 * is not something every grown-up can do, and the PIN still stands behind it.
 */
@Composable
fun HoldToOpen(
    description: String,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 60.dp,
    tint: Color = KidsColors.Muted,
    holdMillis: Int = HOLD_TO_OPEN_MILLIS,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val opened by rememberUpdatedState(onOpened)

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick {
                    opened()
                    true
                }
            }
            .pointerInput(holdMillis) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val hold = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        opened()
                    }
                    waitForUpOrCancellation()
                    hold.cancel()
                    scope.launch { progress.snapTo(0f) }
                }
            }
            .drawBehind {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(
                    color = tint.copy(alpha = 0.7f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
                )
                if (progress.value > 0f) {
                    drawArc(
                        color = KidsColors.Yellow,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke * 1.6f, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.4f))
    }
}
