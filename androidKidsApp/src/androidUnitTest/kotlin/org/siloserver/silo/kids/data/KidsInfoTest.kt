package org.siloserver.silo.kids.data

import org.siloserver.silo.model.catalog.ItemDetail
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KidsInfoTest {
    @Test
    fun aFilmsPageHasItsBackdropCoverAndLogo() {
        val info = ItemDetail(
            contentId = "f1", type = "movie", title = "Frozen", runtime = 102,
            backdropUrl = "b.jpg", posterUrl = "p.jpg", logoUrl = "logo.png",
        ).toInfo(ItemKind.Film)
        assertEquals("b.jpg", info.backdrop?.url)
        assertEquals(2f / 3f, info.cover?.aspect)
        assertEquals("logo.png", info.logoUrl)
        assertEquals(102, info.runtimeMinutes)
    }

    @Test
    fun aStoryHasASquareCoverAndNoLogo() {
        val info = ItemDetail(contentId = "b1", type = "audiobook", title = "The Gruffalo", posterUrl = "p.jpg", logoUrl = "logo.png")
            .toInfo(ItemKind.Story)
        assertEquals(1f, info.cover?.aspect)
        assertNull(info.logoUrl)
    }

    @Test
    fun aFilmIsPartWatchedOnlyBetweenHalfAMinuteInAndNearlyTheEnd() {
        assertEquals(0.5f, progressOf(played = false, positionSeconds = 3000.0, durationSeconds = 6000.0))
        assertEquals(0f, progressOf(played = false, positionSeconds = 20.0, durationSeconds = 6000.0))
        assertEquals(0f, progressOf(played = false, positionSeconds = 5990.0, durationSeconds = 6000.0))
        assertEquals(0f, progressOf(played = true, positionSeconds = 3000.0, durationSeconds = 6000.0))
        assertEquals(0f, progressOf(played = false, positionSeconds = null, durationSeconds = 6000.0))
    }
}
