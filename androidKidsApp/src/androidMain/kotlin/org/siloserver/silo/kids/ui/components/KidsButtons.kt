package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** The one yellow button a screen may have: the way forward. */
@Composable
fun KidsPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    KidsPill(
        text = text,
        onClick = onClick,
        modifier = modifier.shadow(if (enabled) 10.dp else 0.dp, CircleShape, clip = false),
        container = KidsColors.Yellow,
        content = KidsColors.OnYellow,
        enabled = enabled,
        busy = busy,
        padding = PaddingValues(horizontal = 40.dp, vertical = 18.dp),
    )
}

/** Every other button: quiet, on the cobalt ground. */
@Composable
fun KidsQuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    KidsPill(
        text = text,
        onClick = onClick,
        modifier = modifier,
        container = KidsColors.Panel,
        content = KidsColors.White,
        enabled = enabled,
        busy = busy,
        padding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
    )
}

@Composable
private fun KidsPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    container: Color,
    content: Color,
    enabled: Boolean,
    busy: Boolean,
    padding: PaddingValues,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            // A faded yellow turns muddy on cobalt, so a button that can't be
            // pressed yet takes the panel colour instead.
            .background(if (enabled) container else KidsColors.Panel)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 56.dp)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        val shown = if (enabled) content else KidsColors.Muted
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), color = shown, strokeWidth = 3.dp)
            }
            Text(text, style = KidsType.Button, color = shown, maxLines = 1)
        }
    }
}
