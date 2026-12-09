package org.siloserver.silo.kids.ui.grownups

import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsTile
import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadsSearchTest {
    private fun tile(title: String, section: KidsSection) = KidsTile(title, title, section, artUrl = null, thumbhash = null, libraryId = 1)

    private val library = mapOf(
        KidsSection.Shows to listOf(tile("Bluey", KidsSection.Shows), tile("Sarah & Duck", KidsSection.Shows)),
        KidsSection.Films to listOf(tile("Pokémon Detective Pikachu", KidsSection.Films), tile("The Snowman", KidsSection.Films)),
    )

    @Test
    fun nothingTypedShowsEverything() {
        assertEquals(library, matching(library, "  "))
    }

    @Test
    fun everyWordMustMatchInAnyOrderAndCase() {
        assertEquals(listOf("The Snowman"), matching(library, "snow THE")[KidsSection.Films]?.map { it.title })
        assertEquals(emptyMap(), matching(library, "snow duck"))
    }

    @Test
    fun accentsDoNotMatter() {
        assertEquals(listOf("Pokémon Detective Pikachu"), matching(library, "pokemon").values.flatten().map { it.title })
    }

    @Test
    fun sectionsWithNoMatchAreDropped() {
        assertEquals(setOf(KidsSection.Shows), matching(library, "duck").keys)
    }
}
