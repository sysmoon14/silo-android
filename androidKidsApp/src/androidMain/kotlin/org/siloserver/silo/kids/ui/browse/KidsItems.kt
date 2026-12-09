package org.siloserver.silo.kids.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.siloserver.silo.common.ui.components.DefaultArtworkKind
import org.siloserver.silo.kids.R
import org.siloserver.silo.kids.data.FilmRule
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsExtra
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsRow
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.RowStyle
import org.siloserver.silo.kids.ui.components.KidsArt
import org.siloserver.silo.kids.ui.components.KidsProgressBar
import org.siloserver.silo.kids.ui.components.NumberBadge
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsType

/** Where a tap on a picture leads. */
class ItemRoutes(
    val onShow: (seriesId: String, libraryId: Int?) -> Unit,
    /** [approved] is true when a grown-up has just entered the PIN for it. */
    val onWatch: (contentId: String, approved: Boolean) -> Unit,
    val onStory: (contentId: String, libraryId: Int?) -> Unit,
    val onSong: (contentId: String) -> Unit,
)

/**
 * Gives [content] a way to open any item, asking for the grown-ups' PIN first
 * when films need it.
 */
@Composable
fun OpensItems(
    routes: ItemRoutes,
    settings: KidsSettings,
    isPin: (String) -> Boolean,
    onOpened: (KidsItem) -> Unit = {},
    content: @Composable (open: (KidsItem) -> Unit) -> Unit,
) {
    var gateFor by remember { mutableStateOf<KidsItem?>(null) }
    val open: (KidsItem) -> Unit = { item ->
        onOpened(item)
        when (item.kind) {
            ItemKind.Show -> routes.onShow(item.id, item.libraryId)
            ItemKind.Episode -> routes.onWatch(item.id, false)
            ItemKind.Story -> routes.onStory(item.id, item.libraryId)
            ItemKind.Song -> routes.onSong(item.id)
            ItemKind.Film -> if (settings.films == FilmRule.AskGrownUp) gateFor = item else routes.onWatch(item.id, false)
        }
    }
    Box(Modifier.fillMaxSize()) {
        content(open)
        gateFor?.let { film ->
            GrownUpsGate(
                isPin = isPin,
                onPassed = {
                    gateFor = null
                    routes.onWatch(film.id, true)
                },
                onDismiss = { gateFor = null },
                title = stringResource(R.string.gate_film_title),
                subtitle = stringResource(R.string.gate_film_subtitle),
            )
        }
    }
}

/** Gives [content] a way into the grown-ups' pages that asks for the PIN first. */
@Composable
fun BehindPin(isPin: (String) -> Boolean, onGrownUps: () -> Unit, content: @Composable (ask: () -> Unit) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        content { asking = true }
        if (asking) {
            GrownUpsGate(
                isPin = isPin,
                onPassed = {
                    asking = false
                    onGrownUps()
                },
                onDismiss = { asking = false },
            )
        }
    }
}

/** A row's name, said aloud and spelled out. */
@Composable
fun KidsRow.name(): String = title ?: stringResource(extra!!.label())

fun KidsExtra.label(): Int = when (this) {
    KidsExtra.KeepWatching -> R.string.row_keep_watching
    KidsExtra.Favourites -> R.string.row_favourites
    KidsExtra.Quick -> R.string.row_quick
    KidsExtra.Shows -> R.string.section_shows
    KidsExtra.Films -> R.string.section_films
    KidsExtra.Songs -> R.string.section_songs
    KidsExtra.Stories -> R.string.section_stories
}

fun KidsRow.icon(): ImageVector = when (extra) {
    KidsExtra.KeepWatching -> Icons.Rounded.PlayArrow
    KidsExtra.Favourites -> Icons.Rounded.Favorite
    KidsExtra.Quick -> Icons.Rounded.Bolt
    KidsExtra.Shows, KidsExtra.Films, KidsExtra.Songs, KidsExtra.Stories -> extra.section!!.icon()
    null -> Icons.Rounded.AutoAwesome
}

fun KidsSection.icon(): ImageVector = when (this) {
    KidsSection.Shows -> Icons.Rounded.Tv
    KidsSection.Films -> Icons.Rounded.Movie
    KidsSection.Songs -> Icons.Rounded.MusicNote
    KidsSection.Stories -> Icons.AutoMirrored.Rounded.MenuBook
}

/** One row: a heading to tap, then pictures to scroll sideways. */
@Composable
fun ItemRow(
    row: KidsRow,
    settings: KidsSettings,
    onHeading: (KidsRow, String) -> Unit,
    onItem: (KidsItem) -> Unit,
    modifier: Modifier = Modifier,
    start: Dp = 36.dp,
) {
    val name = row.name()
    Column(modifier.fillMaxWidth()) {
        RowHeading(row.icon(), name, onClick = { onHeading(row, name) }, modifier = Modifier.padding(start = start - 8.dp))
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = start),
            horizontalArrangement = Arrangement.spacedBy(if (row.style == RowStyle.Cards) 24.dp else 22.dp),
        ) {
            items(row.items, key = { it.id }) { item ->
                if (row.style == RowStyle.Cards) {
                    KeepCard(item, locked = settings.locks(item), onClick = { onItem(item) })
                } else {
                    ItemTile(item, locked = settings.locks(item), onClick = { onItem(item) })
                }
            }
        }
    }
}

