package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

const val PIN_LENGTH = 4

/**
 * A four-digit PIN pad. [onComplete] is called with the PIN once the fourth
 * digit is in. When [error] arrives the digits clear, ready for another try.
 */
@Composable
fun PinPad(
    title: String,
    onComplete: (String) -> Unit,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    error: String? = null,
    /** False while the keys must not be pressed, without showing a spinner. */
    enabled: Boolean = true,
    subtitle: String? = null,
) {
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(error) { if (error != null) pin = "" }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = KidsType.Heading, color = KidsColors.White, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = KidsType.Small, color = KidsColors.Soft, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        val progress = stringResource(R.string.pin_progress, pin.length, PIN_LENGTH)
        Row(
            modifier = Modifier.semantics { contentDescription = progress },
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            repeat(PIN_LENGTH) { index ->
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (index < pin.length) KidsColors.Yellow else KidsColors.Indigo),
                )
            }
        }
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(26.dp), color = KidsColors.Yellow, strokeWidth = 3.dp)
                error != null -> Text(error, style = KidsType.Small, color = KidsColors.Yellow, textAlign = TextAlign.Center)
            }
        }
        val rows = listOf("123", "456", "789")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { digit ->
                        PinKey(enabled = !busy && enabled, onClick = {
                            if (pin.length < PIN_LENGTH) {
                                pin += digit
                                if (pin.length == PIN_LENGTH) onComplete(pin)
                            }
                        }) { Text(digit.toString(), style = KidsType.Heading, color = KidsColors.White) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.size(76.dp))
                PinKey(enabled = !busy && enabled, onClick = {
                    if (pin.length < PIN_LENGTH) {
                        pin += '0'
                        if (pin.length == PIN_LENGTH) onComplete(pin)
                    }
                }) { Text("0", style = KidsType.Heading, color = KidsColors.White) }
                val delete = stringResource(R.string.pin_delete)
                PinKey(
                    enabled = !busy && enabled && pin.isNotEmpty(),
                    onClick = { pin = pin.dropLast(1) },
                    modifier = Modifier.semantics { contentDescription = delete },
                ) { Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, tint = KidsColors.White) }
            }
        }
        if (onCancel != null) {
            Spacer(Modifier.height(22.dp))
            KidsQuietButton(text = stringResource(R.string.pin_cancel), onClick = onCancel)
        }
    }
}

@Composable
private fun PinKey(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(76.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(KidsColors.PanelRaised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
