package org.siloserver.silo.kids.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsLogo
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** The set-up steps, in order. */
enum class SetupStep(val labelRes: Int) {
    SignIn(R.string.setup_step_sign_in),
    Child(R.string.setup_step_child),
    Pin(R.string.setup_step_pin),
    HowMuch(R.string.setup_step_how_much),
    Lock(R.string.setup_step_lock),
}

/**
 * The frame every set-up step shares: the steps down the left, and on the
 * right a title, the step's own [content], and its buttons along the bottom.
 */
@Composable
fun SetupScaffold(
    step: SetupStep,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    bottomStart: @Composable RowScope.() -> Unit = {},
    bottomEnd: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight()
                .background(KidsColors.Rail)
                .systemBarsPadding()
                .padding(start = 44.dp, end = 24.dp, top = 52.dp, bottom = 32.dp),
        ) {
            KidsLogo()
            Spacer(Modifier.height(44.dp))
            SetupStep.entries.forEach { entry ->
                StepRow(
                    number = entry.ordinal + 1,
                    label = stringResource(entry.labelRes),
                    state = when {
                        entry.ordinal < step.ordinal -> StepState.Done
                        entry == step -> StepState.Current
                        else -> StepState.Ahead
                    },
                )
                Spacer(Modifier.height(22.dp))
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .systemBarsPadding()
                .padding(start = 64.dp, end = 64.dp, top = 52.dp, bottom = 36.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = title,
                    style = KidsType.Title,
                    color = KidsColors.White,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(text = subtitle, style = KidsType.Body, color = KidsColors.Soft)
                }
                Spacer(Modifier.height(32.dp))
                content()
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), content = bottomStart)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), content = bottomEnd)
            }
        }
    }
}

private enum class StepState { Done, Current, Ahead }

@Composable
private fun StepRow(number: Int, label: String, state: StepState) {
    val done = stringResource(R.string.setup_step_done)
    Row(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = if (state == StepState.Done) "$label, $done" else label
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    when (state) {
                        StepState.Done -> KidsColors.White
                        StepState.Current -> KidsColors.Yellow
                        StepState.Ahead -> KidsColors.Panel
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (state == StepState.Done) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = KidsColors.Ground)
            } else {
                Text(
                    text = number.toString(),
                    style = KidsType.Label,
                    color = if (state == StepState.Current) KidsColors.OnYellow else KidsColors.White,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = KidsType.Label,
            color = if (state == StepState.Ahead) KidsColors.Muted else KidsColors.White,
        )
    }
}
