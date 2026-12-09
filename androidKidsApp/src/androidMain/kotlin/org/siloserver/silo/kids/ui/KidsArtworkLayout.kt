package org.siloserver.silo.kids.ui

import org.siloserver.silo.kids.ui.components.STAGE_WIDTH
import org.siloserver.silo.network.ArtworkWidths
import org.siloserver.silo.repository.ArtworkLayout
import org.siloserver.silo.repository.ArtworkSurface

/**
 * How wide Silo Kids draws each kind of artwork, so the server can send
 * pictures of that size instead of full-size ones.
 *
 * Every screen is drawn on a stage 1280 units wide (see `KidsStage`), so a
 * width here is in stage units, turned into pixels by the screen's real width.
 */
class KidsArtworkLayout(
    /** The screen's longer side in pixels: the app only runs in landscape. */
    private val screenWidthPx: () -> Int,
) : ArtworkLayout {
    override fun widths(surface: ArtworkSurface, cardScale: Float): ArtworkWidths {
        val scale = screenWidthPx() / STAGE_WIDTH
        return when (surface) {
            // Keep watching cards, and the round tiles: a backdrop with the logo on it.
            // Lists, search and favourites draw the same tiles, so they ask for the same sizes:
            // a full-size backdrop for each tile is what made pictures slow to appear.
            ArtworkSurface.HOME, ArtworkSurface.DISCOVER, ArtworkSurface.SIMILAR, ArtworkSurface.BROWSE ->
                ArtworkWidths.ofDp(scale, poster = HOME_POSTER, backdrop = HOME_BACKDROP, logo = TILE_LOGO)
            // A show's page: its art fills the left half; its logo sits above Play.
            ArtworkSurface.DETAIL -> ArtworkWidths.ofDp(scale, poster = DETAIL_POSTER, backdrop = STAGE_WIDTH, logo = DETAIL_LOGO)
            ArtworkSurface.EPISODES, ArtworkSurface.SEASON_EPISODES -> ArtworkWidths.ofDp(scale, still = EPISODE_STILL)
        }
    }

    private companion object {
        const val HOME_POSTER = 220f
        const val HOME_BACKDROP = 400f
        const val TILE_LOGO = 200f
        const val DETAIL_POSTER = 420f
        const val DETAIL_LOGO = 420f
        const val EPISODE_STILL = 300f
    }
}