/** A film shows a padlock when a grown-up has to enter the PIN for it. */
fun KidsSettings.locks(item: KidsItem): Boolean = item.kind == ItemKind.Film && films == FilmRule.AskGrownUp

/** A row's name with its picture, and an arrow: tap it to see the whole row. */
@Composable
fun RowHeading(icon: ImageVector, title: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { heading() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(KidsColors.Panel), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = KidsColors.Yellow, modifier = Modifier.size(28.dp))
        }
        Text(title, style = KidsType.Heading, color = KidsColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = KidsColors.Muted, modifier = Modifier.size(34.dp))
        }
    }
}

/**
 * One picture with its name underneath. Shows are round; films, stories and
 * songs are rounded squares with a little badge saying which; an episode is
 * a wide picture with its number.
 */
@Composable
fun ItemTile(item: KidsItem, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 150.dp, locked: Boolean = false) {
    val wide = item.kind == ItemKind.Episode
    val width = if (wide) size * 1.6f else size
    val shape = if (item.kind == ItemKind.Show) CircleShape else RoundedCornerShape(size * 0.18f)
    val description = item.episodeNumber?.takeIf { wide }?.let { stringResource(R.string.home_card_episode, item.title, it) }
        ?: item.title
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = item.title, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(width).height(size)) {
            KidsArt(
                url = item.artUrl,
                thumbhash = item.thumbhash,
                kind = item.kind.artwork(),
                modifier = Modifier.fillMaxSize().clip(shape).border(5.dp, KidsColors.White, shape),
            )
            if (wide && item.progress > 0.01f) {
                KidsProgressBar(
                    item.progress,
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 14.dp).fillMaxWidth(),
                    height = 8.dp,
                )
            }
            when {
                wide -> item.episodeNumber?.let { NumberBadge(it, Modifier.align(Alignment.TopStart).padding(10.dp), size = 40.dp) }
                item.kind != ItemKind.Show -> KindBadge(item.kind, Modifier.align(Alignment.BottomEnd).offsetBadge())
            }
            if (locked) LockBadge(Modifier.align(Alignment.TopStart).offsetBadge())
        }
        Text(
            item.title,
            style = KidsType.Label,
            color = KidsColors.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        )
    }
}

private fun Modifier.offsetBadge(): Modifier = padding(4.dp)

/** A small yellow disc saying what kind of thing a picture is. */
@Composable
private fun KindBadge(kind: ItemKind, modifier: Modifier = Modifier) {
    val icon = when (kind) {
        ItemKind.Film -> Icons.Rounded.Movie
        ItemKind.Story -> Icons.AutoMirrored.Rounded.MenuBook
        ItemKind.Song -> Icons.Rounded.MusicNote
        else -> return
    }
    Box(
        modifier.size(42.dp).shadow(6.dp, CircleShape, clip = false).clip(CircleShape).background(KidsColors.Yellow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun LockBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(42.dp).shadow(6.dp, CircleShape, clip = false).clip(CircleShape).background(KidsColors.White),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.film_needs_grown_up), tint = KidsColors.Ground, modifier = Modifier.size(24.dp))
    }
}

/** A part-watched episode or film, or the next episode, as a big wide card to play. */
@Composable
fun KeepCard(item: KidsItem, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 380.dp, locked: Boolean = false) {
    val description = item.episodeNumber?.let { stringResource(R.string.home_card_episode, item.title, it) }
        ?: stringResource(R.string.home_card_film, item.title)
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier = modifier
            .width(width)
            .height(width * 9f / 16f)
            .shadow(12.dp, shape, clip = false)
            .clip(shape)
            .border(5.dp, KidsColors.White, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        KidsArt(item.wideArtUrl ?: item.artUrl, if (item.wideArtUrl != null) item.wideThumbhash else item.thumbhash, Modifier.fillMaxSize(), kind = item.kind.artwork())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.4f to Color.Transparent, 1f to KidsColors.Night.copy(alpha = 0.88f)),
            ),
        )
        PlayDisc(84.dp, Modifier.align(Alignment.Center))
        if (item.upNext) {
            Text(
                stringResource(R.string.row_next),
                style = KidsType.Label,
                color = KidsColors.OnYellow,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .clip(CircleShape)
                    .background(KidsColors.Yellow)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (locked) LockBadge(Modifier.align(Alignment.TopStart).padding(12.dp))
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                item.episodeNumber?.let { NumberBadge(it, size = 40.dp) }
                Text(item.title, style = KidsType.Label, color = KidsColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.progress > 0.01f) KidsProgressBar(item.progress, Modifier.fillMaxWidth(), height = 10.dp)
        }
    }
}

/** The yellow play button that sits on a card. */
@Composable
fun PlayDisc(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).shadow(12.dp, CircleShape, clip = false).clip(CircleShape).background(KidsColors.Yellow),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = KidsColors.OnYellow, modifier = Modifier.size(size * 0.66f))
    }
}

fun ItemKind.artwork(): DefaultArtworkKind = when (this) {
    ItemKind.Show, ItemKind.Episode -> DefaultArtworkKind.Tv
    ItemKind.Film -> DefaultArtworkKind.Video
    ItemKind.Song, ItemKind.Story -> DefaultArtworkKind.Audiobook
}

/** How many tiles of [tile] width fit across [width], with [gap] between. */
fun columnsFor(width: Dp, tile: Dp, gap: Dp): Int = ((width + gap) / (tile + gap)).toInt().coerceAtLeast(1)
