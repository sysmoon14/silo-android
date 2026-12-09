package org.siloserver.silo.kids.data

import org.siloserver.silo.model.catalog.ItemDetail

/** One picture and its shape, width over height. */
data class KidsPicture(val url: String, val thumbhash: String?, val aspect: Float)

/** What an item's own page shows before it plays. */
data class KidsInfo(
    val id: String,
    val kind: ItemKind,
    val title: String,
    /** The show an episode belongs to. */
    val showTitle: String? = null,
    val episodeNumber: Int? = null,
    val overview: String? = null,
    val runtimeMinutes: Int? = null,
    /** The title drawn as a picture, when the server has one. */
    val logoUrl: String? = null,
    /** The big picture behind the page. */
    val backdrop: KidsPicture? = null,
    /** The tall (or square) cover. */
    val cover: KidsPicture? = null,
)

/** Turns a server item into its page. */
internal fun ItemDetail.toInfo(kind: ItemKind): KidsInfo {
    val coverAspect = if (kind == ItemKind.Story || kind == ItemKind.Song) 1f else 2f / 3f
    val wide = 16f / 9f
    val backdrop = picture(backdropUrl, backdropThumbhash, wide) ?: picture(seriesBackdropUrl, seriesBackdropThumbhash, wide)
    val cover = picture(posterUrl, posterThumbhash, if (posterIsEpisodeStill == true) wide else coverAspect)
        ?: picture(seasonPosterUrl, seasonPosterThumbhash, 2f / 3f)
        ?: picture(seriesPosterUrl, seriesPosterThumbhash, 2f / 3f)
    return KidsInfo(
        id = contentId,
        kind = kind,
        title = title,
        showTitle = seriesTitle?.takeIf { kind == ItemKind.Episode },
        episodeNumber = episodeNumber?.takeIf { kind == ItemKind.Episode },
        overview = (overview ?: tagline)?.trim()?.takeIf { it.isNotEmpty() },
        runtimeMinutes = runtime.takeIf { it > 0 } ?: versions.firstOrNull()?.duration?.takeIf { it > 0 }?.let { (it / 60).toInt() },
        logoUrl = logoUrl?.takeIf { it.isNotBlank() && kind == ItemKind.Film },
        backdrop = backdrop,
        cover = cover,
    )
}

private fun picture(url: String?, thumbhash: String?, aspect: Float): KidsPicture? =
    url?.takeIf { it.isNotBlank() }?.let { KidsPicture(it, thumbhash, aspect) }
