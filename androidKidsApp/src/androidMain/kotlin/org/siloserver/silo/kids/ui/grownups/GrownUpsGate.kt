package org.siloserver.silo.kids.ui.grownups

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.components.KidsOverlay
import org.siloserver.silo.kids.ui.components.PinPad
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/**
 * The keypad between the child's side and anything only a grown-up may do.
 * [isPin] checks the digits. After [MAX_TRIES] wrong tries the keypad rests
 * for a while, which makes guessing slow for a persistent small finger.
 */
@Composable
fun GrownUpsGate(
    isPin: (String) -> Boolean,
    onPassed: () -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.gate_title),
    subtitle: String = stringResource(R.string.gate_subtitle),
) {
    var wrongTries by remember { mutableIntStateOf(0) }
    var resting by remember { mutableStateOf(false) }
    // Changes on every wrong try so the keypad clears each time.
    var error by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(R.string.gate_wrong)
    val wrongAgain = stringResource(R.string.gate_wrong_again)
    val restingText = stringResource(R.string.gate_resting)
    val forgotten = stringResource(R.string.gate_forgotten)

    LaunchedEffect(resting) {
        if (resting) {
            delay(REST_MILLIS)
            wrongTries = 0
            error = null
            resting = false
        }
    }

    KidsOverlay(onDismiss = onDismiss, maxWidth = 460.dp) {
        PinPad(
            title = title,
            onComplete = { pin ->
                if (isPin(pin)) {
                    onPassed()
                } else {
                    wrongTries += 1
                    if (wrongTries >= MAX_TRIES) {
                        error = restingText
                        resting = true
                    } else {
                        error = if (wrongTries % 2 == 1) wrong else wrongAgain
                    }
                }
            },
            onCancel = onDismiss,
            busy = false,
            enabled = !resting,
            error = error,
            subtitle = subtitle,
        )
        if (wrongTries >= FORGOTTEN_AFTER) {
            Spacer(Modifier.height(14.dp))
            Text(forgotten, style = KidsType.Small, color = KidsColors.Muted, textAlign = TextAlign.Center)
        }
    }
}

private const val MAX_TRIES = 5
private const val FORGOTTEN_AFTER = 3
private const val REST_MILLIS = 30_000L
