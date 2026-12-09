package org.siloserver.silo.kids.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.siloserver.silo.common.ui.components.DefaultArtworkKind
import org.siloserver.silo.common.ui.components.ThumbhashImage
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** A poster or still, with Silo's stand-in picture when there is none. */
@Composable
fun KidsArt(
    url: String?,
    thumbhash: String?,
    modifier: Modifier = Modifier,
    kind: DefaultArtworkKind = DefaultArtworkKind.Tv,
    /** [ContentScale.Fit] shows the whole picture, on whatever is behind it. */
    contentScale: ContentScale = ContentScale.Crop,
) {
    // A whole picture sits on whatever is behind it, not on a panel.
    val ground = if (contentScale == ContentScale.Fit) Modifier else Modifier.background(KidsColors.Panel)
    Box(modifier.then(ground)) {
        ThumbhashImage(
            url = url,
            thumbhash = thumbhash,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            defaultArtwork = kind,
        )
    }
}

/** A round button with a picture on it: the child's controls never use words alone. */
@Composable
fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    container: Color = KidsColors.White,
    content: Color = KidsColors.Ground,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(8.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(container)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * 0.56f))
    }
}

/** How far through something is: yellow on a quiet track. */
@Composable
fun KidsProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    track: Color = KidsColors.White.copy(alpha = 0.28f),
    fill: Color = KidsColors.Yellow,
) {
    Box(modifier.height(height).clip(CircleShape).background(track)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(fill),
        )
    }
}

/** An episode's number in a circle. */
@Composable
fun NumberBadge(
    number: Int,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    container: Color = KidsColors.White,
    content: Color = KidsColors.Ground,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(container).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            style = if (size >= 56.dp) KidsType.Heading else KidsType.Label,
            color = content,
            maxLines = 1,
        )
    }
}

/** A big round picture with its name underneath: a show, film, story or song on Home. */
@Composable
fun RoundTile(
    title: String,
    artUrl: String?,
    thumbhash: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    kind: DefaultArtworkKind = DefaultArtworkKind.Tv,
) {
    Column(
        modifier = modifier
            .width(size)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .clickable(role = Role.Button, onClickLabel = title, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KidsArt(
            url = artUrl,
            thumbhash = thumbhash,
            kind = kind,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(5.dp, KidsColors.White, CircleShape),
        )
        Text(
            title,
            style = KidsType.Label,
            color = KidsColors.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        )
    }
}
