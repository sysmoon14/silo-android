package org.siloserver.silo.kids.ui.limits

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.limits.StopReason
import org.siloserver.silo.kids.ui.components.HoldToOpen
import org.siloserver.silo.kids.ui.components.RoundButton
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/**
 * The goodnight screen: watching is over for today. Nothing here starts
 * anything; the only way on is a grown-up holding the padlock.
 */
@Composable
fun TimesUpContent(
    reason: StopReason,
    onGrownUps: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shown in the player, where the child needs a way back to Home. */
    onHome: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxSize().background(KidsColors.Night).systemBarsPadding()) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.Bedtime,
                contentDescription = null,
                tint = KidsColors.Yellow,
                modifier = Modifier.size(150.dp),
            )
            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(R.string.times_up_title),
                style = KidsType.Title,
                color = KidsColors.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(
                    if (reason == StopReason.Bedtime) R.string.times_up_night else R.string.times_up_tomorrow,
                ),
                style = KidsType.Heading,
                color = KidsColors.Soft,
                textAlign = TextAlign.Center,
            )
            if (onHome != null) {
                Spacer(Modifier.height(36.dp))
                RoundButton(Icons.Rounded.Home, stringResource(R.string.player_home), onHome, size = 96.dp)
            }
        }
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.times_up_grownups), style = KidsType.Small, color = KidsColors.Muted)
            HoldToOpen(description = stringResource(R.string.gate_open), onOpened = onGrownUps)
        }
    }
}

/**
 * Something won't fit in what is left of today, but there is still time:
 * offer the short things instead of saying goodnight.
 */
@Composable
fun TooLongContent(
    onQuickOnes: () -> Unit,
    onHome: () -> Unit,
    onGrownUps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(KidsColors.Ground).systemBarsPadding()) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.HourglassBottom,
                contentDescription = null,
                tint = KidsColors.Yellow,
                modifier = Modifier.size(130.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.too_long_title),
                style = KidsType.Title,
                color = KidsColors.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.too_long_body),
                style = KidsType.Heading,
                color = KidsColors.Soft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                LabelledButton(stringResource(R.string.row_quick)) {
                    RoundButton(
                        Icons.Rounded.Bolt,
                        stringResource(R.string.row_quick),
                        onQuickOnes,
                        size = 112.dp,
                        container = KidsColors.Yellow,
                        content = KidsColors.OnYellow,
                    )
                }
                LabelledButton(stringResource(R.string.player_home)) {
                    RoundButton(Icons.Rounded.Home, stringResource(R.string.player_home), onHome, size = 112.dp)
                }
            }
        }
        HoldToOpen(
            description = stringResource(R.string.gate_open),
            onOpened = onGrownUps,
            modifier = Modifier.align(Alignment.BottomEnd).padding(28.dp),
        )
    }
}

@Composable
private fun LabelledButton(label: String, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        button()
        Text(label, style = KidsType.Label, color = KidsColors.White)
    }
}
