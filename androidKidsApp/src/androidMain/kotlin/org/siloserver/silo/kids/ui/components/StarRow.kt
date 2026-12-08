package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.siloserver.silo.kids.ui.theme.KidsColors

/**
 * Today's time as stars. Each entry of [stars] is how full that star is, from
 * 0 to 1; a star drains from its right edge as the child watches.
 */
@Composable
fun StarRow(
    stars: List<Float>,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    full: Color = KidsColors.Yellow,
    empty: Color = KidsColors.Indigo,
) {
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(size / 5),
    ) {
        stars.forEach { fill ->
            Box {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = empty, modifier = Modifier.size(size))
                if (fill > 0f) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        tint = full,
                        modifier = Modifier
                            .size(size)
                            .drawWithContent {
                                clipRect(right = this.size.width * fill.coerceIn(0f, 1f)) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    )
                }
            }
        }
    }
}
