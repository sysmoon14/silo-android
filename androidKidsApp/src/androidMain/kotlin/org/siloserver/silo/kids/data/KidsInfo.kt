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
    /** How far through they got, from 0 to 1; 0 when not started or already watched. */
    val progress: Float = 0f,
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
        progress = progressOf(userData?.played == true, userData?.positionSeconds, userData?.durationSeconds ?: versions.firstOrNull()?.duration),
    )
}

/** Part-way through: past the first half minute and not finished. */
internal fun progressOf(played: Boolean, positionSeconds: Double?, durationSeconds: Double?): Float {
    if (played || positionSeconds == null || durationSeconds == null || durationSeconds <= 0) return 0f
    if (positionSeconds < STARTED_SECONDS) return 0f
    return (positionSeconds / durationSeconds).toFloat().takeIf { it < 0.98f }?.coerceIn(0f, 1f) ?: 0f
}

private const val STARTED_SECONDS = 30.0

private fun picture(url: String?, thumbhash: String?, aspect: Float): KidsPicture? =
    url?.takeIf { it.isNotBlank() }?.let { KidsPicture(it, thumbhash, aspect) }
