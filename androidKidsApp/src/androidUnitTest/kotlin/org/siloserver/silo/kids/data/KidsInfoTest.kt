package org.siloserver.silo.kids.data

import org.siloserver.silo.model.catalog.FileVersion
import org.siloserver.silo.model.catalog.ItemDetail
import org.siloserver.silo.model.catalog.VersionChapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class KidsInfoTest {
    @Test
    fun aFilmsPageGathersEveryPictureOnceBackdropAndCoverFirst() {
        val detail = ItemDetail(
            contentId = "f1", type = "movie", title = "Frozen", runtime = 102,
            backdropUrl = "b.jpg", posterUrl = "p.jpg", logoUrl = "logo.png",
            versions = listOf(
                FileVersion(
                    fileId = 7,
                    chapters = listOf(VersionChapter(index = 0, thumbnailUrl = "c0.jpg"), VersionChapter(index = 1, thumbnailUrl = "b.jpg")),
                ),
            ),
        )
        val info = detail.toInfo(ItemKind.Film)
        assertEquals(listOf("b.jpg", "p.jpg", "c0.jpg"), info.pictures.map { it.url })
        assertEquals(2f / 3f, info.cover?.aspect)
        assertEquals("logo.png", info.logoUrl)
        // Few chapter pictures: stills come from the seek-bar previews of file 7.
        assertEquals(7, assertNotNull(info.stillsFrom).fileId)
    }

    @Test
    fun aStoryHasASquareCoverAndNoStills() {
        val info = ItemDetail(contentId = "b1", type = "audiobook", title = "The Gruffalo", posterUrl = "p.jpg")
            .toInfo(ItemKind.Story)
        assertEquals(1f, info.cover?.aspect)
        assertNull(info.stillsFrom)
        assertNull(info.logoUrl)
    }

    @Test
    fun stillsAreSpreadThroughTheMiddleMissingTheOpeningAndCredits() {
        val moments = KidsStills.momentsIn(total = 600, count = 12)
        assertEquals(12, moments.size)
        assertEquals(60, moments.first())
        assertEquals(510, moments.last())
        assertEquals(moments.sorted(), moments)
        assertEquals(listOf(0), KidsStills.momentsIn(total = 1, count = 12))
        assertEquals(emptyList(), KidsStills.momentsIn(total = 0, count = 12))
    }
}
